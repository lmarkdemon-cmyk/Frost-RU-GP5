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
    public static void main(String[] a){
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
