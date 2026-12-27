#ifndef FROST_BLACKPILL_H
#define FROST_BLACKPILL_H
#include "../modulation/modulation.h"
#include "../delay/delay.h"

typedef struct {float hp,lp,prev,integral;} BpVoice;
typedef struct {
    FrostModulation *ring;
    BpVoice v[3];
    uint32_t phase[2];
    unsigned pos,valid,voices,vibrato;
} BpMod;
typedef struct {FrostDelay *ring; unsigned pos,valid,back;} BpEcho;
typedef struct {uint32_t phase;} BpTrem;

void bp_mod_reset(BpMod *s,unsigned vibrato);
void bp_echo_reset(BpEcho *s);
float bp_mod_sample(BpMod *s,float x,const float *p);
float bp_echo_sample(BpEcho *s,float x,const float *p);
float bp_trem_sample(BpTrem *s,float x,const float *p);
#endif
