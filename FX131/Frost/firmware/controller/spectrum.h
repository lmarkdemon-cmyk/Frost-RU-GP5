#ifndef FROST_SPECTRUM_H
#define FROST_SPECTRUM_H
#include <stdint.h>

/* R17. One finite capture per transform. SPI owns pcm while left != 0.
 * The foreground starts each capture by publishing left last. Stop/switch
 * is safe because the foreground cannot interrupt the SPI handler. No
 * codec, USB, IR or monitor settings are changed. */
enum { FS_N=2048, FS_BANDS=25, FS_BYTES=37, FS_LEASE=900 };
static struct {
    volatile unsigned left,channel;
    volatile int16_t pcm[FS_N];
    int32_t re[FS_N],im[FS_N];
    uint32_t last,started,finished;
    int32_t mean;
    unsigned active,valid,rec,phase,index,width,seq,local;
    unsigned maxval[FS_BANDS],strongest,bin,band;
    uint8_t report[FS_BYTES];
} fs_an;
static inline void frost_spec_push(const int32_t *words)
{
    unsigned left=fs_an.left;
    if(left){
        unsigned i,shift=fs_an.channel*16u;
        volatile int16_t *dst=fs_an.pcm+FS_N-left;
        for(i=0;i<64u;i++)dst[i]=(int16_t)((uint32_t)words[i]>>shift);
        fs_an.left=left-64u;
    }
}

/* round(32767*sin(pi*i/1024)), quarter wave, Q15. */
static const int16_t fs_sine[513]={
    0,101,201,302,402,503,603,704,804,905,1005,1106,1206,
    1307,1407,1507,1608,1708,1809,1909,2009,2110,2210,2310,2410,2511,
    2611,2711,2811,2911,3012,3112,3212,3312,3412,3512,3612,3712,3811,
    3911,4011,4111,4210,4310,4410,4509,4609,4708,4808,4907,5007,5106,
    5205,5305,5404,5503,5602,5701,5800,5899,5998,6096,6195,6294,6393,
    6491,6590,6688,6786,6885,6983,7081,7179,7277,7375,7473,7571,7669,
    7767,7864,7962,8059,8157,8254,8351,8448,8545,8642,8739,8836,8933,
    9030,9126,9223,9319,9416,9512,9608,9704,9800,9896,9992,10087,10183,
    10278,10374,10469,10564,10659,10754,10849,10944,11039,11133,11228,11322,11417,
    11511,11605,11699,11793,11886,11980,12074,12167,12260,12353,12446,12539,12632,
    12725,12817,12910,13002,13094,13187,13279,13370,13462,13554,13645,13736,13828,
    13919,14010,14101,14191,14282,14372,14462,14553,14643,14732,14822,14912,15001,
    15090,15180,15269,15358,15446,15535,15623,15712,15800,15888,15976,16063,16151,
    16238,16325,16413,16499,16586,16673,16759,16846,16932,17018,17104,17189,17275,
    17360,17445,17530,17615,17700,17784,17869,17953,18037,18121,18204,18288,18371,
    18454,18537,18620,18703,18785,18868,18950,19032,19113,19195,19276,19357,19438,
    19519,19600,19680,19761,19841,19921,20000,20080,20159,20238,20317,20396,20475,
    20553,20631,20709,20787,20865,20942,21019,21096,21173,21250,21326,21403,21479,
    21554,21630,21705,21781,21856,21930,22005,22079,22154,22227,22301,22375,22448,
    22521,22594,22667,22739,22812,22884,22956,23027,23099,23170,23241,23311,23382,
    23452,23522,23592,23662,23731,23801,23870,23938,24007,24075,24143,24211,24279,
    24346,24413,24480,24547,24613,24680,24746,24811,24877,24942,25007,25072,25137,
    25201,25265,25329,25393,25456,25519,25582,25645,25708,25770,25832,25893,25955,
    26016,26077,26138,26198,26259,26319,26378,26438,26497,26556,26615,26674,26732,
    26790,26848,26905,26962,27019,27076,27133,27189,27245,27300,27356,27411,27466,
    27521,27575,27629,27683,27737,27790,27843,27896,27949,28001,28053,28105,28157,
    28208,28259,28310,28360,28411,28460,28510,28560,28609,28658,28706,28755,28803,
    28850,28898,28945,28992,29039,29085,29131,29177,29223,29268,29313,29358,29403,
    29447,29491,29534,29578,29621,29664,29706,29749,29791,29832,29874,29915,29956,
    29997,30037,30077,30117,30156,30195,30234,30273,30311,30349,30387,30424,30462,
    30498,30535,30571,30607,30643,30679,30714,30749,30783,30818,30852,30885,30919,
    30952,30985,31017,31050,31082,31113,31145,31176,31206,31237,31267,31297,31327,
    31356,31385,31414,31442,31470,31498,31526,31553,31580,31607,31633,31659,31685,
    31710,31736,31760,31785,31809,31833,31857,31880,31903,31926,31949,31971,31993,
    32014,32036,32057,32077,32098,32118,32137,32157,32176,32195,32213,32232,32250,
    32267,32285,32302,32318,32335,32351,32367,32382,32397,32412,32427,32441,32455,
    32469,32482,32495,32508,32521,32533,32545,32556,32567,32578,32589,32599,32609,
    32619,32628,32637,32646,32655,32663,32671,32678,32685,32692,32699,32705,32711,
    32717,32722,32728,32732,32737,32741,32745,32748,32752,32755,32757,32759,32761,
    32763,32765,32766,32766,32767,32767
};
static inline int fs_sin(unsigned i)
{
    i&=2047u;
    unsigned j=i&1023u;
    int v=fs_sine[j<=512u?j:1024u-j];
    return i&1024u?-v:v;
}
static inline int32_t fs_mul(int32_t a,int32_t w)
{
    /* No 64-bit helpers or narrowing products on the NDS32. Equivalent
     * to (a*w+16384)>>15 with a 64-bit intermediate. */
    return (((a>>12)*w)+((((a&4095)*w)+16384)>>12))>>3;
}
static unsigned fs_magnitude(unsigned k)
{
    int x=fs_an.re[k],y=fs_an.im[k];
    unsigned a=(unsigned)(x<0?-x:x),b=(unsigned)(y<0?-y:y),c;
    if(b>a){c=a;a=b;b=c;}
    /* Two tangents to hypot, <0.4 dB error. */
    c=a+(b>>2);
    b=a-(a>>2)+(b>>1)+(b>>3);
    return c>b?c:b;
}
/* Full-scale bin-centred sinusoid through Hann = FS_N*32768/4.
 * Lookup descending half-dB decision boundaries at one-dB intervals. */
