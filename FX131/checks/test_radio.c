/* Host integration of the R15 radio, GATT, A2DP and PCM sources.
 * Simulate BP1048 hardware, SDK events and SBC output. No radio or USB I/O. */
#include <assert.h>
#include <stdio.h>
#include <string.h>
#if !defined(R15_RADIO_TEST) || !defined(R15_GATT_TEST) || defined(NDEBUG)
#error Build only as an assertion-enabled host test
#endif
/* bt_platform_interface.h defines pfiOS and pfiBtDdb in the header.
 * Keep a single translation unit for that header, as in the firmware. */
#include "r15_radio.c"
#include "ble_api.h"
#include "sbc_frame_decoder.h"

static BTStackCallbackFunc classic;
static A2dpAppFeatures audio;
static BleCallbackFunc le;
static GATT_SERVER_PROFILE *gatt;
static unsigned failure, now=100, disabled, inits, tick, host, access_calls, busy;
static unsigned disconnects, le_disconnects, sent, adv, decodes, notices;
static BtAccessMode access;
static uint8_t report[53];

uint32_t gp5_ms(void) { return now; }
void gp5_log(const char *fmt,...) { assert(fmt); ++notices; }
void gp5_irq_priority(unsigned line,unsigned prio) { assert((line==18||line==19) && prio==2); }
void gp5_irq_disable(unsigned line) { assert(line==18||line==19); disabled|=1u<<(line-18); }
void Clock_BTDMClkSelect(int v) { assert(v==1); }
void Clock_OSC32KClkSelect(int v) { assert(v==2); }
void Clock_32KClkDivSet(uint32_t v) { assert(v==750); }
void Clock_BBCtrlHOSCInDeepsleep(uint8_t v) { assert(v==0); }
void BLE_Interrupt(void) {}
void BT_Interrupt(void) {}
uint8_t read_id_byte(unsigned n) { return (uint8_t)(n+1); }
void SetRfTxPwrMaxLevel(unsigned char a,unsigned char b) { assert(a && b); }
void Bt_init(void *p) {
    const BtBbParams *b=p;
    uint8_t addr[6]; r15_ble_address(addr);
    assert(b && strcmp((char *)b->localDevName,"Frost Audio")==0);
    assert(memcmp(b->localDevAddr,addr,6));
    ++inits; BtCntClkSet();
}
void SetBtPlatformInterface(PLATFORM_INTERFACE_OS_T *os, PLATFORM_INTERFACE_BT_DDB_T *db) {
    BT_DB_RECORD item={0}, out;
    assert(os && db && db->OpenBtRecord(item.bdAddr));
    for (uint8_t i=1;i<=3;i++) {
        item.bdAddr[0]=i; assert(db->AddBtRecord(&item));
        assert(db->FindBtRecordByIndex(0,&out) && out.bdAddr[0]==i);
    }
    item.bdAddr[0]=1; assert(!db->FindBtRecord(item.bdAddr,&out));
    item.bdAddr[0]=2; assert(db->DeleteBtRecord(item.bdAddr));
    assert(!db->FindBtRecord(item.bdAddr,&out) && db->CloseBtRecord());
}
uint32_t BTStackMemAlloc(uint32_t n,void *p,uint8_t os) {
    assert(n && p && !((uintptr_t)p & 15u) && !os);
    return failure!=0xe4;
}
void SetBtClassOfDevice(uint32_t cod) { assert((cod & COD_AUDIO) && (cod & COD_RENDERING)); }
int32_t BTStackRunInit(BtStackParams *cfg) {
    assert(cfg->supportProfiles & BT_PROFILE_SUPPORTED_A2DP);
    classic=cfg->callback; audio=cfg->a2dpFeatures;
    assert(classic && audio.a2dpAppCallback && audio.a2dpAudioDataFormat==A2DP_AUDIO_DATA_SBC);
    return failure==0xe2 ? -1 : 0;
}
void rw_main(void) { assert(host==tick); ++tick; }
void BTStackRun(void) { ++host; assert(host==tick); }
bool BTSetAccessMode(BtAccessMode mode) {
    ++access_calls;
    if (busy) { --busy; return FALSE; }
    access=mode;
    return TRUE;
}
static unsigned blocked_disconnects;
bool BTDisconnect(void) {
    if (blocked_disconnects) { --blocked_disconnects; return FALSE; }
    ++disconnects; return TRUE;
}
void BleAppCallBackRegister(BleCallbackFunc f) { le=f; }
void SetAdvIntervalParams(uint16_t min,uint16_t max) { assert(min && max>=min); }
void SetGapMode(GAP_MODE m) { assert(m.connectable_mode==UNDIRECTED_CONNECTABLE_MODE); }
void SetAdvertisingData(uint8_t *data,uint32_t bytes) { assert(data && bytes<=31); adv=!!bytes; }
void SetScanResponseData(uint8_t *data,uint32_t bytes) { assert(data && bytes<=31); }
int8_t InitBleStack(BLE_APP_CONTEXT *ctx,GATT_SERVER_PROFILE *p) {
    assert(classic && le && ctx->ble_device_role==PERIPHERAL_DEVICE);
    gatt=p; return failure!=0xe3;
}
void DisableAdvertising(void) { adv=0; }
void BleDisconnect(void) { ++le_disconnects; le(BLE_STACK_DISCONNECTED,NULL); }
int GattServerNotify(uint16_t h,uint8_t *v,uint16_t n) {
    assert(h==9 && n==5 && v[2]==0xb0 && v[3]==86 && v[4]==127);
    ++sent; return sent==1 ? 0x57 : 0;
}
int32_t sbc_frame_decoder_initialize(SBCFrameDecoderContext *c) {
    static int16_t samples[256];
    for (int i=0;i<256;i++) samples[i]=(i&1) ? -1600 : 1600;
    c->pcm=samples; return 0;
}
int32_t sbc_frame_decoder_decode(SBCFrameDecoderContext *c,uint8_t *b,int32_t n) {
    assert(b[0]==0x9c && n==119);
    c->num_channels=2; c->sample_rate=44100; c->pcm_length=128;
    ++decodes; return 0;
}

