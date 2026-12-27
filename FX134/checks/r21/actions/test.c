/* Build with -I<Frost> -I<Frost>/tests/stubs -std=c99 -ffp-contract=off -lm.
 * The host emulates the controller, DSP and flash, with no USB hardware. */
#include <stdio.h>
#include <stdint.h>
#include <stdlib.h>
#define FROST_EDITOR_WRITE_MS 120u
#define FROST_CP_TEST_PORT 1
uint8_t proto_port;
#ifdef R21_ACTIONS_STUB
/* For running solely the MIDI patch before the storage stage is available. */
static unsigned cp_group_mask(unsigned key);
static void cp_group_set(unsigned key,unsigned slot,unsigned on);
#endif
#include "tests/slot_editor_host.c"
#define CHECK(x) do { if(!(x)){fprintf(stderr,"L%u: %s (r%u preset %u ready %u error %u faults %u)\n",__LINE__,#x,editor.revision,current_preset,fw_editor_ready(),editor.error,ge_faults());exit(1);} } while(0)
#define BIT(i) (1u<<(i))
#ifdef R21_ACTIONS_STUB
static unsigned stub_mask[4];
static unsigned cp_group_mask(unsigned key){return stub_mask[key];}
static void cp_group_set(unsigned key,unsigned slot,unsigned on)
{
    if(on)stub_mask[key]|=BIT(slot);
    else stub_mask[key]&=~BIT(slot);
}
#endif
static void set_group(unsigned key,unsigned mask)
{
    unsigned i;
    for(i=0;i<FROST_SLOT_COUNT;i++)if(editor.types[i]!=FROST_EMPTY)
        cp_group_set(key,i,!!(mask&BIT(i)));
    CHECK(cp_group_mask(key)==mask);
}
static void tick(void){ge_tick();ge_audio(14);now+=20;}
static void run(unsigned count){while(count--)tick();}
static void cc(unsigned num,unsigned value)
{
    uint8_t packet[]={0x0b,0xb0,(uint8_t)num,(uint8_t)value};
    fw_midi_event(packet);
}
static unsigned enabled(void)
{
    unsigned mask=0,i;
    for(i=0;i<FROST_SLOT_COUNT;i++)if(ge_actual_enabled(i))mask|=BIT(i);
    return mask;
}
static unsigned gates(void)
{
    return (ge_actual_value(0,0)>=0.5f) | ((ge_actual_value(2,0)>=0.5f)<<1) |
           ((ge_actual_value(3,0)>=0.5f)<<2);
}
static void edges(unsigned arp,unsigned sample,unsigned fart,unsigned held)
{
    unsigned i,n,prior=gates(),rises[3]={0,0,0};
    for(n=0;n<100+15*(arp+sample+fart);++n){
        unsigned next;
        tick();next=gates();
        for(i=0;i<3;i++)if((next&~prior)&BIT(i))rises[i]++;
        prior=next;
    }
    CHECK(rises[0]==arp && rises[1]==sample && rises[2]==fart);
    CHECK(prior==held && !editor_pending(&editor) && !cp_pending && !ge_faults());
}
static void save_at(unsigned preset)
{
    CHECK(fw_flash_save(preset));run(120);
    CHECK(!capture_client.error && store_preset(preset) && ge_ready());
}
int main(void)
{
    unsigned i,rev;
    const unsigned pair=BIT(1)|BIT(4),labs=BIT(0)|BIT(2)|BIT(3);
    uint8_t slots[FROST_SLOT_COUNT],order[FROST_SLOT_COUNT];
    ge_init();run(75);boot_load_done=1;
    CHECK(ge_editable() && ge_ready());
    for(i=0;i<FROST_SLOT_COUNT;i++){slots[i]=FROST_EMPTY;order[i]=(uint8_t)i;}
    order[8]=0;order[0]=8;
    slots[0]=FROST_ARPHOLD;slots[1]=slots[4]=slots[8]=FROST_GAIN;
    slots[2]=FROST_SAMPLE;slots[3]=FROST_FART;
    CHECK(editor_queue_route(&editor,slots,order,0));run(80);
    CHECK(ge_ready() && ge_actual_order(0)==8);
    CHECK(editor_queue_mask(&editor,BIT(4)));run(20);
    CHECK(enabled()==BIT(4));
    globals.cp_usb=1;
    view=PRESET_HOME;ctl_sync();ctl_mask=BIT(3);
    set_group(0,labs|pair);set_group(1,pair);set_group(2,0);set_group(3,BIT(8));
    CHECK(ctl_mask==BIT(3));
    /* Two ordinary blocks share keys A and B. Check the last transmitted
     * scan lines, not only the state held in the editor. */
    CHECK(!ge_paint());
    CHECK(pixels[68*160+11]==BG && pixels[68*160+30]==effect_color(slots[4]));
    CHECK(pixels[68*160+55]==BG && pixels[68*160+71]==effect_color(slots[4]));

    rev=ge_actual_revision();
    cc(6,0);cc(2,3);cc(3,127);run(10);
    CHECK(ge_actual_revision()==rev && !gates() && enabled()==BIT(4));
    cc(5,0);run(10);
    CHECK(ge_actual_revision()==rev+1 && enabled()==BIT(1));
    CHECK(!ge_paint());
    CHECK(pixels[68*160+11]==effect_color(slots[1]) && pixels[68*160+30]==BG);
    CHECK(pixels[68*160+55]==effect_color(slots[1]) && pixels[68*160+71]==BG);
    puts("One Chocolate B press updated both overlapping groups on the panel.");
    cc(125,0);cc(9,0);run(10);
    CHECK(ge_actual_revision()==rev+1 && enabled()==BIT(1));
    cc(127,0);run(10);CHECK(enabled()==(BIT(1)|BIT(8)));
    cc(3,0);run(10);CHECK(enabled()==BIT(1));
    puts("Stable slots, empty key, bank aliases, one mask revision and double tap passed.");

    cc(0,0);edges(1,1,1,1);CHECK(enabled()==(labs|BIT(4)));
    cc(4,0);edges(0,1,1,0);CHECK(enabled()==(labs|BIT(1)));
    cc(8,0);cc(1,0);edges(1,1,1,1);CHECK(enabled()==(labs|BIT(1)));
    cc(12,0);edges(0,1,1,0);CHECK(enabled()==(labs|BIT(4)));
    CHECK(editor_queue_parameter(&editor,0,5,1));run(16);
    editor.busy=1;
    for(i=0;i<5;i++)cc(i*4,0);
    cp_service(now);CHECK(cp_pending && !lab_hits[0]);
    editor.busy=0;edges(5,5,5,0);CHECK(enabled()==(labs|BIT(1)));
    CHECK(editor_queue_parameter(&editor,0,5,2));run(16);
    ge_drop(1,1);cc(124,0);edges(1,1,1,0);CHECK(enabled()==(labs|BIT(4)));
    ge_drop(1,1);set_group(2,BIT(2));cc(2,0);edges(0,1,0,0);
    puts("Mixed groups, HOLD, SHOT, LATCH, overlapping assignments, bursts and ACK replay passed.");

    cc(3,0);view=TUNER;cp_service(now);view=PRESET_HOME;CHECK(!cp_pending);
    cc(3,0);cp_service(now+1500u);CHECK(!cp_pending && enabled()==(labs|BIT(4)));
    for(i=0;i<256;i++)cc(1,0);
    edges(0,0,0,0);CHECK(enabled()==(labs|BIT(4)));
    proto_port=1;cc(1,127);run(12);CHECK(enabled()==(labs|BIT(4)|BIT(8)));
    proto_port=0;globals.cp_usb=0;cc(1,0);run(12);CHECK(enabled()==(labs|BIT(4)));
    globals.cp_usb=1;
    ge_foot();edges(0,0,1,0);
    puts("Tuner, timeout, counter isolation, non-USB and profile-off CCs, native CTL passed.");

    CHECK(editor_queue_parameter(&editor,0,5,0));run(18);
    set_group(0,labs|pair);save_at(0);
    set_group(0,BIT(8));save_at(2);
    cc(0,0);CHECK(cp_pending && fw_flash_load(2));run(100);
    CHECK(!cp_pending && enabled()==(labs|BIT(4)) && !gates());
    cc(2,5);cc(8,0);cc(12,0);
#ifdef R21_ACTIONS_STUB
    set_group(0,labs|pair);
#endif
    edges(1,2,2,0);
    CHECK(current_preset==0 && enabled()==(labs|BIT(4)));
    cc(4,0);edges(1,1,1,1);
    cc(2,0);cc(3,5);cc(0,0);
#ifdef R21_ACTIONS_STUB
    set_group(0,BIT(8));
#endif
    edges(0,0,0,0);
    CHECK(current_preset==2 && enabled()==(labs|BIT(4)|BIT(8)));
    CHECK(!lab_external && !lab_down && ctl_mask==BIT(3));
    puts("A+B / C+D, incoming preset mapping, direct same-preset reload, stale taps and HOLD reset passed.");
    return 0;
}
