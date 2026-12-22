package ru.frost.remote;

import java.util.Arrays;
import static ru.frost.remote.PresetSync.Action.*;

/** Pure JVM test. All pedal responses are synthesized here. */
public final class Fx131Test {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static byte[] ble(byte[] payload){
        int[] p=new int[payload.length];for(int i=0;i<p.length;i++)p[i]=Wire.u(payload[i]);
        Wire wire=new Wire();byte[] result=null;
        for(byte[] frag:Wire.packets(127,p)){check(frag.length<=20);result=wire.accept(frag);}
        check(Arrays.equals(payload,result));return result;
    }
    static byte[] status(int count,boolean detailed){
        byte[] p=new byte[detailed?31:15];p[0]=126;p[1]=28;p[2]=1;p[3]=5;p[9]=1;
        R8.put(p,10,234);p[14]=(byte)count;return ble(p);
    }
    static void test(int id,int params){
        PresetSync sync=new PresetSync();
        check(sync.status(status(133,false))==READ);
        byte[] chain=new byte[37];chain[0]=126;chain[1]=24;chain[2]=1;
        for(int i=0;i<9;i++){chain[3+i]=(byte)(i==8?id:255);chain[12+i]=(byte)i;}
        chain[29]=1;R8.put(chain,30,234);chain[34]=1;
        sync.pending=new PresetSync.Snapshot(ble(chain),8);
        byte[] b=new byte[params>8?28:24];
        b[0]=126;b[1]=20;b[2]=1;b[3]=8;b[4]=(byte)id;b[5]=1;b[6]=8;b[7]=(byte)params;
        for(int i=0;i<params;i++){int v=i*300-1500;b[8+2*i]=(byte)v;b[9+2*i]=(byte)(v>>8);}
        if(params>8)check(!sync.pending.attach(Arrays.copyOf(b,24)));
        check(sync.pending.attach(ble(b)));
        check(sync.status(status(133,true))==PUBLISH&&sync.fx131());
        check(sync.shown.type[8]==id&&sync.shown.parameters==params);
        for(int i=0;i<params;i++)check(sync.shown.values[i]==i*300-1500);
        byte[] state=new byte[29];state[0]=126;state[1]=54;state[2]=1;state[3]=9;state[4]=5;
        R8.put(state,5,234);check(new R8.State(ble(state)).matches(sync));
        state[3]=8;check(!new R8.State(ble(state)).matches(sync));
        check(sync.status(status(87,false))==UNSUPPORTED);
    }
    static void readBanks(R8.Storage storage){
        for(int id=0;id<storage.groups;id++){
            byte[] source=new byte[storage.size(id)];
            if(id==storage.global){
                R8.put(source,0,0x14746);
                if(storage==R8.V4){source[27]=2;source[28]=1;source[30]=60;source[31]=2;source[32]=1;}
                R8.put(source,60,R8.crc(source,0,60));
            }
            R8.Block block=new R8.Block(id,storage);
            while(block.offset<source.length){
                int[] ask=block.ask();check(ask[1]==58&&ask[2]==id);
                int offset=ask[3]+(ask[4]<<8),length=Math.min(64,source.length-offset);
                byte[] reply=new byte[11+length];
                reply[0]=126;reply[1]=58;reply[2]=1;reply[3]=(byte)id;reply[4]=1;
                R8.put(reply,5,0x88776655);reply[9]=(byte)offset;reply[10]=(byte)(offset>>8);
                System.arraycopy(source,offset,reply,11,length);
                check(block.accept(ble(reply))==(offset+length==source.length));
            }
            check(block.exists&&Arrays.equals(source,block.data));storage.validate(id,block.data);
        }
    }
    public static void main(String[] args){
        readBanks(R8.V4);readBanks(R8.V3);
        test(31,10);test(39,9);test(114,10);
        test(38,3);test(57,2);
        int[] counts={8,8,4,3,5,3,3,4,3,5,5,5,5,6,6,6};
        for(int i=117;i<=132;i++)test(i,counts[i-117]);
        int visible=0;
        for(int id=0;id<=132;id++)if(PresetSync.allowed(id,133))visible++;
        check(visible==131&&!PresetSync.allowed(38,133)&&!PresetSync.allowed(57,133));
        check(!PresetSync.allowed(133,133)&&PresetSync.allowed(255,133));
        check(new PresetSync().status(status(117,false))==UNSUPPORTED);
        byte[] v=new byte[31];v[0]=126;v[1]=48;v[2]=1;v[3]=2;
        v[6]=2;v[15]=2;v[24]=v[25]=v[26]=1;
        R8.put(v,27,R8.crc(v,4,23));int[] settings=RemoteWire.settings(ble(v));
        check(settings.length==23&&settings[2]==2&&settings[11]==2&&settings[22]==1);
        v[3]=1;check(RemoteWire.settings(v)==null);
        v[3]=2;v[26]=2;R8.put(v,27,R8.crc(v,4,23));check(RemoteWire.settings(v)==null);
        R8.Storage s=R8.V4;
        check(s.groups==29&&s.amp==7&&s.ir==14&&s.global==28&&s.bank(1,63)==13&&s.bank(2,42)==27);
        check(s.size(6)==3924&&s.size(7)==4000&&s.size(14)==3144&&s.size(28)==4032);
        for(int g=0;g<s.groups;g++)check(s.group(s.tag(g),s.index(g))==g);
        check(R8.V3.groups==28&&R8.V3.size(5)==4004&&R8.V3.bank(2,42)==26);
        check(Chocolate.knob(1,1,true)==10&&Chocolate.knob(9,10,true)==99);
        check(Telemetry.cc(0,true,true)[3]==105&&Telemetry.cc(0,true,false)[3]==86);
        System.out.println("FX131: BLE, 9/10 parameters, 117..132, settings v2, profiles, MIDI, storage maps OK");
    }
}
