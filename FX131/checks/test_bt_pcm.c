/* Run on a host, not on the pedal. No Bluetooth or USB hardware needed.
 * gcc -std=c99 -O2 -Wall -Wextra -Werror bt_pcm.c test_bt_pcm.c -o test_bt_pcm
 * Optional: -DBT_PCM_THREADS -pthread for the additional concurrent test.
 * Optional: -DBT_PCM_RING_FRAMES=1024 for a smaller RAM configuration. */
#include "bt_pcm.h"
#include <assert.h>
#include <stdio.h>
#include <string.h>
#include <stdlib.h>

#define CAP BT_PCM_RING_FRAMES
#define PRE BT_PCM_PRIME_FRAMES
#define N BT_PCM_BLOCK
static int16_t pcm[2 * (CAP + 128u)];
static int32_t guarded[N + 2u];
static int32_t *const out = guarded + 1;

static int32_t pack(int l, int r)
{
    return (int32_t)((uint16_t)l | ((uint32_t)(uint16_t)r << 16));
}
static int left(unsigned j) { return (int16_t)out[j]; }
static int right(unsigned j) { return (int16_t)((uint32_t)out[j] >> 16); }
static BtPcmStats snapshot(void)
{
    BtPcmStats s;
    bt_pcm_stats(&s);
    assert(s.queued <= CAP && s.correction_ppm >= -2000 && s.correction_ppm <= 2000);
    return s;
}
static void mix(int l, int r)
{
    guarded[0] = 0x12345678;
    guarded[N + 1u] = 0x2468ace0;
    for (unsigned j = 0; j < N; ++j) out[j] = pack(l, r);
    bt_pcm_mix64(out);
    assert(guarded[0] == 0x12345678 && guarded[N + 1u] == 0x2468ace0);
}
static void expect_usb_only(void)
{
    mix(-23123, 29001);
    for (unsigned j = 0; j < N; ++j) assert(out[j] == pack(-23123, 29001));
}
static void reset_source(void)
{
    bt_pcm_stop();
    expect_usb_only();
    BtPcmStats s = snapshot();
    assert(s.queued == 0 && s.input_hz == 0 && !s.running);
    bt_pcm_set_volume(100);
}
static void constant(int l, int r)
{
    for (unsigned j = 0; j < CAP + 128u; ++j) {
        pcm[2 * j] = (int16_t)l;
        pcm[2 * j + 1] = (int16_t)r;
    }
}
static void test_idle_and_bad_data(void)
{
    assert(snapshot().volume == BT_PCM_DEFAULT_VOLUME);
    for (unsigned j = 0; j < 100; ++j) expect_usb_only();
    bt_pcm_stats(NULL);
    assert(bt_pcm_push(NULL, 17, 44100) == 0);
    assert(bt_pcm_push(pcm, 0, 48000) == 0);
    assert(bt_pcm_push(pcm, 17, 32000) == 0);
    assert(!snapshot().queued && !snapshot().underruns);
    constant(2000, -3000);
    assert(bt_pcm_push(pcm, PRE - 1, 44100) == PRE - 1);
    expect_usb_only();
    assert(bt_pcm_push(pcm, 1, 44100) == 1);
    mix(0, 0);
    assert(left(63) == 20 * BT_PCM_DEFAULT_VOLUME);
    assert(right(63) == -30 * (int)BT_PCM_DEFAULT_VOLUME);
    assert(snapshot().running && snapshot().queued == PRE - N);
    reset_source();
}
static void test_volume_and_clip(void)
{
    reset_source();
    constant(32767, -32768);
    assert(bt_pcm_push(pcm, CAP, 44100) == CAP);
    bt_pcm_set_volume(200);
    assert(snapshot().volume == 100);
    mix(0, 0);
    assert(left(0) == 512 && right(0) == -512);
    assert(left(63) == 32767 && right(63) == -32768);
    mix(19000, -12345);
    for (unsigned j = 0; j < N; ++j) assert(out[j] == pack(32767, -32768));
    bt_pcm_set_volume(25);
    mix(-999, 333);
    assert(left(63) == 8192 - 999 && right(63) == -8192 + 333);
    for (unsigned j = 1; j < N; ++j) {
        assert(left(j) <= left(j - 1));
        assert(right(j) >= right(j - 1));
    }
    bt_pcm_set_volume(0);
    mix(0, 0);
    assert(!left(63) && !right(63));
    expect_usb_only();
    assert(snapshot().queued == CAP - 5u * N);
}
static void test_underflow_and_resume(void)
{
    reset_source();
    uint32_t before = snapshot().underruns;
    constant(16384, -16384);
    assert(bt_pcm_push(pcm, PRE + 23u, 44100) == PRE + 23u);
    int prev = 0;
    for (unsigned block = 0; block < PRE / N + 1; ++block) {
        mix(7, 23);
        for (unsigned j = 0; j < N; ++j) {
            int v = left(j) - 7;
            assert(v == 23 - right(j));
            assert(abs(v - prev) <= 256);
            prev = v;
        }
    }
    assert(!prev && snapshot().underruns == before + 1);
    assert(snapshot().queued == 0 && !snapshot().running);
    expect_usb_only();
    assert(snapshot().underruns == before + 1);
    assert(bt_pcm_push(pcm, PRE, 44100) == PRE);
    mix(0, 0);
    assert(left(0) == 256 && left(63) == 16384);
    reset_source();
}
static void test_full_queue_and_wrap(void)
{
    reset_source();
    for (unsigned i = 0; i < CAP + N; ++i) {
        pcm[2*i] = (int16_t)(i + 13);
        pcm[2*i+1] = (int16_t)(-11 - (int)i);
    }
    uint32_t before = snapshot().short_writes;
    assert(bt_pcm_push(pcm, CAP + N, 44100) == CAP);
    assert(!bt_pcm_writable());
    assert(!bt_pcm_push(pcm + 2*CAP, N, 44100));
    assert(snapshot().short_writes == before + 2);
    mix(0, 0);
    assert(bt_pcm_push(pcm + 2*CAP, N, 44100) == N);
    assert(snapshot().queued == CAP);
    for (unsigned b = 1; b < CAP/N; ++b) {
        mix(0, 0);
        for (unsigned j = 0; j < N; ++j) {
            unsigned i = b*N + j;
            assert(left(j) == pcm[2*i] && right(j) == pcm[2*i+1]);
        }
    }
    mix(0, 0);
    assert(left(0) == ((pcm[2*CAP] * 63 + 32) >> 6));
    assert(!snapshot().queued);
}
static void test_48k(void)
{
    reset_source();
    /* A bipolar ramp with changes of direction. Exact source position
     * for output k is k * 160 / 147 in the absence of clock skew. */
    for (unsigned i = 0; i < CAP; ++i) {
        pcm[2*i] = (int16_t)((i * 173u) % 65001u - 32500u);
        pcm[2*i+1] = (int16_t)-pcm[2*i];
    }
    unsigned accepted = 0;
    while (accepted < CAP) {
        unsigned chunk = 1u + (accepted * 17u) % 127u;
        if (chunk > CAP - accepted) chunk = CAP - accepted;
        assert(bt_pcm_push(pcm + 2*accepted, chunk, 48000) == chunk);
        accepted += chunk;
    }
    const unsigned count = (CAP - 1u) * 147u / 160u + 1u;
    assert(snapshot().queued == count);
    unsigned k = 0;
    while (snapshot().queued > 2*N) {
        mix(0, 0);
        for (unsigned j = 0; j < N; ++j, ++k) {
            if (k < N) continue; /* start ramp */
            unsigned i = k * 160u / 147u;
            int f = (int)(k * 160u % 147u);
            int expected = (pcm[2*i] * (147 - f) + pcm[2*i + 2] * f) / 147;
            assert(abs(left(j) - expected) <= 2);
            assert(abs(right(j) + expected) <= 2);
        }
    }
    /* Switching rate must throw away all old audio, even with no gap. */
    constant(1000, -983);
    assert(bt_pcm_push(pcm, PRE, 44100) == PRE);
    mix(0, 0);
    assert(left(63) == 1000 && right(63) == -983);
    assert(snapshot().input_hz == 44100 && snapshot().queued == PRE-N);
}
static void test_skew(int skew, unsigned rate)
{
    reset_source();
    constant(3000, -9000);
    uint32_t before = snapshot().underruns;
    unsigned initial = (PRE * rate + 44099u) / 44100u;
    assert(bt_pcm_push(pcm, initial, rate) == initial);
    /* Model ~3 minutes of playback, decoding in bursts of 128 frames. */
    const int64_t unit = 44100LL * 1000000;
    int64_t source = 0, sum_ppm = 0;
    for (unsigned block = 0; block < 120000; ++block) {
        mix(0, 0);
        assert(left(63) == 3000 && right(63) == -9000);
        if (block >= 80000) sum_ppm += snapshot().correction_ppm;
        source += (int64_t)N * rate * (1000000 + skew);
        while (source >= unit * 128) {
            assert(bt_pcm_writable() >= 128);
            assert(bt_pcm_push(pcm, 128, rate) == 128);
            source -= unit * 128;
        }
    }
    BtPcmStats s = snapshot();
    assert(s.underruns == before && s.running);
    int avg = (int)(sum_ppm / 40000);
    printf("  %u Hz, clock %+d ppm, mean correction %+d ppm, queued %u\n",
           rate, skew, avg, (unsigned)s.queued);
    fflush(stdout);
    assert(abs(avg - skew) < 20);
}

