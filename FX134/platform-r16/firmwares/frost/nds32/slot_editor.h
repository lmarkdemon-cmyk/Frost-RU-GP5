/* FX134 CTL */
/* FX131 slot editor, selected by FROST_SLOT_EDITOR. */
#include <stdint.h>
#include "gp5_firmware.h"
#include "hal/tick.h"
#include "font5x7.h"
#include "display_color.h"
#include "editor_client.h"
#include "preset_client.h"
#include "capture_client.h"
#include "bank_read.h"
#include "fcm_client.h"
#include "ir_file_client.h"
#include "global_settings.h"
#include "firmware/protocol/expression_wire.h"
#ifdef FROST_FACTORY_PRESETS
#include "factory_store.h"
#endif
#include "setlist.h"
#include "tuner_client.h"
#ifdef FROST_IR_LINK
#include "ir_link.h"
#endif
#if (defined(FROST_IR_LINK) && defined(FROST_USB_AUDIO)) || defined(FROST_TEST_LEVELS)
#define FROST_LEVELS 1
#include "levels.h"
#endif
#ifdef FROST_DSP_USAGE
#include "dsp_usage.h"
static FrostDSPUsage dsp_usage;
static unsigned dsp_usage_dirty,dsp_usage_band;
void fw_dsp_report(const uint8_t *p,unsigned n)
{frost_dsp_usage_report(&dsp_usage,p,n,gp5_ms());}
#endif
#ifdef FROST_LINE_TEST
#include "line_control.h"
static FrostLineControl line_control;
#endif
#define BG COLOR(6,12,24)
/* Text contrast: INK is full white and MUTED / WIRE are lighter than before, so the 1-pixel font stays readable on the
 * real panel (it shows dark colours darker than a PC screen). */
#define INK COLOR(255,255,255)
#define FOCUS COLOR(40,156,255)
#define SELECTION COLOR(12,36,76)
#define WIRE COLOR(98,136,186)
#define MUTED COLOR(178,194,214)
/* The blocks' colours on the screen: the website's "Color Dark" hues per category (web/color.js PAINT_DARK: amber, burnt
 * orange, seafoam, violet, orchid, cobalt, slate, oxblood, olive), pushed brighter and more saturated so they read on the
 * small panel and keep the dark block text legible. The footswitch LED (LED ON: EFFECT) uses them too, so the light
 * matches the selected block. (frost_category_rgb in control_catalog.h holds the same colours for the website.) */
static const unsigned long frost_screen_rgb[FROST_CATEGORIES]={
    0xFFAE1F,   /* OVERDRIVE  amber */
    0xFF6A2B,   /* DISTORTION burnt orange */
    0x1FD6C2,   /* DELAY      seafoam */
    0x9C7BFF,   /* REVERB     violet */
    0xF25CCB,   /* MODULATION orchid */
    0x3D8EFF,   /* DYNAMICS   cobalt */
    0xA9B6CC,   /* UTILITY    slate */
    0xFF4545,   /* AMP        oxblood, lit */
    0xB8DC2E};  /* PITCH      olive, lit */
static uint16_t category_color(unsigned c)
{
    unsigned long rgb=frost_screen_rgb[c<FROST_CATEGORIES?c:0u];
    return COLOR((rgb>>16)&255,(rgb>>8)&255,rgb&255);
}
static uint16_t effect_color(unsigned type){return category_color(frost_type_category(type));}
/* The letters on a lit block: white on the deep cobalt (DYNAMICS) and red (AMP), dark on the light colours. */
static uint16_t category_ink(unsigned c){return c==5u || c==7u?INK:BG;}
static uint16_t effect_ink(unsigned type){return category_ink(frost_type_category(type));}
/* The selection ring: FOCUS blue, but white around the cobalt DYNAMICS/EQ blocks, where the blue ring vanished
 * (2026-12-10, a tester's photo of the EQ picker). */
static uint16_t category_focus(unsigned c){return c==5u?INK:FOCUS;}
static uint16_t effect_focus(unsigned type){return type==FROST_EMPTY?FOCUS:category_focus(frost_type_category(type));}
typedef FrostControlParameter Parameter;
enum { CHAIN, PARAMETERS, VALUE, PRESETS, PRESET_CONFIRM, VIEW_RETIRED_5, VIEW_RETIRED_6 /* IR SOURCE picker, removed; numbers kept */, TYPE_CATEGORY, TYPE_MODEL,
       SETTINGS, SETTINGS_VALUE, SETTINGS_CONFIRM, PRESET_HOME, STOMP, TUNER, SETLIST_HOME,
       NAM_LIST, IR_LIST /* the NAM model and CAB IR pickers, lists like PRESETS */,
       PRESET_NAME /* PRESETS -> NAME: the name editor */ };
static FrostEditor editor;
static FrostPresetClient preset_client;
static FrostCaptureClient capture_client;
static FrostFcmClient fcm_client;
static FrostGlobalClient global_client;
static FrostTunerClient tuner_client;
/* Stage 2c: footswitch hold on a home screen opens the tuner, or steps back with FOOTSWITCH -> HOLD = BACK (docs/User%20Guide.md). */
static unsigned foot_down,foot_long,foot_pending,tuner_ref_dirty,tuner_ref_unlocked;
static uint32_t foot_down_ms;
static unsigned tuner_home;                      /* the home view to return to */
/* Stage 2b: global settings menu, home screens, long press (docs/User%20Guide.md). */
enum { SET_IN_GAIN, SET_OUT_LEVEL, SET_OUT_MODE, SET_CAB, SET_BRIGHT, SET_HOME, SET_HOLD, SET_VERSION, SET_RESET, SET_FACTORY, SET_EQ_BASS, SET_EQ_MIDDLE, SET_EQ_TREBLE, SET_TAP_NOTE, SET_TEMPO_LIGHT, SET_TAP_TEMPO, SET_TAP_TARGET, SET_BACK, SET_FOOTSWITCH, SET_FIRMWARE, SET_DIRECT_MONITOR, SET_BLUETOOTH, SET_LED_ON, SET_LED_OFF, SET_CHAIN, SET_LIST, SET_USB_REC, SET_INSTRUMENT, SET_LANGUAGE, SET_CP_USB, SET_CP_A, SET_CP_B, SET_CP_C, SET_CP_D, SET_ROWS };
#define FROST_LONG_PRESS_MS 700u
#define FROST_HOME_RETURN_MS 15000u
/* FOOTSWITCH -> LED ON / LED OFF (global_settings.h FROST_LED_*): names on screen and colours (0..32 per channel).
 * MINT and DIM RED are the platform's own on/bypass light; EFFECT uses the category colour of the selected effect. */
static const char *const led_on_names[FROST_LED_ON_CHOICES]={"MINT","GREEN","BLUE","ICE","PURPLE","PINK","RED","ORANGE","YELLOW","WHITE","EFFECT"};
static const uint32_t led_on_rgb[FROST_LED_ON_CHOICES]={1u,GP5_LED(0,32,0),GP5_LED(0,6,32),GP5_LED(6,22,32),GP5_LED(18,0,32),GP5_LED(32,3,16),GP5_LED(32,0,0),GP5_LED(32,9,0),GP5_LED(32,26,0),GP5_LED(28,32,32),0u};
static const char *const led_off_names[FROST_LED_OFF_CHOICES]={"DIM RED","DARK","DIM BLUE","DIM WHITE","DIM EFFECT"};
static const uint32_t led_off_rgb[FROST_LED_OFF_CHOICES]={0u,GP5_LED(0,0,0),GP5_LED(0,1,5),GP5_LED(2,2,2),0u};
/* 32k: Global settings is a menu tree. Entries are SET_* rows (leaves),
 * SET_BACK (one level up; saves and leaves at the top) or a submenu. The
 * highlighted leaf stays in settings_row, so editing is unchanged. */
/* 2026-12-19: the footswitch settings (what a tap does, HOLD, LED ON, LED OFF) have their own FOOTSWITCH menu, out of
 * DISPLAY. Only the menus moved: the settings and their storage are unchanged. */
enum { SM_TOP, SM_AUDIO, SM_DISPLAY, SM_SYSTEM, SM_EQ, SM_TAP, SM_FOOT, SM_CP, SM_MENUS };
enum { SE_AUDIO=40, SE_DISPLAY, SE_SYSTEM, SE_EQ, SE_TAP, SE_FOOT, SE_CP };
static const uint8_t settings_menus[SM_MENUS][9]={
    {SE_AUDIO,SE_DISPLAY,SE_FOOT,SE_TAP,SE_SYSTEM,SET_BACK,255,255,255},
#ifdef FROST_USB_AUDIO
    {SET_IN_GAIN,SET_OUT_LEVEL,SET_OUT_MODE,SET_CAB,SE_EQ,SET_DIRECT_MONITOR,SET_USB_REC,SET_INSTRUMENT,SET_BACK},
#else
    {SET_IN_GAIN,SET_OUT_LEVEL,SET_OUT_MODE,SET_CAB,SE_EQ,SET_INSTRUMENT,SET_BACK,255,255},
#endif
    {SET_HOME,SET_CHAIN,SET_LIST,SET_BRIGHT,SET_BACK,255,255,255,255},
#ifdef FROST_USB_AUDIO
    {SET_FIRMWARE,SET_VERSION,SET_BLUETOOTH,SET_LANGUAGE,SET_RESET,SET_FACTORY,SET_BACK,255,255},
#else
    {SET_FIRMWARE,SET_VERSION,SET_LANGUAGE,SET_RESET,SET_FACTORY,SET_BACK,255,255,255},
#endif
    {SET_EQ_BASS,SET_EQ_MIDDLE,SET_EQ_TREBLE,SET_BACK,255,255,255,255,255},
    {SET_TAP_TEMPO,SET_TAP_NOTE,SET_TAP_TARGET,SET_TEMPO_LIGHT,SET_BACK,255,255,255,255},
    {SET_FOOTSWITCH,SET_HOLD,SET_LED_ON,SET_LED_OFF,SE_CP,SET_BACK,255,255,255},
    {SET_CP_USB,SET_CP_A,SET_CP_B,SET_CP_C,SET_CP_D,SET_BACK,255,255,255}};
/* Submenu entry SE_* <-> menu SM_*: SE_AUDIO..SE_SYSTEM map in order. */
static unsigned settings_submenu(unsigned entry){return entry==SE_CP?SM_CP:entry==SE_EQ?SM_EQ:entry==SE_TAP?SM_TAP:entry==SE_FOOT?SM_FOOT:SM_AUDIO+entry-SE_AUDIO;}
static unsigned settings_menu_entry(unsigned menu){return menu==SM_CP?SE_CP:menu==SM_EQ?SE_EQ:menu==SM_TAP?SE_TAP:menu==SM_FOOT?SE_FOOT:SE_AUDIO+menu-SM_AUDIO;}
static unsigned settings_menu,settings_pos;
static unsigned factory_stage,settings_row,settings_dirty,settings_confirm,para_down,para_long,current_preset,last_preset_dirty,boot_load_done;
/* The website's looper (CC 42 on channel 16, midi_control.h): while the page keeps sending it, the footswitch light
 * shows the looper instead of the effect. 0 off, 1 loop mode (nothing recording), 2 recording, 3 overdubbing,
 * 4 playing, 5 waiting for the bar (flashes), 6 drum mode. CC 43 = loop position (0..127), CC 44 = track + 4 * section;
 * while the state is on, the screen shows the looper over the usual view (render_loop). */
static unsigned loop_state,loop_pos,loop_info;static uint32_t loop_state_ms;
#define FROST_LOOP_KEEP_MS 2500u                 /* the page repeats the state every second; silence = looper gone */
static uint32_t para_down_ms,last_input_ms;
static uint16_t recall_old_cabs[FROST_SLOT_COUNT];
static unsigned recall_pending,recall_previous;
static FrostCpGroups cp_groups,recall_cp_groups;
static unsigned cp_pending,midi_preset=255u;
static unsigned ctl_mask,recall_ctl_mask,ctl_pending;   /* ctl_pending: FOOT_CTL or FOOT_AB, a tap waiting for its release */
static unsigned ab_preset=255u;   /* FOOT_AB: the preset before the current one, 255 none yet */
static uint8_t ctl_types[FROST_SLOT_COUNT];
/* Assignments follow stable slot IDs through reordering, but replacements default off. */
static void ctl_sync(void)
{unsigned i;if(!editor.ready || preset_client.state || recall_pending)return;
 for(i=0;i<FROST_SLOT_COUNT;++i){
    if(ctl_types[i]!=editor.types[i] || editor.types[i]==FROST_EMPTY){
        unsigned k;
        ctl_mask&=~(1u<<i);
        for(k=0;k<4u;++k)cp_groups.mask[k]&=(uint16_t)~(1u<<i);
    }
    ctl_types[i]=editor.types[i];
 }}
static unsigned editor_transport_status;
static unsigned midi_volume=127;
static void midi_init(void);
static void midi_boot(void);
static unsigned home_view(void){return globals.home==HOME_SETLIST?SETLIST_HOME:globals.home==HOME_PRESET?PRESET_HOME:globals.home==HOME_STOMP?STOMP:CHAIN;}
/* The LIST screen (DISPLAY -> LIST), a stop before block 1 in CHAIN and STOMP: the preset or the setlist, full screen;
 * list_base is the home it was reached from (PARA goes back to its blocks). */
static unsigned list_view(void){return globals.list_mode==LIST_SETLIST?SETLIST_HOME:PRESET_HOME;}
static unsigned list_base;
/* The screen at start: the home, or the setlist card when LIST is SETLIST (so its first song loads). */
static unsigned start_view(void)
{
    unsigned home=home_view();list_base=home==STOMP?STOMP:CHAIN;
    return home==PRESET_HOME?home:globals.list_mode==LIST_SETLIST?SETLIST_HOME:home;
}
static int foot_uses_ctl(unsigned v){return v==PRESET_HOME || (v==STOMP && globals.footswitch_ctl==FOOT_CTL);}
static int is_home_view(unsigned v){return v==CHAIN || v==PRESET_HOME || v==STOMP || v==SETLIST_HOME;}
static unsigned preset_choice,preset_action;
/* PRESETS -> NAME (2026-12-20): the name so far on top, the characters on a wheel below. PARA turns the wheel, a press
 * adds the character under the ring. After the characters: AUTO (the automatic name, "PRESET NN"), OK (save the name)
 * and DEL (remove the last character); the wheel opens on A, so DEL is one turn back. The footswitch leaves unchanged.
 * Only what the list shows: A-Z, space, 0-9 and - . / : + (preset_label). */
static const char name_chars[]="ABCDEFGHIJKLMNOPQRSTUVWXYZ 0123456789-./:+";
#define NAME_CHARS (sizeof name_chars-1u)
#define NAME_AUTO NAME_CHARS
#define NAME_OK (NAME_CHARS+1u)
#define NAME_DEL (NAME_CHARS+2u)
#define NAME_ITEMS (NAME_CHARS+3u)
static char name_text[17];
static unsigned name_len,name_pick;
static const char *name_notice;
/* Home chain: PARA also stops on the title bar (the preset); a press there opens PRESETS, whose BACK returns home. */
static unsigned chain_head,presets_from_home;
/* Block settings: PARA also stops on the title bar (the effect's name); a press there opens the effect picker. */
static unsigned param_head;
static void preset_label(unsigned i,char out[24]);
static unsigned selected,view,parameter,choice,changed,generation,draw_generation,band;
/* R21 per-preset assignment. Keep old position defaults live until the
 * first local edit. Take a complete snapshot before modifying one key. */
static unsigned cp_group_mask(unsigned key)
{
    unsigned pos,s,mask;
    if(key>=4u)return 0;
    if(!cp_groups.local){
        pos=globals.cp_pos[key];
        if(!pos || pos>FROST_SLOT_COUNT)return 0;
        s=editor.order[pos-1u];
        return s<FROST_SLOT_COUNT && editor.types[s]!=FROST_EMPTY?1u<<s:0;
    }
    mask=cp_groups.mask[key];
    for(s=0;s<FROST_SLOT_COUNT;++s)if(editor.types[s]==FROST_EMPTY)mask&=~(1u<<s);
    return mask;
}
static void cp_group_set(unsigned key,unsigned slot,unsigned on)
{
    unsigned k,bit;
    if(key>=4u || slot>=FROST_SLOT_COUNT || editor.types[slot]==FROST_EMPTY ||
       !editor.ready || preset_client.state || recall_pending)return;
    ctl_sync();
    bit=1u<<slot;
    if(!!(cp_group_mask(key)&bit)==!!on)return;
    if(!cp_groups.local){
        for(k=0;k<4u;++k)cp_groups.mask[k]=(uint16_t)cp_group_mask(k);
        cp_groups.local=1;
    }
    cp_groups.mask[key]^=(uint16_t)bit;
    changed=1;++generation;
}

static unsigned pick_category,pick_model,foot_held;
static uint32_t last_para,foot_edge_ms,foot_raw_ms;
static unsigned foot_raw,foot_state;   /* footswitch debounce (foot_debounce) */
static uint16_t framebuffer[160*80];
#include "draw.h"
static unsigned same(const char *a,const char *b){while(*a && *a==*b){++a;++b;}return *a==*b;}
/* Translate interface labels only. Never pass a user name or an effect model to this lookup. */
static const char *ui(const char *key)
{
    unsigned lo=0,hi=sizeof(frost_words)/sizeof(frost_words[0]);
    if(!key || !*key)return key;
    /* Keep the plus visible in the seven-character BP CH and BP FL voice fields. */
    if(globals.language)return same(key,"3 PHASE+")?"3PHASE+":key;
    while(lo<hi){
        unsigned mid=lo+(hi-lo)/2u;
        const unsigned char *a=(const unsigned char *)key,*b=(const unsigned char *)frost_words[mid].en;
        while(*a && *a==*b){++a;++b;}
        if(*a==*b)return frost_words[mid].ru;
        if(*a<*b)hi=mid;else lo=mid+1u;
    }
    return key;
}
#ifdef FROST_DSP_USAGE
void frost_render_dsp_usage(void)
{
    char value[12];frost_dsp_usage_text(&dsp_usage,value);
    rect(108,2,48,10,BG);text(155-(int)(length(value)*6u-1u),3,value,INK);
}
#endif
#ifdef FROST_BOOT_SPLASH
#include "boot_logo.h"
static unsigned boot_band,boot_complete,boot_waiting;
static uint32_t boot_mark;
#endif
static unsigned picker_count(unsigned category)
{return (unsigned)(frost_picker_start[category+1]-frost_picker_start[category]);}
static unsigned picker_type(unsigned category,unsigned index)
{return frost_picker_types[frost_picker_start[category]+index];}
/* Model-specific footswitch modes are explicit parameters of the selected
 * block: DD-3 FOOT=HOLD (momentary HOLD) and VB-2 MODE=UNLATCH (enabled only
 * while held). FREEZE FOOT=LATCH (3): a press of any length toggles its HOLD (no
 * tuner from the footswitch, 2026-12-16); FOOT=MOMENT (4): HOLD is on while the footswitch is down.
 * The momentary effects (STUTTER .. HAVOC, and FORMANT) take the same FOOT (sixth) as FREEZE and work the same way; their HOLD
 * is the first parameter (STUTTER, TAPESTOP, GLITCH) or the fifth (RICOCHET, FILTRAMP, HAVOC, FORMANT).
 * Every other block keeps the selected-only bypass toggle. */
static int foot_parameter(unsigned slot,unsigned type,unsigned p)
{return frost_control_from_dsp(type,p,editor_float(editor.desired[slot][p]));}
static int hold_foot(unsigned type){return type==FROST_FREEZE || type==FROST_PAD || (type>=FROST_STUTTER && type<=FROST_GLITCH) || (type>=FROST_RICOCHET && type<=FROST_HAVOC) || type==FROST_FORMANT;}
static unsigned hold_index(unsigned type){return (type>=FROST_RICOCHET && type<=FROST_HAVOC) || type==FROST_FORMANT?4u:0u;}
static int foot_latch(unsigned slot){return hold_foot(editor.types[slot]) && foot_parameter(slot,editor.types[slot],5)==1;}
static unsigned foot_mode(void)
{
    unsigned type=editor.types[selected];
    if(type==FROST_DD3 && foot_parameter(selected,type,4)==1)return 1;
    if(type==FROST_VB2 && foot_parameter(selected,type,3)==1)return 2;
    if(hold_foot(type)){int f=foot_parameter(selected,type,5);if(f==1)return 3;if(f==2)return 4;}
    return 0;
}
/* HOLD from the footswitch (FREEZE and the momentary effects). HOLD on a bypassed block switches it on too, so it is heard. */
static int freeze_hold(unsigned slot,int on)
{
    int ok=editor_queue_parameter(&editor,slot,hold_index(editor.types[slot]),on);
    if(ok && on && !editor.desired_enabled[slot])(void)editor_queue_enable(&editor,slot,1);
    return ok;
}
static unsigned editor_position(unsigned slot)
{unsigned i;for(i=0;i<FROST_SLOT_COUNT;++i)if(editor.order[i]==slot)return i;return 0;}
/* PARA menu rows of the selected block, top to bottom: CAB (IR only), its
 * parameters, POSITION, REMOVE EFFECT, CTL, CTL A-D, ACTIVE (non-empty blocks), BACK, PRESETS.
 * PRESETS stays last (one turn back from the first row). */
enum { ROW_PARAM, ROW_CAB, ROW_TYPE, ROW_POSITION, ROW_REMOVE, ROW_BACK, ROW_PRESETS, ROW_CTL, ROW_ACTIVE,
       ROW_CP_A, ROW_CP_B, ROW_CP_C, ROW_CP_D };
/* R21 block assignments */
static unsigned row_is_ctl(unsigned kind)
{return kind==ROW_CTL || (kind>=ROW_CP_A && kind<=ROW_CP_D);}
static const char *row_ctl_title(unsigned kind)
{
    static const char *const keys[]={"CTL A","CTL B","CTL C","CTL D"};
    return kind==ROW_CTL?"CTL":keys[kind-ROW_CP_A];
}
/* beta.12 PRESETS list, top to bottom: SAVE CURRENT PRESET, presets 01..60, BACK.
 * preset_choice keeps the preset index (FROST_PRESETS = BACK, PRESET_ROW_SAVE =
 * the save row); the list opens on the current preset. */
