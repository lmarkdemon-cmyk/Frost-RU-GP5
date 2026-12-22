/* Frost R15. Compressed SBC from the BP1048 A2DP sink to the backing-track
 * PCM mixer. One stack callback producer, one cooperative decoder consumer.
 * Only the PCM mixer runs in the audio link interrupt. */
#include "r15_a2dp.h"
#include "sbc_frame_decoder.h"
#include "bt_pcm.h"
#include <stddef.h>
#include <string.h>

#if defined(__nds32__) || defined(__NDS32__)
/* libBtStack_Std.a 0.1.12, A2dpAppInit and AppA2dpCallBack. */
typedef char check_a2dp_abi[
    offsetof(A2dpAppFeatures, a2dpAudioDataFormat) == 0 &&
    offsetof(A2dpAppFeatures, a2dpAppCallback) == 4 &&
    offsetof(BT_A2DP_CALLBACK_PARAMS, params.a2dpStreamDataType) == 8 &&
    offsetof(BT_A2DP_CALLBACK_PARAMS, params.a2dpStreamParams.a2dpStreamData) == 12 &&
    offsetof(BT_A2DP_CALLBACK_PARAMS, params.a2dpStreamParams.a2dpStreamDataLen) == 16 &&
    A2DP_AUDIO_DATA_SBC == 1 && BT_STACK_EVENT_A2DP_STREAM_DATA_IND == 6 &&
    BT_STACK_EVENT_A2DP_STREAM_DATA_TYPE == 7 ? 1 : -1];
#endif

#ifndef R15_SBC_RING_BYTES
#define R15_SBC_RING_BYTES 4096u
#endif
#if R15_SBC_RING_BYTES < 1024 || (R15_SBC_RING_BYTES & (R15_SBC_RING_BYTES - 1))
#error R15_SBC_RING_BYTES must be a power of two of at least 1024
#endif
#define SBC_MASK (R15_SBC_RING_BYTES - 1u)
/* SDK opens a 513-byte ring and reserves one byte for empty/full. */
#define SBC_MAX_BYTES 512u
#define SBC_MAX_SAMPLES 128u
#define SBC_POLL_FRAMES 4u
#define SBC_RESYNC_BYTES 256u

/* The BT stack owns event data only for the duration of the callback.
 * No media parsing, blocking calls or dynamic allocation in that path.
 * On this single-core target publish one aligned head after both copies. */
static uint8_t compressed[R15_SBC_RING_BYTES];
static volatile uint32_t head, tail, cut, epoch;
static volatile uint32_t connected, streaming, unsupported, packets, dropped;
static uint32_t applied_epoch, decoded, errors, skipped, rate;
static SBCFrameDecoderContext decoder;
static unsigned initialized, pending, consumed;
static const int16_t *samples;
static union {
    uint8_t encoded[SBC_MAX_BYTES + 3u];
    int16_t dual_mono[2u * SBC_MAX_SAMPLES];
} scratch;

static inline void publish(void) { __asm__ volatile ("" ::: "memory"); }

/* A new stream must never inherit a partial frame or PCM from the old one.
 * The next poll consumes the cut before it looks for another frame. */
static void stream_boundary(void)
{
    cut = head;
    publish();
    ++epoch;
}

static void receive_sbc(const uint8_t *data, unsigned bytes)
{
    uint32_t h = head;
    unsigned pos = h & SBC_MASK, first = R15_SBC_RING_BYTES - pos;
    if (!bytes) return;
    if (!data || bytes > R15_SBC_RING_BYTES || h - tail > R15_SBC_RING_BYTES - bytes) {
        ++dropped;
        stream_boundary();
        return;
    }
    if (first > bytes) first = bytes;
    memcpy(compressed + pos, data, first);
    if (bytes > first) memcpy(compressed, data + first, bytes - first);
    publish();
    head = h + bytes;
    ++packets;
}

