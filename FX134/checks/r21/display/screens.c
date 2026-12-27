/* Native LCD renderer, simulated flash only. No pedal or MIDI connection. */
#include <assert.h>
#include <stdio.h>
#include <string.h>
#define FROST_SLOT_COUNT 9u
#define FROST_TEST_SPECTRUM 1
#define FROST_TEST_LEVELS 1
#include "tools/doc_screens_host.c"

static unsigned slots[]={FROST_DYNACOMP,FROST_KLON,FROST_DELUXE,FROST_IR,
                         FROST_ARPHOLD,FROST_FART,FROST_SAMPLE,FROST_TAPE,FROST_RV6};
static void demo_setup(const char *name,unsigned ctl)
{
    static uint32_t w[FROST_PRESET_MAX_WORDS];
    w[0]=FROST_PRESET_VERSION_COMPACT;w[1]=44100;w[2]=9;
    for(unsigned i=0;i<9;++i){
        w[FROST_PW_TYPES+i]=editor.types[i]=ctl_types[i]=slots[i];
        w[FROST_PW_ORDER+i]=editor.order[i]=i;
        w[FROST_PW_ENABLED+i]=editor.desired_enabled[i]=i<4 || i==8;
    }
    ctl_mask=store_ctl_mask=ctl;
    assert(strlen(name)<=16);strcpy(store_save_label,name);
    current_preset=28;assert(store_save_preset(current_preset,w,now));
    selected=1;editor.ready=1;preset_client.state=recall_pending=0;
    changed=0;globals.language=1;globals.cp_usb=1;view=PRESET_HOME;
    globals.chain_size=FROST_CHAIN_LARGE;chain_head=0;
}
static void assign(unsigned a,unsigned b,unsigned c,unsigned d)
{
    unsigned mask[]={a,b,c,d};
    for(unsigned k=0;k<4;++k){
        for(unsigned s=0;s<9;++s)
            if(((cp_group_mask(k)^mask[k])>>s)&1u)cp_group_set(k,s,(mask[k]>>s)&1u);
        assert(cp_group_mask(k)==mask[k]);
    }
    changed=0;
}
static void shot(const char *file)
{
    render();render_levels(0);
    FILE *f=fopen(file,"wb");assert(f);
    assert(fwrite(framebuffer,2,160*80,f)==160*80);assert(!fclose(f));
}
/* Desktop checks mirror the visible order and the two independently drawn tags. */
static void format_footer(unsigned mask,char s[10])
{
    uint8_t members[9];
    unsigned n=cp_footer_items(mask,members,s);
    if(!n)strcpy(s,"-");
    else if(n<=2){
        strcpy(s,cp_footer_tag(editor.types[members[0]],n==2));
        if(n==2){strcat(s,"+");strcat(s,cp_footer_tag(editor.types[members[1]],1));}
    }else if(n>5)cp_footer_range(s,n);
}
static void label(unsigned mask,const char *s)
{
    char text[10];format_footer(mask,text);assert(!strcmp(text,s));
}
static void check_masks(void)
{
    char s[10];
    for(unsigned mask=0;mask<512;++mask){
        format_footer(mask,s);
        assert(*s && strlen(s)<=7);
        unsigned seen=0;
        if(*s>='1' && *s<='9'){
            for(unsigned j=0;s[j];++j){
                assert(s[j]>='1' && s[j]<='9');int first=s[j]-'1',last=first;
                if(s[j+1]=='-'){j+=2;last=s[j]-'1';assert(first<last && last<9);}
                for(int k=first;k<=last;++k)seen|=1u<<editor.order[k];
            }
            assert(seen==mask);
        }
    }
}
/* Each of 9 slots may be absent, off or on. Check that the drawn cards
 * follow chain order, even if editor.enabled is still waiting for an ACK. */
