/* Included once by engine/effect.c. */
#include "../../engine/overlay_far_on.h"
/* Pitch-following arpeggiator. No delay line, allocation or math library.
 * The dual-band idea follows Frost's note tracker. Here a pair of agreeing
 * intervals arms the voice, with no invented initial pitch. */
#include "arp.h"

#if defined(__GNUC__)
#define ARP_INLINE static inline __attribute__((always_inline))
#else
#define ARP_INLINE static inline
#endif

/* A crossing is accepted only after the signal has travelled through the
 * negative threshold. The low bits count samples from the last crossing. */
#define ARP_ARM 65536u
#define ARP_GAP 900u
#define ARP_MIN 27u
#define ARP_LOST 2100u
#define ARP_BEAT 2646000.0f

ARP_INLINE float arp_abs(float x) {return __builtin_fabsf(x);}
ARP_INLINE float arp_flush(float x) {return arp_abs(x)<1.0e-18f?0.0f:x;}
ARP_INLINE float arp_clip(float x,float hi) {return x>0.0f?(x<hi?x:hi):0.0f;}

ARP_INLINE void arp_reset(ArpState *s)
{
    unsigned i;
    /* Volatile clear also works on freestanding targets with no memset. */
    volatile unsigned char *b=(volatile unsigned char *)s;
    for(i=0;i<sizeof(*s);++i)b[i]=0;
    s->bass.timer=s->treble.timer=ARP_GAP+1u;
    s->age=ARP_LOST;
    s->interval=-1;
}

#define ARP_DOWN 1u
#define ARP_ACTIVE 2u
#define ARP_WAIT 22050u
/* Butterworth LP at 180 and 700 Hz, two second-order sections per band.
 * Fundamental isolation on guitar's lower strings, additional bandwidth
 * for upper frets. Threshold interpolation occurs only on rising edges. */
ARP_INLINE float arp_pole(float *z,float x,float b,float r,float q)
{
    float bx=b*x,y=bx+z[0];
    z[0]=(bx+bx+r*y)+z[1];
    z[1]=bx-q*y;
    return y;
}

ARP_INLINE float arp_period(ArpBand *b,float x)
{
    unsigned count=(b->timer&65535u)+1u;
    float threshold,diff,prior=0.0f;
    b->level+=0.0028f*(arp_abs(x)-b->level);
    threshold=0.12f*b->level+0.000016f;
    if(count>ARP_GAP+1u)count=ARP_GAP+1u;
    if(x < -threshold)b->timer=ARP_ARM;
    if((b->timer&ARP_ARM) && x>threshold && count>=ARP_MIN){
        float rise=x-b->previous;
        float frac=rise>1.0e-9f?arp_clip((x-threshold)/rise,1.0f):0.0f;
        float t=(float)count+b->fraction-frac;
        if(count<=ARP_GAP){
            diff=arp_abs(t-b->last);
            if(diff<0.040f*t)prior=0.5f*(b->last+t);
            /* Both the fundamental and a hot second harmonic can cross on
             * low strings. A long/short/long pattern measures the full cycle. */
            else if(t>145.0f && b->last>145.0f && t+b->last<ARP_GAP &&
                    arp_abs(t-b->older)<0.018f*t && diff>0.08f*t)
                prior=b->last+0.5f*(b->older+t);
            b->older=b->last;
            b->last=t;
        }else b->last=b->older=0.0f;
        b->timer=0;
        b->fraction=frac;
    }else b->timer=(b->timer&ARP_ARM)|count;
    b->previous=x;
    return prior;
}

ARP_INLINE void arp_clear_tiny(ArpBand *b)
{
    unsigned k;
    b->level=arp_flush(b->level);
    b->previous=arp_flush(b->previous);
    for(k=0;k<4u;++k)b->z[k]=arp_flush(b->z[k]);
}

