/* Frost RU R15 experimental. A single dual-mode host owns both BP1048
 * interrupt lines. Control and incoming audio share neither MIDI nor PCM
 * buffers. Nothing in the BT adapter may erase or program flash. */
#include <stdint.h>
#include <stddef.h>
#include <string.h>
#include "gp5_firmware.h"
#include "irq.h"
#include "bt/ble.h"
#include "bt_stack_api.h"
#include "bt_app_func.h"
#include "bt_platform_interface.h"
#include "bb_api.h"
#include "r15_gatt.h"
#include "r15_a2dp.h"
#include "bt_pcm.h"

#if defined(__nds32__) || defined(__NDS32__)
typedef char r15_host_abi[offsetof(BtBbParams,em_start_addr)==0x0c &&
                         offsetof(BtBbParams,freqTrim)==0x0a &&
                         BT_STACK_EVENT_COMMON_ACCESS_MODE==10 &&
                         offsetof(BT_STACK_CALLBACK_PARAMS,params.accessMode)==8 &&
                         offsetof(BtStackParams,a2dpFeatures)==0x2c &&
                         sizeof(BT_DB_RECORD)==25 ? 1 : -1];
/* No host I/O or debug traps on the pedal. The base firmware provides printf. */
int puts(const char *s) { (void)s; return 0; }
int putchar(int c) { return c; }
#endif

extern void BT_Interrupt(void), BLE_Interrupt(void);
extern void Clock_BTDMClkSelect(int), Clock_OSC32KClkSelect(int);
extern void Clock_32KClkDivSet(uint32_t);
extern void Clock_BBCtrlHOSCInDeepsleep(uint8_t);
extern void r15_ble_set_enabled(int enabled);
void gp5_bt_irq(void) { BT_Interrupt(); }
void gp5_ble_irq(void) { BLE_Interrupt(); }

static uint32_t heap32[32*1024/sizeof(uint32_t)] __attribute__((aligned(16)));
static uint8_t local_name[BT_NAME_SIZE]="Frost Audio";
static BtBbParams baseband;
static BtStackParams config;
static unsigned started, wanted, ready, rescan, last_connected, applied;
static volatile uint32_t faults, last_error;
static uint32_t poll_ms, worst_gap, free_min=sizeof heap32, retry_at;
static uint32_t disconnect_at;
static unsigned disconnect_pending;
/* BTSetAccessMode only queues a request. The initial ACCESS_MODE(0) may
 * arrive after STACK_INITIALIZED. Track the observed and requested modes
 * independently, and never enqueue from inside a stack callback. */
static uint32_t initial_deadline, access_events, requests, rejects, last_change;
static uint8_t confirmed=255, target_mode=255, awaiting, attempts;

/* SDK DDB callbacks: volatile only. Do not let SDK code touch user sectors.
 * After cycling power the phone may need to forget Frost Audio and pair again. */
static BT_DB_RECORD peers[2];
static unsigned npeer;
static bool db_open(const uint8_t *a) { (void)a; return TRUE; }
static bool db_close(void) { return TRUE; }
static bool db_index(uint8_t i, BT_DB_RECORD *r) {
    if (!r || i >= npeer) return FALSE;
    *r=peers[i]; return TRUE;
}
static bool db_find(const uint8_t *a,BT_DB_RECORD *r) {
    unsigned i;
    if (!a) return FALSE;
    for (i=0;i<npeer;i++) if (!memcmp(peers[i].bdAddr,a,6)) return db_index(i,r);
    return FALSE;
}
static bool db_delete(const uint8_t *a) {
    unsigned i;
    if (!a) return FALSE;
    for (i=0;i<npeer;i++) if (!memcmp(peers[i].bdAddr,a,6)) {
        peers[i]=peers[--npeer]; memset(&peers[npeer],0,sizeof peers[0]); return TRUE;
    }
    return FALSE;
}
static bool db_add(const BT_DB_RECORD *r) {
    BT_DB_RECORD copy;
    if (!r) return FALSE;
    copy=*r; db_delete(copy.bdAddr);
    if (npeer) peers[1]=peers[0];
    if (npeer<2) npeer++;
    peers[0]=copy; return TRUE;
}
/* No RTOS. Static memory via BTStackMemAlloc. Same hooks as the SDK's
 * cooperative host. Event service is always running in the foreground. */
