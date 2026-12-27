/* Stereo PCM feeder for the NDS32 controller. The main loop does the
 * fractional-rate conversion. The link interrupt only mixes one block. */
#include "bt_pcm.h"

#if BT_PCM_RING_FRAMES < 512 || BT_PCM_RING_FRAMES > 16384 || (BT_PCM_RING_FRAMES & (BT_PCM_RING_FRAMES - 1))
#error "BT_PCM_RING_FRAMES must be a power of two from 512 to 16384"
#endif
#if BT_PCM_DEFAULT_VOLUME > 100 || BT_PCM_DEFAULT_VOLUME < 0
#error "BT_PCM_DEFAULT_VOLUME must be 0..100"
#endif
#define MASK (BT_PCM_RING_FRAMES - 1u)
#define ONE (147u << 16)
#define STEP48 (160u << 16)
#define MAX_PPM 2000

/* Only one NDS32 core accesses this queue. The producer can be interrupted
 * by the consumer but cannot preempt it. Aligned word accesses are indivisible
 * and both contexts use the same data cache. No DMA targets this memory.
 * Compiler barriers order data vs. publication without a libatomic dependency
 * on the Andes compiler. Host tests use acquire/release even with real threads. */
#if defined(__nds32__) || defined(__NDS32__)
static inline uint32_t load_word(const uint32_t *p)
{
    uint32_t x = *(const volatile uint32_t *)p;
    __asm__ volatile("" ::: "memory");
    return x;
}
static inline void store_word(uint32_t *p, uint32_t x)
{
    __asm__ volatile("" ::: "memory");
    *(volatile uint32_t *)p = x;
}
#else
#define load_word(p) __atomic_load_n((p), __ATOMIC_ACQUIRE)
#define store_word(p,v) __atomic_store_n((p), (v), __ATOMIC_RELEASE)
#endif

/* Unsigned indices wrap naturally. Only the writer advances head. Only
 * the reader advances tail, including when a stream is cancelled. */
static uint32_t ring[BT_PCM_RING_FRAMES];
static uint32_t head, tail, flush_at, epoch;
static uint32_t volume = BT_PCM_DEFAULT_VOLUME;
static uint32_t active, underruns, ppm_offset = MAX_PPM;
static struct {
    uint32_t rate, phase, short_writes;
    int32_t left, right;
} src;
static struct {
    uint32_t epoch, gain;
    int32_t fill_q8;
} dst;

static inline uint32_t pack_lr(int32_t left, int32_t right)
{
    return (uint32_t)(uint16_t)left | ((uint32_t)(uint16_t)right << 16);
}

static inline int32_t clip16(int32_t x)
{
    return x > 32767 ? 32767 : x < -32768 ? -32768 : x;
}

void bt_pcm_set_volume(unsigned percent)
{
    store_word(&volume, percent > 100u ? 100u : percent);
}

void bt_pcm_stop(void)
{
    src.rate = src.phase = 0;
    store_word(&flush_at, load_word(&head));
    store_word(&epoch, load_word(&epoch) + 1u);
}

unsigned bt_pcm_writable(void)
{
    uint32_t free_frames = BT_PCM_RING_FRAMES - (load_word(&head) - load_word(&tail));
    /* A 0.2% slowdown can emit a second frame at the start of a chunk. */
    return free_frames ? (free_frames * 998u) / 1000u : 0;
}

void bt_pcm_stats(BtPcmStats *stats)
{
    if (!stats) return;
    stats->queued = load_word(&head) - load_word(&tail);
    stats->input_hz = src.rate;
    stats->short_writes = src.short_writes;
    stats->underruns = load_word(&underruns);
    stats->running = load_word(&active);
    stats->volume = load_word(&volume);
    stats->correction_ppm = (int32_t)load_word(&ppm_offset) - MAX_PPM;
}

static inline int32_t interpolate(int32_t a, int32_t b, int32_t f)
{
    /* |b-a| <= 65535, f <= 32768. Arithmetic right shift on NDS32/GCC. */
    return a + (((b - a) * f + 16384) >> 15);
}

