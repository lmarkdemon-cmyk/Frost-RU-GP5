/* R19 host-only pixel regression for the 160x80 preset display.
 * cc -std=c99 -O2 -I Frost/tests/stubs -I Frost checks/lcd_spectrum_test.c -lm -o lcd_test
 * No device I/O. No save operations, even in the host. */
#define FROST_TEST_SPECTRUM 1
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "tests/levels_host.c"

enum { LCD_W=160, LCD_H=80 };
static uint16_t still[LCD_W*LCD_H], before_stripe[LCD_W*LCD_H];
static unsigned cases, rows, bottom, mask;
static const char *label;
#define CHECK(c) do { if(!(c)){fprintf(stderr,"lcd_spectrum_test:%d %s (%s, mask %x, rows %u)\n", \
    __LINE__,#c,label,mask,rows);exit(1);} }while(0)

/* Feed only the synthetic record header and name needed by render_stage2b.
 * No store commands are issued. The host maps controller reads to host_files. */
static void fixture(unsigned index)
{
    const unsigned bytes=FROST_PST_BYTES*FROST_PST_SLOTS;
    uint8_t *h=host_files,*data=h+FROST_FILE_HEADER;
    uint8_t *r=data+(index%FROST_PST_SLOTS)*FROST_PST_BYTES;
    memset(h,0,FROST_FILES_SECTOR);
    CHECK(strlen(label)<=16);
    r[0]='F'; r[1]='P'; r[2]=FROST_PST_VERSION; r[3]=FROST_SLOT_COUNT;
    memcpy(r+4,label,strlen(label));
    frost_wire_put32(r+FROST_PST_BYTES-4,store_crc_ram(r,FROST_PST_BYTES-4));
    frost_wire_put32(h,FROST_FILE_MAGIC);
    frost_wire_put32(h+4,1);
    frost_wire_put32(h+8,FROST_PST_FIRM);
    frost_wire_put32(h+12,bytes);
    frost_wire_put32(h+16,store_crc_ram(data,bytes));
    frost_wire_put32(h+20,1);
    store_group_name((char *)h+24,'p','s',FROST_PST_LETTER,index/FROST_PST_SLOTS);
    frost_wire_put32(h+56,store_crc_ram(h,56));
    CHECK(store_preset(index));
    current_preset=index;
}
/* Compare all eight scale lines, including both blank separators, against
 * independent 4x6 bitmap snapshots. A nibble encodes one horizontal row. */
static void check_scale(const uint16_t *fb)
{
    static const char *const labels[]={"63","125","250","500","1k","2k","4k","8k","16k"};
    static const unsigned glyph[]={
        0x699996,0x262227,0xe1168f,0xe1611e,0x26af22,0xf8e11e,
        0x68e996,0xf12244,0x696996,0x699716,0x889aca
    };
    uint16_t expected[8*LCD_W];
    unsigned i;
    CHECK(bottom+8<=LCD_H);
    for(i=0;i<8*LCD_W;i++)expected[i]=BG;
    for(i=0;i<9;i++){
        const char *p=labels[i];
        unsigned width=(unsigned)strlen(p)*5-1,x=7+i*18-width/2;
        CHECK(x+width<=LCD_W);
        for(;*p;p++,x+=5){
            unsigned code=glyph[*p=='k'?10:*p-'0'];
            for(unsigned j=0;j<24;j++)
                if(code&(0x800000u>>j))expected[(1+j/4)*LCD_W+x+j%4]=
                    i==4?COLOR(95,232,247):COLOR(132,177,205);
        }
    }
    for(i=0;i<8*LCD_W;i++)CHECK(fb[bottom*LCD_W+i]==expected[i]);
}
static void foreground(unsigned ctl,unsigned language,unsigned clip)
{
    static const unsigned types[]={30,132,3,20,45,9,31,17,130};
    static const unsigned limit[]={59,45,37,25};
    unsigned i,j=0,first=LCD_H,last=0;
    mask=ctl;
    for(i=0;i<FROST_SLOT_COUNT;i++){
        editor.order[i]=(uint8_t)i;
        lv_slot(i,types[i],i%3!=0);
        j+=(ctl>>i)&1u;
    }
    rows=(j+2)/3; bottom=limit[rows];
    ge_set_ctl_mask(ctl);
    editor.ready=1;
    view=PRESET_HOME; globals.language=language;
    changed=language; lcd_clips=clip?2:0;
    fixture(ctl?1:20);
    memset(&lcd_spec,0,sizeof lcd_spec);
    rect(0,0,LCD_W,LCD_H,BG);
    render_stage2b(NULL);
    levels.valid=1; levels.code[0]=86; levels.code[1]=104;
    render_levels(0);
    CHECK(framebuffer[0]!=BG&&framebuffer[79*LCD_W]!=BG);
    CHECK(framebuffer[LCD_W+112]==INK&&framebuffer[78*LCD_W+128]==INK);
    for(i=12*LCD_W;i<bottom*LCD_W;i++)if(framebuffer[i]==INK){
        if(first==LCD_H)first=i/LCD_W;
        last=i/LCD_W;
    }
    unsigned n=(unsigned)strlen(label);
    unsigned h=rows==3||(rows==2&&n>13)?7:n>13?30:n<=8?21:14;
    CHECK(first==(12+bottom+1-h)/2&&last==first+h-1);
    check_scale(framebuffer);
    memcpy(still,framebuffer,sizeof still);
    CHECK(lcd_spec.rows==rows&&lcd_spec.stop==bottom);
}