static void *no_os_alloc(uint32_t n) { (void)n; return NULL; }
static void no_os_free(void *p) { (void)p; }
void BtStackRunNotify(void) {}
void WakeupBtStackService(void) {}
void SendDeepSleepMsg(void) {}
void BtCancelConnect(void) { rescan=1; }
void BtCancelReconnect(void) { rescan=1; }
void BtFreqOffsetAdjustComplete(uint8_t offset) { (void)offset; }
void BBMatchReport(void) {}
void update_btDdb(uint8_t index) { (void)index; }
void BBErrorReport(uint8_t mode, uint32_t code) {
    ++faults; last_error=code | ((uint32_t)mode<<24);
}
void BtCntClkSet(void) {
    /* OSC_32K_MODE, HOSC_DIV_32K_CLK_MODE. Keep the crystal on during audio. */
    Clock_BTDMClkSelect(1); Clock_OSC32KClkSelect(2);
    Clock_32KClkDivSet(750u); Clock_BBCtrlHOSCInDeepsleep(0);
}

static void on_stack(BT_STACK_CALLBACK_EVENT e, BT_STACK_CALLBACK_PARAMS *p) {
    switch (e) {
    case BT_STACK_EVENT_COMMON_STACK_INITIALIZED:
        ready=1; rescan=1; initial_deadline=gp5_ms()+850; break;
    case BT_STACK_EVENT_COMMON_ACCESS_MODE:
        if(p && p->params.accessMode<=BtAccessModeGeneralAccessible) {
            confirmed=p->params.accessMode; ++access_events; last_change=gp5_ms();
            if(confirmed==target_mode) { awaiting=0; attempts=0; }
            else if(!awaiting) retry_at=last_change;
        }
        break;
    case BT_STACK_EVENT_COMMON_STACK_OUT_OF_MEM_ERR: ++faults; last_error=0xe1; break;
    case BT_STACK_EVENT_COMMON_STACK_FREE_MEM_SIZE:
        if (p && p->params.stackMemParams.stackFreeMemSize<free_min)
            free_min=p->params.stackMemParams.stackFreeMemSize;
        break;
    case BT_STACK_EVENT_COMMON_BB_LOST_CONNECTION:
    case BT_STACK_EVENT_COMMON_CONNECTION_ABORTED:
    case BT_STACK_EVENT_SIMPLE_PAIRING_FAILURE: rescan=1; break;
    default: break;
    }
}

void gp5_bt_set_enabled(int on) {
    if (wanted!=!!on) { wanted=!!on; rescan=1; retry_at=0; }
    r15_ble_set_enabled(on);
}
void gp5_bt_start(void) {
#ifdef R15_RADIO_TEST
    static volatile uint32_t em[8192], bank_value;
    volatile uint32_t *const bank=&bank_value;
    (void)em;
#else
    volatile uint32_t *const em=(volatile uint32_t *)0x80000000u;
    volatile uint32_t *const bank=(volatile uint32_t *)0x4003007cu;
#endif
    uint32_t old_bank=*bank;
    unsigned i;
    if (started) return;
    for (i=0;i<32768u/4;i++) em[i]=0;
    r15_ble_address(baseband.localDevAddr);
    /* Separate the Classic identity from the original BLE random address. */
    baseband.localDevAddr[5]=(baseband.localDevAddr[5]&0x3cu)|0x02u;
    baseband.localDevName=local_name; baseband.freqTrim=0x18;
    /* Physical SRAM 0x20038000..0x2003ffff, mapped uncached at 0x80000000.
     * The top bank used in Demo_BT is not all available with SPI DMA enabled. */
    baseband.em_start_addr=0xe0; baseband.pAgcLevel=1;
    baseband.pSniffInterval=0x320; baseband.pSniffAttempt=baseband.pSniffTimeout=1;
    SetRfTxPwrMaxLevel(19,16);
    Bt_init(&baseband);
    /* Bt_init selects 0x10. Restore the platform's DMA bank before SPI starts. */
    *bank=old_bank;
    gp5_irq_priority(18,2); gp5_irq_priority(19,2);
    pfiOS=(PLATFORM_INTERFACE_OS_T){no_os_alloc,no_os_free,0,0};
    pfiBtDdb=(PLATFORM_INTERFACE_BT_DDB_T){db_open,db_close,db_add,db_delete,db_find,db_index};
    SetBtPlatformInterface(&pfiOS,&pfiBtDdb);
    if (!BTStackMemAlloc(sizeof heap32,heap32,0)) {
        last_error=0xe4; ++faults; gp5_irq_disable(18); gp5_irq_disable(19);
        gp5_log("R15: BT memory init failed"); return;
    }
    config.localDevName=local_name;
    config.supportProfiles=BT_PROFILE_SUPPORTED_A2DP;
    config.callback=on_stack; config.btSimplePairing=1;
    SetBtClassOfDevice(COD_AUDIO|COD_RENDERING|COD_MAJOR_AUDIO|COD_MINOR_AUDIO_HIFIAUDIO);
    r15_a2dp_register(&config.a2dpFeatures);
    if (BTStackRunInit(&config)!=0) {
        last_error=0xe2; ++faults; gp5_irq_disable(18); gp5_irq_disable(19);
        gp5_log("R15: BT host init failed"); return;
    }
    started=1;
    if (r15_ble_start()!=0) { ++faults; last_error=0xe3; gp5_log("R15: BLE init failed"); }
    poll_ms=gp5_ms();
}