#define PRESET_ROW_SAVE (FROST_PRESETS+1u)
#define PRESET_ROWS (FROST_PRESETS+2u)
static unsigned preset_row_pos(unsigned c){return c==PRESET_ROW_SAVE?0u:c>=FROST_PRESETS?FROST_PRESETS+1u:c+1u;}
static unsigned preset_row_at(unsigned pos){return pos==0u?PRESET_ROW_SAVE:pos>FROST_PRESETS?FROST_PRESETS:pos-1u;}
static unsigned row_has_cab(void){return editor.types[selected]==FROST_IR;}
static unsigned row_has_remove(void){return editor.types[selected]!=FROST_EMPTY;}
static unsigned row_total(const FrostControlEffect *e){return e->count+3u+row_has_cab()+7u*row_has_remove();}   /* POSITION, BACK, PRESETS (+ CAB, + REMOVE, CTL, CTL A-D and ON/OFF) */
static unsigned row_kind(const FrostControlEffect *e,unsigned row,unsigned *p)
{
    if(row_has_cab()){if(!row)return ROW_CAB;--row;}   /* the cabinet: its IR selector first, then its knobs */
    if(row<e->count){if(p)*p=row;return ROW_PARAM;}   /* the knobs, then POSITION, REMOVE, CTL, CTL A-D, ON/OFF, BACK */
    row-=e->count;
    /* The effect block itself opens the type picker. PRESETS stays last. */
    if(row==0)return ROW_POSITION;
    --row;
    if(row_has_remove()){
        if(!row)return ROW_REMOVE;
        if(row==1u)return ROW_CTL;
        if(row<6u)return ROW_CP_A+row-2u;
        if(row==6u)return ROW_ACTIVE;
        row-=7u;
    }
    return row?ROW_PRESETS:ROW_BACK;
}
static const char *editor_message(void)
{
#ifdef FROST_FACTORY_PRESETS
    if(factory_error)return "FACTORY SETUP FAILED";
#endif
    if(capture_client.state)return "SAVING / WAIT";
    if(capture_client.error)return "SAVE FAILED";
    if(preset_client.state)return "LOADING / WAIT";
    if(preset_client.error==2)return "CHAIN TOO BIG";
    if(preset_client.error==3)return "DSP LIMIT";
    if(preset_client.error)return "LOAD FAILED";
    if(editor.error==1)return "DSP ERROR";
    if(editor.busy)return "SYNC BUSY";
    if(editor.route_state)return "SYNC ROUTE";
    if(!editor.ready)return "SYNC WAIT";
    if(editor.error==2)return "ROUTE CHANGED";
    if(editor.error==3)return "EDIT REJECTED";
    if(editor.error==4)return "CHAIN TOO BIG";
    if(editor.error==5)return "DSP LIMIT";
    if(editor.error==6)return "MEMORY IN USE";
    if(editor.revision==UINT32_MAX)return "DSP READ ONLY";
    return 0;
}
/* 32i: a refused chain (effect memory or DSP load) also shows a popup over
 * the screen for FROST_POPUP_MS. 1 = CHAIN TOO BIG, 2 = DSP LIMIT, 3 = MEMORY IN USE (2026-12-20: the new block
 * needs a memory another block holds, e.g. a delay beside SHIMMER; the popup names that block). The website
 * reads refusal_code (live_host.h), which keeps 1 and 2 only. */
#ifndef FROST_POPUP_MS
#define FROST_POPUP_MS 2500u
#endif
static unsigned popup_kind,popup_seen;   /* popup_seen: editor.refusals already shown */
static uint32_t popup_until;
static unsigned refusal_code(void)
{return editor.error==4 || preset_client.error==2?1u:editor.error==5 || preset_client.error==3?2u:0u;}
static void popup_tick(uint32_t now)
{
    unsigned code=refusal_code();
    if(!code && editor.error==6)code=3u;
    if(editor.refusals!=popup_seen && code){popup_kind=code;popup_until=now+FROST_POPUP_MS;++generation;}
    popup_seen=editor.refusals;
    if(popup_kind && (int32_t)(now-popup_until)>=0){popup_kind=0;++generation;}
    /* The website's looper went quiet (its tab closed): when its FROST_LOOP_KEEP_MS run
     * out, redraw so the screen leaves the looper with the light (render_popup). */
    {static unsigned loop_drawn;unsigned shown=loop_state && (uint32_t)(now-loop_state_ms)<FROST_LOOP_KEEP_MS;
     if(shown!=loop_drawn){loop_drawn=shown;++generation;}}
}
/* Footswitch tap tempo, only with GLOBAL SETTINGS -> TAP TEMPO -> TAP TEMPO ON
 * (OFF by default: the footswitch then behaves exactly as before). On a "tempo
 * block" (a delay with a TIME/RATE in ms, or a modulation effect with a rate in
 * Hz; not the ring modulator; REVERSE's TIME, kept on the beat by halving or
 * doubling into its 100..700 ms) on the Chain/Stomp screen (32v):
 *   a short press is a TAP (counted on release, timed at the press);
 *   a press-and-hold (FROST_TAP_HOLD_MS) switches the block on/off.
 * Each tap shows the TAP TEMPO overlay (BPM and ms) for 2.5 s; the tempo is the
 * average of the last taps (30..300 BPM); TAP NOTE turns it into the delay time
 * or modulation period. TAP TARGET SELECTED sets only the selected block;
 * GLOBAL sets every tempo block in the chain (as MIDI tap and clock always do).
 * The footswitch LED flashes yellow on the beat (TEMPO LIGHT), on blue while
 * the overlay is up. Controller only. */
#define FROST_TAP_TIMEOUT_MS 2500u
#define FROST_TAP_FLASH_MS 70u
#define FROST_TAP_HOLD_MS 500u
static unsigned tap_mode,tap_slot,tap_count,tap_beat_now,tap_pending;   /* tap_mode: overlay shown */
static uint32_t tap_until,tap_mark,tap_press_ms;
static unsigned tap_beat[FROST_SLOT_COUNT];static int tap_value[FROST_SLOT_COUNT];static uint32_t tap_phase[FROST_SLOT_COUNT];
/* The parameter a tap sets for `type`, or -1 (no tempo control). */
static int tap_param(unsigned type)
{
    const FrostControlEffect *e=frost_control_find(type);unsigned j,cat;
    if(!e || type==FROST_EMPTY || type==FROST_RINGMOD)return -1;
    if(type==FROST_REVERSE)return 0;   /* TIME: each note comes back reversed on the beat */
    cat=frost_type_category(type);
    for(j=0;j<e->count;++j){
        const char *u=e->p[j].unit;
        if(cat==FROST_CATEGORY_DELAY && u[0]=='M' && u[1]=='S')return (int)j;
        if(cat==FROST_CATEGORY_MODULATION && u[0]=='H' && u[1]=='Z')return (int)j;
    }
    return -1;
}
/* 2026-12-20: a tail delay beside a ring owner (engine/metadata.h frost_ring_tail_ok): the longest TIME it plays, in
 * ms, from the chain and the owner's QUALITY as the editor holds them; 0 when it is not capped. TIME keeps its full
 * range and the stored value; the screen shows the cap with MAX, and a tap halves to fit. */
static unsigned tail_cap_ms(unsigned slot)
{
    unsigned i,t=editor.types[slot],o=FROST_SLOT_COUNT,delays=0,q,most,ms,st=0,duck=0;float qv=0.0f;const FrostControlEffect *e;
    if(slot>=FROST_SLOT_COUNT || !frost_ring_tail_ok(t))return 0;
    /* option 2: a DUCKVERB that plays from the reverb memory is not on the ring (engine/chain.h frost_ring_bind) */
    for(i=0;i<FROST_SLOT_COUNT;++i)st=frost_ring_step(st,editor.types[i]);
    duck=frost_ring_duck_moves(st);
    for(i=0;i<FROST_SLOT_COUNT;++i)if(frost_type_is_delay(editor.types[i])){
        if(duck && editor.types[i]==FROST_DUCKVERB){duck=0;continue;}
        ++delays;if(i!=slot)o=i;}
    if(delays!=2u || o==FROST_SLOT_COUNT || !frost_ring_owner_ok(editor.types[o]))return 0;
    q=frost_ring_owner_q(editor.types[o]);if(q<FROST_PARAMETERS)qv=(float)editor_integer(&editor,o,q);
    most=frost_ring_tail_most(t,frost_ring_tail_len(t,frost_ring_tail_start(editor.types[o],qv)));
    ms=t==FROST_TAPE && editor_integer(&editor,slot,7u)==1?most*40u/441u:most*20u/441u;   /* TAPE STD: 11,025 Hz core, else 22,050 */
    e=frost_control_find(t);i=frost_ring_tail_time_p(t);
    return e && i<e->count && (int)ms<e->p[i].maximum?ms:0u;
}
/* Delay time / modulation period for a beat: 1/4, dotted 1/8 (3/4) or 1/8 (1/2). */
static unsigned tap_period(unsigned beat){unsigned n=tap_note_now();return n==1u?beat*3u/4u:n==2u?beat/2u:beat;}
static void tap_apply(unsigned slot,unsigned beat,uint32_t now)
{
    int j=tap_param(editor.types[slot]),v;const Parameter *p;unsigned period=tap_period(beat);
    if(j<0 || !period)return;
    p=&frost_control_find(editor.types[slot])->p[j];
    /* REVERSE: a note value that fits TIME (a slow beat's half, a fast beat's double) rather than a clamp off the beat */
    if(editor.types[slot]==FROST_REVERSE){while(period>(unsigned)p->maximum)period/=2u;while(period<(unsigned)p->minimum)period*=2u;}
    /* a tail delay beside a reverb: the note value that fits its room (a quarter becomes an eighth), on the beat */
    {unsigned cap=(unsigned)j==frost_ring_tail_time_p(editor.types[slot])?tail_cap_ms(slot):0u;while(cap && period>cap && period>=2u*(unsigned)p->minimum)period/=2u;}
    v=p->unit[0]=='M'?(int)period:(int)((1000u*(unsigned)p->scale+period/2u)/period);
    if(v<p->minimum)v=p->minimum;if(v>p->maximum)v=p->maximum;
    if(editor_queue_parameter(&editor,slot,(unsigned)j,v)){changed=1;tap_beat[slot]=beat;tap_value[slot]=v;tap_phase[slot]=now;}
}
/* Global tap: one beat sets the tempo control of every tempo block in the
 * chain (footswitch with TAP TARGET GLOBAL, MIDI CC 85 and MIDI Clock). */
static void tap_apply_all(unsigned beat,uint32_t now)
{unsigned slot;for(slot=0;slot<FROST_SLOT_COUNT;++slot)tap_apply(slot,beat,now);}
static void tap_press(uint32_t now)
{
    unsigned ms;
    if(!tap_mode || tap_slot!=selected){tap_mode=1;tap_slot=selected;tap_count=0;tap_mark=0;tap_beat_now=0;}
    ms=now-tap_mark;
    if(tap_mark && ms>=200u && ms<=2000u){
        unsigned n=tap_count<3u?tap_count:3u;
        if(tap_count && (ms*10u<tap_beat_now*6u || ms*10u>tap_beat_now*14u)){tap_beat_now=ms;tap_count=1;}   /* an outlier restarts */
        else {tap_beat_now=tap_count?(tap_beat_now*n+ms)/(n+1u):ms;++tap_count;}
        if(tap_target_now())tap_apply_all(tap_beat_now,now);else tap_apply(tap_slot,tap_beat_now,now);
    }else if(tap_mark)tap_count=0;
    tap_mark=now;tap_until=now+FROST_TAP_TIMEOUT_MS;++generation;
}
/* The beat to flash for `slot` in ms (0 = none): the tapped beat while the
 * value is still the tapped one, otherwise the control's own period. */
static unsigned tap_flash_beat(unsigned slot)
{
    int j=tap_param(editor.types[slot]),v;const Parameter *p;
    if(j<0)return 0;
    p=&frost_control_find(editor.types[slot])->p[j];v=editor_integer(&editor,slot,(unsigned)j);
    if(tap_beat[slot] && v==tap_value[slot])return tap_beat[slot];
    if(v<=0)return 0;
    return p->unit[0]=='M'?(unsigned)v:(1000u*(unsigned)p->scale+(unsigned)v/2u)/(unsigned)v;
}
/* MODEL row of an AMP block: "NN NAME" from its file, "NN DEFAULT" without one.
 * Uppercase; characters the font lacks become '*'. */
#if defined(__GNUC__) || defined(__clang__)
__attribute__((unused))
#endif
static void fcm_model_label(char out[24],int index)
{
    char name[17];unsigned i,n=0;
    out[n++]=(char)('0'+(unsigned)index/10u%10u);out[n++]=(char)('0'+(unsigned)index%10u);out[n++]=' ';
    if(index<0 || !fcm_file_label((unsigned)index,name)){const char *d="DEFAULT";for(i=0;d[i];++i)name[i]=d[i];name[i]=0;}
    for(i=0;name[i] && n<14u;++i){
        char ch=name[i];
        if(ch>='a' && ch<='z')ch=(char)(ch-'a'+'A');
        if(!((ch>='A' && ch<='Z') || (ch>='0' && ch<='9') || ch==' ' || ch=='-' || ch=='.' || ch=='/' || ch==':' || ch=='+'))ch='*';
        out[n++]=ch;
    }
    out[n]=0;
}
/* NAM model / IR names for the logos and lists: read from flash (a group CRC check each), so a few are cached,
 * direct-mapped by index, and dropped whenever any flash file changes (files_epoch). Uppercase, font-safe, 10 letters. */
#define NAME_CACHE 8u
static struct {unsigned epoch;uint8_t kind,index,state;char name[11];} name_cache[NAME_CACHE];
static const char *list_notice;                         /* a refusal shown in the list's title until the next move */
static unsigned list_pos;                               /* cursor row of NAM_LIST / IR_LIST */
static char name_clean(char ch)
{
    if(ch>='a' && ch<='z')ch=(char)(ch-'a'+'A');
    return (ch>='A' && ch<='Z') || (ch>='0' && ch<='9') || ch==' ' || ch=='-' || ch=='.' || ch=='/' || ch==':' || ch=='+'?ch:'*';
}
/* 1 = a model (kind 0, NAM) or IR (kind 1) is stored at `index` and its name is in `out`; 0 = empty slot. */
static int stored_name(unsigned kind,unsigned index,char out[11])
{
    unsigned s=(index+kind*4u)%NAME_CACHE,n;
    if(name_cache[s].state && name_cache[s].epoch==files_epoch && name_cache[s].kind==kind && name_cache[s].index==index){
        for(n=0;n<11u;++n)out[n]=name_cache[s].name[n];
        return name_cache[s].state==1u;
    }else{
        char raw[17];unsigned ok=0;uint32_t crc,a;const volatile uint8_t *q;
        raw[0]=0;
        if(kind==0u)ok=(unsigned)fcm_file_label(index,raw);
        else if((a=store_ir_record(index,&crc))){q=FROST_FILE_AT(a);for(n=0;n<16u && q[n];++n)raw[n]=(char)q[n];raw[n]=0;ok=1;}
        n=0;
        if(ok){for(;raw[n] && n<10u;++n)out[n]=name_clean(raw[n]);while(n && out[n-1u]==' ')--n;
               if(!n){const char *u="UNNAMED";for(;u[n];++n)out[n]=u[n];}}
        out[n]=0;
        name_cache[s].epoch=files_epoch;name_cache[s].kind=(uint8_t)kind;name_cache[s].index=(uint8_t)index;name_cache[s].state=ok?1u:2u;
        for(n=0;n<11u;++n)name_cache[s].name[n]=out[n];
        return (int)ok;
    }
}
/* The name of NAM model `row` (kind 0) or of cab `row` (kind 1: 0 = built in, k = user IR k-1): "DEFAULT" / "EMPTY" for an empty
 * slot. Returns 1 when something is there (or it is the built-in cab). */
static unsigned pick_name(unsigned kind,unsigned row,char out[11])
{
    const char *t;unsigned i,have;
    if(kind==1u && row==0u){t="NONE";have=1u;}
    else{have=(unsigned)stored_name(kind,kind?row-1u:row,out);if(have)return 1u;t=kind==0u && row==0u?"DEFAULT":"EMPTY";}
    for(i=0;t[i];++i)out[i]=t[i];out[i]=0;return have;
}
/* One list row: "NN NAME". */
static unsigned pick_row(unsigned kind,unsigned row,char out[24])
{
    char name[11];unsigned i,n=0,have=pick_name(kind,row,name);
    out[n++]=(char)('0'+row/10u%10u);out[n++]=(char)('0'+row%10u);out[n++]=' ';
    for(i=0;name[i];++i)out[n++]=name[i];
    out[n]=0;return have;
}
static unsigned list_total(void){return view==NAM_LIST?FROST_FCM_MODELS+1u:FROST_IR_SLOTS+2u;}   /* + BACK */
static void list_open(unsigned kind,unsigned row){view=kind?IR_LIST:NAM_LIST;list_pos=row;list_notice=0;}
/* Heavy letters for STOMP: the font at `scale` with every dot one pixel wider and taller, so the strokes are thick. */
static void text_heavy_adv(int x,int y,const char *str,uint16_t color,int scale,int adv)
{
    for(;*str;++str,x+=adv){unsigned c=(unsigned char)*str,col,row;if(c>='a' && c<='z')c-=32;
        for(col=0;col<5;++col)for(row=0;row<7;++row)if(frost_glyph(c)[col]&(1u<<row))rect(x+(int)col*scale,y+(int)row*scale,scale+1,scale+1,color);}
}
static void text_heavy(int x,int y,const char *str,uint16_t color,int scale){text_heavy_adv(x,y,str,color,scale,6*scale+1);}
static void text_heavy_center(int y,const char *str,uint16_t color,int scale)
{text_heavy((160-((int)length(str)*(6*scale+1)-1))/2,y,str,color,scale);}
#include "fx_icons.h"   /* the website's pictograms, 48 x 48, one bit a pixel */
static void __attribute__((unused)) fx_icon(int x,int y,unsigned type,uint16_t color)
{
    unsigned r,c;if(type>=sizeof frost_fx_icons/sizeof frost_fx_icons[0])return;
    for(r=0;r<FROST_FX_ICON_SIZE;++r)for(c=0;c<FROST_FX_ICON_SIZE;++c)if(frost_fx_icons[type][r*6u+(c>>3)]&(0x80u>>(c&7u)))pixel(x+(int)c,y+(int)r,color);
}
#include "chain_view.h"   /* text_big, text_bold, rounded blocks, SIGNAL CHAIN views */
#include "knob_view.h"    /* block settings as knobs */
#ifdef FROST_LEVELS
static unsigned lcd_clips;
#else
#define lcd_clips 0u
#endif
/* Name the earliest marked position in signal order, even if it is off-page.
 * Leave the CTL boxes, selection frame, page dots and meter guides intact. */
static void render_clip_footer(void)
{
    unsigned pos;
    for(pos=0;pos<FROST_SLOT_COUNT;++pos){
        unsigned slot=editor.order[pos];
        if(lcd_clips&(1u<<slot)){
            char tag[3]={(char)('1'+pos),'.',0};
            int y=view==CHAIN?71:70;
            round_fill(3,y,36,79-y,2,CHAIN_CLIP_RED);
            text_bold(7,71,"CLIP",INK);
            text_bold(45,71,tag,INK);
            text_bold(62,71,frost_control_find(editor.types[slot])->short_name,INK);
            break;
        }
    }
}
/* R21.1. Four cells fit below CTL cards (last row 65), above meter guides
 * (78). Resolve the same stable IDs as MIDI, always in live chain order. */
static int cp_footer_visible(void)
{
    return globals.cp_usb && editor.ready && !preset_client.state && !recall_pending;
}
static const char *cp_footer_tag(unsigned t,unsigned pair)
{
    switch(t){
    case FROST_ARPHOLD:return "ARP";
    case FROST_FART:return pair?"FRT":"FART";
    case FROST_SAMPLE:return pair?"SMP":"SAMPLE";
    case FROST_SYNTH:return pair?"SYN":"SYNTH";
    case FROST_CHORUS:case FROST_CE2:case FROST_BPCH:return "CHO";
    case FROST_FLANGER:case FROST_BPFL:return "FLG";
    case FROST_PHASE90:return "PHS";
    case FROST_GATE:if(pair)return "GAT";break;
    case FROST_DROP:if(pair)return "DRP";break;
    case FROST_BASS:if(pair)return "BAS";break;
    case FROST_RINGMOD:if(pair)return "RNG";break;
    default:break;
    }
    return chain_tag(t);
}
/* R21.1: the bottom eleven scan lines above the two level guides.
 * Walk in visible chain order. An effect can belong to more than one key. */
enum { CP_CARD_TOP=67, CP_CARD_H=11, CP_CELL_W=40 };
static unsigned cp_footer_items(unsigned mask,uint8_t slots[FROST_SLOT_COUNT],char positions[10])
{
    unsigned n=0;
    for(unsigned p=0;p<FROST_SLOT_COUNT;p++){
        unsigned s=editor.order[p];
        if(s>=FROST_SLOT_COUNT || !(mask&(1u<<s)) || editor.types[s]==FROST_EMPTY)continue;
        slots[n]=(uint8_t)s;
        positions[n++]=(char)('1'+p);
    }
    positions[n]=0;
    return n;
}
/* A run of four or more positions is shorter as a range. The resulting
 * string is at most seven glyphs for every subset of nine positions. */
static void cp_footer_range(char positions[10],unsigned n)
{
    unsigned at=0;
    for(unsigned i=0;i<n;++i){
        unsigned first=i;
        while(i+1<n && positions[i+1]==positions[i]+1)++i;
        if(i-first>=3){
            positions[at++]=positions[first];
            positions[at++]='-';
            positions[at++]=positions[i];
        }else while(first<=i)positions[at++]=positions[first++];
    }
    positions[at]=0;
}

/* Three columns per glyph for long labels. The regular 5x7 face is used
 * for short names. Columns are stored in the same order as font5x7.h. */
static void cp_footer_narrow(int x,int top,const char *s,uint16_t ink)
{
    static const uint8_t glyph[][3]={
        {126,9,126},{127,73,54},{62,65,65},{127,65,62},{127,73,65},{127,9,1},
        {62,65,121},{127,8,127},{65,127,65},{32,64,63},{127,8,119},{127,64,64},
        {127,6,127},{127,28,127},{62,65,62},{127,9,6},{62,97,126},{127,25,102},
        {70,73,49},{1,127,1},{63,64,63},{31,96,31},{127,48,127},{119,8,119},
        {7,120,7},{113,73,71},
        {66,127,64},{113,73,70},{65,73,54},{15,8,127},{79,73,49},
        {62,73,49},{1,121,7},{54,73,54},{70,73,62},{8,28,8},{8,8,8}
    };
    for(;*s;++s,x+=4){
        unsigned c=(unsigned char)*s,k=c>='A' && c<='Z'?c-'A':c>='1' && c<='9'?26+c-'1':c=='+'?35:36;
        for(int j=0;j<3;++j)for(int y=0;y<7;++y)
            if(glyph[k][j]&(1u<<y))pixel(x+j,top+y,ink);
    }
}
/* Use the same desired state, category colour and contrast as preset_ctl_draw.
 * A trigger block shows its bypass switch, independent of its audio envelope. */
static void cp_card(int x,int width,unsigned slot,const char *label)
{
    unsigned type=editor.types[slot],on=editor.desired_enabled[slot];
    uint16_t color=effect_color(type),ink=on?effect_ink(type):MUTED;
    int n=(int)length(label),y=CP_CARD_TOP+2;
    round_box(x,CP_CARD_TOP,width,CP_CARD_H,width>=9?2:1,on?color:BG,color);
    if(n*6-1<=width-4)text(x+(width-n*6+1)/2,y,label,ink);
    else cp_footer_narrow(x+(width-n*4+1)/2,y,label,ink);
}
static void cp_footer_draw(void)
{
    for(unsigned key=0;key<4;++key){
        char positions[10],letter[2]={(char)('A'+key),0};
        uint8_t slots[FROST_SLOT_COUNT];
        unsigned n=cp_footer_items(cp_group_mask(key),slots,positions);
        int x=(int)key*CP_CELL_W;
        text(x+1,CP_CARD_TOP+(n>5?0:2),letter,n?INK:WIRE);
        if(!n){
            text(x+21,CP_CARD_TOP+2,"-",WIRE);
        }else if(n<=5){
            /* One full name, two abbreviated tags, then numbered cards.
             * Leave a one-pixel gap between the members of a group. */
            for(unsigned i=0;i<n;++i){
                unsigned slot=slots[i];
                int start=(int)(32*i/n),end=(int)(32*(i+1)/n);
                char digit[2]={positions[i],0};
                const char *tag=n>2?digit:cp_footer_tag(editor.types[slot],n==2);
                cp_card(x+8+start,end-start-1,slot,tag);
            }
        }else{
            /* Even a group of nine must show changes when its mixed state
             * is inverted. Draw one independent swatch per member. */
            cp_footer_range(positions,n);
            int len=(int)length(positions);
            if(len<=5)text(x+8+(32-6*len)/2,CP_CARD_TOP,positions,MUTED);
            else cp_footer_narrow(x+8+(32-4*len)/2,CP_CARD_TOP,positions,MUTED);
            for(unsigned i=0;i<n;++i){
                int a=(int)(39*i/n),b=(int)(39*(i+1)/n);
                unsigned s=slots[i];
                uint16_t color=effect_color(editor.types[s]);
                if(editor.desired_enabled[s])rect(x+a+1,CP_CARD_TOP+8,b-a-1,3,color);
                else rect(x+a+1,CP_CARD_TOP+10,b-a-1,1,color);
            }
        }
    }
}

