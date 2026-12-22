package ru.frost.remote;
import java.util.*;
public class RemoteProbe {
    static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format("%02x",v));return s.toString();}
    public static void main(String[] args){
        if(args.length==0){
            int[] chunk=new int[37];chunk[0]=126;chunk[1]=52;chunk[2]=31;
            for(int i=5;i<37;i++)chunk[i]=i*7;
            for(int[] p:new int[][]{{126,48},{126,50,1,1},{126,50,2,42},{126,51,2,42,0,0,0,0,0,31},chunk}){
                for(byte[] a:Wire.packets(2345,p))System.out.print(hex(a)+" ");
                System.out.println();
            }
        }else{
            Wire w=new Wire();
            for(String s:args){
                byte[] p=new byte[s.length()/2];
                for(int j=0;j<p.length;j++)p[j]=(byte)Integer.parseInt(s.substring(j*2,j*2+2),16);
                byte[] msg=w.accept(p);if(msg!=null)System.out.println(hex(msg));
            }
        }
    }
}