/* Each incremental paint must stay in its requested stripe. Check all pixels
 * outside the background, every letter and one-pixel clearances around text. */
static unsigned paint(unsigned step)
{
    unsigned y,i,area=0;
    for(y=0;y<LCD_H;y+=step){
        unsigned n=y+step>LCD_H?LCD_H-y:step;
        memcpy(before_stripe,framebuffer,sizeof before_stripe);
        frost_lcd_stripe(y,n);
        CHECK(!memcmp(before_stripe,framebuffer,y*LCD_W*sizeof(uint16_t)));
        i=(y+n)*LCD_W;
        CHECK(!memcmp(before_stripe+i,framebuffer+i,(LCD_H*LCD_W-i)*sizeof(uint16_t)));
    }
    for(i=0;i<LCD_H*LCD_W;i++){
        if(framebuffer[i]==still[i])continue;
        CHECK(i/LCD_W>=12&&i/LCD_W<bottom);
        CHECK(still[i]==BG&&framebuffer[i]!=INK);
        CHECK(still[i-1]!=INK&&still[i+1]!=INK&&still[i-LCD_W]!=INK&&still[i+LCD_W]!=INK);
        area++;
    }
    return area;
}
static void exercise(void)
{
    uint8_t db[25];
    unsigned i,peak,previous,steps;
    memset(db,90,sizeof db);
    frost_lcd_update(db,1);
    CHECK(!paint(8));
    CHECK(!frost_lcd_update(db,0));
    memset(db,0,sizeof db);
    CHECK(frost_lcd_update(db,0));
    peak=paint(8);
    /* At full amplitude every drawable pixel of every band must be lit. */
    unsigned allowed=0;
    for(i=12*LCD_W;i<bottom*LCD_W;i++){
        unsigned x=i%LCD_W;
        if(x<5||x>153||(x-5)%6>=5)continue;
        if(still[i]==BG&&still[i-1]!=INK&&still[i+1]!=INK&&
           still[i-LCD_W]!=INK&&still[i+LCD_W]!=INK){
            CHECK(framebuffer[i]!=BG);
            ++allowed;
        }
    }
    CHECK(peak==allowed&&peak>0&&lcd_spec.peak==bottom-12);
    CHECK(!frost_lcd_update(db,0)); /* constant amplitude, no redraw */
    CHECK(paint(5)==peak);
    memset(db,90,sizeof db);
    previous=peak;
    for(steps=0;steps<80&&previous;steps++){
        unsigned remaining;
        CHECK(frost_lcd_update(db,0));
        remaining=paint(8);
        CHECK(remaining<=previous);
        previous=remaining;
    }
    CHECK(steps>1&&previous==0);
    CHECK(!memcmp(still,framebuffer,sizeof still));
    CHECK(!frost_lcd_update(db,0));
    /* Exercise every bar and the decay after missing samples. */
    for(i=0;i<25;i++){
        memset(db,90,sizeof db); db[i]=0;
        CHECK(frost_lcd_update(db,0));
        CHECK(paint(8)>0);
    }
    for(i=0;i<80&&frost_lcd_update(NULL,0);i++)paint(8);
    CHECK(i>1&&i<80&&!paint(8));
    CHECK(!host_flash_ops&&!bad_blit);
    ++cases;
}
/* An unchanged frame must not trigger an LCD transmission. A moving
 * spectrum must send all changed pixels on its first dirty pass. */