static uint8_t fs_atten(unsigned mag)
{
    static const uint32_t limit[90]={
    15838713,14116268,12581137,11212950,9993552,8906763,7938161,7074893,6305505,5619788,
    5008641,4463956,3978505,3545846,3160239,2816566,2510267,2237278,1993976,1777133,
    1583871,1411627,1258114,1121295,999355,890676,793816,707489,630551,561979,
    500864,446396,397850,354585,316024,281657,251027,223728,199398,177713,
    158387,141163,125811,112130,99936,89068,79382,70749,63055,56198,
    50086,44640,39785,35458,31602,28166,25103,22373,19940,17771,
    15839,14116,12581,11213,9994,8907,7938,7075,6306,5620,
    5009,4464,3979,3546,3160,2817,2510,2237,1994,1777,
    1584,1412,1258,1121,999,891,794,707,631,562
    };
    unsigned lo=0,hi=90;
    while(lo<hi){
        unsigned m=(lo+hi)>>1;
        if(mag>=limit[m])hi=m;else lo=m+1;
    }
    return (uint8_t)lo;
}
static void fs_begin(uint32_t now)
{
    fs_an.phase=0;fs_an.index=0;fs_an.mean=0;fs_an.started=now;
    fs_an.left=FS_N;
}
static void fs_stop(void)
{
    fs_an.left=0;fs_an.valid=0;fs_an.active=0;fs_an.local=0;
}
/* The preset LCD shares the existing FFT. A fresh phone request owns the
 * channel. When the lease expires use processed L again, with no BLE writes. */
static inline void frost_spec_lcd(uint32_t now,unsigned visible,unsigned usb_rec)
{
    if(!visible){if(fs_an.local)fs_stop();return;}
    if(fs_an.active && !fs_an.local && now-fs_an.last<FS_LEASE)return;
    if(!fs_an.active || fs_an.channel || fs_an.rec!=usb_rec){
        fs_stop();fs_an.channel=0;fs_an.rec=usb_rec;fs_an.active=1;fs_begin(now);
    }
    fs_an.local=1;
}
static void fs_publish(uint32_t now)
{
    uint8_t *r=fs_an.report;
    unsigned i,hz=0,bin=fs_an.bin;
    r[10]=fs_atten(fs_an.strongest);
    if(bin && r[10]<90u){
        /* Interpolate only the winning bin. Scale first to stay in int32. */
        int a=(int)(fs_magnitude(bin-1)>>6),b=(int)(fs_an.strongest>>6),c=(int)(fs_magnitude(bin+1)>>6);
        int d=2*b-a-c,offset=d>0?(c-a)*128/d:0;
        if(offset>128)offset=128;
        if(offset< -128)offset= -128;
        hz=(((bin*256u+offset)*11025u)+65536u)>>17;
    }
    r[8]=(uint8_t)hz;r[9]=(uint8_t)(hz>>8);
    for(i=0;i<FS_BANDS;i++)r[12u+i]=fs_atten(fs_an.maxval[i]);
    fs_an.seq++;fs_an.valid=1;fs_an.finished=now;
    fs_begin(now);
}
/* Bounded work per foreground pass. One pass never waits for a frame.
 * Peak bin magnitude per nominal third-octave band, not integrated SPL. */
