/* Mono GP-5 adaptations at 44100 Hz. See WaveOD-LICENSE.txt and
 * DaisySeedProjects-LICENSE.txt. Rhythm slicer inspired by KnightHill's Chopper.
 * https://github.com/bkshepherd/DaisySeedProjects/tree/main/Software/GuitarPedal/Effect-Modules/Chopper
 * https://github.com/zxmarcos/waveod/tree/main/src/blocks/{drives,delays}
 * Own patterns, interpolated time, bounded feedback, 16-bit ring. */
#define OF_INLINE static inline __attribute__((always_inline))
OF_INLINE float of_clip(float x,float a){return x>a?a:x< -a?-a:x;}
OF_INLINE float of_wave(float phase){
    float v=phase<.25f?4*phase:phase<.75f?2-4*phase:4*phase-4;
    float z=v*1.57079633f,q=z*z;
    return z*(1+q*(-.16666667f+q*(.008333333f+q*(-.000198413f+q*.000002756f))));
}
FROST_XCODE static void chop_reset(FrostEffectState *s){s->of=(OpenState){0};s->of.a=1;}
FROST_XCODE static float chop_sample(FrostEffectState *s,float x,const float *p){
    static const uint16_t beats[] FROST_XDATA={0x5555,0x3333,0x1111,0x4949,0x9249,0x7531,0x5f05,0x137f};
    OpenState *v=&s->of;
    unsigned pattern=(unsigned)(p[1]+.5f)&7u,step=(unsigned)v->phase&15u;
    float gate=(float)((beats[pattern]>>step)&1u);
    v->a+=(gate-v->a)*(.8f/(1+.88f*p[3]));
    v->phase+=p[0]*(4.0f/(60*44100));
    if(v->phase>=16)v->phase-=16;
    return x*(1+(v->a-1)*p[2]*.01f);
}
FROST_XCODE static void solar_reset(FrostEffectState *s){s->of=(OpenState){0};}
FROST_XCODE static float solar_sample(FrostEffectState *s,float x,const float *p){
    OpenState *v=&s->of;
    float pre=2.98095703125f*x-2.98046875f*v->a+.99951171875f*v->b;
    v->a=x;v->b=pre;
    float u=pre*(.5f+.00495f*p[0]*p[0]);
    float y=.25f*(v->d+2*of_clip((u+v->c)*.5f,.6f)+of_clip(u,.6f));
    v->c=u;v->d=of_clip(u,.6f);
    float z=.43359375f*y+v->e;
    v->e=-.7802734375f*y+1.736328125f*z+v->f;
    v->f=.3544921875f*y-.7509765625f*z;
    v->g+=(z-v->g)*(.04f+.0096f*p[1]);
    return of_clip(v->g*p[2]*.024f,1);
}
FROST_XCODE static void fxecho_reset(FrostEffectState *s){
    FrostDelay *r=s->of.ring;
    s->of=(OpenState){0};s->of.ring=r;
    r->position=r->valid=0;r->distance=0;
}
enum {OF_LOFI,OF_RING,OF_SWEEP,OF_ICE};
FROST_XCODE static float of_echo(OpenState *v,float x,const float *p,unsigned mode){
    FrostDelay *r=v->ring;
    float rate=p[3],depth=.01f*p[4],t=p[0]*44.1f;
    if(mode==OF_ICE)t+=50*depth*(1+of_wave(v->phase));
    if(t>22050)t=22050;
    if(r->distance==0)r->distance=t;
    r->distance+=.005f*(t-r->distance);
    unsigned n=(unsigned)r->distance,pos=r->position;
    unsigned i=pos>=n?pos-n:pos+FROST_DELAY_SAMPLES-n,j=i?i-1:FROST_DELAY_SAMPLES-1;
    float a=r->valid>=n?r->line.pcm[i]*(1/32768.0f):0;
    float b=r->valid>n?r->line.pcm[j]*(1/32768.0f):0;
    float raw=a+(b-a)*(r->distance-n),wet=raw,fb=raw;
    if(mode==OF_LOFI){
        if(!v->hold){
            v->hold=1+(unsigned)(62*.000001f*rate*rate*rate);
            unsigned scale=1u<<(15u-(unsigned)(7*depth+.5f));
            v->a=(int)(raw*scale+(raw<0?-.5f:.5f))/(float)scale;
        }else --v->hold;
        v->b+=(v->a-v->b)*.45f;v->c+=(v->b-v->c)*.45f;wet=v->c;
    }else{
        if(mode==OF_RING){
            fb=raw*(1+depth*(of_wave(v->phase+.25f)-1));
            v->a+=(fb-v->a)*.62f;wet=v->a;
        }else if(mode==OF_SWEEP){
            float tri=v->phase<.5f?2*v->phase:2-2*v->phase;
            float g=.000071238f*(100+2900*depth*tri);
            g*=1+.33333333f*g*g;
            float band=(v->a+g*(raw-v->b))/(1+g*(g+.2f));
            float low=v->b+g*band;
            v->a=2*band-v->a;v->b=2*low-v->b;wet=of_clip(1.25f*band,1);
        }else{
            v->a+=(raw-v->a)*.54f;v->b+=(v->a-v->b)*.01415f;
            wet=fb=v->a-v->b;
        }
        v->phase+=rate*(1/44100.0f);if(v->phase>=1)v->phase-=1;
    }
    r->line.pcm[pos]=(int16_t)(32767*of_clip(x+fb*p[1]*.01f,1));
    r->position=pos+1==FROST_DELAY_SAMPLES?0:pos+1;
    if(r->valid<FROST_DELAY_SAMPLES)r->valid++;
    return p[2]>=100?wet:x+(wet-x)*(p[2]*.01f);
}
#define OF_ECHO(stem,mode) FROST_XCODE static float stem##_sample(FrostEffectState *s,float x,const float *p){return of_echo(&s->of,x,p,mode);}
#define lofi_reset fxecho_reset
#define ringd_reset fxecho_reset
#define sweepd_reset fxecho_reset
#define iced_reset fxecho_reset
OF_ECHO(lofi,OF_LOFI)
OF_ECHO(ringd,OF_RING)
OF_ECHO(sweepd,OF_SWEEP)
OF_ECHO(iced,OF_ICE)
#undef OF_ECHO
#undef OF_INLINE
