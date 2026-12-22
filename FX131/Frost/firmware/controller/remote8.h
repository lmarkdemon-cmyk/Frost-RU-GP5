/* Frost Remote protocol 9, nine-slot FX131 only. Messages 54..62 (decimal).
 * Transactions use typed groups, never caller-provided flash addresses. */
#ifndef FROST_REMOTE8_H
#define FROST_REMOTE8_H
#if FROST_SLOT_COUNT == 9u
typedef struct { char name[8]; uint32_t firm,addr,key; unsigned size,valid; } R8Group;
static struct {
    uint8_t data[FROST_GROUP_DATA];
    uint32_t base,hash,last;
    unsigned id,token,pos;
} r8_upload;
static unsigned r8_u16(const uint8_t *v){return v[0]+256u*v[1];}
static void r8_put16(uint8_t *v,unsigned x){v[0]=(uint8_t)x;v[1]=(uint8_t)(x>>8);}
/* A CRC over concatenated records with CRC trailers is a poor change token.
 * Use the storage sequence for CAS and an independent hash for readback. */
static uint32_t r8_hash(const uint8_t *b,unsigned n)
{uint32_t h=2166136261u;while(n--)h=(h^*b++)*16777619u;return h;}
static uint8_t r8_byte(const R8Group *g,unsigned i)
{return g->addr && i<g->valid?FROST_FILE_AT(g->addr)[i]:0;}
static int r8_group(unsigned id,R8Group *g){
    unsigned n;
    if(id<7){
        g->firm=FROST_PST_FIRM;g->size=FROST_PST_BYTES*FROST_PST_SLOTS;
        store_group_name(g->name,'p','s',FROST_PST_LETTER,id);
    }else if(id<14){
        g->firm=FROST_FCM_FIRM;g->size=4000u;store_group_name(g->name,'a','m','p',id-7);
    }else if(id<28){
        n=id-14;g->firm=FROST_IR_FIRM;g->size=3144u;
        g->name[0]='i';g->name[1]='r';g->name[2]='-';g->name[3]='0'+n/10u;g->name[4]='0'+n%10u;g->name[5]=0;
    }else if(id==28){
        g->firm=FROST_GLB_FIRM;g->size=4032u;store_group_name(g->name,'g','l','b',0);
    }else return 0;
    g->addr=id==28?globals_record():store_group(g->firm,g->name,g->size);
    if(!g->addr && files_find(g->firm,g->name))return 0;
    g->valid=g->addr?files_word(g->addr-FROST_FILE_HEADER+12):0;
    g->key=g->addr?files_word(g->addr-FROST_FILE_HEADER+4):0;
    return 1;
}
static unsigned r8_blank(const uint8_t *b,unsigned n)
{while(n--)if(*b++)return 0;return 1;}
static int r8_label(const uint8_t *s,unsigned n)
{unsigned i;for(i=0;i<n;i++)if(s[i] && (s[i]<32 || s[i]>126))return 0;return 1;}
static int r8_setlist(const uint8_t *b){
    unsigned i,j,k=96,n=FROST_SET_BYTES,ids[64]={0};
    if(r8_blank(b,n))return 1;
    if(frost_wire_get32(b)!=0x54455346u || b[4]!=1 || b[5]>64 || b[6]>64 || !r8_label(b+8,16) ||
       store_crc_ram(b,n-4)!=frost_wire_get32(b+n-4))return 0;
    for(i=0;i<b[5];i++){
        if(k+18>n-4 || b[k]>=64 || ids[b[k]] || !r8_label(b+k+2,16))return 0;
        ids[b[k]]=1;j=b[k+1];k+=18;if(!j || j>16 || k+17*j>n-4)return 0;
        while(j--){if(!r8_label(b+k,16)||b[k+16]>=60)return 0;k+=17;}
    }
    for(i=0;i<b[6];i++)if(b[32+i]>=64 || !ids[b[32+i]])return 0;
    return 1;
}
static int r8_valid(unsigned id,const uint8_t *data,unsigned size){
    unsigned i,k,n=id<7?FROST_PST_BYTES:id<14?400u:1048u;
    if(id==28){
        const uint8_t *b=data;
        if(frost_wire_get32(b)!=0x14746u || store_crc_ram(b,60)!=frost_wire_get32(b+60))return 0;
        if((int8_t)b[4]<-20 || (int8_t)b[4]>20 || b[5]>100 || b[6]>2 || b[7]>1 ||
           b[8]>100 || b[8]%10 || b[9]>3 || (b[10]>=60 && b[10]!=255) ||
           (b[11] && (b[11]<25 || b[11]>50)) || b[12]>2 || b[13]>1)return 0;
        for(i=14;i<=16;i++)if((int8_t)b[i]<-12||(int8_t)b[i]>12)return 0;
        if(b[17]>3||b[18]>2||b[19]>2||b[20]>2||b[21]>1||b[22]>2||b[23]>2||
           b[24]>FROST_LED_ON_CHOICES||b[25]>FROST_LED_OFF_CHOICES||b[26]>3||b[27]>2 || b[28]>2 || b[29]>1 || b[30]>60 || b[31]>2 || b[32]>1)return 0;
        return r8_setlist(b+64);
    }
    for(k=0;k<size;k+=n){
        const uint8_t *b=data+k;
        if(r8_blank(b,n))continue;
        if(store_crc_ram(b,n-4)!=frost_wire_get32(b+n-4))return 0;
        if(id<7){
            unsigned mask=0;
            if(frost_wire_get32(b)!=0x09035046u || !r8_label(b+4,16) || b[20]>9 || b[31]>1)return 0;
            for(i=0;i<9;i++){
                const uint8_t *s=b+32+i*44;
                if(b[21+i]>=9 || (s[0]!=255 && s[0]>=FROST_EFFECTS) || s[1]>1 || s[3]>FROST_PARAMETERS)return 0;
                mask|=1u<<b[21+i];
            }
            if(mask!=511)return 0;
            for(i=0;i<2;i++){unsigned ref=r8_u16(b+428+2*i);if(ref!=65535u&&ref>=42)return 0;}
        }else if(id<14){
            for(i=16;i<28;i+=4)if(frost_wire_get32(b+i)>4)return 0;
            for(i=28;i<396;i+=4)if((frost_wire_get32(b+i)&0x7f800000u)==0x7f800000u)return 0;
        }else if(!frost_wire_get32(b+16)||frost_wire_get32(b+16)>=0x7f800000u)return 0;
    }
    return 1;
}
static unsigned r8_commit(unsigned id,R8Group *g,const uint8_t *b){
    unsigned i;
    if(!r8_valid(id,b,g->size))return 5;
    for(i=0;i<g->size;i++)store_buf[i]=b[i];
    if(!store_write_group(g->firm,g->name,g->size)||!r8_group(id,g)||!g->addr)return 4;
    for(i=0;i<g->size;i++)if(r8_byte(g,i)!=b[i])return 4;
    if(id==28){
        globals_load();globals_apply_backlight();globals_apply_direct_monitor();
        midi_tap_tempo=midi_tap_note=midi_tap_target=255u;last_preset_dirty=0;setlist_refresh();
    }
    ++generation;return 1;
}
static unsigned r8_storage(const uint8_t *q,unsigned n,uint8_t *p,unsigned max){
    unsigned cmd=q[1],i,id,off,len;R8Group g;
    if(n<3)return 3;
    if(cmd==58 || cmd==59){
        id=q[2];
        if(!r8_group(id,&g)){p[2]=4;return 3;}
        if(cmd==58 && n==5){
            off=r8_u16(q+3);if(off>=g.size)return 3;
            p[3]=id;p[4]=g.addr?1:0;frost_wire_put32(p+5,g.key);r8_put16(p+9,off);
            len=g.addr?g.size-off:0;if(len>64)len=64;
            if(11+len>max)return 3;
            for(i=0;i<len;i++)p[11+i]=r8_byte(&g,off+i);
            p[2]=1;return 11+len;
        }
        if(cmd!=59||n!=13||!q[3]||q[4]>1)return 3;
        if(rem_busy()){p[2]=2;return 3;}
        if(q[4]!=(g.addr!=0)||frost_wire_get32(q+5)!=g.key){p[2]=3;return 3;}
        r8_upload.id=id;r8_upload.token=q[3];r8_upload.pos=0;r8_upload.last=gp5_ms();
        r8_upload.base=g.key;r8_upload.hash=frost_wire_get32(q+9);
        p[2]=1;p[3]=q[3];return 4;
    }
    if(!r8_upload.token||q[2]!=r8_upload.token||gp5_ms()-r8_upload.last>30000u)return 3;
    p[3]=q[2];
    if(cmd==60 && n>5 && n<=53 && r8_u16(q+3)==r8_upload.pos && r8_upload.pos+n-5<=FROST_GROUP_DATA){
        for(i=5;i<n;i++)r8_upload.data[r8_upload.pos++]=q[i];
        r8_upload.last=gp5_ms();p[2]=1;r8_put16(p+4,r8_upload.pos);return 6;
    }
    if(cmd!=61||n!=3)return 3;
    r8_upload.token=0;id=r8_upload.id;
    if(rem_busy()){p[2]=2;return 4;}
    if(!r8_group(id,&g)){p[2]=4;return 4;}
    if(g.key!=r8_upload.base){p[2]=3;return 4;}
    if(g.size!=r8_upload.pos||r8_hash(r8_upload.data,g.size)!=r8_upload.hash)return 4;
    p[2]=(uint8_t)r8_commit(id,&g,r8_upload.data);return 4;
}
static uint32_t r8_pcrc(uint32_t addr){return addr?files_word(addr+FROST_PST_BYTES-4u):0u;}
static int r8_match(uint32_t addr,const uint8_t *q)
{return q[0]==(addr!=0) && frost_wire_get32(q+1)==r8_pcrc(addr);}
static unsigned r8_change(const uint8_t *q,unsigned n){
    unsigned i,k,slot,cab,m,ok=0;uint32_t crc=0,a;
    if(n<8)return 0;
    k=q[7];
    if(k==10 && n==9 && q[8]<=25){
        uint8_t values[REMOTE_N];
        if(settings_dirty||capture_client.state||preset_client.state||view==SETTINGS||view==SETTINGS_VALUE||
           view==SETTINGS_CONFIRM||globals.factory_state==2)return 2;
        rem_encode(values);values[14]=q[8];return rem_save(values);
    }
    if(rem_busy()||!fw_editor_ready()||!editor_editable(&editor)||midi_preset!=255u)return 2;
    if(q[2]!=current_preset || frost_wire_get32(q+3)!=editor.revision)return 3;
    ctl_sync();
    if(k==1 && n==12){
        if(r8_u16(q+8)!=ctl_mask)return 3;
        m=r8_u16(q+10);if(m>511)return 0;
        for(i=0;i<9;i++)if((m&(1u<<i))&&editor.types[i]==FROST_EMPTY)return 0;
        ctl_mask=m;ok=1;
    }else if(k==2 && n==17){
        uint8_t types[9],order[9];m=0;
        for(i=0;i<9;i++){
            types[i]=editor.types[i];order[i]=q[8+i];
            if(order[i]>=9)return 0;
            m|=1u<<order[i];
        }
        if(m==511)ok=(unsigned)editor_queue_route(&editor,types,order,editor.pre);
    }else if(k==3 && n==10 && r8_u16(q+8)<512u){
        ok=(unsigned)midi_scene(0,9,r8_u16(q+8));
    }else if(k==4 && n==15){
        slot=q[8];cab=q[9];
        if(slot>=9 || editor.types[slot]!=FROST_IR || cab>42)return 0;
        if(q[10]!=ir_cabs[slot])return 3;
        if(cab && (!store_ir_record(cab-1u,&crc) || crc!=frost_wire_get32(q+11)))return 3;
        ir_cabs[slot]=cab;ir_file_client.held_cab[slot]=64;ir_file_client.next_check=0;ok=1;
    }else if(k==5 && n==9 && q[8]<2){
        midi_bypass=q[8];global_client.next_check=0;++generation;return 1;
    }else if(k==6 && n==10 && r8_u16(q+8)>=200 && r8_u16(q+8)<=2000){
        if(!midi_editable())return 2;
        midi_tempo_apply(r8_u16(q+8));return 1;
    }else if((k==7||k==8)&&n>=14&&n<=30&&q[8]<60){
        slot=q[8];a=store_preset(slot);
        if(!r8_match(a,q+9))return 3;
        if(k==7)return n==14&&a&&fw_flash_load(slot)?1u:0u;
        if(!r8_label(q+14,n-14))return 0;
        for(i=0;i<17;i++)store_save_label[i]=i+14<n?(char)q[14+i]:0;
        if(!fw_flash_save(slot)){store_save_label[0]=0;return 2;}
        capture_client.error=0;return 1;
    }else if(k==9 && n==8){
        if(!ctl_mask)return 0;
        fsw_ctl();return 1;
    }
    if(ok){changed=1;++generation;}
    return ok;
}
static unsigned r8_host(const uint8_t *q,unsigned n,uint8_t *p,unsigned max){
    unsigned i,j,count,off;uint32_t r,crc;
    if(max<32||n<2)return 0;
    if(r8_upload.token&&gp5_ms()-r8_upload.last>30000u)r8_upload.token=0;
    p[0]=126;p[1]=q[1];p[2]=0;
    if(q[1]==54 && n==2){
        ctl_sync();p[2]=1;p[3]=9;p[4]=(uint8_t)current_preset;
        frost_wire_put32(p+5,editor.revision);r8_put16(p+9,ctl_mask);p[11]=(uint8_t)changed;p[12]=(uint8_t)midi_bypass;
        for(i=0;i<9;i++)p[13+i]=(uint8_t)(editor.types[i]==FROST_IR?ir_cabs[i]:255);
        frost_wire_put32(p+22,files_epoch);p[26]=(uint8_t)(!rem_busy()&&fw_editor_ready()&&editor_editable(&editor));
        p[27]=(uint8_t)(globals.tuner_ref-425);p[28]=(uint8_t)globals.cab_override;return 29;
    }
    if(q[1]==55){p[2]=(uint8_t)r8_change(q,n);return 3;}
    if(q[1]==56 && n==3 && q[2]<60){
        off=q[2];p[3]=off;count=60-off;if(count>4)count=4;if(max<5+21*count)return 3;
        p[4]=count;
        for(i=0;i<count;i++){
            uint8_t *t=p+5+21*i;r=store_preset(off+i);t[0]=r!=0;frost_wire_put32(t+1,r8_pcrc(r));
            for(j=0;j<16;j++)t[5+j]=r?FROST_FILE_AT(r+4)[j]:0;
        }
        p[2]=1;return 5+21*count;
    }
    if(q[1]==57 && n>=14&&n<=30&&q[2]<60&&q[8]<60){
        R8Group g;unsigned id=q[8]/FROST_PST_SLOTS;
        if(rem_busy()||r8_upload.token){p[2]=2;return 3;}
        r=store_preset(q[2]);
        if(!r||!r8_match(r,q+3)||!r8_match(store_preset(q[8]),q+9)){p[2]=3;return 3;}
        if(!r8_label(q+14,n-14)||!r8_group(id,&g))return 3;
        for(i=0;i<g.size;i++)r8_upload.data[i]=r8_byte(&g,i);
        off=q[8]%FROST_PST_SLOTS*FROST_PST_BYTES;
        for(i=0;i<FROST_PST_BYTES;i++)r8_upload.data[off+i]=FROST_FILE_AT(r)[i];
        if(n>14)for(i=0;i<16;i++)r8_upload.data[off+4+i]=(i+14<n)?q[14+i]:0;
        frost_wire_put32(r8_upload.data+off+(FROST_PST_BYTES-4u),store_crc_ram(r8_upload.data+off,(FROST_PST_BYTES-4u)));
        p[2]=(uint8_t)r8_commit(id,&g,r8_upload.data);
        if(p[2]==1 && q[8]==current_preset && q[2]!=q[8])changed=1;
        return 3;
    }
    if(q[1]==62 && n==4 && rem_valid(q[2],q[3])){
        count=(q[2]==1?64u:43u)-q[3];if(count>4)count=4;if(max<6+21*count)return 3;
        p[2]=1;p[3]=q[2];p[4]=q[3];p[5]=count;
        for(i=0;i<count;i++){
            uint8_t *t=p+6+21*i;r=rem_record(q[2],q[3]+i,&crc);t[0]=r!=0;frost_wire_put32(t+1,crc);
            for(j=0;j<16;j++)t[5+j]=r?FROST_FILE_AT(r)[j]:0;
        }
        return 6+21*count;
    }
    if(q[1]>=58&&q[1]<=61)return r8_storage(q,n,p,max);
    return 3;
}
#endif
#endif