static uint32_t word(unsigned n) {
    const uint8_t *p=report+8+4*n;
    return p[0] | (uint32_t)p[1]<<8 | (uint32_t)p[2]<<16 | (uint32_t)p[3]<<24;
}
static void status(void) {
    memset(report,0xaa,sizeof report);
    assert(!r15_radio_status(report,51) && report[0]==0xaa);
    assert(r15_radio_status(report,sizeof report)==52 && report[52]==0xaa);
    assert(!memcmp(report,(uint8_t[]){126,63,1,15},4));
}
static void poll_at(unsigned delta) {
    now+=delta; r15_radio_poll(); status();
    assert(tick==host);
}
static void subscribe(void) {
    uint8_t value[]={1,0};
    le(BLE_STACK_CONNECTED,NULL);
    assert(gatt->attr_write(1,10,0,0,value,2)==0);
}
static void music(void) {
    BT_A2DP_CALLBACK_PARAMS p={0};
    BT_STACK_CALLBACK_PARAMS m={0};
    access=0;
    classic(BT_STACK_EVENT_COMMON_ACCESS_MODE,&m);
    audio.a2dpAppCallback(BT_STACK_EVENT_A2DP_CONNECTED,NULL);
    audio.a2dpAppCallback(BT_STACK_EVENT_A2DP_STREAM_DATA_TYPE,&p);
    audio.a2dpAppCallback(BT_STACK_EVENT_A2DP_STREAM_START,NULL);
    poll_at(1);
    assert(access==BtAccessModeNotAccessible && (report[4]&24)==24);
}
static void dual_run(void) {
    BT_STACK_CALLBACK_PARAMS m={0};
    BT_A2DP_CALLBACK_PARAMS p={0};
    uint8_t frame[119]={0x9c,0xbd,53};
    int32_t output[64]={0};
    gp5_bt_start(); assert(inits==1 && le && classic);
    poll_at(1); assert(!access_calls && !adv && report[4]==1);
    le(BLE_STACK_INIT_OK,NULL);
    classic(BT_STACK_EVENT_COMMON_STACK_INITIALIZED,NULL);
    poll_at(1); assert(!adv && !access && report[4]==3);
    gp5_bt_set_enabled(1); busy=1; access_calls=0;
    poll_at(30); assert(adv && access_calls==0);
    m.params.accessMode=0;
    classic(BT_STACK_EVENT_COMMON_ACCESS_MODE,&m);
    poll_at(1); assert(adv && !access && access_calls==1 && report[4]==7);
    poll_at(499); assert(!access && access_calls==1);
    poll_at(1); assert(access==BtAccessModeGeneralAccessible && access_calls==2);
    {
        uint8_t d[28]={0};
        /* Accepted but silently dropped by the SDK during initialization. */
        poll_at(799); assert(access_calls==2);
        poll_at(1); assert(access_calls==3 && awaiting);
        m.params.accessMode=3;
        classic(BT_STACK_EVENT_COMMON_ACCESS_MODE,&m);
        poll_at(850); assert(access_calls==3 && !awaiting);
        assert(r151_access_status(d,sizeof d-1)==0);
        assert(r151_access_status(d,sizeof d)==28);
        assert(d[2]==2 && d[4]==3 && d[5]==3 && !d[6] && d[8]==2 && d[12]==3 && d[16]==1);
        puts("PASS init race: delayed scan-off, queue busy, dropped access request, confirmed scan-on");
    }
    subscribe(); music(); bt_pcm_set_volume(45);
    p.params.a2dpStreamParams.a2dpStreamData=frame;
    p.params.a2dpStreamParams.a2dpStreamDataLen=sizeof frame;
    for (unsigned i=0;i<10;i++) {
        assert(ble_midi_send((uint8_t[]){0xb0,86,127},3,now)==0);
        audio.a2dpAppCallback(BT_STACK_EVENT_A2DP_STREAM_DATA_IND,&p);
        assert(decodes==i);
        poll_at(3);
        assert(decodes==i+1 && sent && report[5]==2 && report[6]==1);
    }
    bt_pcm_mix64(output); status();
    assert(output[63] && report[4]==63 && report[7]==45 && sent==11);
    assert(word(0)==44100 && word(1)==10 && word(2)==10 && !word(3) && !word(4));
    assert(word(5)==1216 && !word(6) && word(7)==850 && !word(8) && !word(9) && word(10)>0);
    le(BLE_STACK_DISCONNECTED,NULL); poll_at(2);
    assert(report[4]==63 && report[5]==1 && !report[6]);
    subscribe(); poll_at(1); assert(report[6]==1);
    audio.a2dpAppCallback(BT_STACK_EVENT_A2DP_DISCONNECTED,NULL);
    poll_at(2); bt_pcm_mix64(output); status();
    assert(access==BtAccessModeGeneralAccessible && report[4]==7 && report[6]==1 && !word(5));
    music();
    blocked_disconnects=1;
    gp5_bt_set_enabled(0); poll_at(1); assert(!disconnects && !blocked_disconnects);
    poll_at(99); assert(!disconnects);
    poll_at(161);
    assert(!access && !adv && report[4]==3 && !report[5] && !report[6]);
    assert(disconnects==1 && le_disconnects==1);
    gp5_bt_set_enabled(1); poll_at(1);
    assert(access==BtAccessModeGeneralAccessible && adv);
    music(); subscribe(); poll_at(1);
    assert(report[4]==31 && report[6]==1 && inits==1);
    m.params.stackMemParams.stackFreeMemSize=1234;
    classic(BT_STACK_EVENT_COMMON_STACK_FREE_MEM_SIZE,&m);
    m.params.stackMemParams.stackFreeMemSize=4321;
    classic(BT_STACK_EVENT_COMMON_STACK_FREE_MEM_SIZE,&m);
    classic(BT_STACK_EVENT_COMMON_STACK_OUT_OF_MEM_ERR,NULL);
    status(); assert(word(8)==1 && word(9)==0xe1 && word(10)==1234);
    BBErrorReport(3,0x9876); status();
    assert(word(8)==2 && word(9)==0x03009876);
    puts("PASS dual radio: BLE + A2DP + PCM, ACL busy, reconnect, toggle, 52-byte status, faults");
}
int main(int argc,char **argv) {
    if (argc==2) {
        if (!strcmp(argv[1],"mem")) failure=0xe4;
        else if (!strcmp(argv[1],"stack")) failure=0xe2;
        else if (!strcmp(argv[1],"ble")) failure=0xe3;
        else return 2;
    }
    gp5_bt_start();
    if (!failure) { dual_run(); return 0; }
    poll_at(1);
    assert(word(8)==1 && word(9)==failure && notices==1);
    if (failure==0xe3) {
        assert(!disabled && tick==1 && report[4]==1);
        classic(BT_STACK_EVENT_COMMON_STACK_INITIALIZED,NULL);
        gp5_bt_set_enabled(1); poll_at(1); assert(!access_calls);
        poll_at(850);
        assert(access==BtAccessModeGeneralAccessible && !adv);
    } else assert(disabled==3 && !tick && !report[4] && !le);
    printf("PASS radio failure 0x%x\n",failure);
    return 0;
}
