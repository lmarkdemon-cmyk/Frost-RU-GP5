#define FROST_USB_AUDIO 1
#define FROST_IR_LINK 1
#define FROST_IRL_HOST 1
#define REG(a) 0u
#include "line_host.c"
API void media_render(float l,float r,unsigned frame,unsigned off,unsigned valid,unsigned volume)
{
    int32_t left[64],right[64];unsigned i;FrostIrlState *s=FROST_IRL;
    s->frame_ok=valid;s->rxoff=4;s->usb_direct_off=off;
    frost_irl_host_rx[1+FROST_IRL_W_INFO]=(int32_t)off;
    for(i=0;i<64;++i){left[i]=frost_output_pack(l);right[i]=frost_output_pack(r);
        FROST_MEDIA_PLAY[i]=frame;}
    fw_output_block(left,right,left_buffer+1,right_buffer+1,volume);
}
API unsigned media_recorded(unsigned i){return FROST_MEDIA_RECORD[i];}
API int media_right(unsigned i){return (int32_t)right_buffer[i+1];}

API void media_dma_sentinel(void){for(unsigned i=0;i<FROST_IRL_BYTES/4u;++i)frost_irl_host_tx[i]=(int32_t)0xdeadbeefu;}
API unsigned media_dma_word(unsigned i){return (uint32_t)frost_irl_host_tx[i];}

/* Start immediately with a dry, bypassed route. The real IR exchange still
 * runs inside fw_process, before the output of this block exists. */
API void media_probe_init(unsigned master)
{
    FROST_IRL->block=FROST_IRL_BOOT_BLOCKS-1u;
    frost_ir_bypass=1u;frost_global_mode=FROST_GLOBAL_BYPASS;frost_bypass_mix=1.0f;
    line_output.gain=master;
}
API void media_probe_block(int32_t sample,float gain,unsigned master)
{
    int32_t in[GP5_BLOCK]={0},l[GP5_BLOCK],r[GP5_BLOCK];
    in[31]=sample;frost_in_gain_target=gain;
    fw_process(in,l,r);
    fw_output_block(l,r,left_buffer+1,right_buffer+1,master);
}
API uint32_t media_sent_flags(void){return (uint32_t)FROST_IRL_TX[1+FROST_IRL_W_FLAGS];}
API uint32_t media_sent_versions(void){return (uint32_t)FROST_IRL_TX[1+FROST_IRL_W_VERSIONS];}
API uint32_t media_input_peak(void){return frost_input_meter.peak;}
API float media_output_peak(void){return frost_output_meter.peak;}

/* Deliberately reordered gains on both sides of the pre/post boundary:
 * x -> slot 8 (*4) -> off, empty, IR override -> 0 (*1/4) -> 6 (*2)
 * -> 4 (*1/4). A hot intermediate signal can finish well below 0 dBFS. */
API int media_clip_route(void)
{
    unsigned types[9]={FROST_GAIN,FROST_EMPTY,FROST_GAIN,FROST_IR,FROST_GAIN,
                       FROST_EMPTY,FROST_GAIN,FROST_EMPTY,FROST_GAIN};
    unsigned order[9]={8,2,1,3,0,6,4,5,7},i;
    if(!frost_chain_configure(&frost_chain,types,9))return 0;
    frost_chain.pre_count=4;
    for(i=0;i<9;++i){
        FrostInstance *fx=&frost_chain.slots[i];
        frost_chain.order[i]=order[i];
        if(types[i]==FROST_EMPTY || i==2)continue;
        fx->wet=fx->wet_target=fx->current[FROST_PARAMETERS]=1.0f;
        if(types[i]==FROST_GAIN)fx->target[0]=fx->current[0]=i==8?4.0f:i==6?2.0f:0.25f;
    }
    FROST_IRL->block=FROST_IRL_BOOT_BLOCKS-1u;
    frost_ir_bypass=1;
    return 1;
}
API void media_clip_block(int32_t sample,unsigned bypass)
{
    int32_t in[GP5_BLOCK]={0},l[GP5_BLOCK],r[GP5_BLOCK];
    frost_global_mode=bypass?FROST_GLOBAL_BYPASS:0;
    in[GP5_BLOCK-1]=sample;
    fw_process(in,l,r);
    fw_output_block(l,r,left_buffer+1,right_buffer+1,65536);
}
API uint32_t media_sent_side(void){return (uint32_t)FROST_IRL_TX[1+FROST_IRL_W_SIDE];}
API unsigned media_clip_stereo(float m,float s)
{
    float x[GP5_BLOCK]={0},side[GP5_BLOCK]={0},*old=frost_side;
    x[GP5_BLOCK-1]=m;side[GP5_BLOCK-1]=s;
    FROST_IRL->level_collect=0;frost_side=side;frost_side_used=1;
    frost_slot_peak(8,x,GP5_BLOCK);
    frost_side=old;frost_side_used=0;
    return FROST_IRL->level_collect;
}
