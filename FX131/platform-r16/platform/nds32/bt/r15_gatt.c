/* SPDX-License-Identifier: MIT
 * Frost Remote dual-mode BLE-MIDI peripheral. The common BP1048 stack owns RF,
 * clocks and interrupts. Callbacks, MIDI I/O and ble_poll run in its main loop.
 * Address derivation and MIDI framing adapted from OpenGP5 bt/{gp5_bt,ble}.c
 * Copyright (c) 2026 the OpenGP5 contributors. See platform-fx87/LICENSE.
 */
#include "r15_gatt.h"
#include "bt/ble.h"
#include "gp5_firmware.h"
#include "proto.h"
#include "ble_api.h"
#include <stddef.h>

/* libBtStack_Std.a uses word-size enums and passes GAP_MODE by value.
 * Reject incompatible packing or a short-enum build at compile time. */
typedef char r15_ble_abi_check[
    sizeof(GAP_MODE) == 4 && offsetof(GAP_MODE, connectable_mode) == 2 &&
    offsetof(BLE_APP_CONTEXT, ble_device_role) == 8 &&
    sizeof(BLE_DEVICE_ROLE) == 4 && PERIPHERAL_DEVICE == 1 &&
    offsetof(BLE_CALLBACK_PARAMS, params) == 4 &&
    BLE_STACK_INIT_OK == 0 && BLE_STACK_CONNECTED == 1 &&
    BLE_STACK_DISCONNECTED == 2 && BLE_CONN_UPDATE_COMPLETE == 5 &&
    offsetof(GATT_SERVER_PROFILE, profile_data) == 0 &&
    offsetof(GATT_SERVER_PROFILE, attr_read) == sizeof(void *) &&
    offsetof(GATT_SERVER_PROFILE, attr_write) == 2 * sizeof(void *)
    ? 1 : -1];

struct ble_state ble;
struct ble_cfg ble_cfg;
void (*ble_midi_rx)(const uint8_t *, unsigned);

#ifndef R15_GATT_TEST
static uint8_t read_id_byte(unsigned n)
{
    volatile uint16_t *const ctl = (volatile uint16_t *)0x40023008u;
    unsigned k;
    *(volatile uint32_t *)0x40023018u = 1;
    *ctl |= 0x2000u;
    for (k = 0; k < 300u; k++) __asm__ volatile ("nop");
    *ctl = (uint16_t)((*ctl & ~0x1ffu) | n);
    *ctl |= 0x4000u;
    *ctl &= (uint16_t)~0x4000u;
    for (k = 0; k < 300u; k++) __asm__ volatile ("nop");
    for (k = 0; k < 100000u && !(*(volatile uint32_t *)0x40023010u & 2u); k++) { }
    return (uint8_t)*(volatile uint32_t *)0x4002300cu;
}
#else
extern uint8_t read_id_byte(unsigned n);
#endif

void r15_ble_address(uint8_t out[6])
{
    static uint8_t addr[6];
    unsigned i, j;
    if (!addr[5]) {
        uint8_t e[8];
        uint32_t h = 2166136261u;
        for (i = 0; i < 8u; i++) e[i] = read_id_byte(i + 2u);
        for (i = 0; i < 6u; i++) {
            for (j = 0; j < 8u; j++) h = (h ^ e[j]) * 16777619u;
            h ^= i;
            addr[i] = (uint8_t)(h >> 8);
        }
        addr[5] |= 0xc0u;
    }
    for (i = 0; i < 6u; i++) out[i] = addr[i];
}

/* Preserve the old MIDI handles to accommodate the Android service cache.
 * SDK record format: size, flags, handle, UUID, value (little endian).
 * Flags 0x0100 dynamic value, 0x0200 128-bit UUID. The declaration carries
 * READ | WRITE_WITHOUT_RESPONSE | NOTIFY. CCCD uses a normal write request. */
