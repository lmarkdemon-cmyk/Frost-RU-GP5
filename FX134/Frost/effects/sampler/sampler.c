/* Included once by engine/effect.c. */
#include "../../engine/overlay_far_on.h"
#include "sampler.h"
#if defined(FROST_OVERLAYS) && defined(__arm__) && defined(GP5_FIRMWARE)
#define FX_BANK_DATA __attribute__((section(".lab_bank"),aligned(4)))
#define FX_STEP_DATA __attribute__((section(".lab_step"),aligned(4),used))
#else
#define FX_BANK_DATA
#define FX_STEP_DATA
#endif
#include "bank.h"
#undef FX_STEP_DATA
#undef FX_BANK_DATA
#if defined(__GNUC__)
#define SM_LOCAL static inline __attribute__((always_inline))
#else
#define SM_LOCAL static inline
#endif
SM_LOCAL void sampler_reset(SampleState *s){
    volatile unsigned char *p=(volatile unsigned char *)s;
    for(unsigned i=0;i<sizeof(*s);++i)p[i]=0;
}
SM_LOCAL float sm_bound(float x,float lo,float hi){return x>lo?(x<hi?x:hi):lo;}
/* Standard IMA ADPCM, predictor = index = 0 at the beginning of each clip.
 * Read one aligned word every eight source frames. No access past the clip. */
SM_LOCAL float sm_next(SampleState *s,const unsigned short *steps){
    if(s->read>=s->size)return 0.f;
    unsigned j=s->read++;
    if(!(j&7u))s->word=sample_words[s->offset+(j>>3)];
    unsigned value=s->word&15u, code=value&7u;
    s->word>>=4;
    int step=(int)steps[s->index], delta=step>>3;
    if(code&4)delta+=step;
    if(code&2)delta+=step>>1;
    if(code&1)delta+=step>>2;
    int p=s->predictor+((value&8)?-delta:delta);
    s->predictor=p>32767?32767:p<-32768?-32768:p;
    int k=s->index+(code<4?-1:2*((int)code-3));
    s->index=k<0?0:k>88?88:k;
    return (float)s->predictor*(1.f/32768.f);
}
SM_LOCAL void sm_begin(SampleState *s,const float *p,const unsigned short *steps){
    unsigned clip=(unsigned)(sm_bound(p[1],0,7)+.5f);
    if(clip==6u){clip=s->next;s->next=s->next==5u?0u:s->next+1u;}
    if(clip<6u){
        s->offset=sample_info[clip][0];s->size=sample_info[clip][1];
    }else{
        return;
    }
    unsigned n=(unsigned)(sm_bound(p[2],-12,12)+12.5f);
    float rate=16384.f;
    if(n&1u)rate*=1.059463094f;
    if(n&2u)rate*=1.122462048f;
    if(n&4u)rate*=1.259921050f;
    if(n&8u)rate*=1.587401052f;
    if(n&16u)rate*=2.519842100f;
    s->rate=(unsigned)(rate+.5f);
    if(s->rate>65536u)s->rate=65536u;
    s->cut=(unsigned)(((float)s->size*sm_bound(p[3],15.f,100.f))*.01f+.5f);
    if(s->cut>s->size)s->cut=s->size;
    s->old=s->playing?s->out:0.f;
    s->clip=clip;s->playing=1;s->frac=s->read=s->position=0;
    s->index=s->predictor=0;
    s->a=0;s->b=sm_next(s,steps);s->c=sm_next(s,steps);s->d=sm_next(s,steps);
    s->fade=0.f;
    s->release=65536.f/(180.f*(float)s->rate);
    if(s->release*(float)s->cut<1.f)s->release=1.f/(float)s->cut;
    s->volume=sm_bound(p[4],0,100)*.01f;
}
SM_LOCAL float sm_tick(SampleState *s,const float *p,const unsigned short *steps){
    unsigned down=p[0]>=.5f;
    if(down && !s->gate)sm_begin(s,p,steps);
    s->gate=down;
    if(!s->playing)return 0.f;
    float u=(float)s->frac*(1.f/65536.f);
    float v=s->c-s->a,w=2.f*s->a-5.f*s->b+4.f*s->c-s->d;
    float z=3.f*(s->b-s->c)+s->d-s->a;
    float x=s->b+.5f*u*(v+u*(w+u*z));
    float tail=sm_bound(((float)(s->cut-s->position)-u)*s->release,0,1);
    s->volume+=.009f*(sm_bound(p[4],0,100)*.01f-s->volume);
    if(s->volume<.00001f)s->volume=0;
    s->fade=sm_bound(s->fade+.008f,0.f,1.f);
    s->out=(s->old*(1.f-s->fade)+x*s->volume*s->fade)*tail;
    s->frac+=s->rate;
    if(s->frac>=65536u){
        s->frac-=65536u;
        if(++s->position>=s->cut)s->playing=0;
        else{s->a=s->b;s->b=s->c;s->c=s->d;s->d=sm_next(s,steps);}
    }
    return s->out;
}

#undef SM_LOCAL
FROST_XCODE_TAIL_APPEND static void lab_sampler_reset(FrostEffectState *state)
{
    sampler_reset(&state->sampler);
}
FROST_HOT FROST_NOINLINE FROST_OVL(labsample) float frost_lab_sampler_sample(void *state,float x,const float *p);
FROST_HOT FROST_NOINLINE FROST_OVL(labsample) void frost_lab_sampler_block(void *state,const float *xs,float *ys,unsigned n,const float *p,const float *unused)
{
    (void)unused;
    SampleState *s=&((FrostEffectState *)state)->sampler;
    /* Same relocation as the FIR in effects/mz. The 89 IMA steps travel
     * with this kernel; only the packed words and clip directory stay in
     * XFLASH. Both function pointers have Thumb bit 0 set, which cancels. */
#if defined(FROST_OVERLAYS) && defined(__arm__) && defined(GP5_FIRMWARE)
    uintptr_t delta=(uintptr_t)frost_ovl_kernel[FROST_SAMPLE]-(uintptr_t)frost_lab_sampler_sample;
    const unsigned short *steps=(const unsigned short *)((uintptr_t)sample_steps+delta);
#else
    const unsigned short *steps=sample_steps;
#endif
    for(unsigned i=0;i<n;++i){
        float x=xs[i];
        ys[i]=x + sm_tick(s,p,steps);
    }
}
FROST_HOT FROST_NOINLINE FROST_OVL(labsample) float frost_lab_sampler_sample(void *state,float x,const float *p)
{
    float y;
    frost_lab_sampler_block(state,&x,&y,1u,p,0);
    return y;
}
FROST_XCODE_TAIL_APPEND static float lab_sampler_sample(FrostEffectState *state,float x,const float *p)
{
#ifdef FROST_OVERLAYS
    return frost_ovl_call(state,x,p,FROST_SAMPLE);
#else
    return frost_lab_sampler_sample(state,x,p);
#endif
}
#include "../../engine/overlay_far_off.h"
