package ru.frost.remote;
import java.util.*;
public class MeterProbe {
    public static void main(String[] args){
        int token=0x464b0103;
        if(args.length==1&&args[0].equals("cc")){
            System.out.println(Probe.hex(Telemetry.cc(8055,true)));
            System.out.println(Probe.hex(Telemetry.cc(8055,false)));return;
        }
        if(args.length==0){
            for(int[] q:new int[][]{{126,1},Telemetry.stage(token),Telemetry.read()}){
                for(byte[] a:Wire.packets(8055,q))System.out.print(Probe.hex(a)+" ");
                System.out.println();
            }
            return;
        }
        Wire w=new Wire();int count=0;
        for(String s:args){
            byte[] b=new byte[s.length()/2];
            for(int i=0;i<b.length;i++)b[i]=(byte)Integer.parseInt(s.substring(i*2,i*2+2),16);
            byte[] reply=w.accept(b);if(reply==null)continue;
            if(count%3==0){
                if(Telemetry.dsp(reply)<0)throw new AssertionError(Probe.hex(reply));
                System.out.println("DSP peak "+Telemetry.dsp(reply)+"%");
            }else if(count%3==1){
                if(!Arrays.equals(reply,new byte[]{126,3,1}))throw new AssertionError(Probe.hex(reply));
            }else{
                Telemetry.Pitch p=Telemetry.decode(reply,token);
                if(p==null)throw new AssertionError(Probe.hex(reply));
                System.out.println("tuner active="+p.active+" freq="+p.hz+" seq="+p.sequence);
            }
            count++;
        }
        if(count==0||count%3!=0)throw new AssertionError("incomplete");
    }
}
