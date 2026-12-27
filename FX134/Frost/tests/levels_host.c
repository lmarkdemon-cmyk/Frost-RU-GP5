#define FROST_SLOT_COUNT 9u
#define FROST_TEST_LEVELS 1
#include "slot_editor_host.c"
API void lv_pair(uint32_t in,uint32_t out)
{
    frost_levels_push((in<<16)|FROST_IRL_LEVEL_MARK|0x301u,(out<<16)|0xfe03u,0x8000fed1u);
}
API void lv_legacy(void){frost_levels_push(0x301u,0xfe03u,0u);}
API void lv_clip(unsigned mask,unsigned chunk)
{
    frost_levels_push((3277u<<16)|FROST_IRL_LEVEL_MARK|0x301u,(16384u<<16)|0xfe03u,
                      FROST_IRL_CLIP_MARK|(mask<<FROST_IRL_CLIP_SHIFT)|(chunk?0x8000fed1u:0u));
}
API void lv_slot(unsigned slot,unsigned type,unsigned on)
{
    editor.types[slot]=(uint8_t)type;editor.desired_enabled[slot]=(uint8_t)on;
}
API void lv_preset(unsigned preset){current_preset=preset;}
API void lv_revision(unsigned revision){editor.revision=revision;}
API void lv_bypass(unsigned yes){midi_bypass=yes;}
API void lv_override(unsigned yes){globals.cab_override=yes;}
API void lv_recall(unsigned yes){recall_pending=yes;}
API unsigned lv_convert(unsigned q){return frost_level_code(q);}
API void lv_reset_time(uint32_t t,uint32_t sequence)
{
    now=t;level_written=sequence;frost_levels_init(now);
}
API void lv_view(unsigned v){view=v;++generation;}
API void lv_layout(unsigned size,unsigned slot){globals.chain_size=size;selected=slot;++generation;}
API unsigned lv_draw_one(void){return (unsigned)fw_draw(0,0);}
API unsigned lv_lcd_mask(void){return lcd_clips;}
API void lv_busy(unsigned busy){editor.busy=busy;++generation;}
API void lv_swap(unsigned i,unsigned j)
{
    uint8_t a=editor.order[i];editor.order[i]=editor.order[j];editor.order[j]=a;
    ++editor.revision;++generation;
}
API unsigned lv_short(unsigned cap)
{
    uint8_t q[3]={126,28,3},r[8]={0};
    return fw_files_host(q,3,r,cap);
}
API unsigned lv_short_ext(unsigned cap)
{
    uint8_t q[3]={126,28,4},r[18]={0};
    return fw_files_host(q,3,r,cap);
}