static void a2dp_event(BT_A2DP_CALLBACK_EVENT event, BT_A2DP_CALLBACK_PARAMS *p)
{
    switch (event) {
    case BT_STACK_EVENT_A2DP_CONNECTED:
        connected = 1;
        unsupported = streaming = 0;
        stream_boundary();
        break;
    case BT_STACK_EVENT_A2DP_STREAM_DATA_TYPE:
        /* This event uses 0 = SBC, 1 = AAC. The configuration uses bit masks. */
        unsupported = !p || p->params.a2dpStreamDataType != 0;
        stream_boundary();
        break;
    case BT_STACK_EVENT_A2DP_STREAM_START:
        connected = streaming = 1;
        stream_boundary();
        break;
    case BT_STACK_EVENT_A2DP_STREAM_DATA_IND:
        if (streaming && !unsupported && p) {
            const BT_A2DP_STREAM_PARAMS *s = &p->params.a2dpStreamParams;
            receive_sbc(s->a2dpStreamData, s->a2dpStreamDataLen);
        }
        break;
    case BT_STACK_EVENT_A2DP_STREAM_SUSPEND:
        streaming = 0;
        stream_boundary();
        break;
    case BT_STACK_EVENT_A2DP_DISCONNECTED:
    case BT_STACK_EVENT_A2DP_CONNECT_TIMEOUT:
        connected = streaming = unsupported = 0;
        stream_boundary();
        break;
    default:
        break;
    }
}

static void discard_old_stream(void)
{
    uint32_t seen = epoch;
    publish();
    tail = cut;
    initialized = pending = consumed = rate = 0;
    samples = NULL;
    bt_pcm_stop();
    applied_epoch = seen;
}

void r15_a2dp_reset(void)
{
    connected = streaming = unsupported = 0;
    stream_boundary();
    discard_old_stream();
}

void r15_a2dp_register(A2dpAppFeatures *features)
{
    if (!features) return;
    r15_a2dp_reset();
    features->a2dpAudioDataFormat = A2DP_AUDIO_DATA_SBC;
    features->a2dpAppCallback = a2dp_event;
}

/* Parse one SBC header. Packets may contain several complete frames or
 * only part of a frame. In dual-channel mode each channel has a bitpool. */
static unsigned sbc_length(uint32_t start)
{
    unsigned cfg, pool, mode, bands, blocks, channels, bits, n;
    if (compressed[start & SBC_MASK] != 0x9cu) return 0;
    cfg = compressed[(start + 1u) & SBC_MASK];
    pool = compressed[(start + 2u) & SBC_MASK];
    mode = (cfg >> 2) & 3u;
    bands = (cfg & 1u) ? 8u : 4u;
    blocks = 4u * (1u + ((cfg >> 4) & 3u));
    channels = mode == 0 ? 1u : 2u;
    if (pool < 2u || pool > 250u || pool > bands * (mode < 2u ? 16u : 32u)) return 0;
    bits = 4u * bands * channels + blocks * pool * (mode == 1u ? 2u : 1u);
    if (mode == 3u) bits += bands;
    n = 4u + (bits + 7u) / 8u;
    return n <= SBC_MAX_BYTES ? n : 0;
}

/* Decode at most one complete frame into the SDK-owned PCM workspace.
 * A short mixer write keeps that workspace alive until the next poll. */
static int decode_one(uint32_t t, unsigned bytes)
{
    unsigned i, pos = t & SBC_MASK, first = R15_SBC_RING_BYTES - pos;
    if (first > bytes) first = bytes;
    memcpy(scratch.encoded, compressed + pos, first);
    if (bytes > first) memcpy(scratch.encoded + first, compressed, bytes - first);
    publish();
    tail = t + bytes;
    if (!initialized) {
        /* SDK 0.1.12 initializes the context, but its binary leaves the
         * address of frame[] in r0. Only decode() returns a status. */
        (void)sbc_frame_decoder_initialize(&decoder);
        initialized = 1;
    }
    if (sbc_frame_decoder_decode(&decoder, scratch.encoded, (int32_t)bytes) != 0 ||
        !decoder.pcm || decoder.pcm_length < 1 || decoder.pcm_length > (int32_t)SBC_MAX_SAMPLES ||
        (decoder.sample_rate != 44100 && decoder.sample_rate != 48000) ||
        (decoder.num_channels != 1 && decoder.num_channels != 2)) return 0;
    rate = (unsigned)decoder.sample_rate;
    pending = (unsigned)decoder.pcm_length;
    consumed = 0;
    samples = decoder.pcm;
    if (decoder.num_channels == 1) {
        for (i = 0; i < pending; ++i)
            scratch.dual_mono[2u*i] = scratch.dual_mono[2u*i + 1u] = decoder.pcm[i];
        samples = scratch.dual_mono;
    }
    ++decoded;
    return 1;
}