static void frost_spec_poll(uint32_t now)
{
    unsigned i,n;
    if(!fs_an.active)return;
    if(!fs_an.local && now-fs_an.last>=FS_LEASE){fs_stop();return;}
    if(now-fs_an.started>260u){fs_an.valid=0;fs_an.left=0;fs_begin(now);return;}
    if(fs_an.left)return;
    i=fs_an.index;
    switch(fs_an.phase){
    case 0:
        for(n=0;n<256u;n++,i++)fs_an.mean+=fs_an.pcm[i];
        if(i==FS_N){fs_an.mean>>=11;fs_an.phase=1;i=0;}
        break;
    case 1:
        for(n=0;n<128u;n++,i++){
            unsigned j=i,k=0,m;
            for(m=0;m<11u;m++){k=(k<<1)|(j&1u);j>>=1;}
            fs_an.re[k]=fs_mul(fs_an.pcm[i]-fs_an.mean,(32767-fs_sin(i+512u))>>1);
            fs_an.im[k]=0;
        }
        if(i==FS_N){fs_an.phase=2;fs_an.width=1u;i=0;}
        break;
    case 2:{
        unsigned w=fs_an.width,step=1024u/w;
        for(n=0;n<128u;n++,i++){
            unsigned j=i&(w-1u),a=2u*i-j,b=a+w,angle=j*step;
            int c=fs_sin(angle+512u),s=fs_sin(angle);
            int tr=fs_mul(fs_an.re[b],c)+fs_mul(fs_an.im[b],s);
            int ti=fs_mul(fs_an.im[b],c)-fs_mul(fs_an.re[b],s);
            fs_an.re[b]=fs_an.re[a]-tr;fs_an.im[b]=fs_an.im[a]-ti;
            fs_an.re[a]+=tr;fs_an.im[a]+=ti;
        }
        if(i==1024u){
            fs_an.width=w*2u;i=0;
            if(w==1024u){
                for(n=0;n<FS_BANDS;n++)fs_an.maxval[n]=0;
                fs_an.strongest=fs_an.bin=fs_an.band=0;
                fs_an.phase=3;i=3;
            }
        }
        break;
    }
    default:{
        /* Last bin before each geometric edge at 44.1 kHz. */
        static const uint16_t end[FS_BANDS]={3,4,5,6,8,10,13,16,20,26,32,41,52,65,82,104,131,165,208,262,330,417,525,661,834};
        for(n=0;n<128u&&i<=end[24];n++,i++){
            unsigned m=fs_magnitude(i);
            while(i>end[fs_an.band])fs_an.band++;
            if(m>fs_an.maxval[fs_an.band])fs_an.maxval[fs_an.band]=m;
            if(m>fs_an.strongest){fs_an.bin=i;fs_an.strongest=m;}
        }
        if(i>end[24]){fs_publish(now);return;}
    }}
    fs_an.index=i;
}
static unsigned frost_spec_reply(uint8_t *r,unsigned max,uint32_t now,unsigned usb_rec,unsigned channel)
{
    unsigned i,valid;
    if(max<FS_BYTES || channel>1u)return 0;
    if(!fs_an.active || (!fs_an.local && now-fs_an.last>=FS_LEASE) || fs_an.channel!=channel || fs_an.rec!=usb_rec){
        fs_stop();fs_an.channel=channel;fs_an.rec=usb_rec;fs_an.active=1;fs_begin(now);
    }
    fs_an.local=0;fs_an.last=now;
    valid=fs_an.valid && now-fs_an.finished<400u;
    r[0]=126;r[1]=28;r[2]=1;r[3]=5;r[4]=1;
    r[5]=(uint8_t)(valid|(usb_rec<<1)|(channel<<2));
    r[6]=(uint8_t)fs_an.seq;r[7]=(uint8_t)(fs_an.seq>>8);
    for(i=8;i<FS_BYTES;i++)r[i]=valid?fs_an.report[i]:(i<10u||i==11u?0u:90u);
    return FS_BYTES;
}
#endif
