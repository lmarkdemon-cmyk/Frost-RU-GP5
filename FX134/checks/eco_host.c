/* From the directory containing checks/ and Frost/:
 * cc -std=c99 -O2 -ffp-contract=off -I Frost checks/eco_host.c -lm -o eco_host
 * Also run with -DFROST_EDIT_BLOCKS. No hardware or preset files are accessed.
 */
#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "tests/chain_host.c"
#ifdef FROST_NO_TAILS
#error This test requires the real guarded block path with tail dispatch enabled.
#endif

enum { BLOCK=64 };
static unsigned tested, blocks, frame, current_type;
static float input[BLOCK], output[BLOCK];
#define CHECK(cond) do { if(!(cond)){ \
    fprintf(stderr,"eco_host line %d type %u block %u: %s\n",__LINE__,current_type,blocks,#cond); \
    exit(1); } } while(0)

static void tick(int dry, int in_place) {
    unsigned j;
    for(j=0;j<BLOCK;++j,++frame) {
        double angle=6.283185307179586*frame/44100.0;
        input[j]=(float)(0.19*sin(angle*117.0)+0.07*sin(angle*1513.0));
    }
    if(in_place){
        memcpy(output,input,sizeof(input));
        CHECK(chain_process_block(output,output,BLOCK));
    }else CHECK(chain_process_block(input,output,BLOCK));
    ++blocks;
    CHECK(!chain_faults());
    for(j=0;j<BLOCK;++j)CHECK(isfinite(output[j]) && fabsf(output[j])<=16.0f);
    if(dry)CHECK(!memcmp(input,output,sizeof(input)));
}
static void start_one(unsigned type) {
    current_type=type;
    chain_init();
    CHECK(chain_configure(&type,1));
    CHECK(state.slots[0].bypass_policy==FROST_BYPASS_KEEP_HISTORY);
}
static void settled_on(void) {
    unsigned i;
    CHECK(chain_enable(0,1));
    for(i=0;i<80;i++)tick(0,i&1);
    CHECK(!chain_suspended(0) && chain_wet(0)>.9999f);
    CHECK(memcmp(input,output,sizeof(input))!=0);
}
static void sleep_wake(unsigned type) {
    unsigned i,j,asleep=0;
    start_one(type);
    settled_on();
    CHECK(chain_enable(0,0));
    for(i=0;i<44100/BLOCK;i++){
        float previous=chain_wet(0);
        tick(0,i&1);
        CHECK(chain_wet(0)<=previous);
        if(chain_suspended(0)){
            CHECK(previous<=1.0e-4f && !memcmp(input,output,sizeof(input)));
            CHECK(chain_suspended(0)==1 && chain_wet(0)==0.0f);
            asleep=i+1;
            break;
        }
    }
    CHECK(asleep>1);
    /* Real, changing input must not advance internal delay lines, filters
       or envelope followers while the slot is completely dry. */
    unsigned char snapshot[sizeof(state.slots[0].state)];
    memcpy(snapshot,&state.slots[0].state,sizeof(snapshot));
    for(i=0;i<128;i++){
        tick(1,i&1);
        CHECK(!memcmp(snapshot,&state.slots[0].state,sizeof(snapshot)));
        CHECK(chain_suspended(0)==1 && chain_wet(0)==0.0f);
    }
    CHECK(chain_set(0,0,31.0f));
    CHECK(chain_set(0,0,77.0f));
    if(type==FROST_COMPPLUS)CHECK(chain_set(0,4,2.0f));
    else CHECK(chain_set(0,3,2100.0f));
    for(i=0;i<5;i++)tick(1,i&1);
    CHECK(chain_suspended(0)==1 && state.slots[0].target[0]==77.0f);
    CHECK(chain_enable(0,1));
    tick(0,0);
    CHECK(!chain_suspended(0) && chain_wet(0)>.24f && chain_wet(0)<.27f);
    CHECK(fabsf(output[0]-input[0]) < .08f);
    for(j=0;j<chain_parameter_count(type);j++)
        CHECK(state.slots[0].current[j]==state.slots[0].target[j]);
    settled_on();
    /* Reverse repeatedly during the fade. Check the original blend curve
       on every block. This bounds switching jumps without treating intentional
       distortion as a click. */
    for(i=0;i<60;i++){
        unsigned target=(i/3)&1u;
        float expected=chain_wet(0);
        CHECK(chain_enable(0,target));
        CHECK(chain_wet(0)==expected);
        for(j=0;j<BLOCK;j++)expected+=.004525f*((float)target-expected);
        tick(0,i&1);
        CHECK(!chain_suspended(0) && fabsf(chain_wet(0)-expected)<.00001f);
        CHECK(state.slots[0].bypass_policy==FROST_BYPASS_KEEP_HISTORY);
    }
    printf("id=%u sleep block=%u, dry/wake/edits/reversals OK\n",type,asleep);
    ++tested;
}
static void explicit_cut(unsigned type) {
    start_one(type);
    CHECK(chain_bypass_policy(0,FROST_BYPASS_CUT_AND_SUSPEND));
    CHECK(chain_enable(0,1));
    tick(0,0); CHECK(chain_wet(0)==.5f);
    tick(0,0); CHECK(chain_wet(0)==1.0f);
    CHECK(chain_enable(0,0));
    tick(0,0); CHECK(chain_wet(0)==.5f);
    tick(0,0); CHECK(chain_wet(0)==0.0f && chain_suspended(0)==1);
    tick(1,0);
    CHECK(chain_enable(0,1));
    tick(0,0);
    CHECK(chain_wet(0)==.5f && !chain_suspended(0));
}
static void routed_pair(void) {
    unsigned i,types[FROST_SLOTS],order[FROST_SLOTS];
    for(i=0;i<FROST_SLOTS;i++){types[i]=FROST_EMPTY;order[i]=i;}
    types[0]=current_type=FROST_COMPPLUS;
    types[1]=FROST_MZULTRA;
    chain_init();
    CHECK(chain_configure(types,FROST_SLOTS));
    tick(1,1);
    CHECK(chain_suspended(0)==1 && chain_suspended(1)==1);
    settled_on();
    CHECK(chain_suspended(1)==1);
    CHECK(chain_enable(0,0) && chain_enable(1,1));
    for(i=0;i<96;i++)tick(0,i&1);
    CHECK(chain_suspended(0)==1 && !chain_suspended(1));
    order[0]=1;order[1]=0;
    CHECK(chain_route(types,order,1));
    for(i=0;i<16;i++)tick(0,i&1);
    CHECK(!chain_transition() && state.order[0]==1);
    CHECK(chain_suspended(0)==1 && !chain_suspended(1));
    CHECK(chain_enable(1,0));
    for(i=0;i<96;i++)tick(0,0);
    tick(1,1);
    CHECK(chain_suspended(0)==1 && chain_suspended(1)==1);
    /* Sleeping effects cannot suppress the chain's input fault guard. */
    input[BLOCK/2]=NAN;
    CHECK(!chain_process_block(input,output,BLOCK) && chain_faults()==1);
    for(i=0;i<BLOCK;i++)CHECK(output[i]==0.0f);
}
int main(void) {
    const unsigned types[]={FROST_COMPPLUS,FROST_MZECO,FROST_MZHQ,FROST_MZULTRA};
    unsigned i;
    for(i=0;i<sizeof(types)/sizeof(types[0]);i++) {
        sleep_wake(types[i]);explicit_cut(types[i]);
    }
    /* Dyna Comp remains a continuously tracking detector in KEEP mode. */
    start_one(FROST_DYNACOMP);
    for(i=0;i<80;i++)tick(1,i&1);
    CHECK(!chain_suspended(0));
    routed_pair();
    printf("eco_host OK: %u effects, %u blocks, CUT, unchanged neighbor, route, fault guard\n",tested,blocks);
    return 0;
}