static void check_status(void)
{
    unsigned count=0;
    FrostCpGroups saved=cp_groups;
    for(unsigned t=0;t<FROST_EFFECTS;t++){
        if(!frost_control_find(t))continue;
        assert(strlen(cp_footer_tag(t,0))<=7);
        assert(strlen(cp_footer_tag(t,1))<=3);
    }
    cp_groups.local=1;
    for(unsigned mask=0;mask<512;++mask){
        unsigned member[9],n=0,key=mask%4,x=key*40;
        for(unsigned k=0;k<4;++k)cp_groups.mask[k]=k==key?mask:0;
        for(unsigned i=0;i<9;++i)if(mask&(1u<<editor.order[i]))member[n++]=editor.order[i];
        for(unsigned active=mask;;active=(active-1)&mask){
            for(unsigned s=0;s<9;++s){
                editor.desired_enabled[s]=!!(active&(1u<<s));
                editor.enabled[s]=!editor.desired_enabled[s];
            }
            rect(0,66,160,13,BG);
            cp_footer_draw();
            for(unsigned j=0;j<160;j++){
                assert(framebuffer[66*160+j]==BG && framebuffer[78*160+j]==BG);
            }
            for(unsigned i=0;i<n;++i){
                unsigned slot=member[i],on=(active>>slot)&1u;
                uint16_t color=effect_color(editor.types[slot]);
                if(n<=5){
                    unsigned a=x+8+32*i/n,w=32*(i+1)/n-32*i/n-1;
                    assert(framebuffer[67*160+a+w/2]==color);
                    assert(framebuffer[68*160+a+w/2]==(on?color:BG));
                    for(unsigned y=67;y<78;++y)assert(framebuffer[y*160+a+w]==BG);
                }else{
                    unsigned a=x+1+39*i/n;
                    assert(framebuffer[77*160+a]==color);
                    assert(framebuffer[75*160+a]==(on?color:BG));
                }
            }
            ++count;
            if(!active)break;
        }
    }
    assert(count==19683);
    cp_groups=saved;
}
static void check_screens(void)
{
    static uint16_t ref[160*80];
    for(unsigned i=0;i<=9;++i){
        ctl_mask=(1u<<i)-1u;
        globals.cp_usb=0;render();memcpy(ref,framebuffer,sizeof(ref));
        globals.cp_usb=1;render();
        unsigned cards=i>6?34:i>3?46:i?54:68;
        unsigned shift=i?3:2;
        assert(!memcmp(ref,framebuffer,12*160*2));
        assert(!memcmp(ref+(cards-8)*160,framebuffer+(cards-shift-8)*160,8*160*2));
        if(i)assert(!memcmp(ref+cards*160,framebuffer+(cards-shift)*160,(69-cards)*160*2));
        for(unsigned x=0;x<160;++x)assert(framebuffer[66*160+x]==BG);
        assert(memcmp(ref+67*160,framebuffer+67*160,11*160*2));
        assert(!memcmp(ref+78*160,framebuffer+78*160,2*160*2));
    }
    for(unsigned stage=0;stage<4;++stage){
        lcd_clips=stage==0;recall_pending=stage==1;preset_client.state=stage==2;
        const char *message=stage==3?"ERROR":0;
        rect(0,0,160,80,BG);globals.cp_usb=0;render_stage2b(message);memcpy(ref,framebuffer,sizeof(ref));
        rect(0,0,160,80,BG);globals.cp_usb=1;render_stage2b(message);
        assert(!memcmp(ref,framebuffer,sizeof(ref)));
    }
}
int main(void)
{
    ge_init();ge_pump(150);ge_advance(FROST_DSP_USAGE_REFRESH_MS);ge_dsp_percent(42);
    frost_dsp_usage_tick(&dsp_usage,now);
    demo_setup("NEON DRIVE",0x82);assign(16,32,64,384);
    editor.desired_enabled[4]=1;
    label(16,"ARP");label(32,"FART");label(64,"SAMPLE");label(384,"DLY+REV");
    label(0,"-");label(511,"1-9");label(0x155,"13579");check_masks();
    shot("preset.rgb565");
    editor.desired_enabled[7]=1;editor.desired_enabled[8]=0;
    shot("swapped.rgb565");
    editor.desired_enabled[7]=0;editor.desired_enabled[8]=1;
    view=STOMP;chain_head=1;shot("stomp.rgb565");
    view=CHAIN;chain_head=0;shot("chain.rgb565");
    view=PARAMETERS;selected=7;param_head=0;
    const FrostControlEffect *e=frost_control_find(editor.types[selected]);
    for(parameter=0;parameter<row_total(e);++parameter)
        if(row_kind(e,parameter,0)==ROW_CP_D)break;
    assert(parameter<row_total(e));shot("assign.rgb565");
    selected=1;
    view=PRESET_HOME;check_screens();
    demo_setup("CLEAN / RHYTHM",0);assign(3,0,0x185,0x1ff);shot("groups.rgb565");
    demo_setup("MIDNIGHT CASCADE",511);assign(3,48,192,256);shot("dense.rgb565");
    check_status();
    editor.order[0]=8;editor.order[8]=0;check_masks();check_status();
    label(0x185,"1389");label(384,"REV+DLY");editor.types[8]=FROST_EMPTY;label(256,"-");
    current_preset=255;render();assert(!bad_blit);
    for(unsigned i=0;i<9;i++)slots[i]=FROST_EMPTY;
    slots[0]=30;slots[1]=45;slots[2]=3;slots[3]=20;
    demo_setup("PRESET 21",0);
    current_preset=20;strcpy(store_save_label,"PRESET 21");
    static uint32_t title[FROST_PRESET_MAX_WORDS];
    title[0]=FROST_PRESET_VERSION_COMPACT;title[1]=44100;
    for(unsigned i=0;i<9;i++){title[FROST_PW_TYPES+i]=slots[i];title[FROST_PW_ORDER+i]=i;}
    assert(store_save_preset(current_preset,title,now));
    assign(1,2,4,9);shot("example-on.rgb565");
    editor.desired_enabled[0]=editor.desired_enabled[3]=0;shot("example-off.rgb565");
    puts("Pass: 19683 membership/on/off layouts in each of two orders, 0-9 CTLs, empty slots, clip, recall, messages and meters.");
    return 0;
}

