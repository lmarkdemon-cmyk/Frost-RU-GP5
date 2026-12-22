/* Whole main-loop rendering, fed by simulated stereo IRQ packets. */
#define main pixel_suite
#include "lcd_spectrum_test.c"
#undef main
#include <math.h>
static void feed(unsigned ms)
{
    static unsigned rem,phase;
    int32_t pcm[64];
    for(unsigned m=0;m<ms;m++){
        ge_advance(1);
        rem+=44100u;
        if(rem>=64000u){
            rem-=64000u;
            for(unsigned k=0;k<64;k++,phase++){
                uint32_t l=(uint16_t)(int16_t)((4000+phase%20000)*sin(phase*0.062689377));
                uint32_t r=(uint16_t)(int16_t)(7000*sin(phase*0.143));
                pcm[k]=(int32_t)(l|(r<<16));
            }
            frost_spec_push(pcm);
        }
        for(unsigned j=0;j<12;j++)fw_draw(0,0);
    }
}
int main(void){
    uint8_t status[32],q[]={126,28,6},right[]={126,28,5,1},out[37];
    ge_init();
    ge_pump(120);
    label="PRESET 21";
    foreground(0,0,0);
    boot_load_done=1;last_preset_dirty=0;
    globals.home=HOME_PRESET;
    ++generation;
    feed(1600);
    CHECK(fw_files_host(q,3,status,24)==24 && status[4]==19 && status[5]==PRESET_HOME && status[6]==15);
    CHECK(lcd_spec.visible && lcd_spec.frames>3 && lcd_spec.peak>10 && fs_an.local && lcd_spec.blits);
    check_scale(pixels);
    CHECK(fw_files_host(q,3,status,23)==0);
    CHECK(fw_files_host(right,4,out,37)==37 && !(out[5]&1));
    feed(200);
    CHECK(fs_an.channel && !fs_an.local && lcd_spec.visible && fs_an.valid);
    check_scale(pixels);
    CHECK(fw_files_host(right,4,out,37)==37 && (out[5]&5)==5);
    feed(1100);
    CHECK(!fs_an.channel && fs_an.local && fs_an.valid);
    /* Move the scale while the analyzer is running, without a reset. */
    static const unsigned ctl[]={511,15,1,0},ends[]={25,37,45,59};
    for(unsigned i=0;i<4;i++){
        mask=ctl[i];rows=3-i;bottom=ends[i];
        ge_set_ctl_mask(mask);++generation;
        feed(220);
        CHECK(fw_files_host(q,3,status,24)==24&&status[21]==rows&&status[6]==15);
        CHECK(lcd_spec.stop==bottom&&lcd_spec.peak>0&&lcd_spec.peak<=bottom-12);
        check_scale(pixels);
        for(unsigned j=12*LCD_W;j<bottom*LCD_W;j++)
            CHECK(pixels[j]!=COLOR(132,177,205)&&pixels[j]!=COLOR(95,232,247));
    }
    popup_kind=1;popup_until=gp5_ms()+300;++generation;
    feed(120);CHECK(!lcd_spec.visible && !fs_an.active);
    unsigned sent=lcd_spec.blits;
    memcpy(before_stripe,pixels,sizeof before_stripe);
    feed(80);
    CHECK(!lcd_spec.pending && sent==lcd_spec.blits);
    CHECK(!memcmp(before_stripe+12*LCD_W,pixels+12*LCD_W,(bottom+8-12)*LCD_W*sizeof *pixels));
    feed(300);CHECK(lcd_spec.visible && fs_an.active && fs_an.valid);
    check_scale(pixels);
    lv_view(CHAIN);feed(200);
    CHECK(!lcd_spec.visible && !fs_an.active && !lcd_spec.pending);
    for(unsigned j=bottom*LCD_W;j<(bottom+8)*LCD_W;j++)
        CHECK(pixels[j]!=COLOR(132,177,205)&&pixels[j]!=COLOR(95,232,247));
    CHECK(!host_flash_ops&&!bad_blit);
    printf("R19 LCD live: %u graph updates, %u partial transfers, BLE L/R, dynamic CTL, scale, overlay, return, idle OK\n",lcd_spec.frames,lcd_spec.blits);
    return 0;
}
