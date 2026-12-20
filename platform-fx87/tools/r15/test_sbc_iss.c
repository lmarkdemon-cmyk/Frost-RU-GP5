/* Andes ISS test. Original BP1048 codec, simulated A2DP callbacks. */
#include <stdio.h>
#include <stdint.h>
#include <stddef.h>
#include <nds32_intrinsic.h>
#include <string.h>
#include "bt_stack_api.h"
#include "r15_a2dp.h"
#include "bt_pcm.h"
#include "sbcenc_api.h"
typedef char check_sdk_a2dp_offset[offsetof(BtStackParams, a2dpFeatures) == 0x2c ? 1 : -1];
static SBCEncoderContext enc;
static BtStackParams stack;
static uint8_t sbc[MAX_SBC_FRAME_LEN];
static int16_t pcm[256];
static int32_t block[64];
static int exercise(unsigned hz, unsigned ch) {
    int32_t n = 0;
    uint32_t bytes = 0;
    unsigned i,j;
    int status = sbc_encoder_initialize(&enc, ch, hz, 16, SBC_ENC_QUALITY_HIGH, &n);
    BTA2dpCallbackFunc send = stack.a2dpFeatures.a2dpAppCallback;
    BT_A2DP_CALLBACK_PARAMS p = {0};
    BtPcmStats mixer;
    R15A2dpStats begin, end;
    unsigned audible = 0;
    printf("SBC enc init=%d n=%d ch=%u hz=%u\n", status, (int)n, ch, hz);
    if (status || n != 128) return 1;
    r15_a2dp_stats(&begin);
    send(BT_STACK_EVENT_A2DP_STREAM_DATA_TYPE,&p);
    send(BT_STACK_EVENT_A2DP_CONNECTED,&p);
    send(BT_STACK_EVENT_A2DP_STREAM_START,NULL);
    r15_a2dp_poll(); bt_pcm_mix64(block);
    for (j=0; j<32; ++j) {
        for(i=0; i<128; ++i) {
            pcm[i*ch] = (i%64 <32) ? -6000:6000;
            if(ch==2) pcm[i*ch+1] = -pcm[i*ch];
        }
        status = sbc_encoder_encode(&enc,pcm,sbc,&bytes);
        if (!j) printf("encode status=%d len=%u header=%02x %02x %02x %02x\n",status,(unsigned)bytes,sbc[0],sbc[1],sbc[2],sbc[3]);
        if (status || !bytes || bytes>MAX_SBC_FRAME_LEN || sbc[0]!=0x9c) return 2;
        p.params.a2dpStreamParams.frameNumber=1;
        p.params.a2dpStreamParams.a2dpStreamData=sbc;
        p.params.a2dpStreamParams.a2dpStreamDataLen=bytes;
        send(BT_STACK_EVENT_A2DP_STREAM_DATA_IND,&p);
        r15_a2dp_poll();
        for(i=0;i<2;++i) {
            unsigned k;
            memset(block,0,sizeof block);
            bt_pcm_mix64(block);
            for (k=0;k<64;++k) {
                int l=(int16_t)block[k], r=(int16_t)((uint32_t)block[k]>>16);
                if ((l>1000 || l < -1000) && (ch==1? l==r: l*r<0)) ++audible;
            }
        }
    }
    bt_pcm_stats(&mixer);
    r15_a2dp_stats(&end);
    printf("decoded=%u errors=%u skipped=%u queued=%u hz=%u audible=%u\n",
            (unsigned)(end.decoded_frames-begin.decoded_frames), (unsigned)(end.decode_errors-begin.decode_errors),
            (unsigned)(end.skipped_bytes-begin.skipped_bytes),(unsigned)mixer.queued,(unsigned)mixer.input_hz,audible);
    send(BT_STACK_EVENT_A2DP_STREAM_SUSPEND,NULL);
    r15_a2dp_poll();
    memset(block,0,sizeof block);
    bt_pcm_mix64(block);
    for(i=0;i<64;++i) if (block[i]) return 3;
    if (end.decoded_frames-begin.decoded_frames != 32 || mixer.input_hz != hz || audible < 2000 ||
        end.decode_errors != begin.decode_errors || end.skipped_bytes != begin.skipped_bytes ||
        end.dropped_packets != begin.dropped_packets) return 4;
    return 0;
}
int main(void) {
    int status = 0;
    __nds32__mtsr(__nds32__mfsr(NDS32_SR_MMU_CTL) | (1u<<23), NDS32_SR_MMU_CTL);
    __nds32__mtsr((__nds32__mfsr(NDS32_SR_PSW)&~6u)|0x70008u,NDS32_SR_PSW);
    __nds32__dsb();
    r15_a2dp_register(&stack.a2dpFeatures);
    status |= exercise(44100,2); status |= exercise(48000,2);
    status |= exercise(44100,1); status |= exercise(48000,1);
    printf("SIM status=%d\n",status);
    return status;
}

