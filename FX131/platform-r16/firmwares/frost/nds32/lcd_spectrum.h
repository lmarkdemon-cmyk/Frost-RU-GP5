#ifndef FROST_LCD_SPECTRUM_H
#define FROST_LCD_SPECTRUM_H
/* R19. Only the name field, never the number, CTL cards, levels or footer.
 * Store heights instead of another framebuffer. In the name field only
 * INK and WIRE are foreground colours. Repaint one stripe per main pass. */
enum { LCD_SPEC_TOP=12, LCD_SPEC_MS=80, LCD_SCALE_H=8,
       LCD_BAR_X=5, LCD_BAR_STEP=6, LCD_BAR_W=5 };
static struct {
    uint8_t h[FS_BANDS];
    unsigned stop,rows,pending,visible,peak;
    uint32_t refresh,frames,blits;
} lcd_spec;
/* Draw the octave labels once with the preset. One blank line above and
 * below the 4x6 glyphs keeps them clear of the bars and CTL cards. */
static void frost_lcd_scale(int y)
{
    static const char labels[9][4]={"63","125","250","500","1k","2k","4k","8k","16k"};
    static const uint8_t glyph[11][6]={
        {6,9,9,9,9,6},{2,6,2,2,2,7},{14,1,1,6,8,15},{14,1,6,1,1,14},
        {2,6,10,15,2,2},{15,8,14,1,1,14},{6,8,14,9,9,6},{15,1,2,2,4,4},
        {6,9,6,9,9,6},{6,9,9,7,1,6},{8,8,9,10,12,10}
    };
    for(unsigned n=0;n<9;n++){
        const char *p=labels[n];
        int x=LCD_BAR_X+LCD_BAR_W/2+3*LCD_BAR_STEP*(int)n-(p[2]?7:4);
        uint16_t c=n==4?COLOR(95,232,247):COLOR(132,177,205);
        for(;*p;p++,x+=5){
            const uint8_t *bits=glyph[*p=='k'?10:*p-'0'];
            for(int row=0;row<6;row++)
                for(int col=0;col<4;col++)
                    if(bits[row]&(8>>col))pixel(x+col,y+row,c);
        }
    }
}
static int frost_lcd_layout(unsigned rows,int bottom)
{
    unsigned i;
    bottom-=LCD_SCALE_H;
    unsigned stop=(unsigned)bottom-1u;
    if(stop!=lcd_spec.stop){
        for(i=0;i<FS_BANDS;i++)lcd_spec.h[i]=0;
        lcd_spec.peak=0;
    }
    lcd_spec.stop=stop;lcd_spec.rows=rows;lcd_spec.pending=0;
    frost_lcd_scale(bottom);
    return bottom;
}
static unsigned frost_lcd_update(const uint8_t *db,unsigned force)
{
    unsigned i,touched=0,peak=0;
    if(lcd_spec.stop<=LCD_SPEC_TOP)return 0;
    unsigned range=lcd_spec.stop-LCD_SPEC_TOP,drop=(range+12u)/13u;
    for(i=0;i<FS_BANDS;i++){
        unsigned before=lcd_spec.h[i],atten=db?db[i]:90u;
        unsigned h=atten>=72u?0u:(72u-atten)*(range+1u)/65u;
        if(h>range)h=range;
        if(before>h+drop)h=before-drop;
        if(h>peak)peak=h;
        if(h!=before || (force && h)){
            /* Include both the old and new peak caps. */
            unsigned tall=before>h?before:h;
            unsigned low=force?0u:before<h?before:h;
            unsigned first=(range-tall)/8u,last=(range-(low?low:1u))/8u;
            touched|=((2u<<last)-1u)&~((1u<<first)-1u);
            lcd_spec.h[i]=(uint8_t)h;
        }
    }
    lcd_spec.peak=peak;
    return touched;
}
static void frost_lcd_stripe(unsigned y,unsigned count)
{
    unsigned end=y+count;
    if(end>lcd_spec.stop)end=lcd_spec.stop;
    if(y<LCD_SPEC_TOP)y=LCD_SPEC_TOP;
    for(;y<end;y++){
        unsigned n=lcd_spec.stop-1u-y,i,j;
        uint16_t shade=n>=35?COLOR(22,148,169):n>=26?COLOR(14,117,149):n>=19?COLOR(8,94,141):n>=10?COLOR(9,73,125):COLOR(12,51,96);
        if(n%4u==3u)shade=COLOR(7,32,56);
        for(i=0;i<FS_BANDS;i++){
            uint16_t *p=framebuffer+160u*y+LCD_BAR_X+LCD_BAR_STEP*i;
            unsigned h=lcd_spec.h[i];
            uint16_t color=n>=h?BG:n+1u==h?COLOR(28,149,191):shade;
            for(j=0;j<LCD_BAR_W;j++,p++){
                if(*p==INK || *p==WIRE)continue;
                /* A one-pixel dark outline, including counters in letters. */
                *p=(p[-1]==INK || p[1]==INK || p[-160]==INK || p[160]==INK)?BG:color;
            }
        }
    }
}
static void frost_lcd_plan(uint32_t now,unsigned visible,unsigned full)
{
    if(!visible || !lcd_spec.stop){
        lcd_spec.visible=0;lcd_spec.pending=0;lcd_spec.stop=0;lcd_spec.peak=0;
        return;
    }
    if(!full && (lcd_spec.pending || (lcd_spec.visible && now-lcd_spec.refresh<LCD_SPEC_MS)))return;
    const uint8_t *db=fs_an.valid && now-fs_an.finished<400u?fs_an.report+12:0;
    unsigned dirty=frost_lcd_update(db,full);
    lcd_spec.visible=1;lcd_spec.refresh=now;
    lcd_spec.pending=full?0u:dirty;
    if(dirty)++lcd_spec.frames;
}
static int frost_lcd_send(void)
{
    unsigned bit=1u,y=LCD_SPEC_TOP,h;
    if(!lcd_spec.pending)return 0;
    while(!(lcd_spec.pending&bit)){bit<<=1;y+=8u;}
    lcd_spec.pending&=~bit;
    h=lcd_spec.stop-y;if(h>8u)h=8u;
    frost_lcd_stripe(y,h);
    gp5_blit(0,y,160,h,framebuffer+160u*y);
    ++lcd_spec.blits;
    return lcd_spec.pending!=0;
}
/* Read-only diagnostics, independent of the spectrum lease and channel. */
static unsigned frost_lcd_status(uint8_t *p,unsigned max)
{
    if(max<24u)return 0;
    p[0]=126;p[1]=28;p[2]=1;p[3]=6;p[4]=19;p[5]=(uint8_t)view;
    p[6]=(uint8_t)(lcd_spec.visible|(fs_an.active<<1)|(fs_an.local<<2)|(fs_an.valid<<3));
    p[7]=(uint8_t)lcd_spec.pending;
    frost_wire_put32(p+8,fs_an.seq);frost_wire_put32(p+12,lcd_spec.frames);frost_wire_put32(p+16,lcd_spec.blits);
    p[20]=(uint8_t)lcd_spec.peak;p[21]=(uint8_t)lcd_spec.rows;
    p[22]=(uint8_t)fs_an.rec;p[23]=(uint8_t)fs_an.channel;
    return 24u;
}
#endif
