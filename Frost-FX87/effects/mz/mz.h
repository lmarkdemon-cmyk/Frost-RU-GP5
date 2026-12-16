/* Original GP-5 Metal Zone-inspired signal path, not the LV2 plugin.
 * State is private to each instance. The main chain always runs at 44.1 kHz.
 * z[0..10] filters, [11..13] interpolation history, [14] rational phase,
 * [15..26] anti-alias FIR, [27] reserved. */
#include "../common/frost_dsp.h"
#include "fir.h"
#ifndef MZ_COUNT_SAMPLE
#define MZ_COUNT_SAMPLE() ((void)0)
#endif
#define MZI static inline __attribute__((always_inline))
MZI float mzpeak(float *z,float v,float c,float k,float gain){
    float a=v-k*z[1],b=a-c*z[0],ap=k*a+z[1];
    z[1]=c*b+z[0];z[0]=b;
    return v+(.5f*(gain-1))*(v-ap);
}
MZI float mzdiode(float v){
    MZ_COUNT_SAMPLE();
    float x=frost_clampf(v,-3,3),q=x*x;
    return .58f*x*(27+q)/(27+9*q);
}
MZI float mzinterp(float a,float b,float c,float d,float t){
    float u=c-a,j=2*a-5*b+4*c-d,k=3*(b-c)+d-a;
    return b+.5f*t*(u+t*(j+t*k));
}
MZI float mzrate(float *z,float x,unsigned mode){
    if(mode==0)return mzdiode(x);
    unsigned period=mode==1?160:147;
    unsigned t=period-(unsigned)z[14];
    float *h=z+15;
    for(;t<=320;t+=period){
        float y=mzinterp(z[11],z[12],z[13],x,t*(1.0f/320));
        for(unsigned j=11;j>0;--j)h[j]=h[j-1];
        h[0]=mzdiode(y);
    }
    z[11]=z[12];z[12]=z[13];z[13]=x;
    unsigned remainder=320+period-t;z[14]=(float)remainder;
    const float *coef=mzfir[mode==1?147:remainder];
    float y=0;
    for(unsigned j=0;j<12;j++)y+=coef[j]*h[j];
    return y;
}
FROST_XCODE static void mz_reset(FrostEffectState *s){
    for(unsigned i=0;i<28;i++)s->drive2.z[i]=0;
}
FROST_LARGE_ONLY FROST_NOINLINE static void mzblock(FrostEffectState *s,const float *xs,float *ys,unsigned n,const float *p,unsigned mode){
    float dg=.01f*p[0],drive=1.15f+85*dg*dg*dg;
    float gl=frost_db_to_gain(p[1])-1,gm=frost_db_to_gain(p[2]),gh=frost_db_to_gain(p[4])-1;
    float f=p[3]*(1.0f/44100),u=2.15f*f,cosine=-frost_sin01(.25f+f),k=(1-u)/(1+u);
    float level=.74f*frost_level(p[5]);
    for(unsigned i=0;i<n;i++){
    float x=xs[i];
    float *z=s->drive2.z;
    /* Input DC removal, resonant mid emphasis at 930 Hz, two gain stages. */
    float v=frost_hp(z,x,frost_onepole(76));
    v=mzpeak(z+1,v,-.991234f,.942f,12.0f);
    v=frost_lp(z+3,v,frost_onepole(4500));
    v=frost_clampf(1.75f*v,-1.55f,1.55f)*drive;
    v=mzrate(z,v,mode);
    /* Fixed post-clip shaping followed by the three active controls. */
    v=frost_lp(z+4,v,frost_onepole(5100));
    v=frost_lp(z+5,v,frost_onepole(7300));
    v+=gl*frost_lp(z+6,v,frost_onepole(110));
    v=mzpeak(z+7,v,cosine,k,gm);
    v+=gh*frost_hp(z+9,v,frost_onepole(4300));
    v=frost_hp(z+10,v,frost_onepole(24));
    ys[i]=frost_clampf(v*level,-1,1);
    }
}
#define mzeco_reset mz_reset
#define mzhq_reset mz_reset
#define mzultra_reset mz_reset
FROST_LARGE_ONLY static float mzeco_sample(FrostEffectState *s,float x,const float *p){float y;mzblock(s,&x,&y,1,p,0);return y;}
FROST_LARGE_ONLY static float mzhq_sample(FrostEffectState *s,float x,const float *p){float y;mzblock(s,&x,&y,1,p,1);return y;}
FROST_LARGE_ONLY static float mzultra_sample(FrostEffectState *s,float x,const float *p){float y;mzblock(s,&x,&y,1,p,2);return y;}
#undef MZI

#ifdef FROST_OVERLAYS
FROST_LARGE_ONLY static void mzeco_block(void *s,const float *x,float *y,unsigned n,const float *p,const float *unused){
    (void)unused;mzblock((FrostEffectState *)s,x,y,n,p,0);
}
#endif

#ifdef FROST_OVERLAYS
FROST_LARGE_ONLY static void mzhq_block(void *s,const float *x,float *y,unsigned n,const float *p,const float *unused){
    (void)unused;mzblock((FrostEffectState *)s,x,y,n,p,1);
}
#endif

#ifdef FROST_OVERLAYS
FROST_LARGE_ONLY static void mzultra_block(void *s,const float *x,float *y,unsigned n,const float *p,const float *unused){
    (void)unused;mzblock((FrostEffectState *)s,x,y,n,p,2);
}
#endif