ARP_INLINE void arp_track(ArpState *s,float x)
{
    ArpBand *lo=&s->bass,*hi=&s->treble;
    float l,h,low,high,t=0.0f,mag;
    s->dc+=0.00355f*(x-s->dc);
    x-=s->dc;
    mag=arp_abs(x);
    s->peak+=(mag>s->peak?0.046f:0.0016f)*(mag-s->peak);
    l=arp_pole(lo->z,x,0.000160610896f,1.95307263f,0.953715069f);
    l=arp_pole(lo->z+2,l,0.00016281818f,1.97991381f,0.980565085f);
    h=arp_pole(hi->z,x,0.00227531094f,1.82242066f,0.831521903f);
    h=arp_pole(hi->z+2,h,0.00239341856f,1.91701949f,0.926593168f);
    low=arp_period(lo,l);
    high=arp_period(hi,h);
    /* The bass path needs audible energy in the guitar band. Broadband
     * hiss can otherwise give a random pair of matching low crossings. */
    if(low>0.0f && lo->level>=0.064f*hi->level && hi->level>0.16f*s->peak)t=low;
    if(high>0.0f && high<147.0f && lo->level<0.064f*hi->level)t=high;
    if(t>0.0f && s->peak>(s->period>0.0f?0.00075f:0.00165f) && hi->level>0.00006f){
        /* Suppress detector jitter without dragging a newly picked note. */
        if(arp_abs(t-s->period)<0.025f*t)s->period+=0.53f*(t-s->period);
        else s->period=t;
        s->age=0;
        if(!s->locked && s->interval>=0)s->target=s->ratio/s->period;
    }else if(s->age<ARP_LOST){
        if(++s->age==ARP_LOST)s->period=0.0f;
    }
    if(!(++s->tick&63u)){
        arp_clear_tiny(lo);
        arp_clear_tiny(hi);
        s->dc=arp_flush(s->dc);
        s->peak=arp_flush(s->peak);
    }
}

/* Eight-step broken chords. Derive intervals without a resident wavetable. */
ARP_INLINE void arp_note(ArpState *s,float pattern)
{
    unsigned k=s->index<=4u?s->index:8u-s->index;
    unsigned n;
    float r=1.0f;
    if(pattern<1.5f){
        unsigned third=pattern<0.5f?3u:4u;
        n=k==0u?0u:k==1u?third:k==2u?7u:k==3u?12u:12u+third;
    }else if(pattern<2.5f)n=k==0u?0u:k==1u?7u:k==2u?12u:k==3u?19u:24u;
    else{
        k=s->index<=5u?s->index:10u-s->index;
        n=k==0u?0u:k==1u?3u:k==2u?5u:k==3u?7u:k==4u?10u:12u;
    }
    if(n&1u)r*=1.059463094f;
    if(n&2u)r*=1.122462048f;
    if(n&4u)r*=1.259921050f;
    if(n&8u)r*=1.587401052f;
    if(n&16u)r*=2.519842100f;
    s->ratio=r;
    s->interval=(int)n;
    s->target=r/(s->locked>0.0f?s->locked:s->period);
    s->increment=s->target;
    s->brightness=1.0f;
}

/* Smooth, continuous phase oscillators. A bright pluck fades to the
 * fundamental plus a shallow, detuned octave. Fade upper partials before
 * they can reach Nyquist on high guitar notes. */
ARP_INLINE float arp_wave(float p)
{
    float x=1.0f-2.0f*p;
    float y=4.0f*x*(1.0f-arp_abs(x));
    return y*(0.775f+0.225f*arp_abs(y));
}

#include "chip.h"

/* Keep the actual foot edge separate from the running voice. A tap may
 * precede the pick by half a second. Once detected, a shot keeps its root
 * and level even if the string is muted or the player changes note. */
ARP_INLINE void arp_gesture(ArpState *s,unsigned mode,unsigned down)
{
    unsigned old=s->flags;
    unsigned edge=down && !(old&ARP_DOWN);
    unsigned active=old&ARP_ACTIVE;
    if((old>>2)!=mode){
        active=0;s->locked=0.0f;s->wait=0;s->interval=-1;
    }
    if(!mode){
        if(!down)active=0;
        else if(edge)active=ARP_ACTIVE;
    }else if(mode==1u){
        if(edge){
            active=ARP_ACTIVE;s->wait=ARP_WAIT;s->locked=0.0f;s->interval=-1;
            s->index=0;s->clock=0.0f;
        }
        if(active && !s->locked){
            if(s->period>0.0f){
                s->locked=s->period;s->shot_amp=0.105f+arp_clip(1.2f*s->peak,0.153f);
                s->wait=0;
            }else if(!s->wait || !--s->wait)active=0;
        }
    }else if(edge)active^=ARP_ACTIVE;
    s->flags=(unsigned char)((mode<<2)|active|down);
}