#define MIDI_SVC 0x00,0xc7,0xc4,0x4e,0xe3,0x6c,0x51,0xa7,0x33,0x4b,0xe8,0xed,0x5a,0x0e,0xb8,0x03
#define MIDI_CHR 0xf3,0x6b,0x10,0x9d,0x66,0xf2,0xa9,0xa1,0x12,0x41,0x68,0x38,0xdb,0xe5,0x72,0x77
#define FROST_NAME 'F','r','o','s','t'
enum { MIDI_VALUE = 9, MIDI_CCCD = 10 };
static uint8_t database[] = {
    10,0, 2,0xf0, 1,0, 0x00,0x28, 0x00,0x18,
    13,0, 2,0xf0, 2,0, 0x03,0x28, 0x02,3,0, 0x00,0x2a,
    13,0, 2,0xf0, 3,0, 0x00,0x2a, FROST_NAME,
    13,0, 2,0xf0, 4,0, 0x03,0x28, 0x02,5,0, 0x01,0x2a,
    10,0, 2,0xf0, 5,0, 0x01,0x2a, 0,0,
    10,0, 2,0xf0, 6,0, 0x00,0x28, 0x01,0x18,
    24,0, 2,0xf0, 7,0, 0x00,0x28, MIDI_SVC,
    27,0, 2,0xf0, 8,0, 0x03,0x28, 0x16,MIDI_VALUE,0, MIDI_CHR,
    22,0, 6,0xf3, MIDI_VALUE,0, MIDI_CHR,
    10,0,14,0xf1, MIDI_CCCD,0, 0x02,0x29, 0,0,
    0,0
};
static BLE_APP_CONTEXT device;
static GATT_SERVER_PROFILE profile;
static uint8_t started, ready, wanted, connected, update_adv, disconnecting;
static uint8_t check_off;
static uint32_t off_at;
static uint8_t ad[32] __attribute__((aligned(4)));
static uint8_t rsp[32] __attribute__((aligned(4)));
static uint8_t ad_len;

/* A 64-byte GP-5 request takes 46 USB-shaped events. A 112-byte reply
 * takes 13 notifications, even at the default ATT MTU 23. Reserve capacity
 * for an entire SysEx before emitting its first byte. */
enum { RX_COUNT = 64, TX_COUNT = 16, ATT_BYTES = 20,
       REPLY_SLOTS = (2 * PROTO_REPLY_MAX + 12 + 18) / 19 };
typedef struct { uint8_t n, b[ATT_BYTES]; } Packet;
static Packet tx[TX_COUNT];
static uint8_t rx[RX_COUNT][4], rx_at, rx_n, tx_at, tx_n;
static uint8_t sx[3], sx_n, in_sx, status, first, have_first, writing;

static void reset_port(void)
{
    rx_at = rx_n = tx_at = tx_n = 0;
    sx_n = in_sx = status = have_first = writing = 0;
    ble.midi_notify = 0;
}

static void put_event(uint8_t cin, uint8_t a, uint8_t b, uint8_t c)
{
    uint8_t *ev;
    if (rx_n >= RX_COUNT) {
        ++ble.port_drop;
        in_sx = sx_n = status = have_first = 0;
        return;
    }
    ev = rx[(rx_at + rx_n) % RX_COUNT];
    ev[0] = cin; ev[1] = a; ev[2] = b; ev[3] = c;
    ++rx_n;
}

static void midi_byte(uint8_t b)
{
    if (b >= 0xf8) { put_event(15, b, 0, 0); return; }
    if (b == 0xf0) { in_sx = 1; sx_n = status = have_first = 0; }
    if (in_sx) {
        sx[sx_n++] = b;
        if (b == 0xf7 || sx_n == 3) {
            uint8_t cin = b == 0xf7 ? (uint8_t)(4 + sx_n) : 4;
            put_event(cin, sx[0], sx_n > 1 ? sx[1] : 0, sx_n > 2 ? sx[2] : 0);
            sx_n = 0;
            if (b == 0xf7) { in_sx = 0; ++ble.sysex_rx; }
        }
    } else if (b & 0x80) {
        status = b < 0xf0 ? b : 0;
        have_first = 0;
    } else if (status) {
        uint8_t cin = status >> 4;
        if (cin == 12 || cin == 13) put_event(cin, status, b, 0);
        else if (have_first) { put_event(cin, status, first, b); have_first = 0; }
        else { first = b; have_first = 1; }
    }
}

static void receive_midi(const uint8_t *p, unsigned len)
{
    uint8_t plain[ATT_BYTES];
    unsigned i, n = 0, stamp = 0;
    for (i = 1; i < len; ++i) {
        if ((p[i] & 0x80) && !stamp) { stamp = 1; continue; }
        stamp = 0;
        midi_byte(p[i]);
        if (ble_midi_rx) {
            plain[n++] = p[i];
            if (n == sizeof plain) { ble_midi_rx(plain, n); n = 0; }
        }
    }
    if (n && ble_midi_rx) ble_midi_rx(plain, n);
    ++ble.midi_rx;
}

