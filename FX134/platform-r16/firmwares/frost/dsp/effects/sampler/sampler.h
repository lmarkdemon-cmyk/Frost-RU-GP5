#ifndef FROST_FX_LAB_SAMPLER_H
#define FROST_FX_LAB_SAMPLER_H
/* 44100 Hz wet-only mono, 22050 Hz recordings. p[0] trigger, p[1] 0..5
 * recording or 6 to cycle. 7 is for a browser-loaded WAV only. p[2] pitch in
 * semitones (-12..12), p[3] retained length (15..100%), p[4] output (0..100).
 * Rising edge retriggers with an attack crossfade. No looping on hold. */
typedef struct {
    unsigned gate,clip,next,read,offset,size,cut,word,position,rate;
    unsigned frac,playing;
    int predictor,index;
    float a,b,c,d,old,out,fade,release,volume;
} SampleState;
typedef char SampleSizeFits[(sizeof(SampleState)<=152u && sizeof(unsigned)==4u)?1:-1];
#endif