/* PRESET: the mask uses stable slot IDs. Show the same short names and colours
 * as CHAIN, in signal order. The position strip disambiguates repeated models. */
static unsigned preset_ctl_draw(int midi)
{
    uint8_t slots[FROST_SLOT_COUNT];
    unsigned pos,count=0,rows,cols,i;
    if(!editor.ready || preset_client.state || recall_pending || !ctl_mask)return 0;
    for(pos=0;pos<FROST_SLOT_COUNT;++pos){
        unsigned slot=editor.order[pos];
        if((ctl_mask&(1u<<slot)) && editor.types[slot]!=FROST_EMPTY &&
           editor.types[slot]==ctl_types[slot])slots[count++]=(uint8_t)slot;
    }
    if(!count)return 0;
    text(155-9*FROST_SLOT_COUNT-21,3,"CTL",MUTED);
    for(pos=0,i=0;pos<FROST_SLOT_COUNT;++pos){
        int x=155-9*(int)(FROST_SLOT_COUNT-pos);
        if(i<count && editor.order[pos]==slots[i]){
            char digit[2]={(char)('1'+pos),0};
            text(x+3,3,digit,effect_color(editor.types[slots[i]]));
            ++i;
        }else rect(x+3,6,5,1,CHAIN_DOT);
    }
    rows=(count+2u)/3u;
    cols=(count+rows-1u)/rows;
    for(i=0;i<count;++i){
        unsigned slot=slots[i],type=editor.types[slot],on=editor.desired_enabled[slot];
        const char *name=frost_control_find(type)->short_name;
        int n=(int)length(name),col=(int)(i%cols),row=(int)(i/cols);
        int in_row=(int)(count-i)+col;
        int w=cols==1?80:cols==2?64:51,h=rows==1?15:11,gap=cols==3?2:4;
        int x,y=(midi?CP_CARD_TOP-1:69)-h-12*((int)rows-1-row);
        uint16_t color=effect_color(type);
        if(in_row>(int)cols)in_row=(int)cols;
        x=(160-in_row*(w+gap)+gap)/2+col*(w+gap);
        round_box(x,y,w,h,3,on?color:BG,color);
        if(n*7<=w-3)text_bold(x+(w-n*7+1)/2,y+(h-7)/2,name,on?effect_ink(type):MUTED);
        else text(x+(w-n*6+1)/2,y+(h-7)/2,name,on?effect_ink(type):MUTED);
    }
    return rows;
}
/* Font scaled by an integer factor (5x7 glyphs, 6-pixel advance). */
static void text_center(int y,const char *str,uint16_t color,int scale)
{text_big((160-(int)length(str)*6*scale+scale)/2,y,str,color,scale);}
static void settings_value(unsigned row,char out[24])
{
    char *q=out;unsigned n;
    switch(row){
    case SET_IN_GAIN:n=(unsigned)(globals.in_gain_db<0?-globals.in_gain_db:globals.in_gain_db);*q++=globals.in_gain_db<0?'-':'+';q=number(q,n);*q++=' ';*q++='D';*q++='B';*q=0;break;
    case SET_EQ_BASS:case SET_EQ_MIDDLE:case SET_EQ_TREBLE:{int db=globals.eq_db[row-SET_EQ_BASS];*q++=db<0?'-':'+';q=number(q,(unsigned)(db<0?-db:db));*q++=' ';*q++='D';*q++='B';*q=0;break;}
    case SET_OUT_LEVEL:q=number(q,globals.out_level);*q++='%';*q=0;break;
    case SET_OUT_MODE:{const char *t=globals.out_mode==2u?"BALANCED":globals.out_mode?"STEREO":"MONO";while(*t)*q++=*t++;*q=0;break;}
    case SET_CAB:{const char *t=globals.cab_override?"ON":"OFF";while(*t)*q++=*t++;*q=0;break;}
    case SET_DIRECT_MONITOR:{const char *t=direct_monitor_now()?"ON":"OFF";while(*t)*q++=*t++;*q=0;break;}
    case SET_USB_REC:{const char *t=globals.usb_rec?"WET+DRY":"STEREO";while(*t)*q++=*t++;*q=0;break;}
    case SET_INSTRUMENT:{const char *t=globals.bass_input?"BASS":"GTR";while(*t)*q++=*t++;*q=0;break;}
    case SET_BLUETOOTH:{const char *t=globals.bluetooth?"ON":"OFF";while(*t)*q++=*t++;*q=0;break;}
    case SET_BRIGHT:q=number(q,globals.brightness);*q++='%';*q=0;break;
    case SET_HOME:{const char *t=globals.home==HOME_SETLIST?"SETLIST":globals.home==HOME_PRESET?"PRESET":globals.home==HOME_STOMP?"STOMP":"CHAIN";while(*t)*q++=*t++;*q=0;break;}
    case SET_LIST:{const char *t=globals.list_mode==LIST_SETLIST?"SETLIST":"PRESETS";while(*t)*q++=*t++;*q=0;break;}
    case SET_HOLD:{const char *t=globals.foot_hold?"BACK":"TUNER";while(*t)*q++=*t++;*q=0;break;}
    case SET_FIRMWARE:{const char *t=FROST_MODEL_DISPLAY;while(*t)*q++=*t++;*q=0;break;}
    case SET_CP_USB:{const char *t=globals.cp_usb?"ON":"OFF";while(*t)*q++=*t++;*q=0;break;}
    case SET_CP_A:case SET_CP_B:case SET_CP_C:case SET_CP_D:
        q=number(q,globals.cp_pos[row-SET_CP_A]);*q=0;break;
    case SET_LANGUAGE:{const char *t=globals.language?"ENGLISH":"RUSSIAN";while(*t)*q++=*t++;*q=0;break;}
    case SET_VERSION:{const char *t=FROST_FIRMWARE_TEXT;while(*t)*q++=*t++;*q=0;break;}
    case SET_TAP_NOTE:{const char *t=tap_note_now()==1u?"DOTTED 1/8":tap_note_now()==2u?"1/8":"1/4";while(*t)*q++=*t++;*q=0;break;}
    case SET_TEMPO_LIGHT:{const char *t=globals.tempo_light?"ON":"OFF";while(*t)*q++=*t++;*q=0;break;}
    case SET_TAP_TEMPO:{const char *t=tap_tempo_on()?"ON":"OFF";while(*t)*q++=*t++;*q=0;break;}
    case SET_FOOTSWITCH:{const char *t=globals.footswitch_ctl==FOOT_AB?"A/B":globals.footswitch_ctl==FOOT_CTL?"CTL":"SELECTED";while(*t)*q++=*t++;*q=0;break;}
    case SET_TAP_TARGET:{const char *t=tap_target_now()?"GLOBAL":"SELECTED";while(*t)*q++=*t++;*q=0;break;}
    case SET_LED_ON:{const char *t=led_on_names[globals.led_on];while(*t)*q++=*t++;*q=0;break;}
    case SET_LED_OFF:{const char *t=led_off_names[globals.led_off];while(*t)*q++=*t++;*q=0;break;}
    case SET_CHAIN:{const char *t=globals.chain_size==0u?"SMALL":globals.chain_size==2u?"LARGE":"MEDIUM";while(*t)*q++=*t++;*q=0;break;}
    default:*q=0;
    }
}
static unsigned settings_at(unsigned menu,unsigned i)
{unsigned k;for(k=0;k<9u && settings_menus[menu][k]!=255u;++k){if(settings_menus[menu][k]==SET_CHAIN && globals.home==HOME_STOMP)continue;if(!i--)return settings_menus[menu][k];}return 255u;}
static unsigned settings_count(unsigned menu)
{unsigned n=0;while(settings_at(menu,n)!=255u)++n;return n;}
static unsigned settings_entry(void){return settings_at(settings_menu,settings_pos);}
static void settings_select(unsigned menu,unsigned pos)
{settings_menu=menu;settings_pos=pos;settings_row=settings_entry()<SET_ROWS?settings_entry():SET_BACK;}
/* Lists (presets, effect picker): no hint line at the bottom; the title row, and an error message in its place. */
#define LIST_ALERT COLOR(240,212,82)
static void list_title(const char *title,const char *message)
{
    const char *t=message?message:ui(title);uint16_t c=message?LIST_ALERT:INK;
    if((int)length(t)*7<=150)text_bold(5,3,t,c);else text(5,3,t,c);
    line(4,12,155,12,WIRE);
}
/* `s` cut to the letters of the big font (11 px each) that fit in `room` px; trailing spaces dropped. */
static const char *fit_tag(const char *s,int room,char out[24])
{int k;for(k=0;k<23 && s[k] && (k+1)*11-1<=room;++k)out[k]=s[k];while(k && out[k-1]==' ')--k;out[k]=0;return out;}
/* Row `n` (0..2) of a list: three rows 21 px apart, always in the big font (14 px letters): names are written short
 * for it (screen_name) and anything still too long is cut; `mark` puts a star on the right (the playing preset, the
 * loaded model). */
static void list_row(unsigned n,const char *s,uint16_t color,unsigned selected_row,unsigned mark)
{
    int y=18+(int)n*21;char cut[24];
    if(selected_row){rect(3,y-3,154,20,SELECTION);text_tag(4,y,">",FOCUS);}
    text_tag(16,y,fit_tag(s,(mark?142:155)-16,cut),color);
    if(mark)text_tag(145,y,"*",FOCUS);
}
/* Settings rows: the label and its value side by side in the big font, so both are written short for the screen
 * (the setting itself is unchanged); `arrow` marks a submenu. */
static const char *short_value(const char *v)
{
    static const char *const from[]={"SELECTED","GLOBAL","DOTTED 1/8","PREV PART","DIM RED","DIM BLUE","DIM WHITE","DIM EFFECT"};
    static const char *const to[]={"BLOCK","ALL","1/8 DOT","PREV","RED","BLUE","WHITE","EFFECT"};
    unsigned i;for(i=0;i<sizeof from/sizeof from[0];++i)if(same(v,from[i]))return to[i];return v;
}
static void setting_line(unsigned n,const char *label,const char *value,unsigned selected_row,unsigned focus,unsigned arrow)
{
    int y=18+(int)n*21,lw;char a[24],b[24];
    if(selected_row){rect(3,y-3,154,20,SELECTION);text_tag(4,y,">",FOCUS);}
    label=ui(label);
    if(value && *value){
        value=globals.language?short_value(value):ui(value);
        if(length(label)+length(value)>11u){
            int right=155-((int)length(value)*6-1);
            unsigned k=0;
            while(label[k] && k+1<sizeof a && 16+(int)(k+1)*6+4<=right){a[k]=label[k];++k;}
            a[k]=0;text(16,y+3,a,INK);text(right,y+3,value,focus?FOCUS:INK);return;
        }
    }
    fit_tag(label,arrow?126:139,a);text_tag(16,y,a,INK);lw=(int)length(a)*11-1;
    if(arrow)text_tag(145,y,">",INK);
    else if(value && value[0]){fit_tag(value,155-(16+lw+8),b);text_tag(155-((int)length(b)*11-1),y,b,focus?FOCUS:INK);}
}
/* The LIST cards' name (2026-12-05, design V2): the heavy font stretched, kx wide and ky tall a dot (each dot one
 * pixel more both ways), so a name fills its box; ky may be up to 2 more than kx. */
static void text_stretch(int x,int y,const char *str,uint16_t color,int kx,int ky)
{
    for(;*str;++str,x+=6*kx+1){unsigned c=(unsigned char)*str,col,row;if(c>='a' && c<='z')c-=32;
        for(col=0;col<5;++col)for(row=0;row<7;++row)if(frost_glyph(c)[col]&(1u<<row))rect(x+(int)col*kx,y+(int)row*ky,kx+1,ky+1,color);}
}
static void stretch_fit(int n,int w,int h,int *kx,int *ky)
{
    int k;
    for(k=6;k>1;--k)if(n*(6*k+1)-1<=w)break;
    *kx=k;*ky=k;
    while(*ky<k+2 && 7*(*ky+1)+1<=h)++*ky;
    while(*ky>1 && 7**ky+1>h)--*ky;
}
/* A name centred in (x, y, w, h) as big as it can be: on one line, or on two split at the most even space when
 * that is bigger. */
static void __attribute__((unused)) card_name(int x,int y,int w,int h,const char *name,uint16_t c)
{
    char l1[17],l2[17];int m=(int)length(name),k,cut=-1,best=99,kx,ky,kx2=0,ky2=0;
    for(k=0;k<m;++k)if(name[k]==' '){int a=k,b=m-k-1,d=a>b?a-b:b-a;if(d<best){best=d;cut=k;}}
    stretch_fit(m,w,h,&kx,&ky);
    if(cut>0){
        for(k=0;k<cut && k<16;++k)l1[k]=name[k];l1[k]=0;
        for(k=0;k<16 && name[cut+1+k];++k)l2[k]=name[cut+1+k];l2[k]=0;
        {int n=(int)length(l1)>(int)length(l2)?(int)length(l1):(int)length(l2);stretch_fit(n,w,(h-3)/2,&kx2,&ky2);}
    }
    if(kx2*ky2>kx*ky){
        int lh=7*ky2+1,top=y+(h-2*lh-3)/2;
        text_stretch(x+(w-((int)length(l1)*(6*kx2+1)-1))/2,top,l1,c,kx2,ky2);
        text_stretch(x+(w-((int)length(l2)*(6*kx2+1)-1))/2,top+lh+3,l2,c,kx2,ky2);
    }else text_stretch(x+(w-(m*(6*kx+1)-1))/2,y+(h-(7*ky+1))/2,name,c,kx,ky);
}
/* The big names of the full-screen cards (STOMP, the preset card, the DSP LIMIT and TAP TEMPO screens; 2026-12-06):
 * one size for all, letters 4 x 4 at normal proportions, centred in (x, y, w, h) on two lines split at the most even
 * space (one line for a single word). A line too long for that (over six letters) takes the next smaller normal size,
 * 3 x 3 and so on, never stretched. mark=1 ends the name with a '*' of the same size (STOMP: the effect has its own
 * footswitch mode, 2026-12-08); it counts as one more letter of the last line.
 * 2026-12-12: a name with no space too long for 3 x 3 on one line (over eight letters) splits after a sign instead
 * (FREEZE& / SATURATE), and one of twelve or more letters with no sign either, in half: never the 1 x 1 letters. */
static void stomp_name_mark(int x,int y,int w,int h,const char *name,uint16_t c,int mark)
{
    char l1[17],l2[18];int m=(int)length(name),k,cut=-1,best=99,n,adv,lh,n2,skip=1;
    for(k=0;k<m;++k)if(name[k]==' '){int a=k,b=m-k-1,d=a>b?a-b:b-a;if(d<best){best=d;cut=k;}}
    if(cut<0 && m+mark>8){
        skip=0;   /* the sign stays at the end of the first line */
        for(k=2;k<m;++k){char q=name[k-1];if(q=='&' || q=='-' || q=='/' || q=='+' || q=='.' || q==',' || q==':'){int d=2*k>m?2*k-m:m-2*k;if(d<best){best=d;cut=k;}}}
        if(cut<0 && m+mark>11)cut=(m+1)/2;
    }
    if(cut>0){
        for(k=0;k<cut && k<16;++k)l1[k]=name[k];l1[k]=0;
        for(k=0;k<16 && name[cut+skip+k];++k)l2[k]=name[cut+skip+k];l2[k]=0;
    }else{for(k=0;k<16 && name[k];++k)l2[k]=name[k];l2[k]=0;}
    if(mark){n2=(int)length(l2);l2[n2]='*';l2[n2+1]=0;}
    n2=(int)length(l2);
    n=cut>0 && (int)length(l1)>n2?(int)length(l1):n2;
    for(k=4;k>1 && n*(6*k+1)-1>w;--k);
    adv=6*k+1;lh=7*k+1;
    if(cut>0){
        int top=y+(h-2*lh-3)/2;
        text_stretch(x+(w-((int)length(l1)*adv-1))/2,top,l1,c,k,k);
        text_stretch(x+(w-(n2*adv-1))/2,top+lh+3,l2,c,k,k);
    }else text_stretch(x+(w-(n2*adv-1))/2,y+(h-lh)/2,l2,c,k,k);
}
static void stomp_name(int x,int y,int w,int h,const char *name,uint16_t c){stomp_name_mark(x,y,w,h,name,c,0);}
/* One line centred in (x, y, w, h), as big as it fits. */
static void card_line_fit(int x,int y,int w,int h,const char *str,uint16_t c)
{int kx,ky,m=(int)length(str);stretch_fit(m,w,h,&kx,&ky);text_stretch(x+(w-(m*(6*kx+1)-1))/2,y+(h-(7*ky+1))/2,str,c,kx,ky);}
/* The song card's colours (2026-12-05, option 2): a colour a song, round the setlist order so neighbours differ, and
 * a colour a kind of part, learnt by sight: INTRO blue, VERSE green, CHORUS red, SOLO yellow, BRIDGE purple, OUTRO
 * grey (a name that starts with the word, as "VERSE 2", counts); other parts take a song colour by their place. */
