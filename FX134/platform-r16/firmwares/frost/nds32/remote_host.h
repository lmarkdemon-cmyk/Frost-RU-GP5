/* Frost Remote v1. Serialized GP-5 host commands, Android and USB.
 * Never expose flash offsets. Stage exactly one record, compare the old slot
 * again at commit, and use the preset store's header-last group replacement. */
#define REMOTE_N 23u
static struct {
    uint8_t data[FROST_IR_RECORD_BYTES];
    unsigned kind,slot,offset,occupied,token;
    uint32_t old_crc,last_ms;
} rem_upload;

static void rem_encode(uint8_t *p) {
    unsigned i;
    p[0]=globals.in_gain_db+20;p[1]=globals.out_level;p[2]=globals.out_mode;
    p[3]=globals.direct_monitor;p[4]=globals.cab_override;
    for(i=0;i<3;i++)p[5+i]=globals.eq_db[i]+12;
    p[8]=globals.brightness/10;p[9]=globals.home;p[10]=globals.chain_size;
    p[11]=globals.footswitch_ctl;p[12]=globals.led_on;p[13]=globals.led_off;
    p[14]=globals.tuner_ref-425;p[15]=globals.tempo_light;p[16]=globals.tap_tempo;
    p[17]=globals.tap_note;p[18]=globals.tap_target;p[19]=globals.foot_hold;
    p[20]=globals.list_mode;p[21]=globals.usb_rec;p[22]=globals.bass_input;
}
static int rem_busy(void) {
    return view==SETTINGS || view==SETTINGS_VALUE || view==SETTINGS_CONFIRM || view==TUNER ||
        settings_dirty || globals.factory_state==2 || capture_client.state || preset_client.state ||
        ir_file_client.state || ir_file_client.recover || fcm_client.state || recall_pending ||
        (files_host_written && (uint32_t)(gp5_ms()-files_host_write_ms)<FROST_STORE_GUARD_MS);
}
static unsigned rem_save(const uint8_t *p) {
    FrostGlobals prev=globals,g=prev;unsigned i;
    g.in_gain_db=(int)p[0]-20;g.out_level=p[1];g.out_mode=p[2];g.direct_monitor=p[3];g.cab_override=p[4];
    for(i=0;i<3;i++)g.eq_db[i]=(int)p[5+i]-12;
    g.brightness=p[8]*10u;g.home=p[9];g.chain_size=p[10];g.footswitch_ctl=p[11];
    g.led_on=p[12];g.led_off=p[13];g.tuner_ref=425u+p[14];g.tempo_light=p[15];
    g.tap_tempo=p[16];g.tap_note=p[17];g.tap_target=p[18];g.foot_hold=p[19];
    g.list_mode=p[20];g.usb_rec=p[21];g.bass_input=p[22];
    if(!globals_valid(&g))return 0;
    if(files_find(FROST_GLB_FIRM,"glb-0") && !globals_record())return 4;
    globals=g;
    if(!globals_save(gp5_ms())){globals=prev;return 4;}
    if(g.tap_note!=prev.tap_note)midi_tap_note=255;
    if(g.tap_tempo!=prev.tap_tempo)midi_tap_tempo=255;
    if(g.tap_target!=prev.tap_target)midi_tap_target=255;
    globals_apply_backlight();globals_apply_direct_monitor();
    if(is_home_view(view) && prev.home!=g.home)view=home_view();
    ++generation;return 1;
}
static unsigned rem_size(unsigned kind){return kind==1?FROST_FCM_RECORD_BYTES:FROST_IR_RECORD_BYTES;}
static unsigned rem_valid(unsigned kind,unsigned slot) {
    return slot && ((kind==1 && slot<FROST_FCM_MODELS) || (kind==2 && slot<=FROST_IR_SLOTS));
}
static uint32_t rem_record(unsigned kind,unsigned slot,uint32_t *crc) {
    *crc=0;return kind==1?store_amp_record(slot,crc):store_ir_record(slot-1,crc);
}
static unsigned rem_commit(void) {
    unsigned i,k=rem_upload.kind,s=rem_upload.slot,n=rem_size(k),bytes,off;
    uint32_t firm,d,crc,a;char name[8]={0};uint8_t *b=rem_upload.data;
    if(rem_upload.offset!=n || !b[0] || b[15] || store_crc_ram(b,n-4)!=frost_wire_get32(b+n-4))return 0;
    for(i=0;i<15 && b[i];i++)if(b[i]<32 || b[i]>126)return 0;
    if(k==1){
        for(i=16;i<28;i+=4)if(frost_wire_get32(b+i)>4)return 0;
        for(i=28;i<396;i+=4)if((frost_wire_get32(b+i)&0x7f800000u)==0x7f800000u)return 0;
        firm=FROST_FCM_FIRM;store_group_name(name,'a','m','p',s/FROST_AMP_SLOTS);
        bytes=n*FROST_AMP_SLOTS;off=(s%FROST_AMP_SLOTS)*n;
    }else{
        unsigned group=(s-1)/3u;uint32_t scale=frost_wire_get32(b+16);
        if(!scale || scale>=0x7f800000u)return 0;
        name[0]='i';name[1]='r';name[2]='-';name[3]='0'+group/10;name[4]='0'+group%10;
        firm=FROST_IR_FIRM;bytes=n*3u;off=((s-1)%3u)*n;
    }
    if(rem_busy())return 2;
    a=rem_record(k,s,&crc);
    if((a!=0)!=rem_upload.occupied || crc!=rem_upload.old_crc)return 3;
    d=store_group(firm,name,bytes);
    if(!d && files_find(firm,name))return 4;
    for(i=0;i<bytes;i++)store_buf[i]=d?FROST_FILE_AT(d)[i]:0;
    for(i=0;i<n;i++)store_buf[off+i]=b[i];
    if(!store_write_group(firm,name,bytes))return 4;
    if(!rem_record(k,s,&crc) || crc!=frost_wire_get32(b+n-4))return 4;
    ++generation;return 1;
}
static unsigned rem_host(const uint8_t *q,unsigned n,uint8_t *p,unsigned max) {
    uint32_t a,crc,now=gp5_ms();unsigned i,cmd=q[1];
    if(max<28)return 0;
    p[0]=126;p[1]=cmd;p[2]=0;
    if(cmd==48 || cmd==49){
        if(max<8u+REMOTE_N)return 0;
        p[3]=2;rem_encode(p+4);crc=store_crc_ram(p+4,REMOTE_N);
        if(cmd==49){
            if(n!=6+REMOTE_N)return 3;
            if(rem_busy()){p[2]=2;return 3;}
            if(frost_wire_get32(q+2)!=crc){p[2]=3;return 3;}
            if((p[2]=rem_save(q+6))!=1)return 3;
            rem_encode(p+4);crc=store_crc_ram(p+4,REMOTE_N);
        }else if(n!=2)return 3;
        frost_wire_put32(p+4+REMOTE_N,crc);p[2]=1;return 8+REMOTE_N;
    }
    if(cmd==50 || cmd==51){
        if(n!=(cmd==50?4u:10u) || !rem_valid(q[2],q[3]))return 3;
        a=rem_record(q[2],q[3],&crc);
        if(cmd==50){
            p[2]=1;p[3]=q[2];p[4]=q[3];p[5]=a!=0;frost_wire_put32(p+6,crc);
            for(i=0;i<16;i++)p[10+i]=a?FROST_FILE_AT(a)[i]:0;
            return 26;
        }
        if(q[4]!=(a!=0) || frost_wire_get32(q+5)!=crc){p[2]=3;return 3;}
        if(!q[9])return 3;
        rem_upload.kind=q[2];rem_upload.slot=q[3];rem_upload.occupied=q[4];rem_upload.old_crc=crc;
        rem_upload.token=q[9];rem_upload.offset=0;rem_upload.last_ms=now;
        p[2]=1;p[3]=q[9];return 4;
    }
    if(n<3 || !rem_upload.token || q[2]!=rem_upload.token || now-rem_upload.last_ms>30000u)return 3;
    p[3]=q[2];
    if(cmd==52 && n>5 && n<=37 && (unsigned)(q[3]+256u*q[4])==rem_upload.offset &&
       rem_upload.offset+n-5<=rem_size(rem_upload.kind)){
        for(i=5;i<n;i++)rem_upload.data[rem_upload.offset++]=q[i];
        rem_upload.last_ms=now;p[2]=1;p[4]=rem_upload.offset;p[5]=rem_upload.offset>>8;return 6;
    }
    if(cmd==53 && n==3){
        p[2]=rem_commit();rem_upload.token=0;return 4;
    }
    return 3;
}
