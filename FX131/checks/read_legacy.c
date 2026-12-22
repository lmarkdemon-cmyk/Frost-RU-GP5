/* Decode synthetic images in RAM only. Never initialise a device or a store. */
#include "tests/slot_editor_host.c"
API int read_slots(const uint8_t *rec,uint8_t *types,uint8_t *order,float *params)
{
    uint32_t w[FROST_PRESET_COMPACT_WORDS]; unsigned i,j;
    union {uint32_t u;float f;} v;
    if(!store_record_to_words(rec,w))return -1;
    for(i=0;i<FROST_SLOT_COUNT;i++){
        types[i]=(uint8_t)w[FROST_PW_TYPES+i];
        order[i]=(uint8_t)w[FROST_PW_ORDER+i];
        for(j=0;j<FROST_PARAMETERS;j++){
            v.u=w[j<3?FROST_PW_PARAMS+3*i+j:FROST_PW_IR+(FROST_PARAMETERS-3u)*i+j-3];
            params[i*FROST_PARAMETERS+j]=v.f;
        }
    }
    return (int)store_rec_ctl(rec);
}