unsigned gp5_midi_port_read(uint8_t *out, unsigned max)
{
    unsigned n = 0, i;
    while (rx_n && n + 4u <= max) {
        for (i = 0; i < 4; ++i) out[n++] = rx[rx_at][i];
        rx_at = (rx_at + 1u) % RX_COUNT;
        --rx_n;
    }
    return n;
}

static Packet *new_packet(uint32_t ms)
{
    Packet *p = &tx[(tx_at + tx_n) % TX_COUNT];
    p->n = 1;
    p->b[0] = 0x80u | ((ms >> 7) & 63u);
    return p;
}

int ble_midi_send(const uint8_t *msg, unsigned n, uint32_t ms)
{
    unsigned i;
    Packet *p;
    if (!ble.midi_notify || !n || n > 18u || writing || tx_n >= TX_COUNT) return -1;
    p = new_packet(ms);
    p->b[p->n++] = 0x80u | (ms & 127u);
    for (i = 0; i < n; ++i) p->b[p->n++] = msg[i];
    ++tx_n; ++ble.midi_tx;
    return 0;
}

int gp5_midi_port_write(const uint8_t *ev, unsigned n)
{
    uint32_t ms = gp5_ms();
    unsigned i, j;
    if (!ble.midi_notify) return 0;
    for (i = 0; i + 4 <= n; i += 4) {
        unsigned cin = ev[i] & 15u;
        unsigned count = cin == 4 || cin == 7 ? 3 : cin == 6 ? 2 : cin == 5 ? 1 : 0;
        for (j = 0; j < count; ++j) {
            uint8_t b = ev[i+1+j];
            unsigned timed = b == 0xf0 || b == 0xf7;
            Packet *p;
            if (b == 0xf0) {
                if (tx_n + REPLY_SLOTS > TX_COUNT) { ++ble.tx_drop; return 0; }
                writing = 1;
                new_packet(ms);
            }
            if (!writing) return 0;
            p = &tx[(tx_at + tx_n) % TX_COUNT];
            if (p->n + 1u + timed > ATT_BYTES) {
                if (++tx_n >= TX_COUNT) { writing = 0; ++ble.tx_drop; return 0; }
                p = new_packet(ms);
            }
            if (timed) p->b[p->n++] = 0x80u | (ms & 127u);
            p->b[p->n++] = b;
            if (b == 0xf7) { writing = 0; ++tx_n; ++ble.sysex_tx; }
        }
    }
    return 1;
}

static int16_t read_value(uint16_t con, uint16_t h, uint16_t off, uint8_t *buf, uint16_t n)
{
    unsigned i, size;
    (void)con;
    if (h != MIDI_CCCD || off >= 2u) return 0;
    size = 2u - off;
    if (!buf) return (int16_t)size;
    if (size > n) size = n;
    for (i = 0; i < size; ++i) buf[i] = off + i == 0 ? (uint8_t)ble.midi_notify : 0;
    return (int16_t)size;
}

static int16_t write_value(uint16_t con, uint16_t h, uint16_t mode, uint16_t off,
                           uint8_t *buf, uint16_t n)
{
    (void)con;
    if (!wanted || !connected || disconnecting || !buf || mode != TRANSACTION_MODE_NONE || off) return -1;
    ++ble.att_rx;
    if (h == MIDI_CCCD && n == 2 && buf[1] == 0 && buf[0] <= 1) {
        if (!buf[0]) reset_port();
        else ble.midi_notify = 1;
        return 0;
    }
    if (h == MIDI_VALUE && n >= 2 && (buf[0] & 0xc0u) == 0x80u) {
        receive_midi(buf, n);
        return 0;
    }
    ++ble.rx_err;
    return -1;
}

static void stack_event(BLE_CALLBACK_EVENT event, BLE_CALLBACK_PARAMS *p)
{
    ++ble.events;
    switch (event) {
    case BLE_STACK_INIT_OK:
        ready = update_adv = 1;
        break;
    case BLE_STACK_CONNECTED:
        reset_port();
        connected = 1;
        ++ble.connects;
        ble.state = wanted ? BLE_CONNECTED : BLE_OFF;
        update_adv = !wanted;
        break;
    case BLE_STACK_DISCONNECTED:
        reset_port();
        connected = disconnecting = 0;
        ++ble.disconnects;
        ble.interval = 0;
        ble.last_reason = p ? (uint8_t)p->errorCode : 0;
        ble.state = BLE_OFF;
        update_adv = 1;
        break;
    case BLE_CONN_UPDATE_COMPLETE:
        /* In the Std binary gap_hci_event_callback fills only the three
         * fields in params, leaving paramsLen and errorCode unspecified. */
        if (connected && p && p->params.conn_update_params.conn_interval >= 6u &&
            p->params.conn_update_params.conn_interval <= 3200u) {
            ble.interval = 2u * p->params.conn_update_params.conn_interval;
            ++ble.updates;
        }
        break;
    default: break;
    }
}

