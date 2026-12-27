package ru.frost.remote;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Local IR-2 collection. No USB, Bluetooth or Android dependencies. */
final class CabinetBank {
    static final String FILE="ir2.bin";
    static final int BYTES=1048;
    static final class Model {
        final String key,title,layout,mode,mic;
        Model(String key,String title,String layout,String mode,String mic){
            this.key="IR2 "+key;this.title=title;this.layout=layout;this.mode=mode;this.mic=mic;
        }
    }
    static final Model[] models={
        new Model("V-Type 112","V-Type","1×12","CLEAN","R-121 · Balanced"),
        new Model("A-Type 212","A-Type","2×12","TWN","421 + 121 · Lo-Gn"),
        new Model("G10Gold 410","G10 Gold","4×10","TWEED","121 + 57 · Lo-Gn"),
        new Model("Blue 212","Blue","2×12","DIAMOND","421 + 121 · Hi-Gn"),
        new Model("G12-65 212","G12-65","2×12","CRUNCH","421 + 121 · Lo-Gn"),
        new Model("G12M 412","G12M Heritage","4×12","BRIT / BROWN","MD421 · Balanced"),
        new Model("Creambk 412","G12M Creamback","4×12","HI-GAIN","MD421 · Balanced"),
        new Model("V30 412","V30","4×12","SLDN / RFIER","MD421 · Balanced"),
        new Model("G12K100 412","G12K-100","4×12","MODDED","MD421 · Balanced")
    };
    final byte[][] records=new byte[models.length][BYTES];
    CabinetBank(InputStream stream)throws IOException{
        DataInputStream in=new DataInputStream(stream);
        for(int i=0;i<records.length;i++){
            byte[] r=records[i];in.readFully(r);
            float scale=Float.intBitsToFloat(R8.word(r,16));
            long sum=0;
            for(int j=20;j<1044;j+=2)sum+=Math.abs((int)Wire.i16(r,j));
            if(!RemoteWire.goodCRC(r,0)||!models[i].key.equals(R8.text(r,0))||
                    !(scale>0&&sum>0&&sum*scale<=8))throw new IOException("Invalid IR "+i);
        }
        if(in.read()!=-1)throw new IOException("Unexpected IR count");
    }
    // Slot 00 is reserved. A full bank requires an explicit choice.
    static int preferred(R8.Entry[] entries,byte[] record){
        int crc=R8.word(record,BYTES-4),first=0;
        for(R8.Entry entry:entries){
            if(entry.used&&entry.crc==crc)return entry.id;
            if(!entry.used&&first==0)first=entry.id;
        }
        return first;
    }
    // 80 Hz .. 10 kHz, relative to the largest displayed response.
    static float[] response(byte[] record){
        float[] db=new float[193];
        double peak=-Double.MAX_VALUE;
        for(int k=0;k<db.length;k++){
            double hz=80*Math.pow(125.0,(double)k/(db.length-1));
            double w=2*Math.PI*hz/44100.0,c=Math.cos(w),s=Math.sin(w),re=0,im=0;
            // Evaluate H(z) directly on the unit circle. The common gain cancels.
            for(int j=511;j>=0;j--){
                double next=c*re-s*im+Wire.i16(record,20+2*j);
                im=s*re+c*im;re=next;
            }
            db[k]=(float)(10*Math.log10(Math.max(1e-18,re*re+im*im)));
            peak=Math.max(peak,db[k]);
        }
        for(int i=0;i<db.length;i++)db[i]=(float)Math.max(-36,db[i]-peak);
        return db;
    }
}
