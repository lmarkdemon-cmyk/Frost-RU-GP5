package ru.frost.remote;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import static ru.frost.remote.R8.*;

/** Offline checks for FPST v3, with an optional binary group of presets 37–45. */
public final class CpGroupsTest {
    static void check(boolean value){if(!value)throw new AssertionError();}
    static void reject(Runnable fn){
        try{fn.run();throw new AssertionError("Accepted incompatible data");}
        catch(IllegalArgumentException expected){}
    }
    static Block preset(byte[] data){
        Block b=new Block(4,V4_FX134);
        b.exists=true;b.key=0x4a525354;b.offset=b.data.length;
        System.arraycopy(data,0,b.data,0,data.length);
        return b;
    }
    static Block header(){
        Block global=new Block(V4_FX134.global,V4_FX134);
        byte[] page=new byte[75];
        page[0]=126;page[1]=58;page[2]=1;page[3]=(byte)global.id;page[4]=1;
        put(page,11,0x14746);page[44]='C';page[45]='P';page[46]=1;
        page[47]=9;page[48]=1;page[49]=5;page[50]=2;
        put(page,71,crc(page,11,60));
        check(!global.accept(page)&&global.offset==64);
        return global;
    }
    static byte[] fixture(boolean dense){
        byte[] data=new byte[3924];put(data,0,0x09035046);data[4]='T';
        data[30]=11;data[31]=1;
        for(int i=0;i<9;i++){
            data[21+i]=(byte)(8-i);int p=32+i*44;
            data[p]=(byte)(i%2==0?133:31);data[p+1]=(byte)(i%2);data[p+2]=(byte)(i%2);
            data[p+3]=(byte)(!dense&&i==8?8:9+(i%2));
            for(int j=0;j<data[p+3];j++)put(data,p+4+4*j,Float.floatToIntBits(i*10+j));
        }
        put(data,428,0xffff0008);put(data,432,crc(data,0,432));
        return data;
    }
    static void locality(CpGroups g,byte[] before,byte[] after){
        for(int i=0;i<before.length;i++){
            if(before[i]==after[i])continue;
            int r=i-g.base;
            if(r>=432&&r<436)continue;
            if(g.at>=0)check(i>=g.at&&i<g.at+8);
            else check(r>=34&&r<428&&(r-34)%44==0&&((before[i]^after[i])&1)==0);
        }
    }
    static void layout(boolean dense){
        byte[] orig=fixture(dense);
        Block g=header(),b=preset(orig);
        CpGroups c=new CpGroups(b,36,g);
        check(!c.wasLocal&&c.usb&&c.at==(dense?-1:420));
        check(Arrays.equals(c.masks,new int[]{1,256,16,128})&&Arrays.equals(c.encode(),orig));
        for(int i=0;i<512;i++){
            c.toggle(0,0); // The local extension must also represent all keys empty.
            for(int k=0;k<4;k++)c.masks[k]=(i*(2*k+1))&511;
            byte[] saved=c.encode();
            locality(c,orig,saved);
            check(Arrays.equals(b.data,orig));
            if(dense){
                for(int s=0;s<9;s++){
                    int q=0xa0|(s&1);
                    for(int k=0;k<4;k++)q|=((c.masks[k]>>s)&1)<<(1+k);
                    check(Wire.u(saved[34+44*s])==q);
                }
            }else{
                check(saved[420]=='C'&&saved[421]=='P'&&saved[422]=='1');
                for(int s=0;s<9;s++)for(int k=0;k<4;k++)
                    check(((saved[423+s/2]>>(k+(s%2)*4))&1)==((c.masks[k]>>s)&1));
                check((saved[427]&0xf0)==0xa0);
            }
            CpGroups reread=new CpGroups(preset(saved),36,g);
            check(reread.local&&!reread.changed()&&Arrays.equals(c.masks,reread.masks));
            reread.reset();check(reread.changed()&&Arrays.equals(reread.encode(),orig));
            c.reset();check(!c.changed());
        }
        Block noGlobals=new Block(V4_FX134.global,V4_FX134);
        check(Arrays.equals(new CpGroups(b,36,noGlobals).masks,new int[]{256,128,64,32}));
        g.data[40]=11;reject(()->new CpGroups(b,36,g));
        reject(()->new CpGroups(b,37,header()));reject(()->new CpGroups(b,45,header()));
        b.data[40]^=1;reject(()->new CpGroups(b,36,header()));
        b.data[40]^=1;b.data[dense?34:420]=42;put(b.data,432,crc(b.data,0,432));
        reject(()->new CpGroups(b,36,header()));
    }
    static void actual(byte[] data){
        Block b=preset(data),g=header();
        int[][] matrix={{1,2,4,6},{8,1,16,17},{1,16,32,8},{2,16,32,64},
            {1,8,16,32},{1,8,16,32},{2,8,32,64},{1,8,16,32},{2,16,32,64}};
        for(int i=0;i<9;i++){
            final CpGroups c=new CpGroups(b,36+i,g);
            check(c.local&&Arrays.equals(c.masks,matrix[i])&&Arrays.equals(data,c.encode()));
            reject(()->c.toggle(0,8));
            c.toggle(2,0);check(c.changed());
            byte[] changed=c.encode();locality(c,data,changed);
            int[] begin=b.begin(99,changed);
            check(begin[1]==59&&begin[2]==4&&begin[3]==99&&begin[4]==1&&begin[5]==0x54);
            CpGroups q=new CpGroups(preset(changed),36+i,g);
            check(Arrays.equals(q.masks,c.masks));q.toggle(2,0);
            check(Arrays.equals(q.encode(),data));
        }
        check(Arrays.equals(b.data,data));
        System.out.println("Presets 37–45, guarded upload, edit/undo and untouched neighbors OK");
    }
    public static void main(String[] args)throws Exception{
        layout(false);layout(true);
        System.out.println("CP1 + packed groups, 512 combinations each, reset, defaults and refusal checks OK");
        if(args.length==1)actual(Files.readAllBytes(Paths.get(args[0])));
    }
}
