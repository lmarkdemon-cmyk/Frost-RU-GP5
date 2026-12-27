/* Host test against the R21 stage. Compile with -I<stage> -I<stage>/tests/stubs. */
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#define FROST_EDITOR_WRITE_MS 120u
#include "tests/slot_editor_host.c"

#define CHECK(x) do {if(!(x)){fprintf(stderr,"editor test line %d: %s (view=%u slot=%u row=%u choice=%u)\n",__LINE__,#x,view,selected,parameter,choice);exit(1);}} while(0)

static void settle(void)
{
    unsigned i;
    for(i=0;i<90;++i){ge_tick();ge_audio(14);now+=20;}
    CHECK(ge_editable() && ge_ready() && !ge_faults());
}

static void open_block(unsigned slot)
{
    CHECK(view==CHAIN);
    ge_select(slot);ge_press();
    CHECK(view==PARAMETERS && param_head);
}

static unsigned assignment(unsigned kind)
{
    return kind==ROW_CTL?ctl_mask:cp_group_mask(kind-ROW_CP_A);
}

/* Use PARA and the physical BACK action for every change, including preview and cancellation. */
static void edit_assignment(unsigned slot,unsigned kind,unsigned on)
{
    static uint16_t before[160*80];
    unsigned n,prior,was_changed,i,others[5];
    open_block(slot);
    for(n=0;n<ge_row_total() && ge_row_kind(n)!=kind;++n){}
    CHECK(n<ge_row_total());
    ge_turn((int)n+1);
    CHECK(!param_head && parameter==n && ge_paint()==0);
    prior=assignment(kind);
    was_changed=changed;
    ge_press();
    CHECK(view==VALUE && choice==((prior>>slot)&1u));
    CHECK(ge_paint()==0);
    memcpy(before,pixels,sizeof before);
    ge_turn(-1);
    CHECK(choice!=((prior>>slot)&1u) && ge_paint()==0);
    CHECK(memcmp(before,pixels,sizeof before)!=0);
    CHECK(assignment(kind)==prior && changed==was_changed);
    ge_foot();
    CHECK(view==PARAMETERS && assignment(kind)==prior && changed==was_changed);
    for(i=0;i<5;++i)others[i]=assignment(i?ROW_CP_A+i-1u:ROW_CTL);
    ge_press();
    CHECK(view==VALUE && choice==((prior>>slot)&1u));
    if(choice!=on)ge_turn(1);
    CHECK(choice==on);
    ge_press();
    CHECK(view==PARAMETERS && assignment(kind)==((prior&~(1u<<slot))|(on<<slot)));
    if(prior!=assignment(kind))CHECK(changed);
    for(i=0;i<5;++i){
        unsigned other=i?ROW_CP_A+i-1u:ROW_CTL;
        if(kind!=other)CHECK(assignment(other)==others[i]);
    }
    CHECK(ge_paint()==0);
    ge_foot();
    CHECK(view==CHAIN);
}

int main(void)
{
    unsigned i,k,n;
    uint8_t types[FROST_SLOT_COUNT],order[FROST_SLOT_COUNT];
    static const char *const labels[]={"CTL A","CTL B","CTL C","CTL D"};
    ge_init();settle();boot_load_done=1;
    CHECK(FROST_SLOT_COUNT==9u);
    for(i=0;i<FROST_SLOT_COUNT;++i){types[i]=FROST_EMPTY;order[i]=(uint8_t)i;}
    types[0]=FROST_ARPHOLD;types[1]=FROST_GAIN;types[2]=FROST_FART;types[3]=FROST_SAMPLE;
    types[7]=FROST_IR;types[8]=FROST_GAIN;
    CHECK(editor_queue_route(&editor,types,order,0));settle();
    globals.cp_usb=1;globals.home=HOME_CHAIN;view=CHAIN;chain_head=0;
    ctl_sync();changed=0;
    open_block(5);
    CHECK(ge_row_total()==3u && ge_row_kind(0)==ROW_POSITION && ge_row_kind(1)==ROW_BACK && ge_row_kind(2)==ROW_PRESETS);
    ge_foot();
    open_block(7);
    n=ge_human_count(FROST_IR)+1u;
    CHECK(ge_row_total()==n+10u && ge_row_kind(0)==ROW_CAB);
    CHECK(ge_row_kind(n)==ROW_POSITION && ge_row_kind(n+1)==ROW_REMOVE && ge_row_kind(n+2)==ROW_CTL);
    for(k=0;k<4;++k){
        CHECK(ge_row_kind(n+3+k)==ROW_CP_A+k);
        CHECK(strcmp(row_ctl_title(ROW_CP_A+k),labels[k])==0);
    }
    CHECK(ge_row_kind(n+7)==ROW_ACTIVE && ge_row_kind(n+8)==ROW_BACK && ge_row_kind(n+9)==ROW_PRESETS);
    ge_turn(-1);CHECK(ge_row_kind(parameter)==ROW_PRESETS);
    ge_turn(-1);ge_press();CHECK(view==CHAIN);
    edit_assignment(8,ROW_CP_D,1);
    CHECK(changed);
    edit_assignment(8,ROW_CTL,1);
    for(k=0;k<4;++k){
        globals.language=k%2u;
        edit_assignment(k,ROW_CP_A+k,1);
        edit_assignment(8,ROW_CP_A+k,1);
        CHECK((cp_group_mask(k)&((1u<<k)|256u))==((1u<<k)|256u));
    }
    order[0]=8;order[8]=0;
    CHECK(editor_queue_route(&editor,types,order,0));settle();
    CHECK(ge_actual_order(0)==8 && (ctl_mask&256u));
    for(k=0;k<4;++k){
        CHECK((cp_group_mask(k)&((1u<<k)|256u))==((1u<<k)|256u));
        for(i=0;i<FROST_SLOT_COUNT;++i)if(cp_group_mask(k)&(1u<<i))edit_assignment(i,ROW_CP_A+k,0);
        CHECK(cp_group_mask(k)==0);
    }
    CHECK(ctl_mask&256u);
    edit_assignment(8,ROW_CTL,0);
    for(k=0;k<4;++k)CHECK(cp_group_mask(k)==0);
    CHECK(!(ctl_mask&256u) && !bad_blit && !ge_faults());
    puts("R21 editor passed: PARA, FOOT cancel, RU/EN, CAB, empty, slot 9, order, overlapping and cleared groups, native CTL.");
    return 0;
}
