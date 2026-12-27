package ru.frost.remote;
import java.util.*;
public class Probe {
    static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format("%02x",v));return s.toString();}
    public static void main(String[] args){
        if(args.length==0){
            for(int i=-1;i<9;i++){
                int[] p=i<0?new int[]{126,24}:new int[]{126,20,i};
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
