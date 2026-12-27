/* SPDX-License-Identifier: MIT */
#ifndef FROST_R15_GATT_H
#define FROST_R15_GATT_H
#include <stdint.h>

/* The existing GP-5 BLE address in LSB-first order. May be read before Classic init. */
void r15_ble_address(uint8_t out[6]);
/* Once, after Classic init. 0 means accepted. Poll ble_poll() in the stack loop.
 * The GP-5 setting (gp5_bt_set_enabled) calls r15_ble_set_enabled(). */
int r15_ble_start(void);
void r15_ble_set_enabled(int enabled);

#endif
