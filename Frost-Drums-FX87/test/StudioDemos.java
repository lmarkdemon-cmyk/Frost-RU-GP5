package ru.frost.remote;

import java.util.*;
import java.io.*;

/** Offline Android export path, one complete arrangement for each demo. */
public final class StudioDemos {
    private static void render(DrumBeat b,File file)throws IOException{
        if(!file.createNewFile())throw new IOException("File exists: "+file);
        try(OutputStream o=new BufferedOutputStream(new FileOutputStream(file))){
            DrumExport.writeWav(o,b,1);
        }
        if(file.length()!=44+4L*b.frames(44100))throw new AssertionError();
        System.out.println(file.getName()+" "+SongPlanner.time(b)+" bars "+b.bars()+" "+Arrays.toString(b.form));
    }
    public static void main(String[] args)throws Exception{
        File out=new File(args[0]);
        if(!out.isDirectory())throw new IOException("Expected output directory");
        DrumBeat a=SongPlanner.create(DrumStyles.ALL[0],9,true,100,96,82,new Random(140));
        a.chords=new int[]{12,8,3,10};a.guitar=true;a.synth=true;a.synthLevel=24;
        a.keys=true;a.keyLevel=38;a.guitarLevel=50;a.fill=4;
        render(a,new File(out,"Frost-1.4-Rock-Am-100.wav"));
        DrumBeat b=SongPlanner.create(DrumStyles.ALL[96],9,false,90,112,84,new Random(142));
        b.chords=new int[]{24,29,24,24,29,29,24,24,31,29,24,31};
        b.form=new int[]{10002,20012,40012,50002};b.fill=4;
        b.keys=true;b.guitar=true;b.guitarLevel=39;
        render(b,new File(out,"Frost-1.4-Blues-A-12-8.wav"));
    }
}
