/* MIT, see both licenses here. Spiral (c) 2016 airwindows, DaisySP (c) 2020 Electrosmith, Corp.
 * https://github.com/electro-smith/DaisySP/blob/master/Source/Effects/wavefolder.cpp
 * https://github.com/airwindows/airwindows/blob/master/plugins/LinuxVST/src/Spiral/SpiralProc.cpp
 * Zero bias, first lobe Spiral, no plugin dither. 2x interpolation and 3-tap decimation. */
FROST_XCODE static void fold_reset(FrostEffectState *s){s->openfx.last=s->openfx.wet=0;}
#define spiral_reset fold_reset
static inline __attribute__((always_inline)) float open_shape(float x,unsigned spiral){
    float a=x<0?-x:x;
    if(spiral){
        if(a>1.253314137f)a=1.253314137f;
        float q=a*a;q*=q;
        a*=1+q*(-1.0f/6+q*(1.0f/120+q*(-1.0f/5040+q*(1.0f/362880-q/39916800))));
    }else{
        if(a>64)a=64;
        int n=(int)((a+1)*0.5f);
        a=(n&1)?2*n-a:a-2*n;
    }
    return x<0?-a:a;
}
static inline __attribute__((always_inline)) float open_process(FrostEffectState *s,float x,const float *p,unsigned spiral){
    float gain=1+p[0]*(spiral?0.08f:0.15f);
    float mid=open_shape((x+s->openfx.last)*0.5f*gain,spiral);
    float y=open_shape(x*gain,spiral);
    float wet=(s->openfx.wet+2*mid+y)*0.25f;
    s->openfx.last=x;s->openfx.wet=y;
    return (x+(wet-x)*(p[1]*0.01f))*(p[2]*0.01f);
}
FROST_XCODE static float fold_sample(FrostEffectState *s,float x,const float *p){return open_process(s,x,p,0);}
FROST_XCODE static float spiral_sample(FrostEffectState *s,float x,const float *p){return open_process(s,x,p,1);}
