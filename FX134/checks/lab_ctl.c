/* Compile in the isolated R19C+FX134 desktop stage, pointing -I at its root. */
#include <stdio.h>
#include <stdlib.h>
#define FROST_EDITOR_WRITE_MS 120u
#include "tests/slot_editor_host.c"

#define CHECK(x) do { if(!(x)){fprintf(stderr,"line %u: %s, editor=%u ready=%u error=%u fault=%u\n",__LINE__,#x,editor.revision,fw_editor_ready(),editor.error,ge_faults());exit(1);} } while(0)
static void step(void)
{
    ge_tick(); ge_audio(14); now+=20;
}
static void wait_steps(unsigned n)
{
    while(n--)step();
}
static void midi_cc(unsigned cc,unsigned v)
{
    uint8_t msg[]={0x0b,0xb0,(uint8_t)cc,(uint8_t)v};
    fw_midi_event(msg);
}
static int high(unsigned i){return ge_actual_value(i,0)>=0.5f;}
static void expect_hits(unsigned slot,unsigned want)
{
    unsigned n,up=0,last=0;
    for(n=0;n<60;n++){
        step();
        if(high(slot) && !last)++up;
        last=high(slot);
    }
    CHECK(up==want && !last && !editor_pending(&editor));
}
int main(void)
{
    unsigned i;
    uint8_t slots[FROST_SLOT_COUNT],order[FROST_SLOT_COUNT];
    ge_init(); wait_steps(75);boot_load_done=1;
    CHECK(ge_editable() && ge_ready());
    for(i=0;i<FROST_SLOT_COUNT;i++){slots[i]=FROST_EMPTY;order[i]=(uint8_t)i;}
    slots[0]=FROST_ARPHOLD;slots[1]=FROST_GAIN;slots[2]=FROST_SAMPLE;slots[3]=FROST_FART;
    CHECK(editor_queue_route(&editor,slots,order,0));
    wait_steps(80);
    for(i=0;i<4;i++){
        CHECK(ge_actual_type(i)==slots[i]);
        CHECK(editor_queue_enable(&editor,i,0));
    }
    wait_steps(20);
    CHECK(ge_ready());
    globals.cp_usb=1;
    for(i=0;i<4;i++)globals.cp_pos[i]=i+1;
    view=STOMP;globals.footswitch_ctl=FOOT_BLOCK;ge_select(0);
    ge_foot_edge(1,50);wait_steps(45);
    (void)fw_draw(0,0);
    CHECK(ge_actual_enabled(0) && high(0) && view==STOMP);
    ge_select(2);
    midi_cc(7,0);expect_hits(3,1);CHECK(ge_actual_enabled(3) && high(0));
    ge_foot_release();wait_steps(20);CHECK(!high(0));
    ge_foot_edge(1,50);ge_foot_edge(0,40);expect_hits(2,1);
    CHECK(ge_actual_enabled(2));
    midi_cc(3,0);midi_cc(15,0);midi_cc(11,0);expect_hits(3,3);
    midi_cc(6,0);midi_cc(10,0);expect_hits(2,2);
    midi_cc(9,0);wait_steps(10);CHECK(ge_actual_enabled(1));
    midi_cc(5,0);wait_steps(10);CHECK(!ge_actual_enabled(1));
    midi_cc(0,0);wait_steps(25);CHECK(high(0));
    midi_cc(4,0);wait_steps(25);CHECK(!high(0));
    CHECK(editor_queue_enable(&editor,0,0));wait_steps(10);
    midi_cc(0,0);wait_steps(25);CHECK(high(0) && ge_actual_enabled(0));
    midi_cc(4,0);wait_steps(25);CHECK(!high(0));
    for(i=1;i<=2;i++){
        CHECK(editor_queue_parameter(&editor,0,5,(int)i));
        wait_steps(12);
        midi_cc(0,0);expect_hits(0,1);
        midi_cc(8,0);expect_hits(0,1);
    }
    puts("STOMP and Chocolate: ARP HOLD/SHOT/LATCH, release after selection change, simultaneous triggers, disabled FX, repeated sample hits and classic bypass passed.");
    view=PRESET_HOME;ctl_sync();ctl_mask=1u<<3;
    ge_foot();expect_hits(3,1);
    globals.footswitch_ctl=FOOT_CTL;view=STOMP;ctl_mask=1u<<2;
    ge_foot();expect_hits(2,1);
    ctl_mask=(1u<<2)|(1u<<3);
    ge_foot();wait_steps(12);CHECK(!ge_actual_enabled(2) && !ge_actual_enabled(3));
    ge_foot();wait_steps(12);CHECK(ge_actual_enabled(2) && ge_actual_enabled(3));
    view=CHAIN;ge_select(3);ge_foot();wait_steps(12);CHECK(!ge_actual_enabled(3));
    ge_foot();wait_steps(12);CHECK(ge_actual_enabled(3));
    puts("Single CTL in PRESET/STOMP, mixed group and original CHAIN bypass passed.");
    ge_drop(1,1);midi_cc(3,0);expect_hits(3,1);
    CHECK(!ge_faults());
    puts("Lost ACK did not cause a second trigger.");
    view=PRESET_HOME;ctl_mask=1u;
    CHECK(editor_queue_parameter(&editor,0,5,0));
    CHECK(editor_queue_parameter(&editor,0,8,78));
    wait_steps(30);
    ge_foot_edge(1,50); wait_steps(20);CHECK(high(0));
    CHECK(fw_flash_save(0));wait_steps(120);
    CHECK(!capture_client.error && store_preset(0));
    ge_foot_release();wait_steps(18);CHECK(!high(0));
    CHECK(fw_flash_load(0));wait_steps(100);
    CHECK(ge_ready() && !high(0) && ge_value(0,8)==78);
    CHECK(ctl_mask==1u && current_preset==0);
    ge_foot_edge(1,50);wait_steps(20);CHECK(high(0));
    CHECK(fw_flash_load(0));wait_steps(100);ge_foot_release();wait_steps(25);
    CHECK(!high(0) && !lab_down && !lab_external);
    CHECK(fw_flash_save(2));wait_steps(120);CHECK(store_preset(2));
    midi_cc(2,5);wait_steps(100);CHECK(current_preset==0 && !high(2));
    midi_cc(3,5);wait_steps(100);CHECK(current_preset==2 && !high(3));
    puts("Simulated FPST save/recall strips gate, preserves DRY, CTL, same-preset recall, Chocolate A+B / C+D passed.");
    return 0;
}
