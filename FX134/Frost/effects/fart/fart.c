/* Included once by engine/effect.c. */
#include "../../engine/overlay_far_on.h"
#include "fart.h"

#if defined(__GNUC__)
#define FART_LOCAL static inline __attribute__((always_inline))
#else
#define FART_LOCAL static inline
#endif

FART_LOCAL void fart_reset(FartState *s)
{
    s->gate=0; s->remaining=0; s->event_seed=0x39a42e71u;
    s->previous=s->dc=0.0f;
}

FART_LOCAL float fart_limit(float x,float lo,float hi)
{
    return x>=lo ? (x<=hi ? x : hi) : lo;
}

/* Uniform signed excitation from the upper 16 bits. Separate random streams
 * for each squeeze and the much faster air/valve noise. */
FART_LOCAL float fart_random(unsigned *state)
{
    *state=1664525u*(*state)+1013904223u;
    return (float)(*state>>16)*0.000030517578125f-1.0f;
}

FART_LOCAL void fart_start(FartState *s,const float *p)
{
    const float tone=fart_limit(p[3],0.0f,100.0f)*0.01f;
    const float ms=fart_limit(p[2],150.0f,1800.0f);
    const unsigned mode=(unsigned)(fart_limit(p[1],0.0f,4.0f)+0.5f);
    const float wet=mode==1u?1.0f:0.0f;
    const float high=mode==2u?1.0f:0.0f;
    const float deep=mode==4u?1.0f:0.0f;
    const float variation=fart_random(&s->event_seed);
    const float pressure=fart_random(&s->event_seed);
    float r;
    s->remaining=(unsigned)(ms*44.1f+0.5f);
    /* Normalize age with two Newton steps once per hit. */
    {
        union { float f; unsigned u; } q;
        q.f=(float)s->remaining; q.u=0x7ef311c3u-q.u;
        r=q.f; r*=2.0f-r*(float)s->remaining;
        s->age_scale=r*(2.0f-r*(float)s->remaining);
    }
    s->pair=mode==3u?1u:0u;
    s->split=0.566f+0.05f*fart_random(&s->event_seed);
    s->spit=0.13f+0.045f*fart_random(&s->event_seed);
    s->noise_seed=s->event_seed;
    s->wet=wet; s->high=high; s->deep=deep;
    s->pitch=(54.0f-16.0f*wet+138.0f*high-24.0f*deep)*(0.72f+0.64f*tone)
             *(1.0f+0.16f*variation)*(1.0f/44100.0f);
    s->sweep=0.88f+0.29f*pressure;
    s->f1=(0.034f+0.021f*tone+0.026f*high-0.009f*wet-0.024f*deep)
          *(1.0f+0.12f*variation);
    s->f2=(0.105f+0.078f*tone+0.067f*high-0.058f*deep)*(1.0f+0.17f*pressure);
    if(s->pair){s->pitch*=1.86f; s->f1*=1.5f; s->f2*=1.38f;}
    s->cavity=s->f2;
    s->flutter=0.29f;
    s->flutter_nominal=(8.0f+6.2f*wet-2.5f*deep+2.2f*pressure)*(1.0f/44100.0f);
    s->flutter_rate=s->flutter_nominal;
    s->rebound=0.0f; s->seal=1.0f;
    s->phase=1.0f; s->speed=0.0f; s->width=1.0f; s->strength=0.0f;
    s->air=s->low=s->band=s->low2=s->band2=s->smooth=0.0f;
    s->from=s->previous;
    s->fade=0.0f;
}

/* Airflow through a flexible aperture. The short closing edge makes the
 * characteristic crackle, a delayed smaller rebound adds irregular doublets. */
FART_LOCAL float fart_pulse(float t)
{
    if(t<0.0f || t>=1.0f)return 0.0f;
    t=t<0.90f?t*1.1111111f:(1.0f-t)*10.0f;
    return t*(2.0f-t);
}

