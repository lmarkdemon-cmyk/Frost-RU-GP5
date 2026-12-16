static unsigned mz_count;
#define MZ_COUNT_SAMPLE() (++mz_count)
#include "blackpill_host.c"
BP_API unsigned mz_total(void){return mz_count;}
BP_API void mz_zero(void){mz_count=0;}
