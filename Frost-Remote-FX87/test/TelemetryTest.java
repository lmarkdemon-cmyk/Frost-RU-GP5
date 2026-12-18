package ru.frost.remote;
import java.nio.*;
import java.util.*;
public class TelemetryTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static byte[] stats(int id,int code){
        ByteBuffer b=ByteBuffer.allocate(40).order(ByteOrder.LITTLE_ENDIAN);
        b.putShort(0,(short)0x017e);b.putShort(4,(short)id);
        b.putInt(16,0x00184001);b.putInt(20,0x31585246);
        b.putInt(32,((code>>>7)<<30)|123);b.putInt(36,(code&127)|0xabcd0000);
        return b.array();
    }
    static byte[] reply(int id,float hz,float clarity){
        ByteBuffer b=ByteBuffer.allocate(36).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(0x2001047e).putInt(0x00207f4b).putInt(1).putInt(55).putInt(0).putInt(1).putInt(id).putFloat(hz).putFloat(clarity);
        return b.array();
    }
    static void levels(){
        Telemetry.Levels x=new Telemetry.Levels();
        check(!x.visible()&&!x.pending&&x.input(0)==-1);
        check(Arrays.equals(x.request(0),new int[]{126,28,3})&&x.pending);
        byte[] reply={126,28,1,1,11,1,96,114};
        check(Telemetry.Levels.matches(3,reply)&&!Telemetry.Levels.matches(1,reply)&&!Telemetry.Levels.matches(2,reply));
        check(!Telemetry.Levels.matches(3,Arrays.copyOf(reply,15)));
        check(!Telemetry.Levels.matches(3,Arrays.copyOf(reply,31)));
        x.accept(reply,100);
        check(!x.pending&&x.visible()&&x.input(699)==96&&x.output(699)==114);
        check(x.input(700)==-1&&x.output(700)==-1);
        byte[] r12={126,28,1,1,12,1,71,72};
        x.accept(r12,710);
        check(Telemetry.Levels.quiet(x.input(710))&&!Telemetry.Levels.quiet(x.output(710)));
        check(!Telemetry.Levels.quiet(0)&&!Telemetry.Levels.quiet(-1));
        check(Telemetry.Levels.label(71).equals("−24,5 dBFS"));
        check(Telemetry.Levels.label(72).equals("−24 dBFS"));
        check(Telemetry.Levels.label(Telemetry.Levels.IN_LOW).equals("−18 dBFS"));
        check(Telemetry.Levels.label(Telemetry.Levels.IN_HIGH).equals("−9 dBFS"));
        check(Telemetry.Levels.label(Telemetry.Levels.OUT_LOW).equals("−12 dBFS"));
        check(Telemetry.Levels.label(Telemetry.Levels.OUT_HIGH).equals("−6 dBFS"));
        check(Telemetry.Levels.pixel(Telemetry.Levels.BLUE_END,160)==95);
        check(Telemetry.Levels.pixel(72,160)==96);
        for(int width:new int[]{121,160,342,511,512,887}){
            int last=0;
            for(int code=0;code<=120;code++){
                int end=Telemetry.Levels.pixel(code,width);
                check(end>=last&&end<=width&&end==Math.round(width*code/120f));
                check(Telemetry.Levels.quiet(code)==(code>0&&code<72));
                last=end;
            }
            check(last==width);
        }
        check(Telemetry.Levels.label(-1).equals("—"));
        check(Telemetry.Levels.label(0).equals("≤−60 dBFS"));
        check(Telemetry.Levels.label(96).equals("−12 dBFS"));
        check(Telemetry.Levels.label(114).equals("−3 dBFS"));
        check(Telemetry.Levels.label(119).equals("−0,5 dBFS"));
        check(Telemetry.Levels.label(120).equals("0 dBFS"));
        for(int i=0;i<=120;i++){
            reply[6]=(byte)i;reply[7]=(byte)(120-i);
            x.accept(reply,800+i);check(x.input(800+i)==i&&x.output(800+i)==120-i);
        }
        for(int n=0;n<8;n++){
            x.accept(reply,1000);x.accept(Arrays.copyOf(reply,n),1001);
            check(!x.fresh(1001)&&!x.unsupported);
        }
        for(int n=0;n<8;n++){
            x.accept(reply,1000);
            byte[] bad=reply.clone();bad[n]=(byte)(n==4?10:127);
            x.accept(bad,1001);check(!x.fresh(1001)&&!x.unsupported);
        }
        reply[5]=0;x.accept(reply,1100);check(!x.fresh(1100)&&x.next>1100&&!x.unsupported);
        x.request(2200);x.missed(2600);check(!x.pending&&!x.unsupported&&x.next>2600);
        x.request(4000);x.accept(new byte[]{126,28,0},4050);
        check(x.unsupported&&!x.pending&&!x.visible());
        System.out.println("OK GP-5 R11/R12 levels, quiet blue, guide positions, 121 steps, timeout, stale and old firmware");
    }
    static void markers(){
        Telemetry.Levels x=new Telemetry.Levels();
        byte[] old={126,28,1,1,13,1,96,89};
        byte[] packet={126,28,1,2,13,7,96,89,2,1,4,1,1,23,0,0,0,0};
        check(x.request(0)[2]==3);x.accept(old,50);
        check(!x.ctlDue(100)&&x.request(130)[2]==4);
        check(Telemetry.Levels.matches(4,packet)&&!Telemetry.Levels.matches(4,old));
        for(int mode:new int[]{1,2,3})check(!Telemetry.Levels.matches(mode,packet));
        x.accept(packet,150);
        check(x.ctl(1,23)==258&&x.clips(1,23,749)==260&&x.clips(1,23,750)==-1);
        check(x.ctl(2,23)==-1&&x.clips(1,24,170)==-1);
        x.published(2,23);check(x.ctl(1,23)==-1);
        packet[5]=3;x.accept(packet,260);
        check(x.clips(1,23,260)==-1&&x.ctl(1,23)==258);
        packet[5]=7;packet[11]=2;x.accept(packet,320);
        check(x.clips(1,23,321)==-1&&!x.fresh(321));
        x.accept(new byte[]{126,28,0},420);
        check(x.ctlDue(421)&&x.request(421)[2]==3);
        check(x.ctlRequest(500)[1]==54);
        byte[] state=new byte[29];state[0]=126;state[1]=54;state[2]=1;state[3]=8;state[4]=1;state[5]=23;state[10]=1;
        x.ctlReply(state,510);check(x.ctl(1,23)==256&&!x.ctlPending);
        x.ctlReply(null,520);check(x.ctl(1,23)==-1);
        System.out.println("PASS R13 assignments, full-scale markers, stale peaks, invalid masks and older firmware");
    }
    public static void main(String[] a){
        markers();
        levels();
        for(int i=0;i<512;i++){
            int want=i==0?-1:(int)Math.round((i-1)*204800.0/278494);
            check(Telemetry.dsp(stats(i,i))==want);
        }
        Telemetry.Meter meter=new Telemetry.Meter();
        meter.accept(stats(1,69),0);check(meter.value(0)==50);
        meter.accept(stats(2,137),1200);check(meter.value(1200)==50);
        meter.accept(stats(3,68),2550);check(meter.value(2550)==100);
        meter.accept(stats(3,68),8550);check(meter.value(8551)==-1);
        for(int i=0;i<35;i++)check(Telemetry.decode(new byte[i],55)==null);
        check(Telemetry.decode(reply(7,440,1),54)==null);
        check(Telemetry.decode(reply(7,Float.NaN,1),55)==null);
        check(Telemetry.decode(reply(8,0,0),55).active);
        Telemetry.Note n=new Telemetry.Note();
        int count=0;
        for(int ref=425;ref<=450;ref++)for(int midi=23;midi<=88;midi++)for(int cents=-49;cents<=49;cents+=7){
            float hz=(float)(ref*Math.pow(2,(midi-69+cents/100.)/12));
            n.clear();n.update(Telemetry.decode(reply(12,hz,.95f),55),ref,2000);
            check(n.valid(2000)&&n.midi==midi&&Math.abs(n.cents-cents)<.001);
            check(!n.valid(3200));count++;
        }
        n.clear();n.update(Telemetry.decode(reply(15,82.407f,1),55),440,0);check(n.name().equals("E2"));
        n.update(Telemetry.decode(reply(16,110f,1),55),440,100);check(n.name().equals("A2"));
        n.update(Telemetry.decode(reply(17,110f,.1f),55),440,200);check(!n.valid(200));
        n.update(Telemetry.decode(reply(18,0f,0),55),440,300);check(!n.valid(300));
        int[] stage=Telemetry.stage(0x12345678);
        check(Arrays.equals(stage,new int[]{126,3,0,0,75,127,16,0,1,0,0,0,120,86,52,18,0,0,0,0}));
        check(Arrays.equals(Telemetry.cc(247,true),new byte[]{(byte)129,(byte)247,(byte)176,86,127}));
        check(Telemetry.cc(247,false)[4]==0);
        System.out.println("OK: "+count+" notes, 512 DSP codes, CC86, stale/invalid responses, silence");
    }
}
