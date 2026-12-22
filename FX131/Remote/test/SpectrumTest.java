package ru.frost.remote;
import java.util.*;
/** Captured-frame schema, packet fragmentation and the shared 7E 1C path. */
public class SpectrumTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        byte[] b=new byte[37];b[0]=126;b[1]=28;b[2]=1;b[3]=5;b[4]=1;
        b[5]=7;b[6]=(byte)255;b[7]=(byte)255;b[8]=(byte)184;b[9]=1;
        b[10]=7;Arrays.fill(b,12,37,(byte)90);b[20]=7;
        check(Arrays.equals(SpectrumFrame.request(1),new int[]{126,28,5,1}));
        for(int i=0;i<5;i++)check(!Telemetry.Levels.matches(i,b));
        check(Telemetry.Levels.matches(5,b));
        for(int i:new int[]{8,10,15,18,31}){
            byte[] x=Arrays.copyOf(b,i);
            check(!Telemetry.Levels.matches(5,x)&&SpectrumFrame.parse(x)==null);
        }
        check(Telemetry.Levels.matches(5,new byte[]{126,28,0}));
        int[] payload=new int[b.length];
        for(int i=0;i<b.length;i++)payload[i]=b[i]&255;
        for(int ms:new int[]{0,255,8191,8192,98765}){
            Wire wire=new Wire();byte[] result=null;
            for(byte[] part:Wire.packets(ms,payload)){
                check(part.length<=20&&result==null);result=wire.accept(part);
            }
            check(Arrays.equals(result,b));
            SpectrumFrame f=SpectrumFrame.parse(result);
            check(f!=null&&f.hz==440&&f.level==-7&&f.channel==1&&f.seq==65535&&f.wetDry&&f.valid);
            check(f.db[8]==-7&&f.db[7]==-90&&f.db[24]==-90);
        }
        for(int index:new int[]{0,1,2,3,4,5,9,10,11,20,36}){
            byte[] x=b.clone();x[index]=(byte)255;
            check(SpectrumFrame.parse(x)==null);
        }
        b[8]=b[9]=0;b[10]=b[20]=90;
        for(int flags=0;flags<8;flags++){
            b[5]=(byte)flags;
            SpectrumFrame f=SpectrumFrame.parse(b);
            check(f!=null&&f.level==-90&&f.hz==0&&f.valid==((flags&1)!=0)&&f.wetDry==((flags&2)!=0)&&f.channel==flags/4);
        }
        check(SpectrumFrame.parse(null)==null);
        for(int ch=0;ch<=1;ch++)for(int t=0;t<5000;t+=100){
            SpectrumFrame f=SpectrumFrame.sample(t,ch);
            check(f.valid&&f.channel==ch&&f.hz>=60&&f.db.length==25&&f.level<0);
        }
        System.out.println("Spectrum: 25 bands, packet routing, flags, invalid data, legacy replies and demo OK");
    }
}