#ifdef BT_PCM_THREADS
#include <pthread.h>
static unsigned done;
static void *producer(void *unused)
{
    (void)unused;
    for (unsigned i = 0; i < 40000u;) {
        if (bt_pcm_writable() < 128) continue;
        assert(bt_pcm_push(pcm, 128, (i / 1000u) % 2u ? 44100 : 48000) == 128);
        if (++i % 907u == 0) bt_pcm_stop();
    }
    __atomic_store_n(&done, 1, __ATOMIC_RELEASE);
    return NULL;
}
static void test_spsc(void)
{
    reset_source();
    constant(25600, -25600);
    pthread_t worker;
    assert(!pthread_create(&worker, NULL, producer, NULL));
    while (!__atomic_load_n(&done, __ATOMIC_ACQUIRE)) {
        mix(0, 0);
        for (unsigned j = 0; j < N; ++j)
            assert(left(j) >= 0 && left(j) <= 25600 && abs(left(j) + right(j)) <= 1);
    }
    assert(!pthread_join(worker, NULL));
    reset_source();
    puts("  concurrent producer and consumer passed");
}
#endif

int main(void)
{
    test_idle_and_bad_data();
    test_volume_and_clip();
    test_underflow_and_resume();
    test_full_queue_and_wrap();
    test_48k();
    if (CAP >= 1024u) {
        test_skew(+300, 44100);
        test_skew(-300, 48000);
    }
#ifdef BT_PCM_THREADS
    test_spsc();
#endif
    printf("BT PCM checks passed, %u frames in ring\n", (unsigned)CAP);
    return 0;
}
