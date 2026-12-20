/* Initialization and command-queue check on the Andes instruction simulator.
 * Real R15 platform code, BLE, Classic and SDK libraries. Replace RF startup,
 * ID reads, interrupts and time. This does not simulate pairing or RF timing. */
#include <stdio.h>
#include <stdint.h>
#include "gp5_firmware.h"
#include "irq.h"
#include "bt/ble.h"
#include "bt_stack_api.h"

extern unsigned BtStackGetFreeHeapSize(void);
extern unsigned r15_radio_status(uint8_t *, unsigned);
extern uint32_t __real_BTStackMemAlloc(uint32_t, void *, uint8_t);
extern int32_t __real_BTStackRunInit(BtStackParams *);

static unsigned heap_size, free_after_classic, rf_init;
void GIE_DISABLE(void) {}
void GIE_ENABLE(void) {}
void NVIC_EnableIRQ(int n) { (void)n; }
void NVIC_SetPriority(int n, uint32_t p) { (void)n; (void)p; }
void gp5_irq_priority(unsigned n, unsigned p) { (void)n; (void)p; }
void gp5_irq_disable(unsigned n) { (void)n; }
uint32_t gp5_ms(void) { return 1; }
void gp5_log(const char *fmt, ...) { (void)fmt; }
uint8_t read_id_byte(unsigned n) { return (uint8_t)n; }
void __wrap_Bt_init(void *p) { if (p) ++rf_init; }
void __wrap_SetRfTxPwrMaxLevel(unsigned char a, unsigned char b) { (void)a; (void)b; }
uint32_t __wrap_BTStackMemAlloc(uint32_t size, void *buf, uint8_t os)
{
    uint32_t rc = __real_BTStackMemAlloc(size, buf, os);
    if (rc == 1 && !os && buf && BtStackGetFreeHeapSize() == size)
        heap_size = (unsigned)size;
    return rc;
}
int32_t __wrap_BTStackRunInit(BtStackParams *p)
{
    int32_t rc = __real_BTStackRunInit(p);
    if (!rc && (p->supportProfiles & BT_PROFILE_SUPPORTED_A2DP) &&
        p->a2dpFeatures.a2dpAppCallback && p->a2dpFeatures.a2dpAudioDataFormat == A2DP_AUDIO_DATA_SBC)
        free_after_classic = BtStackGetFreeHeapSize();
    return rc;
}

static unsigned word(const uint8_t *b)
{
    return b[0] | (unsigned)b[1] << 8 | (unsigned)b[2] << 16 | (unsigned)b[3] << 24;
}

int main(void)
{
    uint8_t reply[52];
    unsigned i, free_after_ble, faults, low_water;
    gp5_bt_set_enabled(1);
    gp5_bt_start();
    gp5_bt_start(); /* idempotence */
    if (r15_radio_status(reply, sizeof reply) != sizeof reply) return 1;
    free_after_ble = BtStackGetFreeHeapSize();
    faults = word(reply + 40);
    low_water = word(reply + 48);
    printf("heap=%u free_after_Classic=%u free_after_BLE=%u low_water=%u faults=%u\n",
           heap_size, free_after_classic, free_after_ble, low_water, faults);
    if (rf_init != 1 || (reply[4] & 5) != 5 || faults || word(reply + 44)) return 2;
    if (!heap_size || !free_after_ble || free_after_ble >= free_after_classic ||
        free_after_classic >= heap_size || low_water != free_after_ble) return 3;
    /* No event loop here. The SDK accepts exactly three queued commands. */
    for (i = 0; i < 4; ++i) {
        unsigned rc = BTSetAccessMode(BtAccessModeGeneralAccessible);
        printf("enqueue[%u]=%u\n", i, rc);
        if (rc != (i < 3)) return 4;
    }
    printf("host ISS status=%d\n", 0);
    return 0;
}
