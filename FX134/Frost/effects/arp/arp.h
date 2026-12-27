#ifndef GP5_ARP_H
#define GP5_ARP_H

/* 44.1 kHz, mono input, wet output only. Keep feeding the tracker when the
 * footswitch is up so a note already ringing can trigger instantly.
 * p = [gate, bpm, pattern, subdivision, wet, mode, voice, sparkle, dry].
 * Gate 0/1, 50..220 bpm, pattern 0 minor / 1 major / 2 fifths / 3 minor
 * pentatonic. Subdivision 0 eighths / 1 sixteenths / 2 eighth triplets.
 * Mode 0 follows the switch, 1 plays one captured eight-note run, 2 latches.
 * Voice 0 is the original synth, 1 the chip oscillator. Wet, sparkle and dry
 * are 0..100. The host mixes dry separately. All state belongs to the slot. */
typedef struct {
    float z[4], level, previous, fraction, last, older;
    unsigned timer;
} ArpBand;

typedef struct {
    ArpBand bass, treble;
    float dc, peak, period, clock;
    float ratio, target, increment, phase, detuned;
    float amplitude, brightness, gate_level;
    float locked, shot_amp, volume, blend;
    unsigned short age, wait;
    unsigned char index, tick, flags;
    signed char interval;
} ArpState;

typedef char ArpStateFitsGp5[(sizeof(ArpState)<=152u)?1:-1];
#endif
