/* No SDK binary, device, flash or radio is used by this test. */
#include <assert.h>
#include <stdio.h>
#include <string.h>
#include "r15_gatt.h"
#include "bt/ble.h"
#include "proto.h"
#include "ble_api.h"
#include "expected.h"

static BleCallbackFunc event;
static GATT_SERVER_PROFILE *profile;
static unsigned now, sent, held, enabled, count_ad, init_count, tx_attempts, tx_frames;
static uint8_t *ad_storage, *scan_storage;
static uint8_t usb[64];
static unsigned usb_len;
uint8_t read_id_byte(unsigned i) { return (uint8_t)(17*i); }
uint32_t gp5_ms(void) { return now; }
void BleAppCallBackRegister(BleCallbackFunc f) { event=f; }
void SetAdvIntervalParams(uint16_t min, uint16_t max) { assert(min==160 && max==160); }
void SetGapMode(GAP_MODE g) {
    assert(g.connectable_mode==UNDIRECTED_CONNECTABLE_MODE && g.discoverable_mode==GENERAL_DISCOVERABLE_MODE);
}
int8_t InitBleStack(BLE_APP_CONTEXT *ctx, GATT_SERVER_PROFILE *p) {
    uint8_t a[6];
    r15_ble_address(a);
    assert(event && p && ctx && ctx->ble_device_role==PERIPHERAL_DEVICE);
    assert(ad_storage && scan_storage);
    assert((ctx->ble_device_addr[0]&192)==192);
    for (int i=0; i<6; ++i) assert(ctx->ble_device_addr[i]==a[5-i]);
    profile=p;
    ++init_count;
    return 1;
}
void SetAdvertisingData(uint8_t *ad, uint32_t n) {
    if (!n) { assert(!init_count && ad); ad_storage=ad; return; }
    assert(ad==ad_storage && ad[30]==0);
    assert(n==28 && ad[0]==2 && ad[1]==1 && ad[2]==2);
    assert(ad[3]==17 && ad[4]==7 && !memcmp(ad+5,service_id,16));
    assert(ad[21]==6 && ad[22]==9 && !memcmp(ad+23,local_name,5));
    enabled=1;
    ++count_ad;
}
void SetScanResponseData(uint8_t *b, uint32_t n) {
    assert(!init_count && b && b[30]==0 && n==0);
    scan_storage=b;
}
void DisableAdvertising(void) { enabled=0; }
void BleDisconnect(void) { event(BLE_STACK_DISCONNECTED,NULL); }
static void print_bytes(const uint8_t *p, unsigned n) {
    for (unsigned i=0; i<n; ++i) printf("%02x",p[i]);
}
int GattServerNotify(uint16_t handle,uint8_t *value,uint16_t n) {
    assert(handle==9 && ble.midi_notify && n>1 && n<=20);
    ++tx_attempts;
    if (held) { --held; return 0x57; }
    if ((tx_attempts%4)==0) return 0x57;
    putchar(' ');
    print_bytes(value,n);
    ++sent; ++tx_frames;
    return 0;
}
int usb_midi_write(uint8_t *p,unsigned n) {
    assert(proto_port==0 && usb_len+n<=sizeof usb);
    memcpy(usb+usb_len,p,n); usb_len+=n; return 1;
}
static void check_database(void) {
    const uint8_t *x=profile->profile_data;
    for (int h=1; h<=10; h++) {
        assert(x[0]>=8 && x[1]==0 && x[4]==h && x[5]==0);
        switch (h) {
        case 3: assert(!memcmp(x+8,local_name,5)); break;
        case 7: assert(x[0]==24 && x[6]==0 && x[7]==0x28 && !memcmp(x+8,service_id,16)); break;
        case 8: assert(x[0]==27 && x[8]==0x16 && x[9]==9 && !memcmp(x+11,char_id,16)); break;
        case 9: assert(x[0]==22 && (x[2]&6)==6 && (x[3]&3)==3 && !memcmp(x+6,char_id,16)); break;
        case 10: assert(x[0]==10 && (x[2]&8) && x[6]==2 && x[7]==0x29); break;
        }
        x+=x[0];
    }
    assert(!x[0] && !x[1]);
}
static int write_midi(uint8_t *v,unsigned n) { return profile->attr_write(1,9,0,0,v,(uint16_t)n); }
static void subscribe(void) {
    uint8_t c[]={1,0}, buf[2]={0};
    assert(profile->attr_write(1,10,0,0,c,2)==0);
    assert(profile->attr_read(1,10,0,NULL,0)==2);
    assert(profile->attr_read(1,10,0,buf,2)==2 && buf[0]==1 && buf[1]==0);
}
static void connect_test(void) {
    uint8_t e[32], t[]={0x80,0xf7,0xb0,86,127,0xf4,86,0,0xf5,0xc0,42};
    uint8_t bad[]={2,0}, trigger[]={0x80,0xf0,0xf0,1,2,3};
    assert(r15_ble_start()==0 && init_count==1);
    assert(r15_ble_start()==0 && init_count==1);
    check_database();
    r15_ble_set_enabled(1);
    ble_poll();
    assert(!enabled);
    event(BLE_STACK_INIT_OK,NULL); ble_poll();
    assert(ble.state==BLE_ADVERTISING && enabled && count_ad==1);
    event(BLE_STACK_CONNECTED,NULL);
    assert(ble.state==BLE_CONNECTED && ble_midi_send(t,2,0)<0);
    assert(profile->attr_write(1,10,0,0,bad,2)!=0);
    subscribe();
    assert(write_midi(t,sizeof t)==0 && gp5_midi_port_read(e,sizeof e)==12);
    assert(!memcmp(e,(uint8_t[]){11,176,86,127,11,176,86,0,12,192,42,0},12));
    assert(write_midi(trigger,sizeof trigger)==0);
    assert(ble_midi_send(t+2,3,5)==0);
    held=1; ble_poll(); assert(sent==0);
    event(BLE_STACK_DISCONNECTED,NULL);
    ble_poll();
    assert(count_ad==2 && !ble.midi_notify && !gp5_midi_port_read(e,sizeof e));
    event(BLE_STACK_CONNECTED,NULL); subscribe(); ble_poll();
    assert(sent==0);
    BLE_CALLBACK_PARAMS p={0}; p.errorCode=0xabcd;
    p.params.conn_update_params.conn_interval=24;
    event(BLE_CONN_UPDATE_COMPLETE,&p); assert(ble.interval==48);
    p.params.conn_update_params.conn_interval=0;
    event(BLE_CONN_UPDATE_COMPLETE,&p); assert(ble.interval==48);
    p.params.rx_mtu=254;
    event(BLE_ATT_EXCHANGE_MTU_RESPONSE,&p);
}
static unsigned bytes(const char *s,uint8_t *dst,unsigned max) {
    unsigned n=0, v;
    assert(s && strlen(s)%2==0);
    for (; *s; s+=2) {
        assert(n<max && sscanf(s,"%2x",&v)==1);
        dst[n++]=(uint8_t)v;
    }
    return n;
}
static void test_request(char *line) {
    uint8_t req[64], reply[100], packet[20], evt[64];
    static const uint8_t usb_req[]={126,28,1};
    unsigned q=bytes(strtok(line," \r\n"),req,sizeof req);
    unsigned r=bytes(strtok(NULL," \r\n"),reply,sizeof reply);
    char *part;
    int got=0;
    /* Interleave one USB command across a complete BLE exchange. */
    proto_port=0; usb_len=0;
    proto_reply(1,0,usb_req,sizeof usb_req);
    assert(usb_len>4 && proto_feed(usb)==PROTO_NONE);
    proto_port=1;
    while ((part=strtok(NULL," \r\n"))!=NULL) {
        unsigned n=bytes(part,packet,sizeof packet);
        assert(write_midi(packet,n)==0);
    }
    for (unsigned n; (n=gp5_midi_port_read(evt,sizeof evt))!=0; ) {
        for (unsigned i=0; i<n; i+=4) {
            int result=proto_feed(evt+i);
            if (result==PROTO_DSP) ++got;
            else assert(result==PROTO_NONE);
        }
    }
    assert(got==1 && proto_req_len==q && !memcmp(proto_req,req,q));
    print_bytes(reply,r);
    proto_reply(1,0,reply,r);
    proto_port=0; got=0;
    for (unsigned i=4; i<usb_len; i+=4) got+=proto_feed(usb+i)==PROTO_DSP;
    assert(got==1 && proto_req_len==sizeof usb_req && !memcmp(proto_req,usb_req,proto_req_len));
    tx_frames=0; held=2;
    for (int i=0; i<30; ++i) {
        unsigned before=tx_frames;
        ++now; ble_poll();
        assert(tx_frames-before<=2);
    }
    assert(tx_frames>0 && tx_frames<=12);
    putchar('\n');
}
int main(void) {
    char line[1024];
    connect_test();
    while (fgets(line,sizeof line,stdin)) test_request(line);
    assert(!ble.tx_drop && !ble.port_drop && !proto_bad && ble.missed>0 && ble.sysex_rx==109);
    r15_ble_set_enabled(0); ble_poll(); ble_poll(); now+=260; ble_poll();
    assert(!enabled && !ble.midi_notify && ble.state==BLE_OFF);
    r15_ble_set_enabled(1); ble_poll(); assert(enabled && count_ad==3);
    fprintf(stderr,"PASS GATT profile, reconnect, CC86, running status, USB interleave, %u ACL retries\n",
            (unsigned)ble.missed);
    return 0;
}
