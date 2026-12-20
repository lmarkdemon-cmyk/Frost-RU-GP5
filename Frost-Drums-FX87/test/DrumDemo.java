package ru.frost.remote;
import java.io.*;
import java.util.Locale;

/** Render exactly the samples used by the Android export dialog. */
public final class DrumDemo {
    public static void main(String[] args)throws Exception{
        if(args.length!=3){
            for(int i=0;i<Jam.ALL.length;i++){
                DrumBeat b=Jam.ALL[i].create(85);
                System.out.println(i+"  "+b.name+"   "+b.bpm+" BPM   "+Jam.progression(b).replace('\n',' '));
            }
            System.out.println("DrumDemo STYLE_ID REPEATS PATH.wav");
            return;
        }
        DrumBeat b=Jam.ALL[Integer.parseInt(args[0])].create(85);
        int repeats=Integer.parseInt(args[1]);
        File path=new File(args[2]);
        int samples=DrumExport.frames(b,repeats);
        if(samples>44100*600||path.exists())throw new IllegalArgumentException("Invalid duration or file already exists");
        try(OutputStream out=new BufferedOutputStream(new FileOutputStream(path))){
            DrumExport.writeWav(out,b,repeats);
        }
        if(path.length()!=44L+4L*samples)throw new IOException("Invalid WAV length");
        System.out.printf(Locale.ROOT,"%s / %.3f s / %d bytes%n",b.name,samples/44100.0,path.length());
    }
}