static const uint32_t song_rgb[6]={0xFFAE1Fu,0x1FD6C2u,0xF25CCBu,0x9C7BFFu,0xFF6A2Bu,0xB8DC2Eu};
static uint16_t rgb_color(uint32_t v){return COLOR((v>>16)&255u,(v>>8)&255u,v&255u);}
static uint16_t part_color(const char *name,unsigned index)
{
    static const char *const words[6]={"INTRO","VERSE","CHORUS","SOLO","BRIDGE","OUTRO"};
    static const uint32_t rgb[6]={0x3D8EFFu,0x48D878u,0xFF4545u,0xF0D452u,0x9C7BFFu,0xA9B6CCu};
    unsigned w,k;
    for(w=0;w<6u;++w){for(k=0;words[w][k] && name[k]==words[w][k];++k){}
        if(!words[w][k] && (name[k]==0 || name[k]==' '))return rgb_color(rgb[w]);}
    return rgb_color(song_rgb[(index+3u)%6u]);
}
#if (defined(FROST_IR_LINK) && defined(FROST_USB_AUDIO)) || defined(FROST_TEST_SPECTRUM)
#define FROST_LCD_SPECTRUM 1
#include "spectrum.h"
#include "lcd_spectrum.h"
#endif
static void render_stage2b(const char *message)
{
    static const char *const labels[SET_ROWS]={"INPUT GAIN","OUTPUT LEVEL","OUTPUT MODE","CAB OVERRIDE","BRIGHTNESS","HOME SCREEN","FOOTSWITCH HOLD","VERSION","RESET SETTINGS","FACTORY RESET","GLOBAL BASS","GLOBAL MIDDLE","GLOBAL TREBLE","TAP NOTE","TEMPO LIGHT","TAP TEMPO","TAP TARGET","BACK","FOOTSWITCH","FIRMWARE","DIRECT MONITORING","BLUETOOTH","LED ON","LED OFF","SIGNAL CHAIN","LIST","USB RECORDING","INSTRUMENT","LANGUAGE","USB MIDI","DEF A","DEF B","DEF C","DEF D"};
    static const char *const menus[]={"AUDIO","DISPLAY","SYSTEM","GLOBAL EQ","TAP TEMPO","FOOTSWITCH","CHOCOLATE"};
    static const char *const titles[SM_MENUS]={"GLOBAL SETTINGS","AUDIO","DISPLAY","SYSTEM","AUDIO / GLOBAL EQ","TAP TEMPO","FOOTSWITCH","CHOCOLATE"};
    unsigned i;char value[24];
    if(view==SETTINGS || view==SETTINGS_VALUE){
        /* three big rows, no hint line; the labels short for the screen (the settings are unchanged) */
        static const char *const shorts[SET_ROWS]={"INPUT","OUTPUT","MODE","CAB OVR","BRIGHT","HOME","HOLD","VER","RESET","FACTORY",
            "BASS","MIDDLE","TREBLE","NOTE","TEMPO LED","TAP TEMPO","TARGET","BACK","FOOTSW","FW","MONITOR","BLUETOOTH","LED ON","LED OFF","CHAIN","LIST","REC","INSTR","LANG","USB MIDI","DEF A","DEF B","DEF C","DEF D"};
        unsigned count=settings_count(settings_menu),first=settings_pos>=3?settings_pos-2:0;
        (void)labels;
        list_title(titles[settings_menu],message);
        for(i=first;i<count && i<first+3;++i){
            unsigned e=settings_at(settings_menu,i);
            if(e>=SE_AUDIO){setting_line(i-first,menus[e-SE_AUDIO],0,i==settings_pos,0,1);continue;}
            settings_value(e,value);
            setting_line(i-first,globals.language?shorts[e]:labels[e],value,i==settings_pos,i==settings_pos && view==SETTINGS_VALUE,0);
        }
    }else if(view==SETTINGS_CONFIRM){
        /* the question in the title (yellow), the answers as big rows */
        unsigned factory=settings_row==SET_FACTORY;
        {const char *q=message?message:factory?(factory_stage?"ERASE AMPS AND IRS TOO?":"ERASE EVERYTHING?"):"SETTINGS TO DEFAULTS?";
         q=ui(q);if((int)length(q)*7<=150)text_bold(5,3,q,LIST_ALERT);else text(5,3,q,LIST_ALERT);line(4,12,155,12,WIRE);}
        list_row(0,ui("CANCEL"),INK,!settings_confirm,0);
        list_row(1,ui(factory?(factory_stage?"ERASE ALL":"YES"):"RESET"),INK,settings_confirm,0);
    }else if(view==PRESET_HOME){
        char num[8]="PRESET ";char name[17];int midi=!message && !lcd_clips && cp_footer_visible();
        unsigned n,rows=preset_ctl_draw(midi);
        int bottom=rows==3?34:rows==2?46:rows==1?54:68;
        if(midi)bottom-=rows?70-CP_CARD_TOP:69-CP_CARD_TOP;
#ifdef FROST_LCD_SPECTRUM
        bottom=frost_lcd_layout(rows,bottom);
#endif
        if(current_preset<FROST_PRESETS){
            num[0]=(char)('0'+(current_preset+1)/10);num[1]=(char)('0'+(current_preset+1)%10);num[2]=0;
            text(5,3,num,FOCUS);text(23,3,changed?"*":"",INK);
        }else text(5,3,ui("PRESETS"),FOCUS);
        if(current_preset<FROST_PRESETS && store_preset(current_preset)){
            store_preset_name(current_preset,name);
            for(n=0;name[n];++n){char c=name[n];if(c>='a' && c<='z')c=(char)(c-32);if(!((c>='A' && c<='Z') || (c>='0' && c<='9') || c==' ' || c=='-' || c=='.' || c=='/' || c==':' || c=='+'))c='*';name[n]=c;}
            if(bottom-12<15 || (n>13 && bottom-12<30)){
                text_bold((161-(int)n*7)/2,(12+bottom-7)/2,name,INK);
            }else if(n<=13){
                int scale=n<=8 && rows!=3?3:2;
                text_center((12+bottom-7*scale)/2,name,INK,scale);
            }else {char a[14],b[14];unsigned k=13,m;
                int y=(12+bottom-30)/2;
                while(k && name[k]!=' ')--k;if(!k || n-k>14)k=13;
                for(m=0;m<k;++m)a[m]=name[m];a[m]=0;
                {unsigned j=k+(name[k]==' ');for(m=0;name[j] && m<13;++m,++j)b[m]=name[j];b[m]=0;}
                text_center(y,a,INK,2);text_center(y+16,b,INK,2);}
        }else text_center((12+bottom-14)/2,ui("NO PRESET"),WIRE,2);
        if(lcd_clips && !message)render_clip_footer();
        else if(midi)cp_footer_draw();
        else text(5,71,message?message:(rows?ui("PARA: PRESET  FOOT: CTL"):ui("PARA: PRESET  CTL: EMPTY")),INK);
    }else if(view==SETLIST_HOME){
        /* LIST (2026-12-05, option 2): the song's name in a band on top in the song's colour, its part big under it
         * in the part's colour (part_color), both as big as they fit; a missing preset shows in place of the part */
        char name[24];uint32_t song=setlist_song(set_order),part=setlist_part(set_order,set_part);
        const uint16_t ink=BG;
        if(song && part){
            uint16_t sc=rgb_color(song_rgb[set_order%6u]);
            setlist_name(part,name);
            round_fill(0,0,160,80,6,set_error?COLOR(255,69,69):part_color(name,set_part));
            round_fill(0,0,160,30,6,sc);rect(0,20,160,10,sc);rect(0,30,160,2,BG);   /* a dark line keeps close colours apart */
            if(set_error)card_line_fit(6,35,148,41,"PRESET MISSING",ink);else card_line_fit(6,35,148,41,name,ink);
            setlist_name(song+2u,name);card_line_fit(6,3,148,24,name,ink);
            if(message){rect(0,68,160,12,BG);text(5,71,message,LIST_ALERT);}
        }else if(setlist_updating()){round_fill(0,0,160,80,6,COLOR(72,216,120));text_heavy(6,20,ui("UPDATING"),ink,2);text_bold(6,50,ui("PLEASE WAIT"),ink);}
        else {round_fill(0,0,160,80,6,COLOR(72,216,120));text_heavy(6,20,ui("NO SETLIST"),ink,2);text_bold(6,50,ui("ADD SONGS ON"),ink);text_bold(6,62,ui("THE WEBSITE"),ink);}
    }else if(view==TUNER){
        static const char *const names[12]={"C","C","D","D","E","F","F","G","G","A","A","B"};
        static const unsigned sharp[12]={0,1,0,1,0,0,1,0,1,0,1,0};
        const uint16_t good=COLOR(72,216,120),near=COLOR(240,212,82);
        unsigned have=tuner_client.have;int cents=0,target=0,k;
        char ref[8];char *q=number(ref,globals.tuner_ref);*q++='H';*q++='Z';*q=0;
        text(124,2,ref,tuner_ref_unlocked?FOCUS:INK);
        if(tuner_ref_unlocked){line(123,0,155,0,FOCUS);line(123,10,155,10,FOCUS);}
        else { /* Small closed lock; pressing PARA unlocks reference editing. */
            line(115,3,115,6,WIRE);line(119,3,119,6,WIRE);line(115,2,119,2,WIRE);rect(114,6,7,4,WIRE);
        }
        if(have){
            int idx=((tuner_client.note%12)+12)%12,oct=tuner_client.note/12-1;
            unsigned in_tune;char o[2]={0,0},cs[8];unsigned n=0;
            cents=(int)(tuner_client.cents+(tuner_client.cents>=0.0f?0.5f:-0.5f));
            in_tune=cents>=-2 && cents<=2;
            text_big(66,13,names[idx],in_tune?good:INK,5);
            if(sharp[idx]){int x=96,y=14;line(x+2,y,x+2,y+12,INK);line(x+6,y,x+6,y+12,INK);line(x,y+4,x+8,y+3,INK);line(x,y+9,x+8,y+8,INK);}
            if(oct>=0 && oct<=9){o[0]=(char)('0'+oct);text_big(97,34,o,INK,2);}
            if(cents>0)cs[n++]='+';else if(cents<0)cs[n++]='-';
            q=number(cs+n,(unsigned)(cents<0?-cents:cents));*q=0;
            text_big(4,23,cs,in_tune?good:INK,2);text(15,40,"CT",MUTED);
            /* Arrows point toward the note: flat -> tighten, sharp -> loosen. */
            for(k=0;k<9;++k){
                line(49+k,24+k/2,49+k,32-k/2,(cents< -2 || in_tune)?good:SELECTION);
                line(121-k,24+k/2,121-k,32-k/2,(cents>2 || in_tune)?good:SELECTION);
            }
            target=cents*9/50;if(target< -9)target=-9;if(target>9)target=9;
            if(!in_tune && !target)target=cents<0?-1:1;
        }else text_big(66,15,"-",MUTED,5);
        /* Nineteen segments arc upward toward the in-tune centre. Only the
         * measured side lights; silence clears every segment and both arrows. */
        for(k=-9;k<=9;++k){
            int distance=k<0?-k:k,x=4+(k+9)*8,y=54+distance;
            unsigned lit=have && ((k>=0 && k<=target) || (k<=0 && k>=target));
            rect(x,y,6,k==0?17:14,lit?(distance<=1?good:distance<=5?near:COLOR(240,120,48)):SELECTION);
        }
        for(k=0;k<4;++k)line(79-k,73+k,79+k,73+k,have?INK:WIRE);
    }else if(chain_head){                        /* STOMP's first screen: the preset (its name and the DSP load); PARA press opens PRESETS */
        char name[17],l1[17],l2[17];unsigned n=0;int k,cut=-1,best=99,m,h,top;
        int midi=cp_footer_visible(),card_h=midi?CP_CARD_TOP-16:63;
        if(current_preset<FROST_PRESETS && store_preset(current_preset))store_preset_name(current_preset,name);
        else {const char *u="UNSAVED";for(n=0;u[n];++n)name[n]=u[n];name[n]=0;}
        for(n=0;name[n];++n){unsigned c=(unsigned char)name[n];if(c>='a' && c<='z')c-=32;name[n]=(char)(c>=32 && c<=90?c:'*');}
        if(message)text_bold(5,3,message,LIST_ALERT);else {text_bold(5,3,ui("PRESET"),INK);text_bold(155-5*7+1,3,"STOMP",INK);}
        round_box(3,15,154,card_h,5,BG,INK);
        if(midi)cp_footer_draw();
        m=(int)length(name);
        for(k=0;k<m;++k)if(name[k]==' '){int d=k-(m-k-1);if(d<0)d=-d;if(d<best){best=d;cut=k;}}
        if(cut<0 || m*13-1<=146){for(k=0;k<16 && name[k];++k)l1[k]=name[k];l1[k]=0;l2[0]=0;}
        else {for(k=0;k<cut && k<15;++k)l1[k]=name[k];l1[k]=0;for(k=0;k<15 && name[cut+1+k];++k)l2[k]=name[cut+1+k];l2[k]=0;}
        {int sc=(int)length(l1)*13-1<=146 && (!l2[0] || (int)length(l2)*13-1<=146)?2:1;
#ifdef FROST_DSP_USAGE
         char dsp[16];frost_dsp_usage_text(&dsp_usage,dsp);
#else
         const char *dsp="";
#endif
         h=(l2[0]?2*(7*sc+1)+4:7*sc+1)+(dsp[0]?6+7:0);top=15+(card_h-h)/2;
         text_heavy_center(top,l1,INK,sc);
         if(l2[0])text_heavy_center(top+7*sc+5,l2,INK,sc);
         if(dsp[0]){int dn=(int)length(dsp);text_bold(80-(dn*7-1)/2,top+h-7,dsp,MUTED);}}
    }else{                                      /* STOMP: read from a distance, so thick, big letters and no hint line */
        char pos[8]="0/0";unsigned on=editor.desired_enabled[selected],empty=editor.types[selected]==FROST_EMPTY;
        const char *name=screen_name(editor.types[selected]);
        uint16_t ink=empty?WIRE:on?effect_ink(editor.types[selected]):INK;
        pos[2]=(char)('0'+FROST_SLOT_COUNT);pos[0]=(char)('1'+editor_position(selected));
        /* 2026-12-05: no dark frame: on, the whole screen is the effect's colour and every letter the same ink; off,
         * dark with the colour as a frame at the screen's edge */
        if(!empty){
            uint16_t color=effect_color(editor.types[selected]);
            if(on)rect(0,0,160,80,color);else round_box(0,0,160,80,5,BG,color);
        }
        if(message){rect(0,0,160,12,BG);text_bold(5,3,message,LIST_ALERT);}
        else {uint16_t hc=empty?INK:ink;text_bold(5,3,pos,hc);text_bold(155-5*7+1,3,"STOMP",hc);}
        stomp_name_mark(4,12,152,66,name,ink,!empty && foot_mode()!=0u);   /* 2026-12-06: every effect (and EMPTY) in the same 4 x 4 letters; '*': own footswitch mode */
    }
}
/* The website's looper on the screen: the mode, the state in large letters, the loop's progress, track and section. */
static unsigned loop_shown(void){return loop_state && (uint32_t)(gp5_ms()-loop_state_ms)<FROST_LOOP_KEEP_MS;}
static void render_loop(void)
{
    static const char *const word[7]={"","READY","REC","DUB","PLAY","COUNT","DRUMS"};
    uint16_t c=loop_state==2?COLOR(255,48,60):loop_state==3?COLOR(255,150,30):loop_state==4?COLOR(50,230,110):
               loop_state==5?COLOR(240,240,240):loop_state==6?COLOR(180,80,255):COLOR(70,150,255);
    char line[24],*q=line;unsigned w=144u*(loop_pos>127u?127u:loop_pos)/127u;
    rect(0,0,160,80,BG);
    text_center(4,ui(loop_state==6?"DRUM MODE":"LOOP MODE"),INK,1);
    text_center(17,word[loop_state<7u?loop_state:0u],c,3);
    rect(8,47,144,8,COLOR(36,40,52));if(w)rect(8,47,(int)w,8,c);
    {const char *t="TRACK ";while(*t)*q++=*t++;}q=number(q,(loop_info&3u)+1u);
    {const char *t="  SECTION ";while(*t)*q++=*t++;}*q++=(char)('A'+((loop_info>>2)%3u));*q=0;
    text_center(64,line,INK,1);
}
static void render_popup(void)
{
    if(loop_shown()){render_loop();return;}
    const char *title=popup_kind==1?"CHAIN TOO BIG":popup_kind==3?"MEMORY IN USE":"DSP LIMIT",*hint="REMOVE AN EFFECT";
    char shares[24];
    if(popup_kind==3){   /* "SHARES WITH SHIMMER": the block that holds the memory (short name, at most 9 letters) */
        const FrostControlEffect *d=frost_control_find(editor.clash);const char *t=ui("SHARES WITH "),*nm=d?d->short_name:"";
        char *q=shares;unsigned k=0;while(*t)*q++=*t++;while(nm[k] && k<9u)*q++=nm[k++];*q=0;hint=shares;
    }
    if(tap_mode){   /* 2026-12-06: full screen like STOMP: yellow, the BPM big, the ms at the top right */
        char big[12],ms[12],*q=big;const uint16_t y=COLOR(240,212,82);
        unsigned beat=tap_count?tap_beat_now:tap_flash_beat(tap_slot);
        ms[0]=0;
        if(beat){unsigned bpm=(60000u+beat/2u)/beat;q=number(q,bpm);*q++=' ';*q++='B';*q++='P';*q++='M';*q=0;
                 q=number(ms,tap_count?tap_period(beat):beat);*q++=' ';*q++='M';*q++='S';*q=0;}
        else {const char *t="TAP";while(*t)*q++=*t++;*q=0;q=ms;t="ON THE BEAT";while(*t)*q++=*t++;*q=0;}
        rect(0,0,160,80,y);
        text_bold(5,3,ui(tap_target_now()?"GLOBAL TAP":"TAP TEMPO"),BG);
        text_bold(156-((int)length(ms)*7-1),3,ms,BG);
        stomp_name(4,12,152,66,big,BG);return;
    }
    if(!popup_kind)return;
    {const uint16_t red=COLOR(255,69,69);   /* 2026-12-06: full screen like STOMP: red, the warning big */
     rect(0,0,160,80,red);text_bold(5,3,ui(hint),BG);
     stomp_name(4,12,152,66,ui(title),BG);}
}
/* A word in a block-menu control, centred on cx: bold when it fits `room` px, the small font otherwise (cut to fit). */
static void menu_word(int cx,int y,const char *s,uint16_t c,int room)
{
    char cut[16];unsigned n=0;while(s[n] && n<15u){cut[n]=s[n];++n;}cut[n]=0;
    if((int)n*7-1<=room){text_bold(cx-((int)n*7-1)/2,y,cut,c);return;}
    while(n && (int)n*6-1>room)cut[--n]=0;
    text(cx-((int)n*6-1)/2,y,cut,c);
}
/* NAM and IR logos: one big block in the effect's colour (y 22..57, the block menu draws it 8 px higher), the word in
 * heavy letters in the middle; the model's or the IR's name goes at the frame's bottom. */
static void icon_word(int cx,const char *w,int scale,uint16_t c)
{
    int n=(int)length(w),tw=n*(6*scale+1)-1,th=7*scale+1;
    round_fill(cx-22,22,44,36,5,c);text_heavy(cx-tw/2,22+(36-th)/2,w,BG,scale);
}
static void icon_nam(int cx,uint16_t c){icon_word(cx,"NAM",2,c);}
static void icon_ir(int cx,uint16_t c){icon_word(cx,"IR",3,c);}
/* The CTL mask belongs to PRESET, never hide other blocks in CHAIN. */
static unsigned chain_only(void){return 0;}
static unsigned chain_shown(void){return (1u<<FROST_SLOT_COUNT)-1u;}
#ifdef FROST_LEVELS
/* Meter codes are half dB above -60 dBFS. Keep the same rounding as
 * Remote and put the guide dots one row inside the LCD, off the bars. */
#define LEVEL_WIDTH(code) (((code)*160u+60u)/120u)
static void render_levels(unsigned send)
{
    unsigned channel,x;
    levels.dirty=0;
    if(!is_home_view(view) || loop_shown() || popup_kind || tap_mode)return;
    for(channel=0;channel<2u;++channel){
        unsigned y=channel?79u:0u,width=LEVEL_WIDTH(levels.code[channel]);
        /* Recommended peaks: in -18..-9, out -12..-6 dBFS. */
        unsigned gy=channel?78u:1u,left=LEVEL_WIDTH(channel?96u:84u),right=LEVEL_WIDTH(channel?108u:102u);
        uint16_t *guide=framebuffer+gy*160u,mark=levels.valid?COLOR(255,255,255):BG;
        uint16_t *row=framebuffer+y*160u;
        /* Only transmit the guides on signal acquisition or timeout. */
        if(guide[left]!=mark || guide[right]!=mark){
            guide[left]=guide[right]=mark;
            if(send)gp5_blit(left,gy,right-left+1u,1,guide+left);
        }
        /* Code 71 (-24.5) is the last blue step. Code 72 starts green. */
        for(x=0;x<160u;++x)
            row[x]=!levels.valid?BG:x>=width?COLOR(24,40,60):
                x<LEVEL_WIDTH(71u)?COLOR(56,152,255):x<LEVEL_WIDTH(96u)?COLOR(32,240,128):
                x<LEVEL_WIDTH(114u)?COLOR(255,184,32):COLOR(255,48,64);
        if(send)gp5_blit(0,y,160,1,row);
    }
}
#undef LEVEL_WIDTH
#endif
static void render(void)
{
    const FrostControlEffect *e=frost_control_find(editor.types[selected]);
    unsigned i;const char *message=ui(editor_message());
    rect(0,0,160,80,BG);
    if(view>=SETTINGS && view<=SETLIST_HOME){render_stage2b(message);return;}
    if(view==CHAIN){
#ifndef FROST_DSP_USAGE
        char count[8]="0/0";count[2]=(char)('0'+FROST_SLOT_COUNT);unsigned on=0;
        for(i=0;i<FROST_SLOT_COUNT;++i)on+=editor.desired_enabled[i];count[0]=(char)('0'+on);
#endif
        {char name[17];unsigned n;
            unsigned saved=current_preset<FROST_PRESETS && store_preset(current_preset);
            if(saved)store_preset_name(current_preset,name);
            else name[0]=0;
            for(n=0;name[n];++n){unsigned c=(unsigned char)name[n];if(c>='a' && c<='z')c-=32;name[n]=(char)(c>=32 && c<=90?c:'*');}
            text(5,3,saved?name:ui("UNSAVED"),globals.chain_size==FROST_CHAIN_LARGE?COLOR(120,190,255):INK);
        }
#ifdef FROST_DSP_USAGE
        frost_render_dsp_usage();
#else
        text(119,3,count,INK);
#endif
        {FrostChainShow v;v.types=editor.types;v.enabled=editor.desired_enabled;v.order=editor.order;v.count=FROST_SLOT_COUNT;v.selected=selected;
         v.clips=lcd_clips;chain_view_draw(&v,globals.chain_size);}
        if(lcd_clips && !message)render_clip_footer();
        else if(!message && (chain_head || globals.chain_size==FROST_CHAIN_LARGE) && cp_footer_visible())cp_footer_draw();
        else if(message || globals.chain_size!=FROST_CHAIN_LARGE)text(5,71,message?message:ui(e->name),INK);
    }else if(view==TYPE_CATEGORY){
        /* the categories three across like the LARGE home chain: the chosen one ringed in the middle with its
         * neighbours either side (the list wraps), each a block in its colour with its short name; BACK at the end */
        static const char *const pick_tags[FROST_CATEGORIES]={"OD","DST","DLY","REV","MOD","EQ","CAB","AMP","PIT"};
        unsigned n=FROST_CATEGORIES+1u,k;
        for(k=0;k<3u;++k){
            unsigned c=(pick_category+n+k-1u)%n,back=c==FROST_CATEGORIES;int x=big_xs[k];
            if(k==1u)big_ring(x,back?FOCUS:category_focus(c));
            if(back)big_word(x,"BACK",BG,WIRE,INK);else big_word(x,pick_tags[c],category_color(c),category_color(c),category_ink(c));
        }
        if(message){rect(0,0,160,11,BG);text(80-(int)(length(message)*6u-1u)/2,2,message,LIST_ALERT);}
    }else if(view==TYPE_MODEL){
        /* the category's effects as pedals, two across (2026-12-05: bigger names): pictogram and name, the chosen one
         * ringed; BACK at the end */
        unsigned count=picker_count(pick_category),total=count+1u,first=two_first(pick_model,total),k;
        for(k=0;k<2u && first+k<total;++k){
            unsigned at=first+k;int x=two_xs[k];
            if(at==pick_model)two_ring(x,at==count?FOCUS:effect_focus(picker_type(pick_category,at)));
            if(at==count)two_word(x,ui("BACK"),BG,WIRE,INK);
            else {unsigned t=picker_type(pick_category,at);two_pedal(x,t,1u);
                  if(t==editor.types[selected])round_fill(x+67,6,5,5,2,effect_ink(t));}   /* the block's current effect: a dot in the corner */
        }
        if(message){rect(0,0,160,11,BG);text(80-(int)(length(message)*6u-1u)/2,2,message,LIST_ALERT);}
    }else if(view==NAM_LIST || view==IR_LIST){
        unsigned kind=view==IR_LIST,total=list_total(),first=list_pos>=3u?list_pos-2u:0u;
        unsigned cur=kind?ir_cabs[selected]:(unsigned)editor_integer(&editor,selected,0);char label[24];
        list_title(kind?"CAB IR":"NAM MODELS",message?message:ui(list_notice));
        for(i=first;i<total && i<first+3u;++i){
            if(i+1u==total)list_row(i-first,ui("BACK"),INK,i==list_pos,0);
            else{unsigned have=pick_row(kind,i,label);list_row(i-first,label,have?INK:WIRE,i==list_pos,i==cur);}
        }
    }else if(view==PRESETS || view==PRESET_CONFIRM){
        char label[24];
        if(view==PRESETS){
            unsigned at=preset_row_pos(preset_choice),first=at>=3?at-2:0;
            list_title("PRESETS",message);
            for(i=first;i<PRESET_ROWS && i<first+3;++i){
                unsigned c=preset_row_at(i);
                if(c<FROST_PRESETS)preset_label(c,label);
                if(c==PRESET_ROW_SAVE)list_row(i-first,ui("SAVE PRESET"),current_preset<FROST_PRESETS?INK:WIRE,c==preset_choice,0);
                else list_row(i-first,c==FROST_PRESETS?ui("BACK"):label,c<FROST_PRESETS && !store_preset(c)?WIRE:INK,c==preset_choice,c<FROST_PRESETS && c==current_preset);
            }
        }else{
            /* the preset's name in the title, or (yellow) what the chosen answer does; the answers as big rows */
            static const char *const answers[4]={"CANCEL","LOAD","SAVE","NAME"};
            unsigned stored=store_preset(preset_choice)!=0,first=preset_action==3u?1u:0u;const char *q;
            preset_label(preset_choice,label);
            q=message?message:preset_action==3?(stored?"RENAME THIS PRESET?":"SAVE WITH A NAME?"):preset_action==2?(stored?"OVERWRITE THIS PRESET?":"SAVE THE SOUND HERE?"):preset_action==1?(stored?"REPLACE ALL EDITS?":"LOAD EMPTY CHAIN?"):label;
            {uint16_t c=message || preset_action?LIST_ALERT:INK;if(preset_action)q=ui(q);if((int)length(q)*7<=150)text_bold(5,3,q,c);else text(5,3,q,c);line(4,12,155,12,WIRE);}
            for(i=0;i<3u;++i)list_row(i,ui(answers[first+i]),INK,preset_action==first+i,0);   /* NAME scrolls the list up one */
        }
    }else if(view==PRESET_NAME){
        /* top: the name so far (the automatic name dim while it is empty), a blue bar where the next character goes,
         * the count on the right; up to ten characters in the big font, then the bold one. Below: the wheel, the
         * character under the ring big, two each side smaller. */
        static const int wheel_x[5]={10,38,80,122,150};
        char auto_name[17],one[2]={0,0};const char *s=name_len?name_text:auto_name;int big=name_len<=10u,adv=big?11:7,j;unsigned k;
        store_auto_name(preset_choice,auto_name);
        if(name_notice)text_bold(5,6,ui(name_notice),LIST_ALERT);
        else{
            if(big)text_tag(5,4,s,name_len?INK:WIRE);else text_bold(5,8,s,INK);
            for(k=0;k<name_len;++k)if(name_text[k]==' ')rect(5+(int)k*adv+adv/2-2,big?12:11,2,2,WIRE);   /* spaces show as a dim dot */
            if(name_len<FROST_PST_NAME)rect(5+(int)name_len*adv,big?20:17,adv-2,2,FOCUS);
            {char count[6];count[0]=(char)('0'+name_len/10u);count[1]=(char)('0'+name_len%10u);count[2]='/';count[3]='1';count[4]='6';count[5]=0;
             text(127,8,count,name_len>=FROST_PST_NAME?LIST_ALERT:WIRE);}   /* right edge on the rule's end, x 155 */
        }
        line(4,24,155,24,WIRE);
        for(j=-2;j<=2;++j){
            unsigned item=(unsigned)(((int)name_pick+j+2*(int)NAME_ITEMS)%(int)NAME_ITEMS);
            int cx=wheel_x[j+2];
            const char *word=item==NAME_AUTO?ui("AUTO"):item==NAME_OK?"OK":item==NAME_DEL?ui("DEL"):0;
            uint16_t c=item==NAME_OK?FOCUS:word?LIST_ALERT:INK;
            if(!j){   /* under the ring */
                int w=word?(int)length(word)*13+11:40;
                round_fill(cx-w/2-2,28,w+4,51,6,FOCUS);round_fill(cx-w/2,30,w,47,4,BG);
                if(word)text_heavy(cx-((int)length(word)*13-1)/2,46,word,c,2);
                else if(name_chars[item]==' '){rect(cx-12,64,25,3,INK);rect(cx-12,55,3,10,INK);rect(cx+10,55,3,10,INK);}
                else{one[0]=name_chars[item];text_heavy(cx-10,39,one,INK,4);}
            }else if(j==-1 || j==1){
                if(word)text(cx-((int)length(word)*6-1)/2,50,word,c);
                else if(name_chars[item]==' '){rect(cx-6,60,13,2,INK);rect(cx-6,55,2,6,INK);rect(cx+5,55,2,6,INK);}
                else{one[0]=name_chars[item];text_heavy(cx-6,46,one,INK,2);}
            }else if(!word){   /* the outer two: characters only, dim */
                if(name_chars[item]==' '){rect(cx-4,58,9,1,WIRE);rect(cx-4,55,1,4,WIRE);rect(cx+4,55,1,4,WIRE);}
                else{one[0]=name_chars[item];text(cx-2,50,one,WIRE);}
            }
        }
    }else{
        /* The block menu, without a title bar: every control a tall frame (y 1..78), three at a time, moving sideways
         * like the knobs. First the effect itself (a block in its colour with its tag and name, like the categories:
         * a press picks another), then the parameters (knobs and switches), CAB (a cabinet), POSITION, REMOVE, CTL, CTL A-D,
         * ON/OFF and BACK. Each control: its name at the top, its picture, its value at the bottom. */
        /* 2026-12-05: the effect is two thirds of the first page (its name only, as big as it fits), the first
         * control beside it; then three controls a page. Slots: the effect takes 0 and 1, row r slot r+2. */
        unsigned total=row_total(e)+1u,shown_at=param_head && view==PARAMETERS?0u:parameter+1u,page=(shown_at?shown_at+1u:0u)/3u;
        static const int at[3][3]={{80,0,0},{52,108,0},{27,80,133}};
        unsigned first_v=page?page*3u-1u:0u,count=page?(total-first_v>3u?3u:total-first_v):(total>2u?2u:total),j;
        uint16_t color=editor.types[selected]==FROST_EMPTY?WIRE:effect_color(editor.types[selected]);
        for(j=0;j<count;++j){
            unsigned vrow=first_v+j,row=vrow-1u,ip=0,rk,sel,turning;
            int cx=page?at[count-1u][j]:133;char shown[24];const char *word="";uint16_t wc;
            if(vrow==0u){   /* the effect: its block, outlined when off, a blue ring when selected */
                unsigned t=editor.types[selected],empty=t==FROST_EMPTY,on=!empty && editor.desired_enabled[selected];
                uint16_t ink=on?effect_ink(t):empty?MUTED:INK;
                if(param_head && view==PARAMETERS){round_fill(1,1,104,78,6,effect_focus(t));round_fill(3,3,100,74,4,BG);}
                round_box(5,5,96,70,4,on?color:BG,color);
                if(empty)fit_word(53,29,"+",ink,88,1);else fit_name(53,40,screen_name(t),ink,88,0,0);
                continue;
            }
            rk=row_kind(e,row,&ip);sel=!param_head && row==parameter;turning=sel && view==VALUE;
            wc=turning?FOCUS:sel?color:INK;
            if(sel){int v=view==VALUE;round_fill(cx-25,1,50,78,5,color);round_fill(cx-24+v,2+v,48-2*v,76-2*v,4,BG);}
            if(rk!=ROW_PARAM){   /* the block's other controls */
                const char *top=rk==ROW_CAB?"CAB":rk==ROW_POSITION?"POSITION":rk==ROW_REMOVE?(turning?"SURE":"REMOVE"):row_is_ctl(rk)?row_ctl_title(rk):rk==ROW_ACTIVE?"POWER":rk==ROW_PRESETS?"PRESETS":"BACK";
                uint16_t tc=sel?color:INK;
                if(rk==ROW_REMOVE && turning)tc=COLOR(255,69,69);
                if(rk!=ROW_CAB)menu_word(cx,6,ui(top),tc,46);   /* the IR logo fills its place */
                if(rk==ROW_POSITION){
                    uint16_t cols[FROST_SLOT_COUNT];uint8_t lit[FROST_SLOT_COUNT];unsigned k;
                    for(k=0;k<FROST_SLOT_COUNT;++k){unsigned t=editor.types[editor.order[k]];lit[k]=t!=FROST_EMPTY;cols[k]=lit[k]?effect_color(t):BG;}
                    pos_dial(cx,44,turning?choice:editor_position(selected),FROST_SLOT_COUNT,cols,lit);
                }else if(rk==ROW_REMOVE){draw_dy=-2;icon_trash(cx,48,turning?COLOR(255,69,69):color);draw_dy=0;}   /* asking: red, SURE over it */
                else if(row_is_ctl(rk)){
                    unsigned mask=rk==ROW_CTL?ctl_mask:cp_group_mask(rk-ROW_CP_A);
                    unsigned on=turning?choice:(mask>>selected)&1u;
                    switch_draw(cx,2u,on,color,BG);word=on?"ON":"OFF";
                }
                else if(rk==ROW_ACTIVE){unsigned on=editor.desired_enabled[selected];switch_draw(cx,2u,on,color,BG);word=on?"ON":"OFF";}   /* a press switches the block */
                else if(rk==ROW_CAB){draw_dy=-8;icon_ir(cx,color);draw_dy=0;(void)pick_name(1u,ir_cabs[selected],shown);word=shown;wc=sel?color:INK;}
                else if(rk==ROW_PRESETS){
                    unsigned k;
                    for(k=0;k<3;++k){rect(cx-15,32+(int)k*9,5,5,color);rect(cx-6,32+(int)k*9,20,5,INK);}
                }
                else {draw_dy=-6;icon_back(cx,50,22,INK);draw_dy=0;}   /* a circle as big as the knobs, where they are */
                if(word[0])menu_word(cx,66,rk==ROW_CAB?word:ui(word),wc,46);
                continue;
            }
            {
            const Parameter *p=&e->p[ip];int v=editor_integer(&editor,selected,ip);
            if(!(editor.types[selected]==FROST_FCM && ip==0u))menu_word(cx,6,ui(p->name),sel?color:INK,46);   /* the NAM logo fills the model's place */
            if(p->labels){   /* a switch (two words a slide toggle, more a rotary selector), the current word under it */
                unsigned pos=(unsigned)(v-p->minimum),np=(unsigned)(p->maximum-p->minimum)+1u;
                if(np>2u)draw_dy=-6;
                switch_draw(cx,np,pos,color,BG);draw_dy=0;
            }else if(editor.types[selected]==FROST_FCM && ip==0u){   /* the amp model: its word, not a knob */
                draw_dy=-8;icon_nam(cx,color);draw_dy=0;(void)pick_name(0u,(unsigned)(v<0?0:v),shown);menu_word(cx,66,shown,sel?color:INK,46);continue;
            }else {draw_dy=-6;knob_draw(cx,50,(unsigned)((long)(v-p->minimum)*1000L/(long)(p->maximum>p->minimum?p->maximum-p->minimum:1)),color,BG,22);draw_dy=0;}
            formatted(shown,p,v);
            {unsigned cap=ip==frost_ring_tail_time_p(editor.types[selected])?tail_cap_ms(selected):0u;   /* a tail delay past its room: "165MAX" */
             if(cap && v>(int)cap){char *q=number(shown,cap);*q++='M';*q++='A';*q++='X';*q=0;}}
            menu_word(cx,66,ui(shown),wc,46);   /* its value (blue while it is being turned) */
            }
        }
        if(message){rect(0,0,160,12,BG);text(5,3,message,LIST_ALERT);}   /* an error: over the tops of the frames */
    }
}
/* A DSP revision counts edits even if they cancel out. Compare the settled
 * editor with what loading the stored preset would restore. Keep a separate
 * copy: load_words can already contain an unsuccessful or pending recall.
 * Only re-read flash when the preset or the storage epoch changes. */
