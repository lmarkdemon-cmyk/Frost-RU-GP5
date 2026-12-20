package ru.frost.remote;

import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioTimestamp;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.SystemClock;
import android.system.ErrnoException;
import android.system.Os;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.nio.channels.FileChannel;
import java.util.Arrays;
import static ru.frost.remote.LoopMix.RATE;

/** All device work, including the nonblocking input drain, runs on DrumAudio's worker. */
final class LoopTransport {
    final DrumEngine engine;
    final LoopMix mix;
    final boolean record;
    final int lead,ticks;
    final AudioDeviceInfo preferred;
    final File cache;
    volatile boolean cancelled,tail;
    volatile String error,inputName="Подключение входа…";
    volatile int head,peak;
    volatile LoopMix.Layer completed;
    private final AudioTimestamp inTime=new AudioTimestamp(),outTime=new AudioTimestamp();
    private final short[] mono=new short[4096],scratch=new short[1024],click=new short[1323];
    private AudioRecord mic;
    private ShortBuffer raw;
    private LoopMix.Layer take;
    private long generated,lastData,routeAt;
    private int offset=Integer.MIN_VALUE,captured,source=-1,high;
    private boolean mixed;

    LoopTransport(DrumBeat b,int frames,int backing,LoopMix.Layer[] layers,boolean record,
                  AudioDeviceInfo preferred,File cache){
        this.record=record;this.preferred=preferred;this.cache=cache;
        engine=new DrumEngine(b);
        mix=new LoopMix(frames,backing,layers);
        lead=record?(int)Math.round((double)RATE*15*b.steps()/b.bpm):0;
        ticks=b.meter==2||b.meter==3?b.steps()/6:b.steps()%4==0?b.steps()/4:b.steps()/2;
    }

    // Reserve space before mapping. Unlink immediately, including on failure:
    // an open mapping survives the unlink, but no recording survives process exit.
    private ShortBuffer allocate(int frames)throws IOException{
        long bytes=frames*2L;
        if(cache.getUsableSpace()<bytes+4194304)throw new IOException("No space");
        File file=File.createTempFile("frost-take-",".pcm",cache);
        try(RandomAccessFile f=new RandomAccessFile(file,"rw")){
            if(!file.delete())throw new IOException("Cannot unlink take");
            try{Os.posix_fallocate(f.getFD(),0,bytes);}
            catch(ErrnoException e){
                byte[] blank=new byte[65536];
                for(long i=0;i<bytes;i+=blank.length){
                    if(cancelled)throw new IOException("Cancelled");
                    f.write(blank,0,(int)Math.min(blank.length,bytes-i));
                }
            }
            return f.getChannel().map(FileChannel.MapMode.READ_WRITE,0,bytes)
                .order(ByteOrder.nativeOrder()).asShortBuffer();
        }finally{if(file.exists())file.delete();}
    }
    private IllegalStateException fail(String message){
        error=message;return new IllegalStateException(message);
    }
    void open(){
        if(!record||cancelled)return;
        try{raw=allocate(lead+mix.length+RATE+4096);}
        catch(IOException|OutOfMemoryError e){throw fail("Не хватает места для дубля. Сократи число кругов.");}
        if(cancelled)return;
        for(int i=0;i<click.length;i++)
            click[i]=(short)(5600*Math.sin(i*2*Math.PI*970/RATE)*Math.exp(-i/260.0));
        int mask=AudioFormat.CHANNEL_IN_MONO,pcm=AudioFormat.ENCODING_PCM_16BIT;
        int min=AudioRecord.getMinBufferSize(RATE,mask,pcm);
        if(min<=0)throw fail("Вход не поддерживает 44,1 кГц моно.");
        mic=new AudioRecord.Builder().setAudioSource(MediaRecorder.AudioSource.MIC)
            .setAudioFormat(new AudioFormat.Builder().setChannelMask(mask).setEncoding(pcm)
                .setSampleRate(RATE).build()).setBufferSizeInBytes(Math.max(min*2,RATE/2)).build();
        if(mic.getState()!=AudioRecord.STATE_INITIALIZED)throw fail("Не удалось открыть вход.");
        if(preferred!=null&&!mic.setPreferredDevice(preferred))throw fail("Выбранный вход недоступен.");
        if(cancelled)return;
        mic.startRecording();lastData=SystemClock.elapsedRealtime();
        if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw fail("Android не разрешил запись.");
    }

