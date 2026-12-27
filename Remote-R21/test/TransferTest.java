package ru.frost.remote;
import java.util.*;
import java.nio.file.*;
public class TransferTest {
    static void check(boolean b){if(!b)throw new AssertionError();}
    static void emit(int[] q){
        if(q[1]==53||q[1]==49)throw new AssertionError("No flash writes in BLE check");
        Wire w=new Wire();byte[] r=null;
        for(byte[] x:Wire.packets(3241,q)){r=w.accept(x);System.out.print(Probe.hex(x)+" ");}
        System.out.println();check(r!=null&&r.length==q.length);
        for(int i=0;i<q.length;i++)check((r[i]&255)==q[i]);
    }
    public static void main(String[] args)throws Exception{
        byte[] globals=new byte[28];String hex="7e30010114640001000c0c0c0a01010000000f010000000132f14c2e";
        for(int i=0;i<28;i++)globals[i]=(byte)Integer.parseInt(hex.substring(i*2,i*2+2),16);
        int[] v=RemoteWire.settings(globals);check(v!=null&&v[0]==20&&v[1]==100&&v[14]==15);
        check(RemoteWire.save(globals,v)[6]==20);globals[7]^=2;check(RemoteWire.settings(globals)==null);
        for(int k:new int[]{1,2}){
            byte[] r=Files.readAllBytes(Paths.get(k==1?"out/check.nam":"out/check.wav"));
            check(RemoteWire.goodCRC(r,0));
            byte[] slot=new byte[26];slot[3]=(byte)k;slot[4]=1;
            emit(RemoteWire.begin(slot,20+k));
            for(int i=0;i<r.length;i+=32)emit(RemoteWire.chunk(r,i,20+k));
            slot[5]=1;System.arraycopy(r,r.length-4,slot,6,4);check(RemoteWire.matches(slot,r));
            slot[8]^=1;check(!RemoteWire.matches(slot,r));
        }
    }
}
