package ru.frost.remote;

import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.Intent;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.widget.ProgressBar;
import android.widget.Toast;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;

/** One foreground Activity owns the picker. Only the worker owns the SAF stream. */
final class DrumExport {
    static final int PICK=4281;
    private static final int RATE=44100, LIMIT=RATE*600, FADE=RATE*120/1000;
    private static final String PARTIAL=" В выбранной папке мог остаться пустой или неполный файл.";
    private final MainActivity a;
    private AlertDialog dialog;
    private ProgressBar progress;
    private DrumBeat pending;
    private int repeats;
    private Job job;
    private boolean destroyed;

    DrumExport(MainActivity a){this.a=a;}

    void choose(DrumBeat b){
        if(destroyed||dialog!=null||pending!=null||job!=null)return;
        final DrumBeat snapshot=new DrumBeat(b);
        ArrayList<String> rows=new ArrayList<>();
        for(int n=1;n<=(snapshot.songMode()?1:16);n*=2){
            int count=frames(snapshot,n);
            if(count>LIMIT)break;
            rows.add(n+"×   ·   "+description(count));
        }
        if(rows.isEmpty()){a.toast("Длина минусовки превышает 10 минут.");return;}
        dialog=new AlertDialog.Builder(a).setTitle(snapshot.songMode()?"Песня целиком · WAV":"Повторы WAV · до 10 минут")
            .setItems(rows.toArray(new String[0]),(d,i)->{
                if(destroyed)return;
                repeats=1<<i;
                pending=snapshot;
                String title=snapshot.name==null?"":snapshot.name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]"," ").trim();
                String file="Frost "+title+" "+snapshot.bpm+" bpm x"+repeats+".wav";
                Intent pick=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("audio/wav").putExtra(Intent.EXTRA_TITLE,file);
                try{a.startActivityForResult(pick,PICK);}
                catch(RuntimeException e){pending=null;a.toast("Не удалось открыть выбор места для WAV.");}
            }).setNegativeButton("Отмена",null).create();
        dialog.setOnDismissListener(d->{if(dialog==d)dialog=null;});
        dialog.show();
    }

    void result(Uri uri){
        if(destroyed||job!=null)return;
        DrumBeat beat=pending;
        pending=null;
        if(uri==null){a.toast("Экспорт WAV отменён.");return;}
        if(beat==null||!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())){
            a.toast("Не удалось начать экспорт WAV."+PARTIAL);return;
        }
        progress=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
        progress.setKeepScreenOn(true);
        progress.setMax(100);
        dialog=new AlertDialog.Builder(a).setTitle("Сохранение WAV")
            .setMessage("Подготовка звука…").setView(progress)
            .setNegativeButton("Отмена",(d,i)->cancel()).setOnCancelListener(d->cancel()).create();
        dialog.setCanceledOnTouchOutside(false);
        dialog.show();
        job=new Job(this,uri,beat,repeats);
        try{job.start();}
        catch(RuntimeException e){finish(job,false);}
    }

    private void cancel(){
        if(job==null||job.signal.isCanceled())return;
        job.interrupt();
        job.signal.cancel();
        Toast.makeText(a.getApplicationContext(),"Экспорт WAV отменён."+PARTIAL,Toast.LENGTH_LONG).show();
    }

    void destroy(){
        destroyed=true;
        pending=null;
        cancel();
        job=null;
        if(dialog!=null)dialog.dismiss();
        dialog=null;progress=null;
    }

    private void update(Job j,int percent){
        if(job!=j||destroyed||j.signal.isCanceled())return;
        progress.setProgress(percent);
        dialog.setMessage("Стерео · 44,1 кГц · 16 бит    "+percent+" %");
    }

    private void finish(Job j,boolean saved){
        if(job!=j||destroyed)return;
        job=null;
        dialog.dismiss();
        dialog=null;progress=null;
        if(!j.signal.isCanceled())a.toast(saved?"WAV сохранён · "+description(frames(j.beat,j.repeats))
                                             :"Не удалось сохранить WAV."+PARTIAL);
    }

    private static String description(int count){
        long tenths=(count*10L+RATE/2)/RATE;
        return String.format(Locale.US,"%d:%02d,%d   ·   %.1f МБ",
            tenths/600,tenths/10%60,tenths%10,(44+count*4)/1000000.0).replace('.',',');
    }

    // A slow cloud provider must not keep a destroyed Activity alive.
    private static final class Job extends Thread {
        final WeakReference<DrumExport> owner;
        final ContentResolver resolver;
        final Handler main=new Handler(Looper.getMainLooper());
        final CancellationSignal signal=new CancellationSignal();
        final Uri uri;
        final DrumBeat beat;
        final int repeats;

        Job(DrumExport owner,Uri uri,DrumBeat beat,int repeats){
            super("Frost WAV");
            this.owner=new WeakReference<>(owner);
            resolver=owner.a.getApplicationContext().getContentResolver();
            this.uri=uri;this.beat=beat;this.repeats=repeats;
        }
        void report(int percent){
            main.post(()->{DrumExport e=owner.get();if(e!=null)e.update(this,percent);});
        }
        @Override public void run(){
            boolean ok=false;
            try{
                signal.throwIfCanceled();
                ParcelFileDescriptor fd=resolver.openFileDescriptor(uri,"wt",signal);
                if(fd==null)throw new IOException("Document provider unavailable");
                try(OutputStream out=new BufferedOutputStream(new ParcelFileDescriptor.AutoCloseOutputStream(fd),65536)){
                    render(out,beat,repeats,this);
                }
                ok=true; // close/flush also succeeded
            }catch(IOException|RuntimeException ignored){}
            final boolean saved=ok;
            main.post(()->{DrumExport e=owner.get();if(e!=null)e.finish(this,saved);});
        }
    }

    static int frames(DrumBeat beat,int repeats){
        if(repeats<1||repeats>16||(repeats&(repeats-1))!=0||beat.bpm<40||beat.bpm>240)
            throw new IllegalArgumentException("Invalid WAV length");
        return (int)Math.min(Integer.MAX_VALUE,Math.round(RATE*15.0*beat.steps()*beat.bars()*repeats/beat.bpm));
    }

    /** JVM test entry point. The caller owns the stream. */
    static void writeWav(OutputStream out,DrumBeat beat,int repeats)throws IOException{
        render(out,new DrumBeat(beat),repeats,null);
    }

    private static void render(OutputStream out,DrumBeat beat,int repeats,Job job)throws IOException{
        int total=frames(beat,repeats);
        if(total<=0||total>LIMIT)throw new IllegalArgumentException("WAV exceeds 10 minutes");
        if(job!=null)job.signal.throwIfCanceled();
        DrumEngine engine=new DrumEngine(beat);
        engine.prepare(RATE);
        if(job!=null)job.signal.throwIfCanceled();
        ByteBuffer header=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        header.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36+total*4)
            .put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16)
            .putShort((short)1).putShort((short)2).putInt(RATE).putInt(RATE*4)
            .putShort((short)4).putShort((short)16)
            .put("data".getBytes(StandardCharsets.US_ASCII)).putInt(total*4);
        out.write(header.array());
        final int block=2048;
        short[] stereo=new short[block*2];
        byte[] pcm=new byte[block*4];
        int last=-1;
        for(int done=0;done<total;){
            if(job!=null)job.signal.throwIfCanceled();
            int n=Math.min(block,total-done);
            engine.render(stereo,n);
            for(int i=0;i<n*2;i++){
                int value=stereo[i],remaining=total-done-i/2-1;
                if(remaining<FADE)value=value*remaining/FADE;
                pcm[2*i]=(byte)value;
                pcm[2*i+1]=(byte)(value>>8);
            }
            out.write(pcm,0,n*4);
            done+=n;
            int percent=(int)(done*99L/total);
            if(job!=null&&percent!=last){job.report(percent);last=percent;}
        }
    }
}
