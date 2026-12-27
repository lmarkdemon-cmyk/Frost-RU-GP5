package ru.frost.remote;
import java.io.*;
import java.util.*;

/** Read-only Remote 0.8 smoke test. Emits only queries, encoded by the app. */
public final class Ble8Probe {
    static void ask(int... q){
        for(byte[] v:Wire.packets(1234,q))System.out.print(Probe.hex(v)+" ");
        System.out.println();
    }
    public static void main(String[] args)throws Exception{
        if(args.length==0){
            ask(126,54);
            for(int i=0;i<60;i+=4)ask(126,56,i);
            ask(126,62,1,1);ask(126,62,2,1);
            ask(126,58,0,0,0);ask(126,58,27,0,0);
            ask(126,34,0);ask(126,54);
            return;
        }
        Wire w=new Wire();
        Scanner s=new Scanner(System.in);
        while(s.hasNext()){
            String h=s.next();byte[] v=new byte[h.length()/2];
            for(int i=0;i<v.length;i++)v[i]=(byte)Integer.parseInt(h.substring(2*i,2*i+2),16);
            byte[] b=w.accept(v);if(b==null)continue;
            if(b.length<3||b[2]!=1)throw new IOException("Unexpected reply "+Probe.hex(b));
            if(b[1]==54)new R8.State(b);
            if(b[1]==56)new R8.Entry(b[3],b,5);
            if(b[1]==58)new R8.Block(b[3]).accept(b);
            System.out.println(Probe.hex(b));
        }
    }
}