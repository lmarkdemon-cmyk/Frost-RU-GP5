package ru.frost.remote;

import java.io.*;

/** Offline copy of the CC0 Virtuosity mid microphone bank. */
final class AcousticKit {
    interface Source { InputStream open() throws IOException; }
    static volatile Source source=()->new FileInputStream("assets/virtuosity.fdk");
    private static float[][] cache;
    private static int hz;
    static synchronized float[][] get(int rate){
        if(cache!=null&&hz==rate)return cache;
        try(DataInputStream data=new DataInputStream(new BufferedInputStream(source.open(),65536))){
            if(data.readInt()!=0x46444b31)throw new IOException("Bad kit header");
            float[][] tmp=new float[16][];
            for(int i=0;i<16;i++){
                int n=data.readInt();
                if(n<100||n>200000)throw new IOException("Bad voice length");
                byte[] raw=new byte[2*n];data.readFully(raw);
                float[] voice=new float[n];
                for(int j=0;j<n;j++)voice[j]=((raw[j*2]<<8)|(raw[j*2+1]&255))/32768f;
                if(rate!=44100){
                    float[] v=new float[(int)Math.round(n*(double)rate/44100.)];
                    for(int j=0;j<v.length;j++){
                        double t=j*44100./rate;int k=Math.min(n-2,(int)t);
                        v[j]=voice[k]+(voice[k+1]-voice[k])*(float)(t-k);
                    }
                    voice=v;
                }
                tmp[i]=voice;
            }
            hz=rate;cache=tmp;return tmp;
        }catch(IOException e){return null;}
    }
}
