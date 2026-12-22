/* Black Pill Guitar Fx, Fx.c (STM Punk, 2026). Personal GP-5 adaptation.
 * Independent per-slot state. Time controls in ms, oscillator rates in Hz.
 * No HAL, DMA, CMSIS or sample-rate assumptions from the STM32 board. */
#include "blackpill.h"
#include "../../engine/hot_code.h"
#define BP_INLINE static inline __attribute__((always_inline))
#define BP_LEN (FROST_MOD_PCM / 3u)
typedef char BpRingFits[(BP_LEN>=768u)?1:-1];

BP_INLINE float bp_abs(float x){return x<0?-x:x;}
BP_INLINE int16_t bp_pcm(float x)
{
    return x>=1.0f?32767:x<=-1.0f?-32768:(int16_t)(x*32768.0f);
}
BP_INLINE float bp_wave(uint32_t phase,unsigned shape)
{
    float t=(float)phase*(1.0f/4294967296.0f);
    if(shape==2)return t<0.5f?1.0f:-1.0f;
    float v=1.0f-4.0f*bp_abs(t<0.75f?t-0.25f:t-1.25f);
    if(shape==1)return v;
    /* Fold to +/- pi/2 before evaluating sin. */
    float z=v*1.570796327f,q=z*z;
    return z*(1.0f+q*(-0.166666667f+q*(0.00833333333f+q*(-0.000198412698f+q*0.000002755732f))));
}
BP_INLINE uint32_t bp_inc(float hz){return (uint32_t)(hz*(4294967296.0f/44100.0f));}

/* Antiderivative anti-aliasing. Hermite knots (log(cosh(i/8)), tanh(i/8))
 * replace libm calls on the bare-metal DSP. Above 6 use the asymptote. */
static const float bp_curve[49][2] FROST_XDATA={
    {0.0000000000f,0.0000000000f},
    {0.0077922393f,0.1243530018f},
    {0.0309298036f,0.2449186624f},
    {0.0687238256f,0.3583573984f},
    {0.1201145070f,0.4621171573f},
    {0.1837819008f,0.5545997223f},
    {0.2582660974f,0.6351489524f},
    {0.3420769699f,0.7039056039f},
    {0.4337808305f,0.7615941560f},
    {0.5320593784f,0.8093010702f},
    {0.6357425537f,0.8482836400f},
    {0.7438204084f,0.8798266997f},
    {0.8554401710f,0.9051482536f},
    {0.9698941911f,0.9253462253f},
    {1.0866032377f,0.9413755385f},
    {1.2050982838f,0.9540452602f},
    {1.3250027474f,0.9640275801f},
    {1.4460162764f,0.9718727459f},
    {1.5679005643f,0.9780261147f},
    {1.6904673032f,0.9828450292f},
    {1.8135681679f,0.9866142982f},
    {1.9370866176f,0.9895597486f},
    {2.0609312627f,0.9918597246f},
    {2.1850305459f,0.9936546343f},
    {2.3093285046f,0.9950547537f},
    {2.4337814126f,0.9961465307f},
    {2.5583551296f,0.9969976355f},
    {2.6830230141f,0.9976609795f},
    {2.8077642859f,0.9981778976f},
    {2.9325627418f,0.9985806592f},
    {3.0574057509f,0.9988944427f},
    {3.1822834692f,0.9991388858f},
    {3.3071882258f,0.9993292997f},
    {3.4321140439f,0.9994776194f},
    {3.5570562671f,0.9995931460f},
    {3.6820112682f,0.9996831276f},
    {3.8069762216f,0.9997532108f},
    {3.9319489265f,0.9998077952f},
    {4.0569276685f,0.9998503075f},
    {4.1819111124f,0.9998834175f},
    {4.3068982183f,0.9999092043f},
    {4.4318881763f,0.9999292875f},
    {4.5568803555f,0.9999449286f},
    {4.6818742646f,0.9999571101f},
    {4.8068695210f,0.9999665972f},
    {4.9318658267f,0.9999739857f},
    {5.0568629495f,0.9999797400f},
    {5.1818607087f,0.9999842215f},
    {5.3068589636f,0.9999877117f}
};
BP_INLINE float bp_curve_at(float x,int derivative)
{
    float u=bp_abs(x);
    if(u>=6.0f)return derivative?(x<0?-1.0f:1.0f):u-0.69314104f;
    unsigned i=(unsigned)(u*8.0f);
    float t=u*8.0f-(float)i;
    float y=bp_curve[i][0],a=bp_curve[i][1]*0.125f,b=bp_curve[i+1][1]*0.125f;
    float d=bp_curve[i+1][0]-y,m=3.0f*d-2.0f*a-b,n=a+b-2.0f*d;
    if(derivative)return (x<0?-8.0f:8.0f)*(a+t*(2.0f*m+3.0f*n*t));
    return y+t*(a+t*(m+t*n));
}
BP_INLINE float bp_sat(BpVoice *v,float x)
{
    float f=bp_curve_at(x,0),dx=x-v->prev;
    float y=bp_abs(dx)<0.001f?bp_curve_at(0.5f*(x+v->prev),1):(f-v->integral)/dx;
    v->prev=x;v->integral=f;
    return y>1?1:y< -1?-1:y;
}
BP_INLINE float bp_tap(const int16_t *r,unsigned pos,unsigned k,unsigned valid)
{
    if(k>valid)return 0;
    unsigned j=pos+k;
    return r[j>=BP_LEN?j-BP_LEN:j]*(1.0f/32768.0f);
}
BP_INLINE float bp_cubic(const int16_t *r,unsigned pos,float dist,unsigned valid)
{
    if(dist<1)dist=1;
    if(dist>BP_LEN-4)dist=BP_LEN-4;
    unsigned k=(unsigned)dist;
    float t=dist-k,a=bp_tap(r,pos,k,valid),b=bp_tap(r,pos,k+1,valid)-a;
    float c=bp_tap(r,pos,k+2,valid)-a,d=bp_tap(r,pos,k+3,valid)-a;
    return a+t*(3*b-1.5f*c+d/3+t*(2*c-2.5f*b-0.5f*d+t*(0.5f*(b-c)+d/6)));
}
BP_INLINE void bp_clear(BpMod *s,unsigned voices)
{
    s->pos=s->valid=0;s->voices=voices;
    for(unsigned i=0;i<3;i++)s->v[i].hp=s->v[i].lp=s->v[i].prev=s->v[i].integral=0;
}
FROST_XCODE void bp_mod_reset(BpMod *s,unsigned vibrato)
{
    s->phase[0]=s->phase[1]=0;s->vibrato=vibrato;bp_clear(s,0);
}
FROST_HOT FROST_NOINLINE FROST_OVL(bpmod) float bp_mod_sample(BpMod *s,float x,const float *p)
{
    /* Chorus / flanger: rate, depth, base time, waveform, mix, feedback,
     * voice configuration, rate 2. Vibrato uses only the first four. */
    unsigned mode=s->vibrato?0:(unsigned)(p[6]+0.5f),wave=(unsigned)(p[3]+0.5f);
    unsigned count=mode<2?1:mode==4||mode==5?3:2;
    float mix=s->vibrato?1.0f:0.01f*p[4],fb=s->vibrato?0:0.01f*p[5];
    uint32_t ph=s->phase[0],ph2=s->phase[1];
    s->phase[0]+=bp_inc(p[0]);
    if(!s->vibrato)s->phase[1]+=bp_inc(p[7]);
    if(s->voices!=count)bp_clear(s,count);
    s->pos=s->pos?s->pos-1:BP_LEN-1;
    float sum=0;
    for(unsigned i=0;i<count;i++){
        BpVoice *v=&s->v[i];
        uint32_t offset=count==3?i*0x55555555u:0;
        float l=bp_wave(ph+offset,wave);
        if(i&&mode==6)l=bp_wave(ph2,wave);
        if(i&&(mode==2||mode==3))l=-l;
        if(mode==1||(mode==3&&i)||mode==5)l+=0.1f*bp_wave(ph2+offset,wave);
        float dist=44.1f*(p[2]+(i==0?0:i==1?0.05f:-0.05f)+(i?0.525f:0.5f)*p[1]*(l+1));
        int16_t *r=s->ring->line.pcm+i*BP_LEN;
        float y=bp_sat(v,5.0f*bp_cubic(r,s->pos,dist,s->valid));
        /* Same one-pole allpasses as Fx.c in transposed form. Prewarp
         * (1+a)/(1-a) by 48000/44100 to preserve filter corners. */
        float ah=i==0?-0.79502727f:i==1?-0.82364002f:-0.93876496f;
        float al=i==1?-0.50417889f:-0.50355189f;
        float hp=ah*x+v->hp;v->hp=x-ah*hp;
        float u=(i==0?0.628f:i==1?1.226f:0.6465f)*(x-hp)+fb*y;
        float lp=al*u+v->lp;v->lp=u-al*lp;
        r[s->pos]=bp_pcm(0.5f*(u+lp));sum+=y;
    }
    if(s->valid<BP_LEN)s->valid++;
    return x+mix*(sum/(float)count-x);
}