unsigned bt_pcm_push(const int16_t *lr, unsigned frames, unsigned hz)
{
    uint32_t h, free_frames, step, phase, i;
    int32_t left, right, correction;
    if (!lr || !frames || (hz != 44100u && hz != 48000u)) return 0;
    if (src.rate && src.rate != hz) bt_pcm_stop();
    h = load_word(&head);
    free_frames = BT_PCM_RING_FRAMES - (h - load_word(&tail));
    /* In units of 1/(147 * 65536) input periods the nominal 48->44.1
     * step is exactly 160/147. Preserve the phase across every packet. */
    step = hz == 48000u ? STEP48 : ONE;
    correction = src.rate ? (int32_t)load_word(&ppm_offset) - MAX_PPM : 0;
    step = (uint32_t)((int32_t)step + ((int32_t)(step / 1000u) * correction) / 1000);
    phase = src.phase;
    left = src.left;
    right = src.right;
    for (i = 0; i < frames; ++i) {
        int32_t l = lr[0], r = lr[1];
        if (phase == 0 || phase == ONE) {
            if (!free_frames) break;
            ring[h++ & MASK] = pack_lr(l, r);
            --free_frames;
            phase = step;
        } else {
            /* At most two outputs per input. Reserve both before touching
             * the state, so a retry on a full queue is sample-exact. */
            unsigned outputs = (unsigned)(phase <= ONE) + (unsigned)(phase + step <= ONE);
            if (free_frames < outputs) break;
            free_frames -= outputs;
            while (phase <= ONE) {
                int32_t f = (int32_t)((phase + 147u) / 294u);
                ring[h++ & MASK] = pack_lr(interpolate(left, l, f), interpolate(right, r, f));
                phase += step;
            }
            phase -= ONE;
        }
        left = l;
        right = r;
        lr += 2;
    }
    if (i < frames) ++src.short_writes;
    if (i) {
        src.rate = hz;
        src.phase = phase;
        src.left = left;
        src.right = right;
        store_word(&head, h);
    }
    return i;
}

/* Smooth the occupancy over ~186 ms so bursts of decoded SBC frames have
 * little influence on pitch. A slow bounded correction absorbs clock skew.
 * The dead zone also keeps normal synchronous 44.1 kHz input bit-exact. */
static inline void steer(uint32_t available)
{
    int32_t error, ppm;
    dst.fill_q8 += (((int32_t)available << 8) - dst.fill_q8) >> 7;
    error = (dst.fill_q8 >> 8) - (int32_t)BT_PCM_PRIME_FRAMES;
    ppm = error > 64 ? (error - 64) * 4 : error < -64 ? (error + 64) * 4 : 0;
    if (ppm > MAX_PPM) ppm = MAX_PPM;
    if (ppm < -MAX_PPM) ppm = -MAX_PPM;
    store_word(&ppm_offset, (uint32_t)(ppm + MAX_PPM));
}

#if defined(__nds32__) && defined(__GNUC__)
__attribute__((optimize("O2")))
#endif
void bt_pcm_mix64(int32_t *play)
{
    uint32_t version = load_word(&epoch);
    uint32_t t = load_word(&tail), h = load_word(&head);
    uint32_t available, n, j;
    int32_t target, gain, delta, ramp;
    if (version != dst.epoch) {
        t = load_word(&flush_at);
        if (h - t > BT_PCM_RING_FRAMES) return;
        dst.epoch = version;
        dst.gain = 0;
        store_word(&active, 0);
        store_word(&ppm_offset, MAX_PPM);
        store_word(&tail, t);
    }
    if (version != load_word(&epoch)) return;
    available = h - t;
    if (!load_word(&active)) {
        if (available < BT_PCM_PRIME_FRAMES) return;
        store_word(&active, 1);
        dst.fill_q8 = (int32_t)BT_PCM_PRIME_FRAMES << 8;
    }
    steer(available);
    n = available < BT_PCM_BLOCK ? available : BT_PCM_BLOCK;
    target = (int32_t)((load_word(&volume) * 32768u + 50u) / 100u);
    gain = (int32_t)dst.gain;
    delta = target - gain;
    ramp = gain * (int32_t)BT_PCM_BLOCK;
    for (j = 0; j < n; ++j) {
        uint32_t sample = ring[(t + j) & MASK];
        uint32_t usb = (uint32_t)play[j];
        int32_t l, r;
        ramp += delta;
        gain = ramp >> 6;
        /* Fade the last block's worth of samples even if the queue
         * ends in the middle of the NEXT block. A refill ramps back up. */
        if (available - j <= BT_PCM_BLOCK) {
            int32_t limit = (target * (int32_t)(available - j - 1u)) >> 6;
            if (gain > limit) gain = limit;
        }
        l = (int16_t)usb + (((int32_t)(int16_t)sample * gain + 16384) >> 15);
        r = (int16_t)(usb >> 16) + (((int32_t)(int16_t)(sample >> 16) * gain + 16384) >> 15);
        play[j] = (int32_t)pack_lr(clip16(l), clip16(r));
    }
    dst.gain = (uint32_t)gain;
    store_word(&tail, t + n);
    if (available <= BT_PCM_BLOCK) {
        store_word(&active, 0);
        store_word(&ppm_offset, MAX_PPM);
        store_word(&underruns, load_word(&underruns) + 1u);
        dst.gain = 0;
    }
}