static struct {
    unsigned preset,epoch,ctl;
    FrostCpGroups cp;
    uint16_t cab[2];
    uint32_t words[FROST_PRESET_COMPACT_WORDS];
} saved_sound;

static int saved_sound_read(void)
{
    uint8_t rec[FROST_PST_BYTES];
    uint32_t addr=store_preset(current_preset);
    unsigned i,offset;
    saved_sound.preset=current_preset;
    saved_sound.epoch=files_epoch;
    saved_sound.words[0]=0;
    if(!addr)return 0;
    for(i=0;i<FROST_PST_BYTES;++i)rec[i]=FROST_FILE_AT(addr)[i];
    if(!store_record_to_words(rec,saved_sound.words))return 0;
    store_rec_cp(rec,&saved_sound.cp);
    saved_sound.ctl=store_rec_ctl(rec)&((1u<<FROST_SLOT_COUNT)-1u);
    offset=store_rec_refs(rec);
    for(i=0;i<2;++i){
        unsigned ref=rec[offset+2*i]|(rec[offset+2*i+1]<<8);
        saved_sound.cab[i]=(uint16_t)(ref<FROST_IR_SLOTS?ref+1u:0u);
    }
    return 1;
}

static void refresh_preset_edits(void)
{
    const uint32_t *w=saved_sound.words;
    unsigned i,j,cab=0;
    ctl_sync();
    if(!changed || current_preset>=FROST_PRESETS || recall_pending || preset_client.state ||
       capture_client.state || !editor_editable(&editor) || editor_pending(&editor))return;
    if(saved_sound.preset!=current_preset || saved_sound.epoch!=files_epoch){
        if(!saved_sound_read())return;
    }
    if(!w[0] || editor.pre!=w[2] || cp_groups.local!=saved_sound.cp.local)return;
    if(cp_groups.local)for(i=0;i<4u;++i)if(cp_groups.mask[i]!=saved_sound.cp.mask[i])return;
    for(i=0;i<FROST_SLOT_COUNT;++i){
        unsigned type=editor.types[i];
        const FrostControlEffect *d;
        if(type!=w[FROST_PW_TYPES+i] || editor.order[i]!=w[FROST_PW_ORDER+i])return;
        if(type==FROST_EMPTY)continue;
        if(((ctl_mask^saved_sound.ctl)&(1u<<i)) || editor.desired_enabled[i]!=w[FROST_PW_ENABLED+i])return;
        if(type==FROST_IR){
            if(cab>=2u || ir_file_client.types[i]!=type || ir_cabs[i]!=saved_sound.cab[cab])return;
            ++cab;
        }
        d=frost_control_find(type);
        for(j=0;j<d->count;++j){
            unsigned k=j<3u?FROST_PW_PARAMS+3u*i+j:FROST_PW_IR+(FROST_PARAMETERS-3u)*i+j-3u;
            if(editor.desired[i][j]!=w[k])return;
        }
    }
    changed=0;
    ++generation;
}
void fw_init(void)
{
#ifdef FROST_LCD_SPECTRUM
    fs_stop();lcd_spec.visible=lcd_spec.stop=lcd_spec.pending=lcd_spec.peak=0;
    lcd_spec.frames=lcd_spec.blits=0;
#endif
#ifdef FROST_LEVELS
    frost_levels_init(gp5_ms());
    lcd_clips=0;
#endif
    saved_sound.preset=FROST_PRESETS;
    midi_boot();
#ifdef FROST_FACTORY_PRESETS
    factory_error=factory_checked=0;
#endif
#ifdef FROST_LINE_TEST
    frost_line_control_init(&line_control);
#endif
    globals_load();globals_apply_direct_monitor();globals_apply_bluetooth();setlist_init();global_client_init(&global_client,gp5_ms());globals_apply_backlight();
    settings_menu=settings_pos=0;settings_row=settings_dirty=settings_confirm=para_down=para_long=last_preset_dirty=boot_load_done=0;current_preset=globals.last_preset;
    cp_groups.local=0;{unsigned i;for(i=0;i<4u;++i)cp_groups.mask[i]=0;}
    ab_preset=globals.ab_preset;ctl_mask=recall_ctl_mask=ctl_pending=0;{unsigned i;for(i=0;i<FROST_SLOT_COUNT;++i)ctl_types[i]=FROST_EMPTY;}
#if FROST_SLOT_COUNT>6u
    store_migrate_done=store_migrate_group=0;   /* check the storage upgrade at every start */
#endif
    para_down_ms=last_input_ms=gp5_ms();recall_pending=editor_transport_status=0;
    tuner_client_init(&tuner_client,gp5_ms());foot_down=foot_long=foot_pending=tuner_ref_dirty=tuner_ref_unlocked=0;foot_down_ms=gp5_ms();tuner_home=CHAIN;
    editor_init(&editor,gp5_ms());selected=1;view=start_view();
    parameter=choice=changed=0;pick_category=pick_model=foot_held=0;
    preset_client_init(&preset_client);preset_choice=preset_action=0;
    ram_bank_init();capture_client_init(&capture_client);
    {unsigned i;for(i=0;i<FROST_SLOT_COUNT;++i)ir_cabs[i]=0;}ir_file_client_init(&editor);
    fcm_client_init(&fcm_client,gp5_ms());
    generation=1;draw_generation=0;band=80;last_para=gp5_ms()-50u;foot_raw=foot_state=0;foot_edge_ms=foot_raw_ms=gp5_ms()-50u;popup_kind=0;popup_seen=editor.refusals;popup_until=0;tap_mode=tap_count=tap_pending=0;tap_mark=0;{unsigned k;for(k=0;k<FROST_SLOT_COUNT;++k){tap_beat[k]=0;tap_value[k]=0;tap_phase[k]=0;}}
#ifdef FROST_IR_LINK
    if(!irl.started)irl_start();
#endif
#ifdef FROST_DSP_USAGE
    frost_dsp_usage_init(&dsp_usage,gp5_ms());dsp_usage_dirty=0;dsp_usage_band=16;
#endif
#ifdef FROST_BOOT_SPLASH
    boot_band=boot_complete=boot_waiting=0;boot_mark=0;
#endif
}
void fw_dsp_ready(void){
    midi_init();
#ifdef FROST_DSP_USAGE
frost_dsp_usage_init(&dsp_usage,gp5_ms());dsp_usage_dirty=0;dsp_usage_band=16;
#endif
#ifdef FROST_LINE_TEST
frost_line_control_init(&line_control);
#endif
preset_client_init(&preset_client);capture_client_init(&capture_client);ir_file_client_init(&editor);fcm_client_init(&fcm_client,gp5_ms());global_client_init(&global_client,gp5_ms());tuner_client_init(&tuner_client,gp5_ms());foot_down=0;editor_reconnect(&editor,gp5_ms());view=start_view();parameter=0;boot_load_done=0;++generation;}
/* One coherent editor-state unit drives the platform startup indicator. */
unsigned fw_setting_count(void){return 1;}
unsigned fw_level(void){
#ifdef FROST_LINE_TEST
return globals_level(line_control.level)*midi_volume/127u;
#else
return 0;
#endif
}
/* 32t: off = dim red, on = mint; a tempo block flashes yellow on the beat
 * (TEMPO LIGHT), on a Frost-blue base while TAP mode is open. */
#define FROST_LED_YELLOW GP5_LED(32,26,0)
#define FROST_LED_BLUE GP5_LED(5,20,32)
/* The light of an effect that is on / off, in the colours chosen in FOOTSWITCH -> LED ON / LED OFF. While one of
 * those two values is being changed, the footswitch shows it, whatever the effect is doing. */
static unsigned led_colour(unsigned on)
{
    unsigned long rgb;unsigned k;
    if(view==SETTINGS_VALUE && settings_row==SET_LED_ON)on=1;
    else if(view==SETTINGS_VALUE && settings_row==SET_LED_OFF)on=0;
    if(on && globals.led_on!=FROST_LED_ON_EFFECT)return (unsigned)led_on_rgb[globals.led_on];
    if(!on && globals.led_off!=FROST_LED_OFF_DIM_EFFECT)return (unsigned)led_off_rgb[globals.led_off];
    rgb=frost_screen_rgb[frost_type_category(editor.types[selected])];k=on?32u:4u;   /* the colour of the selected block on the screen */
    return (unsigned)GP5_LED(((rgb>>16)&255u)*k/255u,((rgb>>8)&255u)*k/255u,(rgb&255u)*k/255u);
}
static unsigned loop_light(uint32_t now)
{
    static const uint32_t rgb[7]={0u,GP5_LED(0,10,32),GP5_LED(32,0,0),GP5_LED(32,14,0),GP5_LED(0,32,0),GP5_LED(24,24,24),GP5_LED(18,0,32)};
    if(loop_state==5u && (now/250u)&1u)return GP5_LED(0,0,0);
    return (unsigned)rgb[loop_state];
}
unsigned fw_active(void)
{
    unsigned on=editor.desired_enabled[selected],slot=tap_mode?tap_slot:selected,beat;uint32_t now;
    if(loop_state){now=gp5_ms();if((uint32_t)(now-loop_state_ms)<FROST_LOOP_KEEP_MS)return loop_light(now);loop_state=0;}
    if(globals.footswitch_ctl==FOOT_AB && view==CHAIN && !tap_mode)   /* A/B: LED ON on the lower preset of the pair (A), LED OFF on B or with no pair yet */
        return led_colour(ab_preset<FROST_PRESETS && current_preset<ab_preset);
    if(editor.types[selected]==FROST_EMPTY && !tap_mode && view!=SETTINGS_VALUE && !(foot_uses_ctl(view)))
        return GP5_LED(0,0,0);                                          /* an empty block: no light */
    if(view==STOMP && foot_mode()>=3u)on=on && foot_parameter(selected,editor.types[selected],hold_index(editor.types[selected]))==1;   /* HOLD LATCH/MOMENT: lit while held */
    if(foot_uses_ctl(view)){unsigned i;on=0;
        for(i=0;i<FROST_SLOT_COUNT;++i)if((ctl_mask&(1u<<i)) && editor.types[i]!=FROST_EMPTY && editor.desired_enabled[i])on=1;return led_colour(on);}
    if(!tap_tempo_on())return led_colour(on);                          /* 32u: TAP TEMPO OFF = the usual light */
    if(!globals.tempo_light || !(tap_mode || (on && (view==CHAIN || view==STOMP))))return tap_mode?FROST_LED_BLUE:led_colour(on);
    beat=tap_mode && !tap_count?0u:tap_flash_beat(slot);
    if(!beat)return tap_mode?FROST_LED_BLUE:led_colour(on);
    now=gp5_ms();
    if((uint32_t)(now-tap_phase[slot])%beat<FROST_TAP_FLASH_MS)return FROST_LED_YELLOW;
    return tap_mode?FROST_LED_BLUE:led_colour(on);
}
int fw_take(uint32_t *id,uint32_t *value){(void)id;(void)value;return 0;}
void fw_retry(uint32_t id){(void)id;}
void fw_knob(unsigned knob){
#ifdef FROST_LINE_TEST
frost_line_control_knob(&line_control,knob);
#else
(void)knob;
#endif
}
unsigned fw_editor_ready(void){return !ir_file_client.state && !ir_file_client.recover && !global_client_wanted(&global_client) && !capture_client.state && !preset_client.state && editor.ready && !editor_pending(&editor);}
unsigned fw_editor_interval(void)
{return preset_client.state || capture_client.state || ir_file_client.state || fcm_client.state?0u:20u;}
void fw_editor_transport_status(unsigned status){editor_transport_status=status;}
static void ab_note(unsigned before){if(before<FROST_PRESETS && before!=current_preset)ab_preset=before;}
static void fw_recall_finish(void)
{
    unsigned i;if(!recall_pending){refresh_preset_edits();return;}if(preset_client.state)return;
    if(preset_client.error){
        for(i=0;i<FROST_SLOT_COUNT;++i){ir_cabs[i]=recall_old_cabs[i];ir_file_client.held_cab[i]=64;}
        current_preset=recall_previous;ir_file_client.next_check=0;
    }else {changed=0;ab_note(recall_previous);ctl_mask=recall_ctl_mask;cp_groups=recall_cp_groups;for(i=0;i<FROST_SLOT_COUNT;++i)ctl_types[i]=editor.types[i];}
    recall_pending=0;
    ctl_sync();
    if(view==PRESET_HOME)++generation;
}
/* Volatile RAM bank save (pre-stage-2 path; kept for the IR SOURCE picker's
 * RAM sources and bank export; the PRESETS menu now saves to flash). */
__attribute__((unused)) static int fw_ram_save(unsigned profile)
{
    if(ram_bank.epoch==UINT32_MAX || preset_client.state || !capture_client_start(&capture_client,&editor,profile))return 0;
    preset_client.error=0;return 1;
}
/* Stored presets (preset_store.h): SAVE captures the compact body and writes
 * it to flash; LOAD uploads a stored record through the atomic recall. */
static int capture_client_store(unsigned preset,const uint32_t *words)
{
    unsigned i,b=0;store_ir_refs[0]=store_ir_refs[1]=0xffffu;
    for(i=0;i<FROST_SLOT_COUNT && b<2;++i)if(words[FROST_PW_TYPES+i]==FROST_IR)store_ir_refs[b++]=ir_cabs[i]?(uint16_t)(ir_cabs[i]-1u):0xffffu;
    ctl_sync();store_ctl_mask=ctl_mask;store_cp_groups=cp_groups;
    if(!store_save_preset(preset,words,gp5_ms()))return 0;
    {unsigned before=current_preset;current_preset=preset;ab_note(before);}
    if(globals.last_preset!=preset){globals.last_preset=preset;globals.ab_preset=ab_preset;last_preset_dirty=globals_save(gp5_ms())?0u:1u;}
    else last_preset_dirty=0; /* Explicit SAVE only; no duplicate global write. */
    return 1;
}
/* Next/previous STORED preset from `from` (255 = none yet); 255 if none stored. */
static unsigned preset_step(unsigned from,int dir)
{
    unsigned k,i=from<FROST_PRESETS?from:(dir>0?FROST_PRESETS-1u:0u);
    for(k=0;k<FROST_PRESETS;++k){i=(unsigned)(((int)i+dir+(int)FROST_PRESETS)%(int)FROST_PRESETS);if(store_preset(i))return i;}
    return 255;
}
static int fw_flash_save(unsigned preset)
{
    if(preset>=FROST_PRESETS || ir_file_client.state || preset_client.state || !capture_client_start_compact(&capture_client,&editor,preset))return 0;
    preset_client.error=0;return 1;
}
static uint32_t load_words[FROST_PRESET_COMPACT_WORDS];
/* An empty preset slot loads as a stored all-empty preset: every block EMPTY,
 * identity order, pre count 0, no CTL group. */
