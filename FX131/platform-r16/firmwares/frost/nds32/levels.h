#ifndef FROST_LEVELS_H
#define FROST_LEVELS_H
#include <stdint.h>
#include "firmware/protocol/ir_link_wire.h"

/* Single producer (SPI interrupt), single consumer (display loop).
 * Publish the pair as one aligned word before incrementing the counter.
 * At 44.1 kHz / 64 frames the last 64 pairs span about 93 ms. */
static volatile uint32_t level_pairs[64],level_written;
/* The upper half of SIDE has the clip marker, nine physical slot bits,
 * and the independent IR chunk-valid bit. Publish before level_written. */
static volatile uint16_t level_side[64];
static inline void frost_levels_push(uint32_t flags,uint32_t versions,uint32_t side)
{
    uint32_t seq;
    if((flags&FROST_IRL_LEVEL_MASK)!=FROST_IRL_LEVEL_MARK ||
       (flags>>16)>32768u || (versions>>16)>32768u)return;
    seq=level_written;
    level_pairs[seq&63u]=(flags>>16)|(versions&0xffff0000u);
    level_side[seq&63u]=(uint16_t)(side>>FROST_IRL_CLIP_SHIFT);
    level_written=seq+1u;
}
static struct {
    uint32_t read,refresh,received,hold[2];
    unsigned code[2],valid,dirty;
    uint32_t clip_read,clip_time[9];
    unsigned clip_mask,clip_valid;
} levels;

/* A preset or route edit invalidates both held peaks and queued SPI frames.
 * Input and output levels remain continuous across the edit. */
static inline void frost_clips_reset(void)
{
    levels.clip_read=level_written;
    levels.clip_mask=levels.clip_valid=0;
}

static inline void frost_levels_init(uint32_t now)
{
    levels.read=level_written;levels.refresh=levels.received=now;
    levels.valid=levels.dirty=levels.code[0]=levels.code[1]=0;
    levels.hold[0]=levels.hold[1]=0;
    frost_clips_reset();
}

/* Each entry is the first Q15 magnitude rounded to the next half dB.
 * ceil(32768 * 10^((i+0.5-120)/40)), i = 0..119. Code zero is the
 * floor, code 120 is full scale. No logarithms in the display loop. */
static inline unsigned frost_level_code(unsigned q)
{
    static const uint16_t first[120]={
        34,36,38,41,43,45,48,51,54,57,60,64,
        68,72,76,80,85,90,96,101,107,113,120,127,
        135,143,151,160,170,180,190,201,213,226,239,253,
        268,284,301,319,338,358,379,401,425,450,477,505,
        535,567,600,636,673,713,756,800,848,898,951,1007,
        1067,1130,1197,1268,1343,1423,1507,1596,1691,1791,1897,2009,
        2128,2254,2388,2530,2679,2838,3006,3184,3373,3573,3784,4009,
        4246,4498,4764,5047,5346,5662,5998,6353,6729,7128,7551,7998,
        8472,8974,9505,10069,10665,11297,11967,12676,13427,14222,15065,15957,
        16903,17904,18965,20089,21279,22540,23876,25291,26789,28376,30058,31839
    };
    unsigned lo=0,hi=120;
    while(lo<hi){unsigned mid=(lo+hi)/2u;if(q<first[mid])hi=mid;else lo=mid+1u;}
    return lo;
}

/* 30 Hz. Immediate attack, hold even a one-block transient long enough
 * for a Bluetooth poll, then fall at about 45 dB/s. Never invent silence
 * when the link stops or the other processor has an older firmware. */
static inline void frost_levels_tick(uint32_t now)
{
    uint32_t n,delta=now-levels.refresh,end,clip_n;
    unsigned q[2]={0,0},i,peaks=0;
    if(delta<33u)return;
    levels.refresh=now;
    end=level_written;n=end-levels.read;
    if(!n){
        if(levels.valid && now-levels.received>=250u){
            levels.valid=0;levels.code[0]=levels.code[1]=0;levels.dirty=1;
            frost_clips_reset();
        }
        return;
    }
    levels.read=end;
    clip_n=end-levels.clip_read;levels.clip_read=end;
    if(n>64u)n=64u;
    while(n){
        unsigned idx=(end-n)&63u;
        uint32_t pair=level_pairs[idx];
        if(n<=clip_n){
            unsigned side=level_side[idx];
            if((side&(FROST_IRL_CLIP_MASK>>FROST_IRL_CLIP_SHIFT))==(FROST_IRL_CLIP_MARK>>FROST_IRL_CLIP_SHIFT)){
                levels.clip_valid=1;peaks|=side&511u;
            }else{
                /* R11 and R12 publish levels but cannot report slot peaks. */
                levels.clip_valid=levels.clip_mask=peaks=0;
            }
        }
        --n;
        if((pair&65535u)>q[0])q[0]=pair&65535u;
        if((pair>>16)>q[1])q[1]=pair>>16;
    }
    if(peaks || levels.clip_mask)for(i=0;i<9;++i){
        unsigned bit=1u<<i;
        if(peaks&bit)levels.clip_time[i]=now;
        else if(now-levels.clip_time[i]>=900u)levels.clip_mask&=~bit;
    }
    levels.clip_mask|=peaks;
    levels.received=now;
    if(!levels.valid)levels.dirty=1;
    for(i=0;i<2u;++i){
        unsigned peak=frost_level_code(q[i]),old=levels.code[i],v=old;
        if(!levels.valid || peak>=old){v=peak;levels.hold[i]=now;}
        else if(now-levels.hold[i]>=133u){
            unsigned drop=delta>=1400u?120u:(delta*90u+500u)/1000u;
            v=old-peak>drop?old-drop:peak;
        }
        if(old!=v)levels.dirty=1;
        levels.code[i]=v;
    }
    levels.valid=1;
}
#endif