void r15_a2dp_poll(void)
{
    unsigned budget = SBC_POLL_FRAMES, scan = SBC_RESYNC_BYTES;
    for (;;) {
        uint32_t t, available;
        unsigned n;
        if (epoch != applied_epoch) { discard_old_stream(); return; }
        if (!streaming || unsupported) return;
        if (pending) {
            n = bt_pcm_push(samples + 2u * consumed, pending, rate);
            consumed += n;
            pending -= n;
            if (pending) return;
        }
        if (!budget || !scan || !bt_pcm_writable()) return;
        t = tail;
        available = head - t;
        publish();
        if (available < 4u) return;
        n = sbc_length(t);
        if (!n) {
            ++skipped;
            --scan;
            tail = t + 1u;
            continue;
        }
        if (available < n) return;
        --budget;
        if (!decode_one(t, n)) {
            initialized = 0;
            ++errors;
        }
    }
}

void r15_a2dp_stats(R15A2dpStats *out)
{
    if (!out) return;
    out->connected = connected;
    out->streaming = streaming;
    out->unsupported = unsupported;
    out->queued_bytes = head - tail;
    out->hz = rate;
    out->packets = packets;
    out->decoded_frames = decoded;
    out->dropped_packets = dropped;
    out->decode_errors = errors;
    out->skipped_bytes = skipped;
}

#ifndef R15_A2DP_EXTERNAL_IO
/* The decoder uses the compact byte ring in SDK audio/src/mvstdio.c.
 * The public MemHandle is larger. On Andes the binary starts its bit reader
 * at +0x133c, only 16 bytes after the handle at +0x132c, so a write to
 * MemHandle.cb would overwrite that reader's io_handle. Copy just the
 * compact representation, with no dependence on type punning. */
typedef struct {
    uint8_t *addr;
    uint32_t cap;
    uint16_t wp, rp;
    mv_mread_callback_t cb;
} MvRing;
#if defined(__nds32__) || defined(__NDS32__)
typedef char check_mv_ring_size[sizeof(MvRing) == 16 ? 1 : -1];
#endif

void mv_mopen(MemHandle *m, uint8_t *buf, uint32_t cap, mv_mread_callback_t cb)
{
    MvRing s = { buf, cap, 0, 0, cb };
    memcpy(m, &s, sizeof s);
}

uint32_t mv_mwrite(void *src, uint32_t size, uint32_t count, void *handle)
{
    MvRing s;
    uint32_t bytes, room, first;
    if (!handle || !src || !count || !size) return 0;
    memcpy(&s, handle, sizeof s);
    if (!s.addr || s.cap > UINT16_MAX || s.wp >= s.cap || s.rp >= s.cap) return 0;
    room = (s.wp < s.rp ? 0u : s.cap) + s.rp - s.wp;
    if (count > (room - 1u) / size) return 0;
    bytes = count * size;
    first = s.cap - s.wp;
    if (first > bytes) first = bytes;
    memcpy(s.addr + s.wp, src, first);
    if (bytes > first) memcpy(s.addr, (const uint8_t *)src + first, bytes - first);
    s.wp = (uint16_t)((s.wp + bytes) % s.cap);
    memcpy(handle, &s, sizeof s);
    return bytes;
}

uint32_t mv_mread(void *dst, uint32_t size, uint32_t count, void *handle)
{
    MvRing s;
    uint32_t bytes, available, first;
    if (!handle || !dst || !count || !size || count > UINT32_MAX / size) return 0;
    memcpy(&s, handle, sizeof s);
    if (!s.addr || s.cap > UINT16_MAX || s.wp >= s.cap || s.rp >= s.cap) return 0;
    bytes = size * count;
    available = (s.wp < s.rp ? s.cap : 0u) + s.wp - s.rp;
    if (available > bytes) available = bytes;
    first = s.cap - s.rp;
    if (first > available) first = available;
    memcpy(dst, s.addr + s.rp, first);
    if (available > first) memcpy((uint8_t *)dst + first, s.addr, available - first);
    s.rp = (uint16_t)((s.rp + available) % s.cap);
    memcpy(handle, &s, sizeof s);
    if (s.cb && bytes > available)
        available += s.cb((uint8_t *)dst + available, bytes - available);
    return available;
}

/* An open memory stream may be refilled. The shared bit reader also
 * references file operations, which are unavailable in this firmware. */
int32_t mv_meom(void *handle) { (void)handle; return 0; }
int32_t mv_feof(void *file) { (void)file; return 1; }
uint32_t mv_fread(void *dst, uint32_t size, uint32_t count, void *file)
{
    (void)dst; (void)size; (void)count; (void)file;
    return 0;
}
#endif
