/* Host check, independent of hardware and the FFT implementation.
 * cc -O2 -std=c99 -I Frost/firmware/controller checks/spectrum_test.c -lm -o spectrum_test
 */
#include <math.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "spectrum.h"

enum { SR=44100, BLOCK=64, FFT_N=2048, BANDS=25, SIZE=37 };
static const int centers[BANDS]={
    63,80,100,125,160,200,250,315,400,500,630,800,1000,
    1250,1600,2000,2500,3150,4000,5000,6300,8000,10000,12500,16000
};
static uint8_t data[SIZE];
static uint32_t now_ms;
static unsigned ticks,requested,usb_mode,tones;
static double hz,amplitude,phase,other_phase,second_phase,worst_hz;
static int two_tone;
static int worst_db;

#define CHECK(x) do { if(!(x)){ \
    fprintf(stderr,"spectrum_test:%d: %s; ms=%lu, tone=%.1f Hz, mode=%u, ch=%u\n", \
        __LINE__,#x,(unsigned long)now_ms,hz,usb_mode,requested); \
    fprintf(stderr,"reply:"); for(unsigned z=0;z<SIZE;z++)fprintf(stderr," %u",(unsigned)data[z]); \
    fputc('\n',stderr);exit(1); } } while(0)

static unsigned word(unsigned i) { return data[i]+256u*data[i+1]; }
static int query(void)
{
    static const uint8_t header[]={126,28,1,5,1};
    uint8_t buf[SIZE+2];
    memset(buf,0xa5,sizeof(buf));
    unsigned n=frost_spec_reply(buf+1,SIZE,now_ms,usb_mode,requested);
    CHECK(n==SIZE && buf[0]==0xa5 && buf[SIZE+1]==0xa5);
    memcpy(data,buf+1,SIZE);
    CHECK(!memcmp(data,header,sizeof(header)));
    CHECK((data[5]&6u)==(2u*usb_mode+4u*requested));
    CHECK(data[11]==0 && data[10]<=90);
    for(unsigned i=0;i<BANDS;i++)CHECK(data[12+i]<=90);
    if(!(data[5]&1)){
        CHECK(!word(8) && data[10]==90);
        for(unsigned i=0;i<BANDS;i++)CHECK(data[12+i]==90);
    }
    return data[5]&1;
}
static void short_replies(void)
{
    uint8_t buf[SIZE+2];
    for(unsigned n=0;n<SIZE;n++){
        memset(buf,0x5a,sizeof(buf));
        CHECK(frost_spec_reply(buf+1,n,now_ms,0,0)==0);
        for(unsigned i=0;i<sizeof(buf);i++)CHECK(buf[i]==0x5a);
    }
    CHECK(frost_spec_reply(buf+1,SIZE,now_ms,0,2)==0);
    for(unsigned i=0;i<sizeof(buf);i++)CHECK(buf[i]==0x5a);
}

/* The unselected channel always carries a loud unrelated tone. A silent
 * selected channel must remain silent even in WET+DRY mode. */
