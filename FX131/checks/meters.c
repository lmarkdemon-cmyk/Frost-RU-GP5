#include "tests/media_audio_host.c"
API unsigned probe_slot_mask(float m,float s,unsigned on,unsigned bypass)
{
    float x[GP5_BLOCK]={0},side[GP5_BLOCK]={0},*old=frost_side;
    unsigned j;
    x[GP5_BLOCK-1]=m;side[GP5_BLOCK-1]=s;
    FROST_IRL->level_collect=0;frost_side=side;frost_side_used=s!=0;
    frost_global_mode=bypass?FROST_GLOBAL_BYPASS:0;
    frost_chain.transition=0;
    for(j=0;j<9;j++){
        frost_chain.slots[j].type=FROST_GAIN;
        frost_chain.slots[j].wet_target=((on>>j)&1u)?1.0f:0.0f;
        frost_slot_peak(j,x,GP5_BLOCK);
    }
    frost_side=old;frost_side_used=0;
    return FROST_IRL->level_collect;
}
API unsigned probe_levels(float dry){
    FROST_IRL->level_dry=dry;
    media_render(.25f,-.50f,0,0,1,65536);
    return ((uint32_t)FROST_IRL->level_in<<16)|FROST_IRL->level_out;
}