FROST_XCODE void bp_echo_reset(BpEcho *s){s->pos=s->valid=s->back=0;}
FROST_HOT FROST_NOINLINE FROST_OVL(bpecho) float bp_echo_sample(BpEcho *s,float x,const float *p)
{
    unsigned len=(unsigned)(44.1f*p[0]+0.5f);
    if(len<2)len=2;
    if(len>FROST_DELAY_WORDS)len=FROST_DELAY_WORDS;
    if(s->pos>=len)s->pos=len-1;
    if(s->valid>len)s->valid=len;
    unsigned j=s->pos;
    float y=j<s->valid?s->ring->line.pcm[j]*(1.0f/32768.0f):0;
    float fb=p[1]*0.01f;
    s->ring->line.pcm[j]=bp_pcm(fb*y+(fb<0.5f?1-fb:0.5f)*x);
    if(j>=s->valid)s->valid=j+1;
    /* Fx.c reverses the read/write cursor together, revisiting the far
     * endpoint twice. No uninitialised history after a reset or time edit. */
    if(p[3]<0.5f){s->back=0;s->pos=j+1>=len?0:j+1;}
    else if(s->back&&j){s->pos=j-1;if(!s->pos)s->back=0;}
    else if(j+1>=len)s->back=1;
    else {s->pos=j+1;s->back=0;}
    return x+p[2]*0.01f*(y-x);
}
FROST_HOT FROST_NOINLINE FROST_OVL(bptrem) float bp_trem_sample(BpTrem *s,float x,const float *p)
{
    float l=bp_wave(s->phase,(unsigned)(p[2]+0.5f));s->phase+=bp_inc(p[0]);
    return x*(1.0f+p[1]*0.005f*(l-1.0f));
}
#undef BP_INLINE
#undef BP_LEN
