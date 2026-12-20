package ru.frost.remote;
import java.util.*;
public class WireTest{
    static void check(boolean v){if(!v)throw new AssertionError();}
    public static void main(String[] args){
        int total=0;
        for(int ms:new int[]{0,1,127,128,240,247,8191,2147483647,-9}){
            for(int len=2;len<=255;len++){
                int[] data=new int[len];data[0]=126;data[1]=21;
                for(int i=2;i<len;i++)data[i]=(i*37+len)&255;
                Wire w=new Wire();byte[] output=null;
                List<byte[]> parts=Wire.packets(ms,data);
                for(byte[] x:parts){
                    check(x.length<=20&&x.length>1);
                    check(output==null);output=w.accept(x);
                }
                check(output!=null&&output.length==len);
                for(int i=0;i<len;i++)check((output[i]&255)==data[i]);
                parts.get(0)[3]^=1;
                for(byte[] x:parts)check(w.accept(x)==null);
                total++;
            }
        }
        System.out.println(total+" frame round trips and bad CRC checks passed");
        int[][] writes={{126,21,3,1,186,255},{126,22,3,1},{126,23,3,68}};
        for(int[] p:writes){
            System.out.print(Probe.hex(Wire.frame(p))+" ");
            for(byte[] b:Wire.packets(247,p))System.out.print(Probe.hex(b)+" ");
            System.out.println();
        }
    }
}
