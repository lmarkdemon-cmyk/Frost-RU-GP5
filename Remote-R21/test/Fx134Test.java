package ru.frost.remote;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import static ru.frost.remote.PresetSync.Action.*;

/** JVM-only. Optional argument is a raw 3924-byte R21 preset group with Lab effects. */
public final class Fx134Test {
    private static void ok(boolean v){if(!v)throw new AssertionError();}
    private static void refused(Runnable fn){
        try{fn.run();throw new AssertionError("invalid data accepted");}
        catch(IllegalArgumentException expected){}
    }
    private static byte[] ble(byte[] src){
        int[] ints=new int[src.length];
        for(int i=0;i<src.length;i++)ints[i]=Wire.u(src[i]);
        Wire w=new Wire();byte[] result=null;
        for(byte[] packet:Wire.packets(8191,ints)){
            ok(packet.length<=20&&result==null);
            result=w.accept(packet);
        }
        ok(Arrays.equals(src,result));return result;
    }
    private static byte[] status(int count,boolean verify){
        byte[] b=Arrays.copyOf(new byte[]{126,28,1,36,-1,0,0,0,127,1,20,0,0,0,(byte)count},verify?31:15);
        if(verify)System.arraycopy(R8.name("8 BIT CHAOS"),0,b,15,11);
        return ble(b);
    }
    private static PresetSync.Snapshot pending(int selected,int type,int... p){
        byte[] chain=new byte[37];
        chain[0]=126;chain[1]=24;chain[2]=1;chain[30]=20;chain[34]=1;
        for(int i=0;i<9;i++){
            chain[3+i]=(byte)(i<3?133+i:255);chain[12+i]=(byte)i;
            chain[21+i]=(byte)(i<3?1:0);
        }
        chain[3+selected]=(byte)type;
        PresetSync.Snapshot s=new PresetSync.Snapshot(ble(chain),selected);
        byte[] b=Arrays.copyOf(new byte[]{126,20,1,(byte)selected,(byte)type,1,(byte)selected,(byte)p.length},p.length>8?28:24);
        for(int i=0;i<p.length;i++){b[8+2*i]=(byte)p[i];b[9+2*i]=(byte)(p[i]>>8);}
        if(p.length>8)ok(!s.attach(Arrays.copyOf(b,24)));
        ok(s.attach(ble(b)));
        ok(Arrays.equals(Arrays.copyOf(s.values,p.length),p));
        return s;
    }
    private static void live(){
        PresetSync s=new PresetSync();
        ok(s.status(status(136,false))==READ);
        ok(s.status(new byte[]{126,28,0})==RETRY&&!s.legacy());
        s.pending=pending(0,133,0,120,2,1,40,0,1,90,95);
        ok(s.status(status(136,true))==PUBLISH&&s.fx131()&&s.fx134());
        ok(s.shown.parameters==9&&s.label().contains("8 BIT CHAOS"));
        ok(Arrays.equals(s.edit(126,21,0,8,95,0),new int[]{126,21,0,8,95,0,36,20,0,0,0}));
        s.pending=pending(1,134,0,3,710,50,20);
        ok(s.status(status(136,true))==PUBLISH&&s.shown.values[2]==710);
        s.pending=pending(2,135,0,1,-2,95,16);
        ok(s.status(status(136,true))==PUBLISH&&s.shown.values[2]==-2);
        byte[] state=Arrays.copyOf(new byte[]{126,54,1,9,36,20,0,0,0,1},29);
        state[26]=1;state[27]=15;
        R8.State now=new R8.State(ble(state));
        ok(now.matches(s));
        ok(Arrays.equals(now.op(7,36,1),new int[]{126,55,36,20,0,0,0,7,36,1}));
        state[5]++;ok(!new R8.State(state).matches(s));
        state[2]=0;refused(()->new R8.State(state));
        ok(s.status(status(133,false))==UNSUPPORTED);
        for(int n:new int[]{132,134,135,137,255})ok(new PresetSync().status(status(n,false))==UNSUPPORTED);
        PresetSync switching=new PresetSync();
        ok(switching.status(status(133,false))==READ);
        switching.pending=pending(0,133,0,120,2,1,40,0,1,90,95);
        ok(switching.status(status(136,true))==UNSUPPORTED&&switching.shown==null);
        PresetSync old=new PresetSync();old.pending=pending(1,134,0,3,710,50,20);
        ok(old.status(status(133,true))==UNSUPPORTED);
        PresetSync invalid=new PresetSync();invalid.pending=pending(0,136);
        ok(invalid.status(status(136,true))==UNSUPPORTED);
        int choices=0;
        for(int i=0;i<136;i++)if(PresetSync.allowed(i,136))choices++;
        ok(choices==134&&PresetSync.allowed(255,136)&&!PresetSync.allowed(136,136));
        ok(!PresetSync.allowed(38,136)&&!PresetSync.allowed(57,136));
        for(int id=133;id<=135;id++)
            ok(PresetSync.allowed(id,136)&&!PresetSync.allowed(id,133)&&!PresetSync.allowed(id,87));
    }
    private static byte[] sample(){
        byte[] data=new byte[3924];
        R8.put(data,0,0x09035046);data[30]=1;
        for(int i=0;i<9;i++){
            data[21+i]=(byte)i;
            int at=32+44*i;
            data[at]=(byte)(i<3?133+i:255);
            if(i<3){data[at+1]=1;data[at+3]=(byte)(i==0?9:5);}
        }
        System.arraycopy(new byte[]{'C','P','1',(byte)0xa1,12,0,0,(byte)0xa0},0,data,112,8);
        R8.put(data,428,-1);R8.put(data,432,R8.crc(data,0,432));return data;
    }
    private static void transfer(byte[] data){
        R8.Storage layout=R8.V4_FX134;
        ok(layout.version==4&&layout.presetBytes==436&&layout.size(4)==data.length);
        R8.Block b=new R8.Block(4,layout);
        for(int off=0;off<data.length;off+=64){
            int len=Math.min(64,data.length-off);
            byte[] packet=Arrays.copyOf(new byte[]{126,58,1,4,1,114,0,0,0,(byte)off,(byte)(off>>8)},11+len);
            System.arraycopy(data,off,packet,11,len);
            if(off==64){
                packet[5]++;
                refused(()->b.accept(ble(packet)));
                refused(()->b.begin(1,data));
                packet[5]--;
            }
            ok(b.accept(ble(packet))==(off+len==data.length));
        }
        ok(b.exists&&b.key==114&&Arrays.equals(b.data,data));
        ok(Arrays.equals(b.begin(203,b.data),R8.append(new int[]{126,59,4,203,1,114,0,0,0},R8.hash(data))));
        ok(Arrays.equals(b.data,data));
        refused(()->b.begin(0,b.data));
        refused(()->new R8.Block(4,R8.V4).begin(1,b.data));
        refused(()->new R8.Block(4,R8.V3).begin(1,b.data));
        byte[] damaged=data.clone();damaged[112]^=1;
        refused(()->b.begin(1,damaged));
        damaged[32]=(byte)136;R8.put(damaged,432,R8.crc(damaged,0,432));
        refused(()->b.begin(1,damaged));
    }
    public static void main(String[] args)throws Exception{
        live();transfer(sample());
        for(String path:args)transfer(Files.readAllBytes(Paths.get(path)));
        System.out.println("FX134 live, BLE, guards, CP1 bytes, storage 4 and older profile isolation OK");
    }
}