ARP_INLINE float arp_render(ArpState *s,float x,const float *p)
{
    float speed,env,amp,voice,a,b,c,level;
    unsigned mode=p[5]<0.5f?0u:p[5]<1.5f?1u:2u;
    arp_track(s,x);
    arp_gesture(s,mode,p[0]>=0.5f);
    if(s->locked && s->index==7 && s->clock>=ARP_BEAT){
        s->flags&=~ARP_ACTIVE;s->locked=0.0f;
    }
    if((s->flags&ARP_ACTIVE) && (s->locked>0.0f || s->period>0.0f)){
        if(s->interval<0){
            s->clock=0.0f;
            s->index=0;
            arp_note(s,p[2]);
        }
        speed=(50.0f+arp_clip(p[1]-50.0f,170.0f))*(p[3]<0.5f?2.0f:p[3]<1.5f?4.0f:3.0f);
        if(s->clock>=ARP_BEAT){
            s->clock-=ARP_BEAT;
            s->index=(s->index+1u)&7u;
            arp_note(s,p[2]);
        }
        /* Tempo-relative decay with a short ramp to zero before each step. */
        s->brightness-=s->brightness*speed*(3.5f/ARP_BEAT);
        env=arp_clip(s->clock*(18.0f/ARP_BEAT),1.0f);
        env*=arp_clip((ARP_BEAT-s->clock)*(8.0f/ARP_BEAT),1.0f);
        env*=0.22f+0.78f*s->brightness;
        s->clock+=speed;
        s->gate_level+=0.057f*(env-s->gate_level);
        /* Gentle dynamic compression for both a decaying string and a hot DI. */
        amp=s->locked?s->shot_amp:0.058f+arp_clip(1.4f*s->peak,0.20f);
        s->amplitude+=0.0025f*(amp-s->amplitude);
    }else{
        s->interval=-1;
        s->gate_level*=0.989f;
        if(s->gate_level<0.00002f){
            s->gate_level=0.0f;
            s->amplitude=0.0f;
            s->phase=s->detuned=0.0f;
            return 0.0f;
        }
    }
    s->increment+=0.035f*(s->target-s->increment);
    a=s->phase+s->increment;
    if(a>=1.0f)a-=1.0f;
    s->phase=a;
    b=s->detuned+2.004f*s->increment;
    if(b>=1.0f)b-=1.0f;
    s->detuned=b;
    c=a*3.0f;
    if(c>=1.0f)c-=1.0f;
    if(c>=1.0f)c-=1.0f;
    /* One oscillator at a time. A voice edit fades through silence in
     * 128 frames. The opening attack starts in the selected voice. */
    if(!s->volume)s->blend=p[6]>=0.5f?1.0f:0.0f;
    if(p[6]>=0.5f){if(s->blend<1.0f)s->blend+=1.0f/128.0f;}
    else if(s->blend>0.0f)s->blend-=1.0f/128.0f;
    if(s->blend<0.5f)voice=(1.0f-2.0f*s->blend)*(0.76f*arp_wave(a)+(0.14f+0.22f*s->brightness)*arp_wave(b)
        +0.22f*s->brightness*arp_clip(3.5f-24.0f*s->increment,1.0f)*arp_wave(c));
    else voice=(2.0f*s->blend-1.0f)*arp_chip(a,b,s->increment,s->brightness,
        arp_clip(s->clock*(1.0f/ARP_BEAT),1.0f),s->index,arp_clip(p[7],100.0f)*0.01f);
    level=arp_clip(p[4],100.0f)*0.01f;
    s->volume+=0.009f*(level-s->volume);
    if(s->volume<0.00001f)s->volume=0.0f;
    return voice*(s->amplitude*s->gate_level*s->volume);
}


#undef ARP_INLINE
FROST_XCODE_TAIL_APPEND static void lab_arp_reset(FrostEffectState *state)
{
    arp_reset(&state->arphold);
}
FROST_HOT FROST_NOINLINE FROST_OVL(labarp) float frost_lab_arp_sample(void *state,float x,const float *p);
FROST_HOT FROST_NOINLINE FROST_OVL(labarp) void frost_lab_arp_block(void *state,const float *xs,float *ys,unsigned n,const float *p,const float *unused)
{
    (void)unused;
    ArpState *s=&((FrostEffectState *)state)->arphold;
    for(unsigned i=0;i<n;++i){
        float x=xs[i];
        ys[i]=p[8]*0.01f*x + arp_render(s,x,p);
    }
}
FROST_HOT FROST_NOINLINE FROST_OVL(labarp) float frost_lab_arp_sample(void *state,float x,const float *p)
{
    float y;
    frost_lab_arp_block(state,&x,&y,1u,p,0);
    return y;
}
FROST_XCODE_TAIL_APPEND static float lab_arp_sample(FrostEffectState *state,float x,const float *p)
{
#ifdef FROST_OVERLAYS
    return frost_ovl_call(state,x,p,FROST_ARPHOLD);
#else
    return frost_lab_arp_sample(state,x,p);
#endif
}
#include "../../engine/overlay_far_off.h"
