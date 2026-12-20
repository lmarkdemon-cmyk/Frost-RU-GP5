package ru.frost.remote;

import android.content.ContentResolver;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.ref.WeakReference;

/** Immutable mix settings and shared read-only takes. No reference to the Activity. */
final class LoopExport extends Thread implements LoopMix.Progress {
    private final WeakReference<LoopStudio> owner;
    private final ContentResolver resolver;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final CancellationSignal signal=new CancellationSignal();
    private final DrumBeat beat;
    private final int length,backing;
    private final LoopMix.Layer[] tracks;
    volatile int percent;
    volatile boolean cancelled;
    private Uri dest;

    LoopExport(LoopStudio studio,ContentResolver resolver,DrumBeat b,int length,int backing,LoopMix.Layer[] tracks){
        super("Frost loop WAV");
        owner=new WeakReference<>(studio);
        this.resolver=resolver;beat=new DrumBeat(b);
        this.length=length;this.backing=backing;
        this.tracks=tracks;
        for(int i=0;i<tracks.length;i++)tracks[i]=tracks[i].copy();
    }
    void write(Uri uri){dest=uri;start();}
    void cancel(){cancelled=true;interrupt();signal.cancel();}
    @Override public void update(int value)throws IOException{
        if(cancelled)throw new IOException("Cancelled");
        percent=value;
    }
    @Override public void run(){
        boolean ok=false;
        try{
            signal.throwIfCanceled();
            ParcelFileDescriptor fd=resolver.openFileDescriptor(dest,"wt",signal);
            if(fd==null)throw new IOException("Cannot open document");
            try(OutputStream stream=new BufferedOutputStream(new ParcelFileDescriptor.AutoCloseOutputStream(fd),65536)){
                LoopMix.wav(stream,beat,length,backing,tracks,this);
            }
            ok=true;
        }catch(IOException|RuntimeException ignored){}
        final boolean done=ok;
        main.post(()->{LoopStudio ui=owner.get();if(ui!=null)ui.exported(this,done);});
    }
}
