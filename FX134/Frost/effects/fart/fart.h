#ifndef FX_LAB_FART_H
#define FX_LAB_FART_H

/* One wet-only mono generator per slot, at 44100 Hz. No input signal required.
 * p[0] momentary trigger, p[1] 0 classic / 1 wet / 2 squeak / 3 double / 4 rumble,
 * p[2] 150..1800 ms, p[3] tone 0..100, p[4] level 0..100.
 * A rising edge latches duration, timbre and tone. Release rearms the trigger.
 * The tail always plays out unless retriggered or reset. */
typedef struct {
    unsigned gate, remaining, event_seed, noise_seed;
    float age_scale, pitch, wet, high, sweep, phase;
    float flutter, flutter_rate, speed, width, strength;
    float air, low, band, low2, band2, dc, smooth;
    float f1, f2, fade, previous, from;
    float deep, split, flutter_nominal, rebound, cavity, seal, spit;
    unsigned pair;
} FartState;
#endif
