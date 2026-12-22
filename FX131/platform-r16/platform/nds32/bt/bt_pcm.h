#ifndef FROST_BT_PCM_H
#define FROST_BT_PCM_H

#include <stdint.h>

/* Controller-side backing audio. Static storage starts empty at boot.
 * Define these for the whole build if the controller's memory budget changes. */
#ifndef BT_PCM_RING_FRAMES
#define BT_PCM_RING_FRAMES 2048u
#endif
#ifndef BT_PCM_DEFAULT_VOLUME
#define BT_PCM_DEFAULT_VOLUME 50u
#endif
#define BT_PCM_PRIME_FRAMES (BT_PCM_RING_FRAMES / 2u)
#define BT_PCM_BLOCK 64u

/* One producer, in the same main-loop context as the decoder. Counts are
 * stereo frames (pairs of int16_t), not bytes. The accepted prefix can be
 * released immediately. On a short write retry the remainder on a later
 * pass, without spinning. 44100 and 48000 Hz only. A rate change flushes
 * the previous track. A null pointer, zero frames or bad rate changes nothing.
 * A decoded packet can be fed in pieces. No dependency on packet boundaries. */
unsigned bt_pcm_push(const int16_t *lr, unsigned frames, unsigned hz);

/* Lower bound on input frames that will fit, including allowance for drift.
 * Call before decoding if there is no room to retain a partial packet. */
unsigned bt_pcm_writable(void);

/* Call on pause, stream close, loss of link, or before a new track.
 * The audio IRQ discards old frames on the next block, even if USB is idle.
 * A full queue may therefore report zero writable until that block. */
void bt_pcm_stop(void);
void bt_pcm_set_volume(unsigned percent);    /* 0..100, affects only BT */

/* Single consumer, in the audio-link IRQ, after USB play_block(). Adds to
 * the existing 64 PCM words in place, L low / R high, saturating each side.
 * No input or still priming: the words are untouched. */
void bt_pcm_mix64(int32_t *play);

typedef struct {
    uint32_t queued, underruns, short_writes, input_hz, volume, running;
    int32_t correction_ppm;
} BtPcmStats;

/* Main loop only. Approximate snapshot of independently updated counters.
 * A short write indicates backpressure, not necessarily discarded audio. */
void bt_pcm_stats(BtPcmStats *stats);

#endif
