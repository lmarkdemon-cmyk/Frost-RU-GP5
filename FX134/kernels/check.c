/* Build with -I<patched Frost> -std=c99 -O2 -ffp-contract=off -lm.
 * This fixture includes just the Lab kernels for direct block-vs-sample tests. */
#include "engine/effect.h"
#include "engine/hot_code.h"
#include "effects/arp/arp.c"
#include "effects/fart/fart.c"
#include "effects/sampler/sampler.c"

#ifndef GP5_FIRMWARE
#include <assert.h>
#include <stdio.h>
#include <math.h>
#include <string.h>

static void check(unsigned type, float *p, unsigned style)
{
    FrostEffectState a,b;
    void (*reset)(FrostEffectState *)=
        type==FROST_ARPHOLD?lab_arp_reset:type==FROST_FART?lab_fart_reset:lab_sampler_reset;
    float (*sample)(FrostEffectState *,float,const float *)=
        type==FROST_ARPHOLD?lab_arp_sample:type==FROST_FART?lab_fart_sample:lab_sampler_sample;
    FrostBlockFn block=
        type==FROST_ARPHOLD?frost_lab_arp_block:type==FROST_FART?frost_lab_fart_block:frost_lab_sampler_block;
    /* Distinct stale state, as after switching an occupied chain slot. */
    memset(&a,0xff,sizeof a);
    memset(&b,0x77,sizeof b);
    reset(&a);
    reset(&b);
    unsigned offset=0;
    float peak=0;
    unsigned hits=0;
    for(unsigned j=0;j<2400;j++){
        float xs[64],ys[64];
        unsigned n=(j%22)?64u:1u+j%64u;
        p[0]=(j==120 || j==172 || j==175 || j==178 || j==204 || j==334 || j==510 || j==700 || (j>=1110 && j<1460));
        for(unsigned k=0;k<n;k++,offset++)
            xs[k]=.12f*sinf(2.f*3.14159265359f*110.f*(float)offset/44100.f);
        block(&a,xs,ys,n,p,0);
        for(unsigned k=0;k<n;k++){
            float y=sample(&b,xs[k],p);
            assert(!memcmp(&y,&ys[k],sizeof(float)));
            assert(isfinite(y) && fabsf(y)<2.f);
            if(j<120)assert(y==xs[k]);
            if(fabsf(y-xs[k])>.001f)++hits;
            if(fabsf(y-xs[k])>peak)peak=fabsf(y-xs[k]);
        }
        if(type==FROST_SAMPLE && style==6 && j==1120)assert(a.sampler.clip==2);
    }
    assert(hits>=3000 && peak>.02f);
    printf("type=%u option=%u %u frames OK peak=%.5f\n",type,style,offset,peak);
}

int main(void)
{
    for(unsigned j=0;j<6;j++){
        float p[9]={0,120,j%4,1,85,j%3,j/3,83,100};
        check(FROST_ARPHOLD,p,j);
    }
    for(unsigned j=0;j<5;j++){
        float p[5]={0,j,800,50,65};
        check(FROST_FART,p,j);
    }
    for(unsigned j=0;j<7;j++){
        float p[5]={0,j,4.f*(float)j-12.f,100,80};
        check(FROST_SAMPLE,p,j);
    }
    return 0;
}
#endif