static void push_audio(void)
{
    const double tau=6.28318530717958647693;
    int32_t samples[BLOCK];
    for(unsigned i=0;i<BLOCK;i++){
        double v=amplitude*(hz?sin(phase):1.0);
        if(two_tone){
            v+=8192.0*sin(second_phase);
            second_phase+=tau*6300.0/SR;
            if(second_phase>=tau)second_phase-=tau;
        }
        uint32_t a=(uint16_t)(int16_t)lrint(v);
        uint32_t b=(uint16_t)(int16_t)lrint(29000.0*sin(other_phase));
        samples[i]=(int32_t)(requested?(a<<16)|b:(b<<16)|a);
        phase+=tau*hz/SR;
        if(phase>=tau)phase-=tau;
        other_phase+=tau*2345.0/SR;
        if(other_phase>=tau)other_phase-=tau;
    }
    int32_t before[BLOCK];
    memcpy(before,samples,sizeof(samples));
    frost_spec_push(samples);
    CHECK(!memcmp(before,samples,sizeof(samples)));
}
static void advance(unsigned ms,int audio)
{
    while(ms--){
        ++now_ms;
        if(audio){
            ticks+=SR;
            if(ticks>=BLOCK*1000){ticks-=BLOCK*1000;push_audio();}
        }
        for(unsigned i=0;i<20;i++)frost_spec_poll(now_ms);
    }
}
static void check_tone(double freq,int db,int band)
{
    hz=freq;amplitude=32767.0*pow(10.0,-db/20.0);
    unsigned before=word(6);
    advance(320,1);
    CHECK(query() && word(6)!=before);
    double err=fabs((double)word(8)-freq);
    int dev=abs((int)data[10]-db),best=90;
    CHECK(err<=SR/(double)FFT_N+0.5 && dev<=2);
    for(int i=0;i<BANDS;i++){
        if(data[12+i]<best)best=data[12+i];
        if(centers[i]>freq*2.1 || centers[i]*2.1<freq)CHECK(data[12+i]>=db+20);
    }
    CHECK(abs(best-db)<=2);
    /* At the lowest frequencies a third of an octave can be narrower
     * than a bin. Test centers by their nearest representable bin. */
    if(band>=0)CHECK(data[12+band]<=best+2);
    if(err>worst_hz)worst_hz=err;
    if(dev>worst_db)worst_db=dev;
    tones++;
}
static void check_quiet(int dc)
{
    hz=0;amplitude=dc;
    advance(320,1);
    CHECK(query() && word(8)==0 && data[10]==90);
    for(unsigned i=0;i<BANDS;i++)CHECK(data[12+i]==90);
}
int main(void)
{
    const double focus[]={82.4,440,1000,6200,15000};
    const int band[]={1,-1,12,20,24};
    now_ms=UINT32_MAX-180u;   /* Exercise wrap during the first capture. */
    short_replies();
    advance(100,1);
    CHECK(!query());
    advance(20,1);
    CHECK(!query());             /* No complete post-request window yet. */
    for(unsigned mode=0;mode<2;mode++){
        for(unsigned ch=0;ch<2;ch++){
            usb_mode=mode;requested=ch;
            if(ch||mode)CHECK(!query());  /* no stale peak after changing source */
            for(unsigned i=0;i<sizeof(focus)/sizeof(focus[0]);i++)check_tone(focus[i],6,band[i]);
            check_quiet(0);
            check_quiet(12345);
            check_quiet(-32768);
        }
    }
    for(int i=0;i<BANDS;i++)check_tone(centers[i],12,i);
    for(int d=0;d<=36;d+=6)check_tone(1000,d,12);
    two_tone=1;hz=1000;amplitude=16384;
    advance(320,1);
    CHECK(query() && abs((int)word(8)-1000)<=22);
    CHECK(abs((int)data[12+12]-6)<=2 && abs((int)data[12+20]-12)<=2);
    CHECK(data[12+16]>40);
    two_tone=0;
    short_replies();
    /* Do not issue keepalives. Audio itself must not keep the FFT enabled. */
    advance(1010,1);
    CHECK(!query());
    check_tone(440,6,-1);
    /* The phone is still polling but DSP packets stop. */
    for(unsigned i=0;i<12;i++){advance(100,0);query();}
    CHECK(!(data[5]&1));
    check_tone(1000,6,12);
    /* The display must not overwrite the phone's choice or revive its
     * lease. The local tap resumes processed L when the lease expires. */
    fs_stop();requested=usb_mode=0;
    frost_spec_lcd(now_ms,1,0);
    unsigned started=fs_an.seq;
    advance(1200,1);
    CHECK(fs_an.local && fs_an.valid && fs_an.seq!=started && !fs_an.channel);
    CHECK(query() && !fs_an.local);
    requested=usb_mode=1;CHECK(!query());
    for(unsigned j=0;j<100;j++){
        advance(10,1);frost_spec_lcd(now_ms,1,1);
        CHECK(fs_an.active && !fs_an.local && fs_an.channel==1);
        if(j%10==9)CHECK(query());
    }
    frost_spec_lcd(now_ms,0,1);CHECK(fs_an.active && !fs_an.local);
    advance(899,1);frost_spec_lcd(now_ms,1,1);CHECK(fs_an.channel==1);
    frost_spec_lcd(++now_ms,1,1);
    CHECK(fs_an.local && !fs_an.channel && !fs_an.valid);
    advance(300,1);CHECK(fs_an.valid);
    frost_spec_lcd(now_ms,0,1);
    CHECK(!fs_an.active && !fs_an.left && !fs_an.valid);
    printf("spectrum: %u tones, max error %.2f Hz / %d dB, 25 bands, two-tone, stereo, wet/dry, DC, "
           "bounds, timer wrap, idle, stalled SPI and recovery OK\n",tones,worst_hz,worst_db);
    return 0;
}