static void transmit(void)
{
    uint32_t stamp=UINT32_MAX-1200u;
    unsigned j,i;
    memcpy(pixels,still,sizeof pixels);
    fs_an.valid=1;
    memset(fs_an.report+12,90,25);
    fs_an.finished=stamp;
    frost_lcd_plan(stamp,1,1);
    CHECK(lcd_spec.visible&&!lcd_spec.pending);
    for(i=0;i<60;i++){
        for(j=0;j<25;j++)fs_an.report[12+j]=(uint8_t)((j*19+i*13)%91);
        stamp+=80;
        fs_an.finished=stamp;
        frost_lcd_plan(stamp-1,1,0);
        CHECK(!lcd_spec.pending);
        frost_lcd_plan(stamp,1,0);
        unsigned sent=0;
        while(lcd_spec.pending){
            unsigned blits=lcd_spec.blits;
            CHECK(++sent<=(bottom-12+7)/8);
            int more=frost_lcd_send();
            CHECK(lcd_spec.blits==blits+1u&&!bad_blit);
            CHECK(more==(lcd_spec.pending!=0));
        }
        CHECK(sent);
        CHECK(paint(8)>0);
        CHECK(!memcmp(framebuffer,pixels,sizeof pixels));
    }
    memset(fs_an.report+12,0,25);
    stamp+=80;
    fs_an.finished=stamp;
    frost_lcd_plan(stamp,1,0);
    while(lcd_spec.pending)frost_lcd_send();
    unsigned saved=lcd_spec.blits;
    frost_lcd_plan(stamp+80,1,0);
    CHECK(!lcd_spec.pending&&!frost_lcd_send()&&lcd_spec.blits==saved);
    /* Stale data, no explicit silence packet. */
    for(i=0;i<=20;i++){
        frost_lcd_plan(stamp+400+i*80,1,0);
        while(lcd_spec.pending)frost_lcd_send();
    }
    CHECK(!memcmp(still,pixels,sizeof pixels));
    CHECK(!memcmp(still,framebuffer,sizeof still));
    frost_lcd_plan(stamp+2100,0,1);
    CHECK(!lcd_spec.visible&&!lcd_spec.stop&&!lcd_spec.pending&&!bad_blit);
}
int main(void)
{
    static const char *const names[]={"A","I","ABCDEFGH","PRESET 21","Deluxe Clean",
        "ABCDEFGHIJKLM","ABCDEFGHIJKLMN","1234567890123456","PRESET FOREST 04"};
    static const unsigned masks[]={0,2,5,7,15,31,63,127,255,511};
    for(unsigned n=0;n<sizeof names/sizeof *names;n++){
        label=names[n];
        for(unsigned m=0;m<sizeof masks/sizeof *masks;m++){
            for(unsigned k=0;k<2;k++){
                foreground(masks[m],k,k);
                exercise();
                if(!k&&n==0)transmit();
            }
        }
    }
    printf("R19 LCD: %u layouts, 0-3 CTL rows, 9 scale labels, 25 bands, peak, decay, silence, stripe bounds, no redundant updates, text/levels/clips intact\n",cases);
    return 0;
}
