/* Host reference for the same default registers and fully wet slot as the
 * ARM execution test. No global state in the actual kernels. */
#include "../engine/bundle.c"
#include <string.h>
#ifdef _WIN32
#define BP_API __declspec(dllexport)
#else
#define BP_API
#endif
static FrostInstance bp_slot;
static FrostDelay bp_delay;
static FrostModulation bp_mod;
BP_API void bp_init(unsigned id)
{
    memset(&bp_delay,0xa5,sizeof bp_delay);
    memset(&bp_mod,0xa5,sizeof bp_mod);
    frost_instance_init_workspace(&bp_slot,id,frost_type_workspace(id)==FROST_WORKSPACE_DELAY?(void *)&bp_delay:(void *)&bp_mod);
    bp_slot.wet=bp_slot.wet_target=1;
}
BP_API void bp_param(unsigned n,float val)
{
    bp_slot.target[n]=bp_slot.current[n]=val;
}
BP_API unsigned bp_run(float *x,unsigned count)
{
    return frost_instance_process(&bp_slot,x,count);
}
BP_API void bp_reset(void){frost_instance_reset_history(&bp_slot);}
BP_API float bp_integral(float x){return bp_curve_at(x,0);}
BP_API float bp_shape(float x){return bp_curve_at(x,1);}
