package ru.frost.remote;

import java.util.Arrays;
import static ru.frost.remote.R8.*;
import static ru.frost.remote.Wire.u;

/**
 * R21 preset_store.h. Masks address physical slots, global defaults address
 * visible positions. Never re-encode the sound, native CTL or adjacent presets.
 */
final class CpGroups {
    static final int STRIDE=44, SIZE=436;
    final int id,base,at,occupied;
    final String title;
    final boolean usb,wasLocal;
    final int[] type=new int[9], order=new int[9], masks=new int[4];
    private final int[] defaults=new int[4], initial;
    private final byte[] original;
    boolean local;

    // Only the first 64 bytes of GLB are needed, including their own CRC.
    CpGroups(Block group,int preset,Block globals){
        require(group.storage==V4_FX134&&group.exists&&group.offset==group.data.length);
        require(preset>=0&&preset<60&&group.id==preset/9);
        group.storage.validate(group.id,group.data);
        original=group.data;
        id=preset;
        base=(id%9)*SIZE;
        require(word(original,base)==0x09035046);
        title=num(id+1)+"   "+text(original,base+4);
        int found=-1,used=0;
        boolean dense=true,plain=true;
        for(int i=0;i<9;i++){
            int p=base+32+STRIDE*i;
            type[i]=u(original[p]);
            order[i]=u(original[base+21+i]);
            if(type[i]!=255)used|=1<<i;
            if(found<0&&u(original[p+3])<=8)found=p+36;
            if((original[p+2]&0xe0)!=0xa0)dense=false;
            if(u(original[p+2])>1)plain=false;
        }
        occupied=used;
        at=found;
        // An incompatible extension is not ours to replace.
        if(at<0)require(dense||plain);
        local=wasLocal=at<0?dense:original[at]=='C'&&original[at+1]=='P'&&original[at+2]=='1'&&(original[at+7]&0xf0)==0xa0;
        if(at>=0&&!local)require(zero(original,at,at+8));

        require(globals.storage==V4_FX134&&globals.id==V4_FX134.global);
        byte[] glb=globals.data;
        if(globals.exists)require(globals.offset>=64&&word(glb,0)==0x14746&&word(glb,60)==crc(glb,0,60));
        boolean valid=globals.exists&&glb[33]=='C'&&glb[34]=='P'&&u(glb[35])<=1;
        for(int k=0;k<4;k++)if(glb[36+k]<1||glb[36+k]>9)valid=false;
        usb=valid&&glb[35]==1;
        for(int k=0;k<4;k++){
            int pos=valid?glb[36+k]-1:k;
            defaults[k]=occupied&(1<<order[pos]);
        }
        if(local){
            for(int i=0;i<9;i++)if(type[i]!=255){
                int bits=at<0?u(original[base+34+i*STRIDE])>>1:u(original[at+3+i/2])>>(4*(i%2));
                for(int k=0;k<4;k++)if((bits&(1<<k))!=0)masks[k]|=1<<i;
            }
        }else reset();
        initial=masks.clone();
    }

    void toggle(int k,int i){
        require(k>=0&&k<4&&i>=0&&i<9&&type[i]!=255);
        masks[k]^=1<<i;
        local=true;
    }
    void reset(){local=false;System.arraycopy(defaults,0,masks,0,4);}
    boolean changed(){return local!=wasLocal||!Arrays.equals(initial,masks);}

    byte[] encode(){
        byte[] data=original.clone();
        if(!changed())return data;
        for(int m:masks)require((m&~occupied)==0);
        if(at>=0){
            Arrays.fill(data,at,at+8,(byte)0);
            if(local){
                data[at]='C';data[at+1]='P';data[at+2]='1';data[at+7]=(byte)0xa0;
            }
        }
        for(int i=0;i<9;i++){
            int bits=0;
            if(local)for(int k=0;k<4;k++)if((masks[k]&(1<<i))!=0)bits|=1<<k;
            if(at>=0)data[at+3+i/2]|=(byte)(bits<<(4*(i%2)));
            else{
                int p=base+34+i*STRIDE;
                data[p]=(byte)((local?0xa0:0)|(bits<<1)|(data[p]&1));
            }
        }
        put(data,base+SIZE-4,crc(data,base,SIZE-4));
        V4_FX134.validate(id/9,data);
        return data;
    }
}
