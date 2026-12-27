/* R21. In-memory GP-5, FPST and simulated power cycles. Optional argument:
 * read a 33-sector storage image into RAM. Never writes to the input. */
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#define FROST_EDITOR_WRITE_MS 120u
#include "tests/slot_editor_host.c"
#define CHECK(x) do { if(!(x)){fprintf(stderr,"line %d: %s (preset %u, ready %u, changed %u, err %u)\n",__LINE__,#x,current_preset,fw_editor_ready(),changed,preset_client.error);exit(1);} } while(0)
#define N FROST_PST_BYTES
static void run(unsigned n){while(n--){ge_tick();ge_audio(14);now+=20;}}
static void reboot(void){ge_reboot();for(unsigned n=0;n<350;++n){run(1);ge_tick_draw();}CHECK(boot_load_done);}
static void save(unsigned p){CHECK(fw_flash_save(p));run(180);CHECK(!capture_client.error && ge_ready() && !changed && store_preset(p));}
static void load(unsigned p){CHECK(fw_flash_load(p));run(180);CHECK(!preset_client.error && ge_ready() && !changed && current_preset==p);}
static void matches(unsigned a,unsigned b,unsigned c,unsigned d)
{
    CHECK(cp_group_mask(0)==a);CHECK(cp_group_mask(1)==b);
    CHECK(cp_group_mask(2)==c);CHECK(cp_group_mask(3)==d);
}
static void roundtrip(uint8_t *r,unsigned dense)
{
    FrostCpGroups a={{0,0,0,0},1},b;
    uint32_t w1[FROST_PRESET_COMPACT_WORDS],w2[FROST_PRESET_COMPACT_WORDS];
    uint8_t copy[N];unsigned k,i,j;
    CHECK(store_record_to_words(r,w1));
    for(i=0;i<512;++i){
        for(k=0;k<4;++k){
            a.mask[k]=(uint16_t)((i*(1+2*k))&511u);
            for(j=0;j<9;++j)if(r[32+44*j]==FROST_EMPTY)a.mask[k]&=~(1u<<j);
        }
        memcpy(copy,r,N);
        store_rec_set_cp(copy,&a);
        frost_wire_put32(copy+N-4,store_crc_ram(copy,N-4));
        CHECK(r8_valid(0,copy,N));
        CHECK(!!store_cp_packed(copy)==dense);
        CHECK(store_record_to_words(copy,w2));
        CHECK(!memcmp(w1,w2,sizeof w1));
        store_rec_cp(copy,&b);
        CHECK(b.local && !memcmp(a.mask,b.mask,sizeof a.mask));
        CHECK(store_convert_record(copy,copy));
        store_rec_cp(copy,&b);
        CHECK(b.local && !memcmp(a.mask,b.mask,sizeof a.mask));
        CHECK(store_rec_ctl(copy)==store_rec_ctl(r));
        CHECK(!memcmp(r+428,copy+428,4));
        CHECK(r8_valid(0,copy,N));
    }
}
int main(int argc,char **argv)
{
    unsigned i,j;
    uint8_t t[9],o[9],r[N],tmp[N];
    FrostCpGroups a;
    ge_init();run(90);boot_load_done=1;
    CHECK(ge_ready() && ge_editable());
    for(i=0;i<9;++i){t[i]=FROST_GAIN;o[i]=i;}
    CHECK(editor_queue_route(&editor,t,o,0));run(100);
    CHECK(ge_ready());globals.cp_usb=1;ctl_sync();ctl_mask=257;
    matches(1,2,4,8);
    save(0);CHECK(ge_preset_record(0,r)==N);
    store_rec_cp(r,&a);CHECK(!a.local);
    for(i=0;i<9;++i)r[34+44*i]=i&1;
    roundtrip(r,0);
    for(i=0;i<9;++i)r[35+44*i]=9+(i&1);
    roundtrip(r,1);
    puts("512 masks x4, both encodings, all bypass policies, record CRC, Remote 9, conversion and DSP payload passed.");
    cp_group_set(0,8,1);cp_group_set(1,8,1);cp_group_set(3,3,0);
    run(60);CHECK(changed && cp_groups.local);
    matches(257,258,4,0);save(1);
    cp_group_set(0,1,1);run(40);CHECK(changed);
    cp_group_set(0,1,0);run(40);CHECK(!changed);
    globals.cp_pos[0]=5;
    load(0);matches(16,2,4,8);CHECK(!cp_groups.local);
    load(1);matches(257,258,4,0);CHECK(ctl_mask==257);
    o[0]=8;o[8]=0;CHECK(editor_queue_route(&editor,t,o,0));run(90);
    matches(257,258,4,0);CHECK(ctl_mask==257);
    t[8]=FROST_FART;CHECK(editor_queue_route(&editor,t,o,0));run(90);
    matches(1,2,4,0);CHECK(ctl_mask==1);
    t[0]=FROST_EMPTY;CHECK(editor_queue_route(&editor,t,o,0));run(90);
    matches(0,2,4,0);CHECK(!ctl_mask);
    cp_group_set(0,0,1);cp_group_set(1,1,0);cp_group_set(2,2,0);
    matches(0,0,0,0);save(2);save(59);
    reboot();
    CHECK(current_preset==59 && cp_groups.local);matches(0,0,0,0);
    load(1);matches(257,258,4,0);save(3);
    CHECK(store_rename_preset(3,"GROUPS",gp5_ms()));load(3);
    matches(257,258,4,0);
    load(2);matches(0,0,0,0);CHECK(cp_groups.local);
    CHECK(ge_preset_record(3,r)==N);
    cp_group_set(1,8,1);
    ge_flash_cut(1,16);CHECK(fw_flash_save(3));run(150);ge_flash_cut(0,0);
    CHECK(ge_preset_record(3,tmp)==N && !memcmp(r,tmp,N));
    puts("Legacy defaults, independent 01/02/03/04/60, dirty undo, native CTL, reorder, removal, replacement, all off, reboot, copy, rename and interrupted save passed.");
    if(argc==2){
        unsigned found=0;
        FILE *f=fopen(argv[1],"rb");
        CHECK(f && fread(host_files,1,sizeof host_files,f)==sizeof host_files && fgetc(f)==EOF);fclose(f);
        ++files_epoch;reboot();
        for(i=0;i<FROST_PRESETS;++i)if(ge_preset_record(i,r)==N){
            store_rec_cp(r,&a);CHECK(!a.local);
            CHECK(r8_valid(i/9,r,N));
            roundtrip(r,0);
            load(i);CHECK(!cp_groups.local);
            for(j=0;j<4;j++){
                unsigned slot=editor.order[globals.cp_pos[j]-1];
                CHECK(cp_group_mask(j)==(editor.types[slot]==FROST_EMPTY?0u:1u<<slot));
            }
            ++found;
        }
        CHECK(found);printf("Loaded %u legacy presets from RAM and tested 512 assignments per record.\n",found);
    }
    return 0;
}
