/* Run on a host with the original SDK headers. Fake only the binary
 * decoder and (unless WITH_PCM) the mixer. No radio or USB required. */
#include <stdint.h>
#include <stdio.h>
#include <assert.h>
#include <string.h>
#include "r15_a2dp.h"
#include "sbc_frame_decoder.h"
#include "bt_pcm.h"

static A2dpAppFeatures features;
static unsigned decodes, in_callback, resets;
static int16_t decoded[256];
static void send_event(BT_A2DP_CALLBACK_EVENT event, uint8_t *buf, unsigned n)
{
    BT_A2DP_CALLBACK_PARAMS params = {0};
    if (event == BT_STACK_EVENT_A2DP_STREAM_DATA_TYPE)
        params.params.a2dpStreamDataType = (uint8_t)n;
    else {
        params.params.a2dpStreamParams.a2dpStreamDataLen = (uint16_t)n;
        params.params.a2dpStreamParams.a2dpStreamData = buf;
    }
    in_callback = 1;
    features.a2dpAppCallback(event, &params);
    in_callback = 0;
}
static void feed(uint8_t *buf, unsigned n)
{
    send_event(BT_STACK_EVENT_A2DP_STREAM_DATA_IND, buf, n);
}
static void start(void)
{
    send_event(BT_STACK_EVENT_A2DP_CONNECTED, NULL, 0);
    send_event(BT_STACK_EVENT_A2DP_STREAM_DATA_TYPE, NULL, 0);
    send_event(BT_STACK_EVENT_A2DP_STREAM_START, NULL, 0);
    r15_a2dp_poll();
}
int32_t sbc_frame_decoder_initialize(SBCFrameDecoderContext *ct)
{
    assert(!in_callback);
    ++resets;
    ct->pcm = decoded;
    return 20; /* SDK 0.1.12 does not return a defined status here. */
}
int32_t sbc_frame_decoder_decode(SBCFrameDecoderContext *ct, uint8_t *frame, int32_t length)
{
    unsigned i, channels;
    assert(!in_callback && frame[0] == 0x9c && frame[2] == 53);
    /* 16 blocks, 8 bands, 53 bits. Channel mode in bits 3-2. */
    switch ((frame[1] >> 2) & 3u) {
    case 0: assert(length == 114); channels = 1; break;
    case 1: assert(length == 224); channels = 2; break;
    case 2: assert(length == 118); channels = 2; break;
    default: assert(length == 119); channels = 2; break;
    }
    for (i = 4; i < (unsigned)length; ++i) assert(frame[i] == (uint8_t)i);
    if (frame[3] == 0xff) return -1;
    ++decodes;
    ct->num_channels = (int32_t)channels;
    ct->sample_rate = (frame[1] & 64) ? 48000 : 44100;
    ct->pcm_length = 128;
    for (i = 0; i < 128; ++i) {
        decoded[i*channels] = (int16_t)(2000+i);
        if (channels == 2) decoded[i*channels+1] = (int16_t)(-2000-(int)i);
    }
    return 0;
}
static void make_frame(uint8_t *p, unsigned cfg, unsigned n)
{
    unsigned i;
    p[0] = 0x9c; p[1] = (uint8_t)cfg; p[2] = 53; p[3] = 0;
    for (i = 4; i < n; ++i) p[i] = (uint8_t)i;
}
#ifndef WITH_PCM
static unsigned accepted, limit = 128, expect_mono, expect_hz = 44100, stopped;
void bt_pcm_stop(void) { assert(!in_callback); ++stopped; }
unsigned bt_pcm_writable(void) { return limit; }
unsigned bt_pcm_push(const int16_t *lr, unsigned frames, unsigned hz)
{
    unsigned i;
    assert(!in_callback && hz == expect_hz);
    if (frames > limit) frames = limit;
    for (i = 0; i < frames; ++i) {
        int x = (int)(2000u + (accepted & 127u));
        assert(lr[2*i] == x);
        assert(lr[2*i+1] == (expect_mono ? x : -x));
        ++accepted;
    }
    return frames;
}
static void test_packets(void)
{
    uint8_t audio[119*6], noise[4100] = {0};
    unsigned i; R15A2dpStats stats;
    start();
    for (i = 0; i < 6; ++i) make_frame(audio+i*119, 0xbd, 119);
    feed(audio, 1); r15_a2dp_poll();
    feed(audio+1, 117); r15_a2dp_poll();
    assert(decodes == 0);
    feed(audio+118, sizeof(audio)-118);
    r15_a2dp_poll(); assert(decodes == 4 && accepted == 512);
    r15_a2dp_poll(); assert(decodes == 6 && accepted == 768);
    /* Repeated wraps including headers crossing the end of the FIFO. */
    for (i = 0; i < 4096; ++i) {
        feed(audio, 119);
        r15_a2dp_poll();
    }
    assert(decodes == 4102 && accepted == decodes*128);
    make_frame(audio, 0xf1, 114); expect_hz = 48000; expect_mono = 1;
    limit = 7;
    feed(audio, 114); r15_a2dp_poll(); assert(accepted % 128 == 7);
    for (i = 0; i < 20; ++i) r15_a2dp_poll();
    assert(accepted == decodes*128);
    expect_mono = 0; expect_hz = 44100; limit = 128;
    make_frame(audio, 0xb5, 224); feed(audio, 224); r15_a2dp_poll();
    make_frame(audio, 0xb9, 118); feed(audio, 118); r15_a2dp_poll();
    assert(decodes == 4105 && accepted == decodes*128);
    feed(noise, 350); feed(audio, 118); r15_a2dp_poll();
    assert(decodes == 4105); r15_a2dp_poll();
    assert(decodes == 4106);
    audio[3] = 0xff; feed(audio, 118); r15_a2dp_poll();
    audio[3] = 0; feed(audio, 118); r15_a2dp_poll();
    assert(decodes == 4107 && resets == 2);
    limit = 0; feed(audio, 118); r15_a2dp_poll(); assert(decodes == 4107);
    limit = 128; feed(noise, sizeof(noise)); r15_a2dp_poll();
    r15_a2dp_stats(&stats);
    assert(stats.dropped_packets == 1 && stats.queued_bytes == 0);
    assert(stats.decode_errors == 1 && stats.skipped_bytes == 350);
    send_event(BT_STACK_EVENT_A2DP_STREAM_DATA_TYPE, NULL, 1);
    feed(audio, 118); r15_a2dp_poll(); r15_a2dp_poll();
    assert(decodes == 4107);
    start();
    limit = 1; feed(audio, 118); r15_a2dp_poll();
    i = stopped;
    send_event(BT_STACK_EVENT_A2DP_STREAM_SUSPEND, NULL, 0);
    feed(audio, 118); r15_a2dp_poll(); r15_a2dp_poll();
    assert(stopped == i+1 && accepted % 128 == 1);
    send_event(BT_STACK_EVENT_A2DP_DISCONNECTED, NULL, 0); r15_a2dp_poll();
    r15_a2dp_stats(&stats);
    assert(!stats.connected && !stats.streaming && !stats.queued_bytes);
}
#else
static void test_packets(void)
{
    uint8_t audio[119*10]; unsigned i, j, nonzero = 0;
    int32_t block[64]; BtPcmStats m;
    for (i = 0; i < 10; ++i) make_frame(audio+i*119, 0xbd, 119);
    start();
    for (i = 0; i < 4; ++i) {
        feed(audio, sizeof(audio));
        for (j = 0; j < 16; ++j) {
            r15_a2dp_poll();
            memset(block, 0, sizeof block); bt_pcm_mix64(block);
            if (block[63]) {
                assert((int16_t)block[63] > 0 && (int16_t)((uint32_t)block[63] >> 16) < 0);
                ++nonzero;
            }
        }
    }
    bt_pcm_stats(&m); assert(m.running && m.queued && m.input_hz == 44100);
    assert(nonzero > 50);
    send_event(BT_STACK_EVENT_A2DP_STREAM_SUSPEND, NULL, 0); r15_a2dp_poll();
    for (j = 0; j < 64; ++j) block[j] = 123456;
    bt_pcm_mix64(block);
    for (j = 0; j < 64; ++j) assert(block[j] == 123456);
    bt_pcm_stats(&m); assert(!m.queued && !m.running);
}
#endif
static void test_io(void)
{
    MemHandle m;
    uint8_t buf[16], data[30], out[30];
    unsigned i;
    const unsigned compact = 2u * sizeof(void *) + 8u;
    memset(&m, 0x5a, sizeof m);
    for (i = 0; i < 30; ++i) data[i] = (uint8_t)i;
    mv_mopen(&m, buf, sizeof buf, NULL);
    assert(mv_mwrite(data, 2, 7, &m) == 14);
    assert(!mv_mwrite(data, 2, 1, &m));
    assert(mv_mread(out, 12, 1, &m) == 12);
    assert(mv_mwrite(data+14, 1, 13, &m) == 13);
    assert(mv_mread(out+12, 1, 17, &m) == 15);
    assert(!memcmp(out, data, 27));
    /* Same bytes hold BufferContext.io_handle in libAudioDecoderLibrary.a. */
    for (i = compact; i < sizeof m; ++i) assert(((uint8_t *)&m)[i] == 0x5a);
}
int main(void)
{
    r15_a2dp_register(&features);
    assert(features.a2dpAppCallback && features.a2dpAudioDataFormat == A2DP_AUDIO_DATA_SBC);
    test_io(); test_packets();
    printf("A2DP host checks OK, %u simulated SBC frames\n", decodes);
    return 0;
}
