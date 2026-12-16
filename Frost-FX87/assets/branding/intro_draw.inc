#include "intro.h"
static void draw_intro(unsigned frame)
{
    const unsigned char *src=intro_pixels+frame*W*H;
    set_window(0,W-1,0,H-1);
    for(unsigned y=0;y<H;y++){
        for(unsigned x=0;x<W;x++){
            uint16_t c=intro_palette[*src++];
            row[2*x]=(uint8_t)(c>>8);row[2*x+1]=(uint8_t)c;
        }
        lcd_dat(row,W*2);
    }
}