    /** Click for one bar. A fresh take can only sound one full loop later.
     * Never pass the live input straight to the output. */
    void render(short[] pcm,int frames){
        int done=0;
        if(generated<lead){
            int n=(int)Math.min(lead-generated,frames);
            Arrays.fill(pcm,0,n*2,(short)0);
            for(int j=0;j<ticks;j++){
                int from=(int)(lead*(long)j/ticks-generated);
                for(int i=Math.max(0,-from);i<click.length&&i+from<n;i++)
                    pcm[(i+from)*2]=pcm[(i+from)*2+1]=click[i];
            }
            done=n;generated+=n;
        }
        while(done<frames){
            long music=generated-lead;
            int pos=(int)(music%mix.length);
            int n=Math.min(mix.length-pos,frames-done);
            if(!mixed&&take!=null&&music>=mix.length&&captured>=take.zero+pos+n){
                mix.add(take);mixed=true;
            }
            if(done==0)engine.render(pcm,n);
            else{engine.render(scratch,n);System.arraycopy(scratch,0,pcm,done*2,n*2);}
            mix.mix(pcm,done,n,pos);
            done+=n;generated+=n;
        }
    }

    static String input(AudioDeviceInfo d){
        if(d==null)return "Авто · Android";
        switch(d.getType()){
            case AudioDeviceInfo.TYPE_USB_ACCESSORY:
            case AudioDeviceInfo.TYPE_USB_DEVICE:
            case AudioDeviceInfo.TYPE_USB_HEADSET:return "USB · "+d.getProductName();
            case AudioDeviceInfo.TYPE_BUILTIN_MIC:return "Микрофон телефона";
            case AudioDeviceInfo.TYPE_WIRED_HEADSET:return "Проводная гарнитура";
            default:return String.valueOf(d.getProductName());
        }
    }
    void advance(AudioTrack track,int position){
        if(cancelled)return;
        long played=position&0xffffffffL;
        head=played<lead?(int)played:lead+(int)((played-lead)%mix.length);
        if(mic==null)return;
        if(!tail&&played>=lead+mix.length)tail=true;
        long now=SystemClock.elapsedRealtime();
        if(now>=routeAt){
            AudioDeviceInfo actual=mic.getRoutedDevice();
            if(actual!=null){
                if((preferred!=null&&actual.getId()!=preferred.getId())||(source!=-1&&source!=actual.getId()))
                    throw fail("Вход изменился. Дубль отменён.");
                source=actual.getId();inputName=input(actual);
            }else if(preferred!=null&&position>lead/2)throw fail("Android не подтвердил выбранный вход.");
            routeAt=now+150;
        }
        int p=0;
        for(int k=0;k<6&&!cancelled;k++){
            int n=mic.read(mono,0,mono.length,AudioRecord.READ_NON_BLOCKING);
            if(n<0)throw fail("Аудиовход отключён. Дубль отменён.");
            if(n==0)break;
            if(raw.remaining()<n)throw fail("Потеряна синхронизация записи.");
            raw.put(mono,0,n);captured+=n;lastData=now;
            for(int i=0;i<n;i++)p=Math.max(p,Math.abs((int)mono[i]));
            if(n<mono.length)break;
        }
        if(cancelled)return;
        if(now-lastData>1500)throw fail("Нет данных с аудиовхода.");
        peak=Math.max(p,peak*97/100);
        if(take==null&&position>RATE/8){
            if(Build.VERSION.SDK_INT>=24&&track.getTimestamp(outTime)
                &&mic.getTimestamp(inTime,AudioTimestamp.TIMEBASE_MONOTONIC)==AudioRecord.SUCCESS){
                int delta=LoopMix.alignment(inTime.framePosition,inTime.nanoTime,outTime.framePosition,outTime.nanoTime);
                if(delta!=Integer.MIN_VALUE)offset=delta;
            }
            if(position>=lead){
                if(preferred!=null&&source<0)throw fail("Не подтверждён выбранный вход.");
                boolean synced=offset!=Integer.MIN_VALUE;
                if(!synced)offset=Math.max(-RATE/4,Math.min(RATE/2,captured-position));
                take=new LoopMix.Layer(raw,lead+offset,synced);
            }
        }
        if(take!=null){
            high=Math.max(high,p);
            if(captured>=take.zero+mix.length+LoopMix.shift(LoopMix.EARLY)){
                close();
                if(high==0)throw fail("На входе тишина. Проверь доступ к микрофону и подключение.");
                if(!cancelled)completed=take;
            }
        }
    }
    void close(){
        if(mic==null)return;
        try{mic.stop();}catch(RuntimeException ignored){}
        try{mic.release();}catch(RuntimeException ignored){}
        mic=null;
    }
}