int ble_start(const uint8_t addr[6], const uint8_t *adv, unsigned len,
              const uint8_t *scan, unsigned slen)
{
    GAP_MODE gap;
    int rc;
    unsigned i;
    if (started) return 0;
    if (!addr || !adv || !len || len > 31u || slen > 31u || (slen && !scan)) return -1;
    for (i = 0; i < 6; ++i) device.ble_device_addr[i] = addr[5-i];
    device.ble_device_role = PERIPHERAL_DEVICE;
    for (i = 0; i < len; ++i) ad[i] = adv[i];
    for (i = 0; i < slen; ++i) rsp[i] = scan[i];
    ad_len = (uint8_t)len;
    profile.profile_data = database;
    profile.attr_read = read_value;
    profile.attr_write = write_value;
    BleAppCallBackRegister(stack_event);
    gap.broadcase_mode = NON_BROADCAST_MODE;
    gap.discoverable_mode = GENERAL_DISCOVERABLE_MODE;
    gap.connectable_mode = UNDIRECTED_CONNECTABLE_MODE;
    gap.bondable_mode = NON_BONDABLE_MODE;
    SetGapMode(gap);
    SetAdvIntervalParams(0xa0, 0xa0);
    /* Std's HCI command encoder copies 31 bytes even for a zero-length
     * scan response. Register both persistent buffers before its automatic
     * advertising sequence. Length zero defers publishing the primary AD. */
    SetAdvertisingData(ad, 0);
    SetScanResponseData(rsp, slen);
    rc = InitBleStack(&device, &profile);
    /* libBtStack_Std.a and Demo_BT return true here, unlike the SDK comment. */
    if (rc != 1) { ble.radio = -1; return -1; }
    started = update_adv = 1;
    return 0;
}

int r15_ble_start(void)
{
    /* General discoverable, dual-mode. Keep name and full service UUID in
     * the 28-byte primary advertisement for the Android ScanFilter. */
    static const uint8_t data[] = {2,1,2, 17,7,MIDI_SVC, 6,9,FROST_NAME};
    uint8_t addr[6];
    r15_ble_address(addr);
    return ble_start(addr, data, sizeof data, 0, 0);
}

void r15_ble_set_enabled(int on)
{
    if (wanted == !!on) return;
    wanted = !!on;
    if (!wanted) { reset_port(); ble.state = BLE_OFF; }
    update_adv = 1;
}

void ble_poll(void)
{
    unsigned k;
    if (!started || !ready) return;
    ble.clock = (gp5_ms() & 0x0fffffffu) * 8u / 5u;
    if (update_adv) {
        update_adv = 0;
        check_off = 0;
        if (!wanted) {
            DisableAdvertising();
            /* The vendor stack queues its own automatic advertisement after
             * disconnect. Stop once more after that asynchronous sequence. */
            off_at = gp5_ms() + 250u;
            check_off = 1;
            if (connected && !disconnecting) { disconnecting = 1; BleDisconnect(); }
        } else if (!connected) {
            SetAdvertisingData(ad, ad_len);
            ble.state = BLE_ADVERTISING;
        } else if (!disconnecting) ble.state = BLE_CONNECTED;
    }
    if (check_off && !wanted && (int32_t)(gp5_ms() - off_at) >= 0) {
        check_off = 0;
        DisableAdvertising();
    }
    /* Limit work per tick. Never busy-wait for Classic ACL buffers. */
    for (k = 0; k < 2 && tx_n && ble.midi_notify; ++k) {
        Packet *p = &tx[tx_at];
        int result = GattServerNotify(MIDI_VALUE, p->b, p->n);
        if (!tx_n) return;  /* a synchronous link-down callback cleared the port */
        if (result == 0x57) { ++ble.missed; return; }
        if (result) { ++ble.errors; ble.tx_drop += tx_n; tx_n = writing = 0; return; }
        tx_at = (tx_at + 1u) % TX_COUNT;
        --tx_n; ++ble.tx_ok;
    }
}