static void empty_record(uint8_t *rec)
{
    unsigned i;for(i=0;i<FROST_PST_BYTES;++i)rec[i]=0;
    rec[2]=FROST_PST_VERSION;rec[3]=FROST_PST_VERSION>=2u?FROST_SLOT_COUNT:0;
    for(i=0;i<FROST_SLOT_COUNT;++i){rec[21+i]=(uint8_t)i;rec[32+store_rec_stride(rec)*i]=FROST_EMPTY;}
}
static int fw_flash_load(unsigned preset)
{
    uint8_t rec[FROST_PST_BYTES];uint32_t r=store_preset(preset);unsigned k,retain_ir=0,reuse_ir=0,custom_ir=0,b=0;
    fw_recall_finish();
    if(preset>=FROST_PRESETS || ir_file_client.state || capture_client.state || preset_client.state)return 0;
    if(!r)empty_record(rec);else for(k=0;k<FROST_PST_BYTES;++k)rec[k]=FROST_FILE_AT(r)[k];
    if(!store_record_to_words(rec,load_words))return 0;
    for(k=0;k<FROST_SLOT_COUNT;++k)if(load_words[FROST_PW_TYPES+k]==FROST_IR && b<2u){
        unsigned ref=rec[store_rec_refs(rec)+2*b]|rec[store_rec_refs(rec)+1+2*b]<<8;++b;
        if(ref<FROST_IR_SLOTS){
            uint32_t crc=0,r=store_ir_record(ref,&crc);custom_ir|=1u<<k;
            /* Keep the previous cabinet during the route fade, as compact
             * legacy recall does. Changed cabinets still upload afterward. */
            if(editor.types[k]==FROST_IR)retain_ir|=1u<<k;
            if(r && !ir_file_client.recover && !ir_file_client.error[k] && editor.types[k]==FROST_IR &&
               ir_file_client.types[k]==FROST_IR && ir_cabs[k]==ref+1u &&
               ir_file_client.held_cab[k]==ref+1u && ir_file_client.held_crc[k]==crc)reuse_ir|=1u<<k;
        }
    }
    if(!preset_client_start_quick_assets(&preset_client,&editor,load_words,editor.revision,retain_ir))return 0;
    if(midi_preset==255u)cp_pending=0;
    store_rec_cp(rec,&recall_cp_groups);
    recall_ctl_mask=store_rec_ctl(rec)&((1u<<FROST_SLOT_COUNT)-1u);recall_pending=1;recall_previous=current_preset;for(k=0;k<FROST_SLOT_COUNT;++k)recall_old_cabs[k]=ir_cabs[k];
    {unsigned b=0;for(k=0;k<FROST_SLOT_COUNT;++k){
        unsigned ref=0xffffu;
        if(load_words[FROST_PW_TYPES+k]==FROST_IR && b<2){ref=rec[store_rec_refs(rec)+2*b]|rec[store_rec_refs(rec)+1+2*b]<<8;++b;}
        ir_cabs[k]=ref<FROST_IR_SLOTS?ref+1u:0;
        ir_file_client.types[k]=load_words[FROST_PW_TYPES+k];
        if(!(preset_client.quick && (reuse_ir&(1u<<k)))){
            ir_file_client.held_cab[k]=preset_client.quick && !(custom_ir&(1u<<k))?0u:64u;ir_file_client.held_crc[k]=0;
        }
    }}
    ir_file_client.next_check=0;
    capture_client.error=0;
    if(current_preset!=preset){current_preset=preset;last_preset_dirty=1;}
    return 1;
}
/* Power-cycle memory (beta.11): the preset you land on is the boot preset.
 * A settings write erases controller flash and pauses the IR link, so the
 * cabinet IR drops out while it runs. The write waits until the preset has
 * been kept FROST_LAST_PRESET_HOLD_MS, the editor is idle and, while an IR
 * stream is running, its input has stayed under -40 dBFS for
 * FROST_LAST_PRESET_QUIET_MS. Browsing several presets costs one write. */
#define FROST_LAST_PRESET_HOLD_MS 2000u
#define FROST_LAST_PRESET_QUIET_MS 1500u
#define FROST_LAST_PRESET_RETRY_MS 5000u
#define FROST_LAST_PRESET_QUIET_Q23 83886   /* -40 dBFS of the Q23 IR input */
static uint32_t last_preset_since,last_preset_quiet,last_preset_next;
static unsigned last_preset_seen=255u;
#ifdef FROST_IR_LINK
/* Main loop only. The IRQ owns irl_in: a torn read misjudges one look. */
static unsigned last_preset_loud(void)
{
    uint32_t streams=irl.streams;unsigned j,n;
    if(!irl.started)return 0;
    for(j=0;j<FROST_IRL_STREAMS;++j)if(streams&(1u<<j))
        for(n=0;n<FROST_IRL_BLOCK;++n){
            int32_t v=irl_in[FROST_IRL_W_AUDIO+j*FROST_IRL_BLOCK+n];
            if(v>FROST_LAST_PRESET_QUIET_Q23 || v<-FROST_LAST_PRESET_QUIET_Q23)return 1;
        }
    return 0;
}
#else
static unsigned last_preset_loud(void){return 0;}
#endif
static void last_preset_service(uint32_t now)
{
    unsigned old,old_ab;
    if(last_preset_loud())last_preset_quiet=now;
    if(current_preset!=last_preset_seen){last_preset_seen=current_preset;last_preset_since=now;}
    if(!last_preset_dirty || !boot_load_done || recall_pending || !fw_editor_ready())return;
    if(current_preset>=FROST_PRESETS || (current_preset==globals.last_preset && ab_preset==globals.ab_preset)){last_preset_dirty=0;return;}
    if((uint32_t)(now-last_preset_since)<FROST_LAST_PRESET_HOLD_MS ||
       (uint32_t)(now-last_preset_quiet)<FROST_LAST_PRESET_QUIET_MS ||
       (int32_t)(now-last_preset_next)<0)return;
    old=globals.last_preset;old_ab=globals.ab_preset;globals.last_preset=current_preset;globals.ab_preset=ab_preset;   /* the A/B pair rides along */
    if(globals_save(now))last_preset_dirty=0;
    else {globals.last_preset=old;globals.ab_preset=old_ab;last_preset_next=now+FROST_LAST_PRESET_RETRY_MS;}
}
/* Expression pedal -> WAH position or input volume (firmware/protocol/expression_wire.h):
 * the latest CC 11 value is sent on its own light command, at most one in flight, the
 * newest value replacing older ones (no queue). 255 = nothing pending. The input volume
 * the DSP should have (midi_input_volume) is resent until the DSP has applied it, so a
 * WAH switching on or off moves the volume even while the pedal rests. */
#ifndef FROST_EXPRESSION_MIN_MS
#define FROST_EXPRESSION_MIN_MS 8u
#endif
/* A switched-off WAH's position waits until the pedal has rested this long (or the WAH
 * is switched on), so it does not halve the rate of the volume updates during a swell. */
#define FROST_EXPRESSION_REST_MS 60u
static unsigned expr_want=255u,expr_awaiting,vol_sent=127u,vol_sending;static uint32_t expr_next_ms;
#include "midi_control.h"
/* Setlist selection only commits after the preset/asset clients settle. */
static int setlist_start(unsigned order,unsigned part)
{
    uint32_t p;setlist_refresh();p=setlist_part(order,part);
    if(!p || !fw_editor_ready() || !editor_editable(&editor) || set_pending)return 0;
    if(!store_preset(FROST_FILE_AT(p)[16])){set_error=1;++generation;return 0;}
    if(!fw_flash_load(FROST_FILE_AT(p)[16]))return 0;
    set_prev_order=set_order;set_prev_part=set_part;set_order=order;set_part=part;set_pending=1;set_error=0;++generation;return 1;
}
static void setlist_step(int dir,int song_only)
{
    unsigned o,p;uint32_t song;
    setlist_refresh();o=set_order;p=set_part;
    if(!set_count || set_pending)return;
    if(!set_loaded){(void)setlist_start(o,p);return;}
    if(song_only){if(dir>0){if(o+1u>=set_count)return;++o;}else {if(!o)return;--o;}p=0;}
    else if(dir>0){song=setlist_song(o);if(!song)return;if(p+1u<FROST_FILE_AT(song)[1])++p;else {if(o+1u>=set_count)return;++o;p=0;}}
    else {if(p)--p;else {if(!o)return;--o;song=setlist_song(o);if(!song)return;p=FROST_FILE_AT(song)[1]-1u;}}
    (void)setlist_start(o,p);
}
/* "NN NAME" or "NN ----" (uppercase; characters the font lacks become '*'). */
static void preset_label(unsigned i,char out[24])
{
    char name[17];unsigned k,n=0;
    out[n++]=(char)('0'+(i+1)/10);out[n++]=(char)('0'+(i+1)%10);out[n++]=' ';
    store_preset_name(i,name);
    if(!store_preset(i)){out[n++]='-';out[n++]='-';out[n++]='-';out[n++]='-';}
    for(k=0;name[k] && n<22u;++k){
        char ch=name[k];if(ch>='a' && ch<='z')ch=(char)(ch-'a'+'A');
        if(!((ch>='A' && ch<='Z') || (ch>='0' && ch<='9') || ch==' ' || ch=='-' || ch=='.' || ch=='/' || ch==':' || ch=='+'))ch='*';
        out[n++]=ch;
    }
    out[n]=0;
}
__attribute__((unused)) static int fw_preset_start(unsigned profile)
{
    if(capture_client.state || !preset_client_start(&preset_client,&editor,profile))return 0;
    capture_client.error=0;return 1;
}
unsigned fw_editor_request(uint8_t *p)
{
    midi_service();
    unsigned old=preset_client.state,saving=capture_client.state;
    unsigned n;
    fw_recall_finish();
    if(!saving && !old && !fcm_client.state && !global_client.state && !tuner_client.awaiting){
        n=ir_file_next(&editor,p,gp5_ms());
        if(n){ir_file_client.awaiting=1;return n;}
        if(ir_file_client.state)return 0;
    }
    /* The expression pedal next: a WAH sweep or volume swell must follow the foot (one light
     * command). A changed global bypass goes first (global_client_due). */
    if(!saving && !old && !fcm_client.state && !global_client.state && !tuner_client.awaiting &&
       midi_bypass==((global_client.dsp_mode&FROST_GLOBAL_BYPASS)!=0) && (int32_t)(gp5_ms()-expr_next_ms)>=0){
        unsigned kind=0,v=midi_input_volume();   /* the volume first: it is the pedal's job while no WAH is on */
        if(v!=vol_sent){kind=2;vol_sending=v;}
        else if((v=expr_want)!=255u && (midi_wah_exp(1) || (int32_t)(gp5_ms()-midi_expression_ms)>=(int32_t)FROST_EXPRESSION_REST_MS)){kind=1;expr_want=255u;}
        if(kind){
            p[0]=0x52;p[1]=0x7f;p[2]=FROST_EXPRESSION_REQUEST_BYTES;p[3]=0;frost_wire_put32(p+4,kind);frost_wire_put32(p+8,v);
            expr_awaiting=kind;expr_next_ms=gp5_ms()+FROST_EXPRESSION_MIN_MS;
            return FROST_EXPRESSION_REQUEST_BYTES;
        }
    }
    /* The tuner first (while open, or until the DSP has stopped it). */
    if(!saving && !old && !fcm_client.state && !global_client.state && (view==TUNER || tuner_client.dsp_active || !tuner_client.known) &&
       tuner_client_due(&tuner_client,gp5_ms())){
        tuner_client.want=view==TUNER;
        n=tuner_client_next(&tuner_client,&editor,p,gp5_ms());
        if(n){tuner_client.awaiting=1;return n;}
    }
    /* Global audio settings first, then AMP model sync, only while nothing else is in flight. */
    if(!saving && !old && !fcm_client.state && global_client_due(&global_client,&editor,gp5_ms())){
        n=global_client_next(&global_client,&editor,p,gp5_ms());
        if(n){global_client.awaiting=1;return n;}
    }
    if(!saving && !old && fcm_client_due(&fcm_client,&editor,gp5_ms())){
        n=fcm_client_next(&fcm_client,&editor,p,gp5_ms());
        if(n){fcm_client.awaiting=1;return n;}
    }
    n=saving?capture_client_next(&capture_client,&editor,p,gp5_ms()):preset_client_next(&preset_client,&editor,p,gp5_ms());
    if(saving && !capture_client.state && !capture_client.error)changed=editor.revision!=capture_client.revision;
    if(old && !preset_client.state && !preset_client.error)changed=editor.revision!=preset_client.revision+1u;
    if(old && !preset_client.state && recall_pending)fw_recall_finish();
    if(old!=preset_client.state || saving!=capture_client.state)++generation;return n;
}
unsigned fw_bank_read(const uint8_t *request,unsigned bytes,uint8_t *reply)
{return bank_read_command(request,bytes,reply);}
/* GLOBAL SETTINGS > AUDIO > INSTRUMENT: the INSTR a newly added effect starts with. Picking an effect for a
 * block (here or from the website, 7E 17) arms new_effect; once the pedal's chain shows that effect there, INSTR
 * (a guitar model's trailing switch, engine/library.h) is set to BASS when INSTRUMENT is BASS. Effects already in
 * the chain or in presets keep their own INSTR. */
static unsigned new_effect_slot,new_effect_type;
static void arm_new_effect(unsigned slot,unsigned type){new_effect_slot=globals.bass_input && type<FROST_EFFECTS?slot+1u:0u;new_effect_type=type;}
#include "live_host.h"
#include "remote_host.h"
#include "remote8.h"
#ifdef FROST_LEVELS
/* Masks refer to physical slots, not their positions on screen. Do not reuse
 * an old block peak after a recall, a route edit or a bypass transition. */
static unsigned frost_clip_context(void)
{
    static uint32_t last_revision;
    static unsigned last_key;
    unsigned ready=editor.ready && !recall_pending && !preset_client.state &&
                   !ir_file_client.state && !ir_file_client.recover;
    unsigned active=ready && !midi_bypass && !tuner_client.dsp_active && view!=TUNER;
    unsigned key=(current_preset<<3)|(globals.cab_override<<2)|(active<<1)|ready;
    if(last_revision!=editor.revision || last_key!=key){
        frost_clips_reset();last_revision=editor.revision;last_key=key;
    }
    return (active<<1)|ready;
}
/* Both the LCD and the remote use this physical-slot mask. No DSP changes,
 * and no additional timer or decay separate from the 900 ms peak hold. */
static unsigned frost_visible_clips(unsigned state,uint32_t now)
{
    unsigned i,mask=levels.clip_mask;
    if(!mask || !(state&2u) || !levels.valid || !levels.clip_valid ||
       now-levels.received>=250u)return 0;
    for(i=0;i<FROST_SLOT_COUNT;++i){
        unsigned type=editor.types[i];
        if(type==FROST_EMPTY || !editor.desired_enabled[i] || (type==FROST_IR && globals.cab_override))
            mask&=~(1u<<i);
    }
    return mask&((1u<<FROST_SLOT_COUNT)-1u);
}
static unsigned frost_level_reply(uint8_t *reply,unsigned max,unsigned extended)
{
    unsigned i,ctl=0,clip=0,state;
    uint32_t now;
    if(max<(extended?18u:8u))return 0;
    reply[0]=126;reply[1]=28;reply[2]=1;reply[3]=extended?2:1;reply[4]=16;
    reply[5]=(uint8_t)levels.valid;
    reply[6]=(uint8_t)levels.code[0];reply[7]=(uint8_t)levels.code[1];
    if(!extended)return 8;
    now=gp5_ms();
    if(now-levels.received>=250u)reply[5]=reply[6]=reply[7]=0;
    state=frost_clip_context();
    clip=frost_visible_clips(state,now);
    if(state&1u){
        reply[5]|=2u;
        if((state&2u) && (reply[5]&1u) && levels.clip_valid)reply[5]|=4u;
        for(i=0;i<FROST_SLOT_COUNT;++i){
            unsigned type=editor.types[i],bit=1u<<i;
            if(type==FROST_EMPTY)continue;
            if(ctl_types[i]==type)ctl|=ctl_mask&bit;
        }
    }
    reply[8]=(uint8_t)ctl;reply[9]=(uint8_t)(ctl>>8);
    reply[10]=(uint8_t)clip;reply[11]=(uint8_t)(clip>>8);
    reply[12]=(uint8_t)current_preset;frost_wire_put32(reply+13,editor.revision);reply[17]=0;
    return 18;
}
#endif
unsigned fw_files_host(const uint8_t *request,unsigned bytes,uint8_t *reply,unsigned max)
{
#if FROST_SLOT_COUNT == 9u
#ifdef R15_DUAL_BT
    if(bytes==3 && request[0]==126 && request[1]==63 && request[2]==16) {
        extern unsigned r151_access_status(uint8_t *,unsigned);
        return r151_access_status(reply,max);
    }
    if(bytes==3 && request[0]==126 && request[1]==63 && request[2]==15) {
        extern unsigned r15_radio_status(uint8_t *,unsigned);
        return r15_radio_status(reply,max);
    }
#endif
    if(bytes==2 && request[0]==126 && request[1]==54)refresh_preset_edits();
    if(bytes>=2 && request[0]==126 && request[1]>=54 && request[1]<=62)return r8_host(request,bytes,reply,max);
#endif
    if(bytes>=2 && request[0]==126 && request[1]>=48 && request[1]<=53)return rem_host(request,bytes,reply,max);
    if(bytes==2u && request[0]==0x7e && request[1]==0x1e){
        static const char identity[]="FROST_FW:" FROST_VERSION;unsigned i;
        if(max<3u+sizeof identity)return 0;
        reply[0]=0x7e;reply[1]=0x1e;reply[2]=1;
        for(i=0;i<sizeof identity;++i)reply[3+i]=(uint8_t)identity[i];return 3u+sizeof identity;
    }
#ifdef FROST_LEVELS
#ifdef FROST_LCD_SPECTRUM
    if(bytes==3u && request[0]==126u && request[1]==28u && request[2]==6u)
        return frost_lcd_status(reply,max);
    /* R17: 7E 1C 05 [channel]. A short lease, never a change to REC. */
    if((bytes==3u || bytes==4u) && request[0]==126u && request[1]==28u && request[2]==5u &&
       (bytes==3u || request[3]<=1u))
        return frost_spec_reply(reply,max,gp5_ms(),globals.usb_rec,bytes==3u?0u:request[3]);
#endif
    /* Mode 3 keeps the 8-byte Remote 0.9 meter response. Mode 4 adds CTL
     * and clip masks, preset and revision. Neither mode writes the editor. */
    if(bytes==3u && request[0]==126u && request[1]==28u && (request[2]==3u || request[2]==4u))
        return frost_level_reply(reply,max,request[2]==4u);
#endif
    /* Website recall uses the same mailbox as MIDI PC; no flash writes. */
    if(bytes>=2u && request[0]==0x7e && (request[1]==0x1c || request[1]==0x1d) && max>=10u){
        reply[0]=0x7e;reply[1]=request[1];reply[2]=0;
        if(request[1]==0x1d && bytes==3u){reply[2]=(uint8_t)midi_load(request[2]);return 3;}
        /* Remote 0.6: keep the old 10-byte reply for web and older apps.
         * 1 adds revision and effect count, 2 also requests the flash name. */
        if(request[1]==0x1c && (bytes==2u || (bytes==3u && (request[2]==1u || request[2]==2u)))){
            unsigned ext=bytes==3u?request[2]:0u;
            if(max<(ext==2u?31u:ext?15u:10u))return 3;
            reply[2]=1;reply[3]=(uint8_t)current_preset;reply[4]=(uint8_t)midi_preset;
            reply[5]=(uint8_t)(preset_client.state || ir_file_client.state || ir_file_client.recover);
            reply[6]=(uint8_t)preset_client.error;reply[7]=(uint8_t)midi_bypass;reply[8]=(uint8_t)midi_volume;reply[9]=(uint8_t)fw_editor_ready();
            if(!ext)return 10;
            if(recall_pending)reply[5]=1;
            frost_wire_put32(reply+10,editor.revision);reply[14]=FROST_EFFECTS;
            if(ext==1u)return 15;
            {char name[17]={0};unsigned i;
             if(!reply[5] && reply[9] && current_preset<FROST_PRESETS)store_preset_name(current_preset,name);
             for(i=0;i<16u;++i)reply[15+i]=(uint8_t)name[i];}
            return 31;
        }
        return 3;
    }
    if(bytes==2u && request[0]==0x7e && request[1]==0x1b && max>=8u){
        setlist_refresh();reply[0]=0x7e;reply[1]=0x1b;reply[2]=1;reply[3]=1;
        reply[4]=(uint8_t)set_count;reply[5]=(uint8_t)set_order;reply[6]=(uint8_t)set_part;reply[7]=(uint8_t)set_pending;return 8;
    }
    /* 32p: 7E 1F o0..o5 reorders the live chain (order[position] = slot), the
     * (o0..o(N-1), N = FROST_SLOT_COUNT) same editor route change as POSITION on the pedal; settings stay with
     * their blocks. -> 7E 1F ok */
    if(bytes==2u+FROST_SLOT_COUNT && request[0]==0x7e && request[1]==0x1f && max>=3u){
        uint8_t types[FROST_SLOT_COUNT],order[FROST_SLOT_COUNT];unsigned i,mask=0,ok=0;
        for(i=0;i<FROST_SLOT_COUNT;++i){order[i]=request[2+i];types[i]=editor.types[i];if(order[i]<FROST_SLOT_COUNT)mask|=1u<<order[i];}
        if(mask==(1u<<FROST_SLOT_COUNT)-1u && editor_editable(&editor) && !ir_file_client.state && !preset_client.state && !capture_client.state){
            ok=(unsigned)editor_queue_route(&editor,types,order,editor.pre);if(ok){changed=1;++generation;}
        }
        reply[0]=0x7e;reply[1]=0x1f;reply[2]=(uint8_t)ok;return 3;
    }
    /* 7E 23 reads the live preset's CTL group (bit i = slot i, the pedal's CTL row) -> 7E 23 1 lo hi;
     * 7E 23 lo hi sets the whole group like the CTL row (empty slots dropped; SAVE stores it) -> 7E 23 ok. */
    if((bytes==2u || bytes==4u) && request[0]==0x7e && request[1]==0x23 && max>=5u){
        unsigned i,ok=0,mask;
        reply[0]=0x7e;reply[1]=0x23;
        if(bytes==2u){ctl_sync();reply[2]=1;reply[3]=(uint8_t)ctl_mask;reply[4]=(uint8_t)(ctl_mask>>8);return 5;}
        if(editor.ready && editor_editable(&editor) && !preset_client.state && !recall_pending){
            ctl_sync();mask=(request[2]|(unsigned)request[3]<<8)&((1u<<FROST_SLOT_COUNT)-1u);
            for(i=0;i<FROST_SLOT_COUNT;++i)if(editor.types[i]==FROST_EMPTY)mask&=~(1u<<i);
            if(mask!=ctl_mask){ctl_mask=mask;changed=1;}
            ++generation;ok=1;
        }
        reply[2]=(uint8_t)ok;return 3;
    }
    /* 32p: 7E 20 n [name 1..16] saves the live sound as preset n (the pedal's
     * PRESETS -> SAVE), optionally renamed. -> 7E 20 ok.
     * 7E 20 alone: save status -> 7E 20 1 busy error current_preset reason retries
     * (32q: reason 2 busy, 3 revision, 4 checksum, 5 storage, 1 other). */
    if(bytes>=2u && request[0]==0x7e && request[1]==0x20 && max>=8u){
        reply[0]=0x7e;reply[1]=0x20;
        if(bytes==2u){reply[2]=1;reply[3]=(uint8_t)(capture_client.state!=0);reply[4]=(uint8_t)capture_client.error;reply[5]=(uint8_t)current_preset;
            reply[6]=(uint8_t)capture_client.reason;reply[7]=(uint8_t)capture_client.retries;return 8;}
        reply[2]=0;
        if(bytes<=19u && request[2]<FROST_PRESETS && !capture_client.state){
            unsigned i,k=0;char label[17];
            for(i=3;i<bytes;++i){unsigned c=request[i];label[k++]=(char)(c>=32u && c<127u?c:'?');}
            label[k]=0;
            for(i=0;i<17u;++i)store_save_label[i]=label[i];
            if(fw_flash_save(request[2])){capture_client.error=0;reply[2]=1;++generation;}
            else store_save_label[0]=0;
        }
        return 3;
    }
    /* 7E 22 i [w] reads the MIDI log (midi_control.h) from entry i (0 = oldest kept), up to 8 entries; w = 1:
     * the copy kept when the website connected (what came before it). -> 7E 22 1 total(u32) clock(u32) kept first n w
     * sysex(u32) copied_at(u32, ms; 0 = no copy yet), then n x (ms u32, packet 4). Read-only. */
    if((bytes==3u || bytes==4u) && request[0]==0x7e && request[1]==0x22 && max>=23u){
        unsigned w=bytes==4u && request[3]==1u,first=request[2],n,k,o=23;
        uint32_t total=w?midi_before_total:midi_log_total,oldest;
        const FrostMidiLog *log=w?midi_before:midi_log;
        unsigned kept=w?midi_before_kept:total<FROST_MIDI_LOG?(unsigned)total:FROST_MIDI_LOG;
        oldest=total-kept;
        n=first<kept?kept-first:0u;if(n>8u)n=8u;if(o+8u*n>max)n=(max-o)/8u;
        reply[0]=0x7e;reply[1]=0x22;reply[2]=1;
        for(k=0;k<4u;++k){reply[3+k]=(uint8_t)(total>>(8u*k));reply[7+k]=(uint8_t)(midi_log_clock>>(8u*k));
            reply[15+k]=(uint8_t)(midi_log_sysex>>(8u*k));reply[19+k]=(uint8_t)(midi_before_at>>(8u*k));}
        reply[11]=(uint8_t)kept;reply[12]=(uint8_t)first;reply[13]=(uint8_t)n;reply[14]=(uint8_t)w;
        for(k=0;k<n;++k){const FrostMidiLog *e=&log[(oldest+first+k)%FROST_MIDI_LOG];unsigned b;
            for(b=0;b<4u;++b)reply[o+b]=(uint8_t)(e->ms>>(8u*b));
            for(b=0;b<4u;++b)reply[o+4u+b]=e->p[b];o+=8u;}
        return o;
    }
    {unsigned n=live_host(request,bytes,reply,max);if(n)return n;}   /* 7E 14..18: live editing (website) */
#ifdef FROST_IR_LINK
    if(bytes==2 && request[0]==0x7e && request[1]==0x13)return irl_host_status(reply,max);   /* read-only */
#endif
    {unsigned n=frost_files_host(request,bytes,reply,max);if(n)++generation;return n;}
}
/* The JOIN picked on the pedal (join_slot = slot + 1): once the route is in, DRY and WET go from their 50 / 50 to 100.
 * Anything else in that block by then (a refused route, another preset) drops it, untouched. */
