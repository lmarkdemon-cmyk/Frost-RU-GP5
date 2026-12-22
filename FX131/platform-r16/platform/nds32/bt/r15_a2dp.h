#ifndef FROST_R15_A2DP_H
#define FROST_R15_A2DP_H

#include <stdint.h>
#include "bt_a2dp_api.h"

/* Set BT_PROFILE_SUPPORTED_A2DP in supportProfiles and register the features
 * before calling BTStackRunInit. Registration does not operate the radio. */
void r15_a2dp_register(A2dpAppFeatures *features);
/* Main loop, after BTStackRun. Call frequently, also when USB is idle. */
void r15_a2dp_poll(void);
/* Main loop, when disabling Bluetooth or tearing down the stack. */
void r15_a2dp_reset(void);

typedef struct {
    uint32_t connected, streaming, unsupported, queued_bytes, hz;
    uint32_t packets, decoded_frames, dropped_packets, decode_errors, skipped_bytes;
} R15A2dpStats;
void r15_a2dp_stats(R15A2dpStats *out);

#endif