void r15_radio_poll(void) {
    R15A2dpStats st;
    uint32_t now;
    if(!started) return;
    now=gp5_ms();
    if(now-poll_ms>worst_gap) worst_gap=now-poll_ms;
    poll_ms=now;
    rw_main(); BTStackRun();
    ble_poll();
    if (!ready) return;
    r15_a2dp_stats(&st);
    if (st.connected!=last_connected) {
        last_connected=st.connected; rescan=1; retry_at=now;
    }
    if (wanted) disconnect_pending=0;
    else if (applied || st.streaming || st.connected) {
        if (!disconnect_pending) { disconnect_pending=1; disconnect_at=now; }
        r15_a2dp_reset();
    }
    applied=wanted;
    if (disconnect_pending && (int32_t)(now-disconnect_at)>=0) {
        /* The SDK command queue can be full when the two links change together. */
        disconnect_pending=!BTDisconnect();
        disconnect_at=now+100;
    }
    {
        const uint8_t mode=wanted && !st.connected ? BtAccessModeGeneralAccessible : BtAccessModeNotAccessible;
        if(rescan || target_mode!=mode) {
            target_mode=mode; rescan=0; retry_at=now; attempts=0;
            /* A command in flight for the previous mode may still complete. */
            awaiting=1;
        }
        if(st.connected) awaiting=0; /* the SDK owns scan mode while a Classic ACL is active */
        else if ((access_events || (int32_t)(now-initial_deadline)>=0) &&
            (awaiting || confirmed!=target_mode) && (int32_t)(now-retry_at)>=0) {
            awaiting=1; ++requests;
            if(attempts<5) ++attempts;
            retry_at=now+(attempts<5 ? 800u : 5000u);
            if (!BTSetAccessMode(target_mode)) { ++rejects; retry_at=now+500u; }
        }
    }
    if (wanted) r15_a2dp_poll();
}

/* 7e 3f 10. Read-only diagnostics, no phone address or pairing material. */
unsigned r151_access_status(uint8_t *out,unsigned max) {
    unsigned i;
    uint32_t w[5]={access_events,requests,rejects,last_change,gp5_ms()};
    if(!out || max<28) return 0;
    out[0]=126;out[1]=63;out[2]=2;out[3]=15;
    out[4]=confirmed;out[5]=target_mode;out[6]=awaiting;out[7]=attempts;
    for(i=0;i<20;i++)out[8+i]=(uint8_t)(w[i/4]>>((i%4)*8));
    return 28;
}

/* Read-only diagnostic payload, 7e 3f 0f. Like other protocol payloads,
 * transported through the existing 7-bit SysEx framing. No pairing data. */
unsigned r15_radio_status(uint8_t *out,unsigned max) {
    R15A2dpStats a; BtPcmStats p;
    unsigned i; uint32_t w[11];
    if (max<52) return 0;
    r15_a2dp_stats(&a); bt_pcm_stats(&p);
    out[0]=126; out[1]=63; out[2]=1; out[3]=15;
    out[4]=(uint8_t)(started|(ready<<1)|(wanted<<2)|(a.connected<<3)|(a.streaming<<4)|(p.running<<5)|(a.unsupported<<6));
    out[5]=(uint8_t)ble.state; out[6]=(uint8_t)ble.midi_notify; out[7]=(uint8_t)p.volume;
    w[0]=a.hz; w[1]=a.packets; w[2]=a.decoded_frames; w[3]=a.dropped_packets;
    w[4]=a.decode_errors; w[5]=p.queued; w[6]=p.underruns; w[7]=worst_gap;
    w[8]=faults; w[9]=last_error; w[10]=free_min;
    for(i=0;i<44;i++) out[i+8]=(uint8_t)(w[i/4]>>((i%4)*8));
    return 52;
}