static unsigned instr_index(unsigned type)
{
    const FrostControlEffect *e=frost_control_find(type);unsigned p;
    if(!e)return FROST_PARAMETERS;
    for(p=0;p<e->count;++p){const char *s=e->p[p].name;if(s[0]=='I' && s[1]=='N' && s[2]=='S' && s[3]=='T' && s[4]=='R' && !s[5])return p;}
    return FROST_PARAMETERS;
}
static void instrument_default(void)
{
    unsigned s=new_effect_slot-1u,p;
    if(!new_effect_slot)return;
    if(!editor_editable(&editor))return;   /* also while the route is on its way: the chain read after it settles */
    if(editor.types[s]!=new_effect_type){new_effect_slot=0;return;}   /* the route was refused or replaced */
    if((p=instr_index(new_effect_type))<FROST_PARAMETERS &&
       editor_integer(&editor,s,p)!=1 && !editor_queue_parameter(&editor,s,p,1))return;   /* refused now: try at the next reply */
    new_effect_slot=0;
}
static unsigned join_slot;
static void join_levels(void)
{
    unsigned s=join_slot-1u;const uint32_t half=editor_bits(50.0f);
    if(!join_slot || !editor_editable(&editor))return;
    if(editor.types[s]==FROST_RAINSEL && editor.current[s][0]==half && editor.current[s][1]==half &&
       chain_split_open(editor.types,editor.order,FROST_SLOT_COUNT,s) &&
       !(editor_queue_parameter(&editor,s,0,100) && editor_queue_parameter(&editor,s,1,100)))return;
    join_slot=0;
}
int fw_editor_reply(const uint8_t *p,unsigned n)
{
    unsigned old_type=editor.types[selected],had_snapshot=editor.initialized,quick=preset_client.quick;uint32_t old_revision=editor.revision;
    int result;
    if(ir_file_client.awaiting){result=ir_file_reply(&editor,p,n);++generation;return result;}
    if(expr_awaiting){
        /* A lost or refused WAH position is not resent: the pedal's next move sends a newer
         * one. The input volume counts as sent only once applied (else it is retried). */
        int ok=p && n>=FROST_EXPRESSION_REPLY_BYTES && p[0]==0x52 && p[1]==0x7f;
        if(ok && expr_awaiting==2u && frost_wire_get32(p+4)==FROST_SLOT_APPLIED)vol_sent=vol_sending;
        expr_awaiting=0;return ok;
    }
    if(tuner_client.awaiting){result=tuner_client_reply(&tuner_client,p,n,globals.tuner_ref);if(result || view==TUNER)++generation;return result;}
    if(global_client.awaiting){result=global_client_reply(&global_client,p,n,gp5_ms());++generation;return result;}
    if(fcm_client.awaiting){result=fcm_client_reply(&fcm_client,&editor,p,n,gp5_ms());++generation;return result;}
    if(preset_client.state==PRESET_QUICK_PROBE && editor_transport_status==0x14u){
        /* An explicit old-firmware ACK means this endpoint is unsupported.
         * A timeout alone must not disable fast recall for this whole boot. */
        preset_client.quick_known=2;preset_client.quick=0;preset_client.state=PRESET_DISCOVER;
        preset_client.pending=preset_client.awaiting=0;
    }
    result=capture_client.state?capture_client_reply(&capture_client,&editor,p,n,gp5_ms()):preset_client_reply(&preset_client,&editor,p,n,gp5_ms());
    if(quick && !preset_client.quick){unsigned i;for(i=0;i<FROST_SLOT_COUNT;++i)ir_file_client.held_cab[i]=64;ir_file_client.next_check=0;}
    if(had_snapshot && editor.ready && (view==PARAMETERS || view==VALUE) && old_type!=editor.types[selected]){view=PARAMETERS;parameter=0;param_head=0;}
    if(had_snapshot && editor.ready && editor.revision!=old_revision)changed=1;
    join_levels();instrument_default();
    /* Commit a quick recall before the display or phone sees the new revision. */
    if(recall_pending && !preset_client.state)fw_recall_finish();
    else if(editor.revision!=old_revision)refresh_preset_edits();
    ++generation;return result;
}
static void settings_leave(void);static void settings_up(void);
/* Footswitch outside the home screens and tuner: one level back, like the
 * BACK rows. A parameter value is already applied while turning; a pending
 * TYPE/POSITION/CAB/REMOVE/CTL choice or a confirmation is cancelled. Leaving
 * Global settings saves them, as its BACK row does. */
static void foot_back(void)
{
    switch(view){
    case SETTINGS:settings_up();break;
    case SETTINGS_VALUE:case SETTINGS_CONFIRM:view=SETTINGS;settings_confirm=0;factory_stage=0;break;
    case PRESETS:view=presets_from_home?home_view():PARAMETERS;presets_from_home=0;break;
    case VALUE:case TYPE_CATEGORY:view=PARAMETERS;break;
    case TYPE_MODEL:view=TYPE_CATEGORY;break;
    case PRESET_CONFIRM:view=PRESETS;break;
    case PRESET_NAME:view=PRESET_CONFIRM;name_notice=0;break;   /* nothing saved */
    case NAM_LIST:case IR_LIST:view=PARAMETERS;break;
    default:view=home_view();break;                        /* PARAMETERS */
    }
}
static void foot_press(uint32_t now)
{
    unsigned mode,held;
#ifdef FROST_BOOT_SPLASH
    if(!boot_complete)return;
#endif
    if(preset_client.state || capture_client.state || (ir_file_client.state && view!=PRESET_HOME))return;
    last_input_ms=now;
    if(view==TUNER){view=tuner_home;tuner_client.want=0;if(tuner_ref_dirty && globals_save(now))tuner_ref_dirty=0;++generation;return;}
    if(!is_home_view(view)){foot_back();++generation;return;}
    if(tap_mode && tap_slot!=selected){tap_mode=0;++generation;}   /* selection changed */
    if(view==SETLIST_HOME){foot_down=1;foot_long=0;foot_down_ms=now;foot_pending=0;return;}
    mode=view==STOMP?foot_mode():0;foot_held=0;held=mode && mode!=3u;   /* LATCH toggles HOLD on release, whatever the press's length (foot_hold_tick) */
    if(lab_press())return;
    /* Preset name: CTL group. Chain: selected block (or explicit A/B mode). */
    if(foot_uses_ctl(view) || (view==CHAIN && globals.footswitch_ctl==FOOT_AB)){
        ctl_sync();foot_down=1;foot_long=0;foot_down_ms=now;foot_pending=0;ctl_pending=view==CHAIN?FOOT_AB:FOOT_CTL;return;
    }
    if(tap_tempo_on() && !mode && view==STOMP && tap_param(editor.types[selected])>=0){
        foot_down=1;foot_long=0;foot_down_ms=now;foot_pending=0;tap_pending=1;tap_press_ms=now;return;   /* 32v: tap on release, on/off on hold */
    }
    if(is_home_view(view) && !(view!=PRESET_HOME && held)){        /* hold: tuner or back (FOOTSWITCH -> HOLD) */
        foot_down=1;foot_long=0;foot_down_ms=now;foot_pending=0;
        foot_pending=1u+selected;                                     /* toggled on a short release; a hold (tuner or back) cancels it */
        return;
    }
    if(mode==1){if(editor_queue_parameter(&editor,selected,3,1)){foot_held=1+selected;changed=1;++generation;}return;}
    if(mode==2){if(editor_queue_enable(&editor,selected,1)){foot_held=1+selected;changed=1;++generation;}return;}
    if(mode==4){if(freeze_hold(selected,1)){foot_held=1+selected;changed=1;++generation;}return;}
    if(editor_queue_enable(&editor,selected,!editor.desired_enabled[selected])){changed=1;++generation;}
}
/* FOOTSWITCH -> FOOTSW = A/B: a tap goes to the preset loaded before this one, however it was loaded, and the next
 * tap comes back. With none yet (or erased since), the next stored preset. A tap while a preset waits to load
 * cancels it: back to the one playing. */
static unsigned ab_target(void)
{
    if(midi_preset<FROST_PRESETS)return current_preset;
    return ab_preset<FROST_PRESETS && ab_preset!=current_preset && store_preset(ab_preset)?ab_preset:preset_step(current_preset,1);
}
/* FOOTSWITCH -> HOLD = BACK: a footswitch hold on any home screen steps back once in the LIST: the previous
 * song part when LIST is SETLIST (or on the song card), else the previous stored preset. The view stays. At the
 * first part of the setlist, or with nothing stored, the hold does nothing (like a tap at the last part). */
static void foot_hold_back(void)
{
    unsigned from,prev;
    if(view==SETLIST_HOME || (view!=PRESET_HOME && globals.list_mode==LIST_SETLIST)){setlist_step(-1,0);return;}
    from=midi_preset<FROST_PRESETS?midi_preset:current_preset;prev=preset_step(from,-1);
    if(prev!=255u)(void)midi_load(prev);
}
/* Footswitch hold, from fw_draw and again on release (a release can come
 * before the next draw). A hold (tuner or back) drops the pending bypass toggle, so
 * a hold never switches the selected block, not even briefly. */
static void foot_hold_tick(uint32_t now)
{
    if(!foot_down || foot_long)return;
    if(tap_pending){
        if((uint32_t)(now-foot_down_ms)<FROST_TAP_HOLD_MS)return;
        foot_long=1;tap_mark=0;tap_count=0;tap_mode=0;                /* 32v: hold = on/off; ends a tap run */
        if(editor_queue_enable(&editor,selected,!editor.desired_enabled[selected]))changed=1;
        ++generation;return;
    }
    if(!is_home_view(view) || (uint32_t)(now-foot_down_ms)<FROST_LONG_PRESS_MS)return;
    /* FOOT=LATCH on FREEZE or a momentary effect: the footswitch belongs to its HOLD, so a long press is a
     * press like any other (HOLD toggles on release) and never opens the tuner or steps back: the tuner
     * mutes the pedal, and a player keeps the switch down in time with the music (2026-12-16). */
    if(view==STOMP && foot_pending && foot_latch(foot_pending-1u))return;
    foot_long=1;foot_pending=0;
    if(globals.foot_hold)foot_hold_back();
    else {tuner_home=view;view=TUNER;tuner_client.want=1;tuner_client.have=0;tuner_ref_unlocked=0;}++generation;
}
/* A short release commits the pending bypass toggle; release also ends a
 * momentary action started by fw_foot on the same block. */
static void foot_release(void)
{
    unsigned slot;
    if(lab_release())return;
    if(foot_down){
        foot_hold_tick(gp5_ms());
        foot_down=0;
        if(ctl_pending==FOOT_AB){ctl_pending=0;if(!foot_long && view==CHAIN && midi_load(ab_target()))++generation;foot_long=0;return;}
        if(ctl_pending){unsigned i,mask=0,targets=0;ctl_pending=0;
            if(!foot_long && foot_uses_ctl(view) && editor_editable(&editor)){ctl_sync();
                for(i=0;i<FROST_SLOT_COUNT;++i)if(editor.types[i]!=FROST_EMPTY){
                    if(editor.desired_enabled[i])mask|=1u<<i;targets|=ctl_mask&(1u<<i);}
                if(targets && editor_queue_mask(&editor,mask^targets))changed=1;
                ++generation;}
            foot_long=0;return;}
        if(tap_pending){tap_pending=0;if(!foot_long)tap_press(tap_press_ms);foot_long=0;return;}   /* 32v: a short press is a tap */
        if(foot_pending){slot=foot_pending-1u;foot_pending=0;
            if(!foot_long && (view==CHAIN || view==STOMP)){
                if(view==STOMP && foot_latch(slot)){   /* HOLD LATCH: a press of any length toggles HOLD */
                    if(freeze_hold(slot,foot_parameter(slot,editor.types[slot],hold_index(editor.types[slot]))!=1)){changed=1;++generation;}}
                else if(editor_queue_enable(&editor,slot,!editor.desired_enabled[slot])){changed=1;++generation;}}}
        if(!foot_long && view==SETLIST_HOME)setlist_step(1,0);
        foot_long=0;return;
    }
    if(!foot_held)return;
    slot=foot_held-1u;foot_held=0;
    if(editor.types[slot]==FROST_DD3)(void)editor_queue_parameter(&editor,slot,3,0);
    else if(editor.types[slot]==FROST_VB2)(void)editor_queue_enable(&editor,slot,0);
    else if(hold_foot(editor.types[slot]))(void)freeze_hold(slot,0);
    changed=1;++generation;
}
/* Footswitch debounce. The platform reports every raw level change of the
 * switch, contact bounce included. The old filter only spaced presses 35 ms
 * apart, so a bounce on RELEASE (press, hold > 35 ms, release, bounce-press)
 * was a second press: the block toggled twice and went back to its previous
 * state, mostly with fast repeated presses. Now each edge acts at once, then
 * the switch is locked for FROST_FOOT_DEBOUNCE_MS; a level that differs when
 * the lock ends (a very short tap's release) is applied from fw_draw. */
#ifndef FROST_FOOT_DEBOUNCE_MS
#define FROST_FOOT_DEBOUNCE_MS 35u
#endif
static void foot_debounce(uint32_t now)
{
    uint32_t open;
    if(foot_raw==foot_state || (uint32_t)(now-foot_edge_ms)<FROST_FOOT_DEBOUNCE_MS)return;
    open=foot_edge_ms+FROST_FOOT_DEBOUNCE_MS;                   /* a held-back edge counts from when it could act */
    foot_state=foot_raw;foot_edge_ms=(int32_t)(foot_raw_ms-open)>0?foot_raw_ms:open;
    if(foot_state)foot_press(now);else foot_release();
}
void fw_foot(void)
{
    uint32_t now=gp5_ms();
    foot_debounce(now);                                             /* a held-back edge first */
    if(foot_raw && foot_state){foot_state=0;foot_release();}   /* no release reported (host benches) */
    foot_raw=1;foot_raw_ms=now;foot_debounce(now);
}
void fw_foot_release(void){uint32_t now=gp5_ms();foot_debounce(now);foot_raw=0;foot_raw_ms=now;foot_debounce(now);}
static void settings_open(void){view=SETTINGS;settings_select(SM_TOP,0);settings_confirm=0;factory_stage=0;}
/* One level up: a submenu returns to its entry in the parent; the top saves and leaves. */
static void settings_up(void)
{
    unsigned parent=settings_menu==SM_EQ?SM_AUDIO:settings_menu==SM_CP?SM_FOOT:SM_TOP,i,want=settings_menu_entry(settings_menu);
    if(settings_menu==SM_TOP){settings_leave();return;}
    for(i=0;i<settings_count(parent);++i)if(settings_at(parent,i)==want)break;
    settings_select(parent,i);
}
static void settings_leave(void)
{
    if(settings_dirty || last_preset_dirty){globals.last_preset=current_preset;if(globals_save(gp5_ms()))settings_dirty=last_preset_dirty=0;}
    view=home_view();
}
static void settings_press(void)
{
    if(view==SETTINGS){
        unsigned entry=settings_entry();
        if(entry>=SE_AUDIO)settings_select(settings_submenu(entry),0);
        else if(settings_row==SET_BACK)settings_up();
        else if(settings_row==SET_VERSION || settings_row==SET_FIRMWARE){}
        else if(settings_row==SET_RESET || settings_row==SET_FACTORY){view=SETTINGS_CONFIRM;settings_confirm=0;factory_stage=0;}
        else view=SETTINGS_VALUE;
    }else if(view==SETTINGS_VALUE)view=SETTINGS;
    else {                                     /* SETTINGS_CONFIRM: choice 0 = CANCEL */
        if(!settings_confirm){view=SETTINGS;return;}
        if(settings_row==SET_FACTORY && !factory_stage){factory_stage=1;settings_confirm=0;return;}   /* asks twice */
        if(settings_row==SET_FACTORY){globals_factory_erase();current_preset=255;
#ifdef FROST_FACTORY_PRESETS
            factory_error=factory_checked=0;boot_load_done=0;
#endif
        }
        else {unsigned keep=globals.last_preset,factory=globals.factory_state;globals_defaults(&globals);globals.last_preset=keep;globals.factory_state=factory;}
        globals_apply_backlight();globals_apply_direct_monitor();globals_apply_bluetooth();settings_dirty=1;(void)globals_save(gp5_ms());settings_dirty=0;
        view=SETTINGS;settings_confirm=0;factory_stage=0;
    }
}
static void settings_turn(int d)
{
    if(view==SETTINGS){int n=(int)settings_count(settings_menu);settings_select(settings_menu,(unsigned)(((int)settings_pos+d%n+n)%n));return;}
    if(view==SETTINGS_CONFIRM){settings_confirm=(unsigned)(((int)settings_confirm+d%2+2)%2);return;}
    switch(settings_row){
    case SET_EQ_BASS:case SET_EQ_MIDDLE:case SET_EQ_TREBLE:{int v=globals.eq_db[settings_row-SET_EQ_BASS]+d;globals.eq_db[settings_row-SET_EQ_BASS]=v<-12?-12:v>12?12:v;break;}
    case SET_IN_GAIN:{int v=globals.in_gain_db+d;globals.in_gain_db=v<-20?-20:v>20?20:v;break;}
    case SET_OUT_LEVEL:{int v=(int)globals.out_level+d;globals.out_level=(unsigned)(v<0?0:v>100?100:v);break;}
    case SET_OUT_MODE:globals.out_mode=(unsigned)(((int)globals.out_mode+d%3+3)%3);break;
    case SET_CAB:globals.cab_override=(unsigned)(((int)globals.cab_override+d%2+2)%2);break;
    case SET_DIRECT_MONITOR:globals.direct_monitor=(unsigned)(((int)direct_monitor_now()+d%2+2)%2);globals_apply_direct_monitor();break;
    case SET_USB_REC:if(d%2)globals.usb_rec=!globals.usb_rec;break;
    case SET_INSTRUMENT:if(d%2)globals.bass_input=!globals.bass_input;break;   /* sent with the output flags (global_output_flags) */
    case SET_BLUETOOTH:globals.bluetooth=(unsigned)(((int)globals.bluetooth+d%2+2)%2);globals_apply_bluetooth();break;
    case SET_BRIGHT:{int v=(int)globals.brightness+10*d;globals.brightness=(unsigned)(v<0?0:v>100?100:v);globals_apply_backlight();break;}
    case SET_HOME:globals.home=(unsigned)(((int)globals.home+d%HOMES+HOMES)%HOMES);break;
    case SET_CP_USB:
        globals.cp_usb^=(uint8_t)(d%2!=0);cp_pending=0;break;
    case SET_CP_A:case SET_CP_B:case SET_CP_C:case SET_CP_D:{
        unsigned key=settings_row-SET_CP_A;
        int count=(int)FROST_SLOT_COUNT;
        globals.cp_pos[key]=(uint8_t)(1+((int)globals.cp_pos[key]-1+d%count+count)%count);
        cp_pending=0;break;}
    case SET_LANGUAGE:globals.language=(unsigned)(((int)globals.language+d%2+2)%2);break;
    case SET_LIST:if(d%2)globals.list_mode=globals.list_mode==LIST_SETLIST?LIST_PRESETS:LIST_SETLIST;break;
    case SET_HOLD:globals.foot_hold=(unsigned)(((int)globals.foot_hold+d%2+2)%2);break;
    case SET_TAP_NOTE:globals.tap_note=(unsigned)(((int)tap_note_now()+d%3+3)%3);midi_tap_note=255u;break;
    case SET_TEMPO_LIGHT:globals.tempo_light=(unsigned)(((int)globals.tempo_light+d%2+2)%2);break;
    case SET_TAP_TEMPO:globals.tap_tempo=(unsigned)(((int)tap_tempo_on()+d%2+2)%2);midi_tap_tempo=255u;if(!globals.tap_tempo)tap_mode=0;break;
    case SET_FOOTSWITCH:globals.footswitch_ctl=(unsigned)(((int)globals.footswitch_ctl+d%3+3)%3);tap_mode=0;break;
    case SET_TAP_TARGET:globals.tap_target=(unsigned)(((int)tap_target_now()+d%2+2)%2);midi_tap_target=255u;break;
    case SET_LED_ON:globals.led_on=(unsigned)(((int)globals.led_on+d%FROST_LED_ON_CHOICES+FROST_LED_ON_CHOICES)%FROST_LED_ON_CHOICES);break;
    case SET_LED_OFF:globals.led_off=(unsigned)(((int)globals.led_off+d%FROST_LED_OFF_CHOICES+FROST_LED_OFF_CHOICES)%FROST_LED_OFF_CHOICES);break;
    case SET_CHAIN:globals.chain_size=(unsigned)(((int)globals.chain_size+d%3+3)%3);break;
    default:return;
    }
    settings_dirty=1;
}
void fw_para_release(void)
{
    if(!para_down)return;
    para_down=0;
    if(para_long || !is_home_view(view)){para_long=0;return;}
    if(view==PRESET_HOME){chain_head=0;view=list_base==STOMP?STOMP:CHAIN;last_input_ms=gp5_ms();}
    else if(view==SETLIST_HOME)setlist_step(1,1);                              /* the next song */
    else if((view==CHAIN || view==STOMP) && chain_head){   /* the title bar / STOMP's preset screen: the preset list */
        chain_head=0;presets_from_home=1;view=PRESETS;preset_choice=current_preset<FROST_PRESETS?current_preset:0u;}
    else {view=PARAMETERS;parameter=0;param_head=1;}    /* chain and stomp: the block menu, on the effect (a press picks another) */
    ++generation;
}
/* PRESETS -> NAME: the editor opens with the stored name (uppercase, characters the list cannot show as '*'); an
 * empty slot, or a preset that still has its automatic name, opens empty (the automatic name shows dim). */