FART_LOCAL float fart_tick(FartState *s,const float *p)
{
    const unsigned gate=p[0]>=0.5f;
    float left,beat,flutter,jet,buzz,noise,flow,body,raw,tail,charge,pressure;
    if(gate&&!s->gate)fart_start(s,p);
    s->gate=gate;
    if(!s->remaining)return 0.0f;
    left=(float)s->remaining*s->age_scale;
    charge=left;
    pressure=1.0f;
    if(s->pair){
        /* The two pushes have separate pressure curves and a sealed gap.
         * Keep their relative timing even on a very short tap. */
        float x=left-s->split;
        if(s->pair==1u && x< -0.067f){
            s->pair=2u; s->phase=1.0f; s->flutter=0.30f;
            s->pitch*=0.38f; s->f1*=0.55f; s->f2*=0.71f;
        }
        if(s->pair==1u){
            pressure=fart_limit((x-0.055f)*18.0f,0.0f,1.0f);
            charge=fart_limit((x-0.055f)*3.0f,0.0f,1.0f);
        }else{
            pressure=fart_limit((-x-0.067f)*35.0f,0.0f,1.0f);
            charge=fart_limit(left*2.0f,0.0f,1.0f);
        }
    }
    s->flutter+=s->flutter_rate;
    if(s->flutter>=1.0f){
        s->flutter-=1.0f;
        s->flutter_rate=s->flutter_nominal*(1.0f+0.48f*fart_random(&s->noise_seed));
    }
    beat=s->flutter*2.0f-1.0f;
    flutter=1.0f-2.0f*beat*beat;
    /* A hesitant pinch, then one final escape as the pressure runs out. */
    if(left<s->spit && s->spit>0.0f){
        s->phase=1.0f; s->spit=0.0f;
        s->pitch*=1.35f+s->high*0.62f;
        s->flutter=0.36f;
    }
    if(s->phase>=1.0f){
        /* A valve slips, snaps shut, then sticks for a slightly different
         * interval each cycle. The last few low-pressure releases sputter. */
        const float a=fart_random(&s->noise_seed);
        const float b=fart_random(&s->noise_seed);
        const float c=fart_random(&s->noise_seed);
        const float jitter=0.19f+0.23f*s->wet-0.15f*s->high-0.06f*s->deep;
        const float decay=0.68f+s->sweep*charge*charge+0.20f*s->high*(1.0f-charge);
        s->phase-=1.0f;
        s->speed=s->pitch*decay*(1.0f+jitter*a+(0.18f-0.12f*s->high)*flutter);
        s->strength=(0.83f+0.16f*b)*(1.0f+0.27f*s->wet*flutter);
        s->width=(3.1f+3.4f*s->wet-1.20f*s->high+0.75f*s->deep)
                 *(1.0f+(0.29f-0.18f*s->high)*c);
        s->rebound=(0.16f+0.64f*s->wet+0.44f*s->deep-0.16f*s->high)
                   *(0.64f-0.31f*b);
        s->cavity=s->f2*(1.0f+(0.12f+0.32f*s->wet)*a+0.13f*flutter);
        if((b < -0.73f && charge<0.52f) || (s->wet>0.5f && a<-0.69f)){
            s->strength*=0.26f;
            s->width*=1.7f;
        }
    }
    /* Turbulent hiss leaks around the seal. Wet flaps rattle and bubble. */
    jet=s->phase*s->width;
    s->phase+=s->speed;
    jet=fart_pulse(jet)+s->rebound*fart_pulse((jet-1.12f)*1.65f);
    noise=fart_random(&s->noise_seed);
    s->air+=(0.29f+0.26f*s->wet-0.18f*s->deep)*(noise-s->air);
    buzz=jet*s->strength;
    flow=buzz+s->air*(0.038f+0.055f*s->wet+buzz*(0.34f+0.63f*s->wet));
    /* Coupled low body and nasal valve resonances, driven by the same jet. */
    s->low+=s->f1*s->band;
    s->band+=s->f1*(flow-s->low-0.56f*s->band);
    s->low2+=s->cavity*s->band2;
    s->band2+=s->cavity*(flow-s->low2-(0.48f-0.23f*s->wet)*s->band2);
    body=0.21f*flow+0.53f*s->low+0.38f*s->band+(0.22f+0.39f*s->wet)*s->band2;
    s->smooth+=(0.29f-0.14f*s->deep+0.20f*s->wet)*(body-s->smooth);
    /* Leave the final 256 samples for the high-pass filter to settle. */
    tail=fart_limit((left-256.0f*s->age_scale)*11.0f,0.0f,1.0f);
    if(left>s->spit && left<s->spit+0.061f && s->spit>0.0f)pressure*=0.06f;
    s->seal+=0.012f*(pressure-s->seal);
    raw=s->smooth*(0.58f+0.42f*charge)*(0.77f+0.23f*flutter)
         *tail*s->seal*(0.93f-0.37f*s->high+0.20f*s->deep);
    if(raw>0.35f || raw< -0.35f){
        float knee=fart_limit((raw<0.0f?-raw:raw)-0.35f,0.0f,0.56f);
        raw=(raw<0.0f?-1.0f:1.0f)*(0.35f+knee*(1.0f-0.89285714f*knee));
    }
    if(s->fade<1.0f){
        raw=s->from+(raw-s->from)*s->fade;
        s->fade+=0.00625f;
    }
    s->previous=raw;
    /* DC blocker after the envelope. Integrate the actual output and bleed
     * the residual smoothly to zero. Do not reset the feedback on retrigger. */
    if(s->remaining<768u){
        const float t=(float)(768u-s->remaining)*(1.0f/768.0f);
        raw-=s->dc*(1.0f+10.0f*t*t);
    }else raw-=s->dc;
    s->dc+=0.0052f*raw;
    if(!--s->remaining)raw=s->dc=s->previous=0.0f;
    return raw*fart_limit(p[4],0.0f,100.0f)*0.01f;
}


#undef FART_LOCAL
FROST_XCODE_TAIL_APPEND static void lab_fart_reset(FrostEffectState *state)
{
    fart_reset(&state->fart);
}
FROST_HOT FROST_NOINLINE FROST_OVL(labfart) float frost_lab_fart_sample(void *state,float x,const float *p);
FROST_HOT FROST_NOINLINE FROST_OVL(labfart) void frost_lab_fart_block(void *state,const float *xs,float *ys,unsigned n,const float *p,const float *unused)
{
    (void)unused;
    FartState *s=&((FrostEffectState *)state)->fart;
    for(unsigned i=0;i<n;++i){
        float x=xs[i];
        ys[i]=x + fart_tick(s,p);
    }
}
FROST_HOT FROST_NOINLINE FROST_OVL(labfart) float frost_lab_fart_sample(void *state,float x,const float *p)
{
    float y;
    frost_lab_fart_block(state,&x,&y,1u,p,0);
    return y;
}
FROST_XCODE_TAIL_APPEND static float lab_fart_sample(FrostEffectState *state,float x,const float *p)
{
#ifdef FROST_OVERLAYS
    return frost_ovl_call(state,x,p,FROST_FART);
#else
    return frost_lab_fart_sample(state,x,p);
#endif
}
#include "../../engine/overlay_far_off.h"