static void name_open(void)
{
    char auto_name[17];unsigned k;
    store_preset_name(preset_choice,name_text);store_auto_name(preset_choice,auto_name);
    if(same(name_text,auto_name))name_text[0]=0;
    for(k=0;name_text[k];++k){char ch=name_text[k];if(ch>='a' && ch<='z')ch=(char)(ch-'a'+'A');
        if(!((ch>='A' && ch<='Z') || (ch>='0' && ch<='9') || ch==' ' || ch=='-' || ch=='.' || ch=='/' || ch==':' || ch=='+'))ch='*';
        name_text[k]=ch;}
    name_len=k;name_pick=0;name_notice=0;view=PRESET_NAME;
}
/* OK: trailing spaces dropped; an empty name is the automatic one. A stored preset is renamed in place (its sound is
 * not touched) and the list shows it; an empty slot saves the live sound there under the name, as SAVE does. */
static void name_finish(void)
{
    char label[17];unsigned k,n=name_len;
    while(n && name_text[n-1u]==' ')--n;
    for(k=0;k<n;++k)label[k]=name_text[k];label[n]=0;
    if(!n)store_auto_name(preset_choice,label);
    if(store_preset(preset_choice)){
        if(store_rename_preset(preset_choice,label,gp5_ms()))view=PRESETS;
        else name_notice="NOT SAVED - TRY AGAIN";
        return;
    }
    for(k=0;k<17u;++k)store_save_label[k]=label[k];
    if(fw_flash_save(preset_choice))view=home_view();
    else {store_save_label[0]=0;name_notice="NOT SAVED - TRY AGAIN";}
}
static void name_press(void)
{
    name_notice=0;
    if(name_pick==NAME_OK){name_finish();return;}
    if(name_pick==NAME_DEL){if(name_len)name_text[--name_len]=0;return;}
    if(name_pick==NAME_AUTO){store_auto_name(preset_choice,name_text);name_len=length(name_text);name_pick=NAME_OK;return;}   /* one more press saves it */
    if(name_len>=FROST_PST_NAME){name_notice="16 CHARACTERS MAX";return;}
    name_text[name_len++]=name_chars[name_pick];name_text[name_len]=0;
}
/* Picking another effect for the selected block: the list of its category's effects, on the one it has (BACK there
 * goes up to the categories); an empty block starts at the categories. */
static void open_picker(void)
{
    unsigned t=editor.types[selected],i,n;
    pick_category=frost_type_category(t);pick_model=0;   /* back out unchanged: on the effect again */
    if(t==FROST_EMPTY){view=TYPE_CATEGORY;return;}
    n=picker_count(pick_category);for(i=0;i<n;++i)if(picker_type(pick_category,i)==t)pick_model=i;
    view=TYPE_MODEL;
}
void fw_para_push(void)
{
    const FrostControlEffect *e=frost_control_find(editor.types[selected]);
#ifdef FROST_BOOT_SPLASH
    if(!boot_complete)return;
#endif
    uint32_t now=gp5_ms();if(now-last_para<35u)return;last_para=now;last_input_ms=now;
    if(popup_kind){popup_kind=0;++generation;return;}   /* a press closes CHAIN TOO BIG / DSP LIMIT too */
    if(ir_file_client.state || preset_client.state || capture_client.state)return;
    if(view==TUNER){tuner_ref_unlocked=!tuner_ref_unlocked;++generation;return;}
    if(is_home_view(view)){para_down=1;para_long=0;para_down_ms=now;return;}   /* decided on release / after the hold time */
    if(view==SETTINGS || view==SETTINGS_VALUE || view==SETTINGS_CONFIRM){settings_press();++generation;return;}
    if(view==CHAIN){view=PARAMETERS;parameter=0;param_head=1;}
    else if(view==PRESETS){
        if(preset_choice==FROST_PRESETS){view=presets_from_home?home_view():PARAMETERS;presets_from_home=0;}
        else if(preset_choice==PRESET_ROW_SAVE){if(current_preset<FROST_PRESETS && fw_flash_save(current_preset))view=home_view();}
        else {view=PRESET_CONFIRM;preset_action=0;}
    }else if(view==PRESET_CONFIRM){
        if(!preset_action)view=PRESETS;
        else if(preset_action==1){
            if(fw_flash_load(preset_choice)){view=home_view();changed=1;}
        }else if(preset_action==3)name_open();
        else if(fw_flash_save(preset_choice)){view=home_view();}
    }else if(view==PRESET_NAME)name_press();
    else if(view==NAM_LIST || view==IR_LIST){
        unsigned kind=view==IR_LIST;char label[24];list_notice=0;
        if(list_pos+1u==list_total())view=PARAMETERS;                      /* BACK */
        else if(!pick_row(kind,list_pos,label))list_notice="EMPTY SLOT";    /* nothing stored there: refused */
        else{
            if(kind){ir_cabs[selected]=(uint16_t)list_pos;ir_file_client.held_cab[selected]=64;ir_file_client.next_check=0;changed=1;}
            else if(editor_editable(&editor) && editor_queue_parameter(&editor,selected,0,(int)list_pos))changed=1;
            view=PARAMETERS;
        }
    }
    else if(view==TYPE_CATEGORY){
        if(pick_category==FROST_CATEGORIES)view=PARAMETERS;
        else {unsigned i,n=picker_count(pick_category);view=TYPE_MODEL;pick_model=0;
            for(i=0;i<n;++i)if(picker_type(pick_category,i)==editor.types[selected])pick_model=i;}
    }else if(view==TYPE_MODEL){
        if(pick_model==picker_count(pick_category))view=TYPE_CATEGORY;
        else {
            if(editor_editable(&editor) && picker_type(pick_category,pick_model)!=editor.types[selected]){
                uint8_t types[FROST_SLOT_COUNT],order[FROST_SLOT_COUNT];unsigned i;
                for(i=0;i<FROST_SLOT_COUNT;++i){types[i]=editor.types[i];order[i]=editor.order[i];}
                types[selected]=(uint8_t)picker_type(pick_category,pick_model);
                if(editor_queue_route(&editor,types,order,editor.pre)){
                    changed=1;
                    arm_new_effect(selected,types[selected]);
                    /* a RAINSEL after an open SPLIT joins the two paths: DRY and WET start at 100, so both keep SPLIT's levels */
                    join_slot=types[selected]==FROST_RAINSEL && chain_split_open(types,order,FROST_SLOT_COUNT,selected)?selected+1u:0u;
                }
            }
            view=PARAMETERS;
        }
    }
    else if(view==PARAMETERS && param_head){   /* the title bar: pick another effect for this block */
        if(editor_editable(&editor))open_picker();   /* straight into the effects of the block's category */
    }
    else if(view==PARAMETERS){
        unsigned pk=0,kind=row_kind(e,parameter,&pk);
        if(kind==ROW_BACK)view=home_view();
        else if(kind==ROW_TYPE && editor_editable(&editor))open_picker();
        else if(kind==ROW_ACTIVE){if(editor_editable(&editor) && editor_queue_enable(&editor,selected,!editor.desired_enabled[selected]))changed=1;}   /* a press switches the block */
        else if(row_is_ctl(kind)){
            unsigned mask;
            ctl_sync();
            mask=kind==ROW_CTL?ctl_mask:cp_group_mask(kind-ROW_CP_A);
            choice=(mask>>selected)&1u;view=VALUE;
        }
        else if(kind==ROW_CAB)list_open(1u,ir_cabs[selected]<=FROST_IR_SLOTS?ir_cabs[selected]:0u);
        else if(kind==ROW_PARAM && editor.types[selected]==FROST_FCM && pk==0u){if(editor_editable(&editor)){int v=editor_integer(&editor,selected,0);list_open(0u,v<0?0u:(unsigned)v>=FROST_FCM_MODELS?FROST_FCM_MODELS-1u:(unsigned)v);}}
        else if(kind==ROW_PRESETS){view=PRESETS;preset_choice=current_preset<FROST_PRESETS?current_preset:0u;}
        else if(kind==ROW_REMOVE){if(editor_editable(&editor))view=VALUE;}  /* asks first: CONFIRM? */
        else if(editor_editable(&editor)){
            choice=kind==ROW_TYPE?editor.types[selected]:editor_position(selected);view=VALUE;
        }
    }else if(row_is_ctl(row_kind(e,parameter,0))){
        unsigned kind=row_kind(e,parameter,0);
        if(kind==ROW_CTL){ctl_mask=(ctl_mask&~(1u<<selected))|(choice<<selected);changed=1;}
        else cp_group_set(kind-ROW_CP_A,selected,choice);
        view=PARAMETERS;
    }else if(row_kind(e,parameter,0)==ROW_CAB){
        ir_cabs[selected]=(uint16_t)choice;ir_file_client.held_cab[selected]=64;ir_file_client.next_check=0;changed=1;view=PARAMETERS;
    }else{
        unsigned kind=row_kind(e,parameter,0);
        if(editor_editable(&editor) && kind!=ROW_PARAM && kind!=ROW_ACTIVE){
            uint8_t types[FROST_SLOT_COUNT],order[FROST_SLOT_COUNT];unsigned i,pos=editor_position(selected);
            for(i=0;i<FROST_SLOT_COUNT;++i){types[i]=editor.types[i];order[i]=editor.order[i];}
            if(kind==ROW_TYPE)types[selected]=(uint8_t)choice;
            else if(kind==ROW_REMOVE){types[selected]=(uint8_t)FROST_EMPTY;parameter=0;}
            else if(kind==ROW_POSITION){
                if(choice>pos){for(i=pos;i<choice;++i)order[i]=order[i+1];order[choice]=(uint8_t)selected;}
                else {for(i=pos;i>choice;--i)order[i]=order[i-1];order[choice]=(uint8_t)selected;}
            }
            if(editor_queue_route(&editor,types,order,editor.pre))changed=1;
        }
        view=PARAMETERS;
    }
    ++generation;
}
static uint32_t knob_ms;static int knob_dir,knob_run;   /* how fast PARA turns a value (acceleration) */
void fw_para_turn(int detents)
{
    const FrostControlEffect *e=frost_control_find(editor.types[selected]);
#ifdef FROST_BOOT_SPLASH
    if(!boot_complete)return;
#endif
    if(!detents)return;
    last_input_ms=gp5_ms();
    /* 2026-12-08: a turn closes the CHAIN TOO BIG / DSP LIMIT screen and does nothing else (it used to
     * reach the value under it, which the DSP refused again, so the screen kept coming back). */
    if(popup_kind){popup_kind=0;++generation;return;}
    if(view==SETTINGS || view==SETTINGS_VALUE || view==SETTINGS_CONFIRM){settings_turn(detents);++generation;return;}
    if(view==TUNER){int r;if(!tuner_ref_unlocked)return;r=detents>20?450:detents< -20?425:(int)globals.tuner_ref+detents;globals.tuner_ref=(unsigned)(r<425?425:r>450?450:r);tuner_ref_dirty=1;tuner_client_update(&tuner_client,globals.tuner_ref);++generation;return;}
    if(view==SETLIST_HOME && globals.home==HOME_SETLIST){setlist_step(detents>0?1:-1,1);++generation;return;}
    if(view==PRESET_HOME){
        if(!capture_client.state){
            unsigned from=midi_preset<FROST_PRESETS?midi_preset:current_preset;
            unsigned next=preset_step(from,detents>0?1:-1);if(next!=255u)(void)midi_load(next);
        }
        ++generation;return;
    }
    if(view==CHAIN || view==STOMP || view==PRESET_HOME || view==SETLIST_HOME){
        /* the LIST screen (preset or setlist, full screen), then the blocks in chain order, round again: turning past
         * the last block (or back from block 1) shows the LIST screen; turning on from it, the blocks of its home */
        int n=(int)FROST_SLOT_COUNT+1,list=view==PRESET_HOME || view==SETLIST_HOME,pos=list?0:(int)editor_position(selected)+1;
        unsigned only=view==CHAIN || (list && list_base==CHAIN)?chain_only():0u;
        if(!only)only=chain_shown();   /* the hidden empty slots are skipped */
        {int step=detents>0?1:-1,k=detents>0?detents:-detents;k%=n;
              while(k--){do pos=(pos+step+n)%n;while(pos && !((only>>editor.order[pos-1])&1u));}}
        chain_head=0;
        if(!pos){if(!list){list_base=view;view=list_view();}}
        else {if(list)view=list_base==STOMP?STOMP:CHAIN;selected=editor.order[pos-1];}
        ++generation;return;
    }
    else if(ir_file_client.state || preset_client.state || capture_client.state)return;
    else if(view==PRESETS){int count=(int)PRESET_ROWS;preset_choice=preset_row_at((unsigned)(((int)preset_row_pos(preset_choice)+detents%count+count)%count));}
    else if(view==PRESET_CONFIRM)preset_action=(unsigned)(((int)preset_action+detents%4+4)%4);
    else if(view==PRESET_NAME){name_notice=0;name_pick=(unsigned)(((int)name_pick+detents%(int)NAME_ITEMS+(int)NAME_ITEMS)%(int)NAME_ITEMS);}
    else if(view==NAM_LIST || view==IR_LIST){int count=(int)list_total();list_notice=0;list_pos=(unsigned)(((int)list_pos+detents%count+count)%count);}
    else if(view==TYPE_CATEGORY){int count=FROST_CATEGORIES+1;pick_category=(unsigned)(((int)pick_category+detents%count+count)%count);}
    else if(view==TYPE_MODEL){int count=(int)picker_count(pick_category)+1;pick_model=(unsigned)(((int)pick_model+detents%count+count)%count);}
    else if(view==PARAMETERS){   /* the title bar, then the rows, round again */
        int count=(int)row_total(e)+1,pos=param_head?0:(int)parameter+1;pos=(pos+detents%count+count)%count;
        param_head=pos==0;if(pos)parameter=(unsigned)(pos-1);}
    else if(row_kind(e,parameter,0)==ROW_ACTIVE){
        if(editor_queue_enable(&editor,selected,editor.desired_enabled[selected]^(unsigned)(detents%2!=0)))changed=1;
    }
    else if(row_is_ctl(row_kind(e,parameter,0))){choice=(unsigned)(((int)choice+detents%2+2)%2);}
    else if(row_kind(e,parameter,0)==ROW_REMOVE)view=PARAMETERS;          /* turning cancels the removal */
    else if(row_kind(e,parameter,0)==ROW_CAB){choice=(unsigned)(((int)choice+detents%(int)(FROST_IR_SLOTS+1u)+(int)(FROST_IR_SLOTS+1u))%(int)(FROST_IR_SLOTS+1u));}
    else if(editor_editable(&editor)){
        unsigned pk=0,kind=row_kind(e,parameter,&pk);
        if(kind==ROW_PARAM){
            const Parameter *p=&e->p[pk];int64_t cur=editor_integer(&editor,selected,pk),value=cur+(int64_t)detents*p->step;
            /* turned fast (the third turn report or later, each under 90 ms after the one before, same way), a knob with at
             * least 50 steps moves ten steps a detent, landing on round tens: 0 to 100 in about ten detents
             * (2026-12-05). Slow turns still move one step. */
            {uint32_t now=gp5_ms();int dir=detents>0?1:-1,k=detents>0?detents:-detents;
             knob_run=now-knob_ms<90u && dir==knob_dir?knob_run+1:1;knob_ms=now;knob_dir=dir;
             if(knob_run>=3 && (p->maximum-p->minimum)/p->step>=50){
                 int64_t q=10*(int64_t)p->step,f=cur>=0?cur/q:-((-cur+q-1)/q);   /* f: cur rounded down to tens */
                 value=dir>0?(f+k)*q:((f*q==cur?f:f+1)-k)*q;}}
            if(value<p->minimum)value=p->minimum;if(value>p->maximum)value=p->maximum;
            if(editor_queue_parameter(&editor,selected,pk,(int)value))changed=1;
        }else if(kind==ROW_TYPE){
            int index=choice==FROST_EMPTY?FROST_EFFECTS:(int)choice,count=FROST_EFFECTS+1;
            index=(index+detents%count+count)%count;choice=index==FROST_EFFECTS?FROST_EMPTY:(unsigned)index;
        }else{int n=(int)FROST_SLOT_COUNT;choice=(unsigned)(((int)choice+detents%n+n)%n);}   /* POSITION 1..N */
    }
    ++generation;
}
int fw_draw(unsigned knob,int force)
{
    (void)knob;
#ifdef FROST_BOOT_SPLASH
    if(!boot_complete){
        if(boot_band<80){gp5_blit(0,boot_band,160,8,frost_boot_pixels+boot_band*160);boot_band+=8;return 1;}
        if(!boot_waiting){boot_mark=gp5_ms();boot_waiting=1;}
        if(gp5_ms()-boot_mark<1500u)return 1;
        boot_complete=1;force=1;
    }
#endif
    {
        uint32_t now=gp5_ms();
#ifdef FROST_IR_LINK
        irl_poll(now);
#endif
#if FROST_SLOT_COUNT>6u
        if(fw_editor_ready() && store_migrate_tick(now)){++generation;return 1;}   /* six-slot storage upgrade */
#endif
#ifdef FROST_FACTORY_PRESETS
        if(!factory_checked && fw_editor_ready()){
            if(factory_store_tick(now)){++generation;return 1;}
            factory_checked=1;
        }
#endif
        foot_debounce(now);
        if(tap_mode && (int32_t)(now-tap_until)>=0){tap_mode=0;++generation;}
        if(para_down && !para_long && is_home_view(view) && (uint32_t)(now-para_down_ms)>=FROST_LONG_PRESS_MS){para_long=1;settings_open();++generation;}
        foot_hold_tick(now);
        if(view==CHAIN && globals.home!=HOME_CHAIN && !para_down && !foot_down && (uint32_t)(now-last_input_ms)>=FROST_HOME_RETURN_MS && editor_editable(&editor)){view=home_view();++generation;}
        /* The boot preset is written by last_preset_service once playing pauses. */
        {uint32_t old_crc=set_crc,old_addr=set_addr,old_epoch=set_epoch;unsigned old_count=set_count;setlist_refresh();
         if(old_crc!=set_crc || old_count!=set_count || old_addr!=set_addr ||
            (old_epoch==UINT32_MAX)!=(set_epoch==UINT32_MAX))++generation;}
        if(set_pending && !preset_client.state && !ir_file_client.state && editor.ready){
            if(preset_client.error){set_order=set_prev_order;set_part=set_prev_part;set_loaded=0;set_error=1;}
            else if(fw_editor_ready()){set_loaded=1;set_error=0;}
            if(preset_client.error || fw_editor_ready()){set_pending=0;++generation;}
        }
        if(view==SETLIST_HOME && set_count)boot_load_done=1;
        if(view==SETLIST_HOME && !set_loaded && !set_pending && !set_error && set_count && fw_editor_ready())(void)setlist_start(set_order,set_part);
        if(!boot_load_done && fw_editor_ready()){
            boot_load_done=1;
            if(view==SETLIST_HOME && set_count){(void)setlist_start(set_order,set_part);last_preset_dirty=0;}
            else if(globals.last_preset<FROST_PRESETS && store_preset(globals.last_preset) && fw_flash_load(globals.last_preset)){last_preset_dirty=0;++generation;}
#ifdef FROST_EMPTY_BOOT_CHAIN
            /* 2026-11-18 (user): without a saved preset to recall, start with an
             * empty chain (all six slots empty) instead of the built-in demo chain. */
            else{uint8_t types[FROST_SLOT_COUNT],order[FROST_SLOT_COUNT];unsigned i;for(i=0;i<FROST_SLOT_COUNT;++i){types[i]=(uint8_t)FROST_EMPTY;order[i]=(uint8_t)i;}
                if(editor_queue_route(&editor,types,order,editor.pre))++generation;}
#endif
        }
        last_preset_service(now);
    }
#ifdef FROST_DSP_USAGE
    if(frost_dsp_usage_tick(&dsp_usage,gp5_ms()))dsp_usage_dirty=1;
#endif
    popup_tick(gp5_ms());
#ifdef FROST_LCD_SPECTRUM
    const unsigned show_spec=view==PRESET_HOME && !popup_kind && !tap_mode && !loop_shown();
    {
        uint32_t stamp=gp5_ms();
        frost_spec_lcd(stamp,show_spec,globals.usb_rec);
        frost_spec_poll(stamp);
    }
#endif
#ifdef FROST_LEVELS
    {
        unsigned state=frost_clip_context(),mask;
        uint32_t now=gp5_ms();
        frost_levels_tick(now);
        /* A peak can change without moving either meter. Finish an ongoing
         * scan before redrawing so repeated hits cannot starve the footer. */
        if(band>=80 || force || draw_generation!=generation){
            mask=(view==CHAIN || view==PRESET_HOME)?frost_visible_clips(state,now):0;
            if(mask && (loop_shown() || tap_mode || popup_kind || editor_message()))mask=0;
            if(mask!=lcd_clips){lcd_clips=mask;force=1;}
        }
    }
#endif
    if(force || draw_generation!=generation){render();render_popup();draw_generation=generation;band=0;
#ifdef FROST_LCD_SPECTRUM
        frost_lcd_plan(gp5_ms(),show_spec,1);
#endif
#ifdef FROST_LEVELS
        render_levels(0);
#endif
#ifdef FROST_DSP_USAGE
        dsp_usage_dirty=0;dsp_usage_band=16;
#endif
    }
    if(band>=80){
#ifdef FROST_LEVELS
        if(levels.dirty)render_levels(1);
#endif
#ifdef FROST_LCD_SPECTRUM
        if(show_spec){
            frost_lcd_plan(gp5_ms(),1,0);
            if(lcd_spec.pending)return frost_lcd_send();
        }
#endif
#ifdef FROST_DSP_USAGE
        if(view==CHAIN && dsp_usage_dirty){frost_render_dsp_usage();dsp_usage_dirty=0;dsp_usage_band=0;}
        if(view==CHAIN && dsp_usage_band<16){
            gp5_blit(0,dsp_usage_band,160,8,framebuffer+dsp_usage_band*160);
            dsp_usage_band+=8;return dsp_usage_band<16;
        }
#endif
        return 0;
    }
#ifdef FROST_LCD_SPECTRUM
    if(show_spec && lcd_spec.visible && lcd_spec.peak)frost_lcd_stripe(band,8u);
#endif
    gp5_blit(0,band,160,8,framebuffer+band*160);band+=8;return band<80;
}
