package ru.frost.remote;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;

/** UI methods run on Main. The worker alone touches the engine and AudioTrack. */
final class DrumAudio {
    private static final int RATE=44100, FRAMES=512;
    private static final String TAG="DrumAudio";
    private final Activity activity;
    private final AudioManager audio;
    private final DrumEngine engine;
    private final Runnable onStopped;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final AudioAttributes media=new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    private volatile Session current;
    private boolean workerBusy;

    DrumAudio(Activity a,DrumEngine engine,Runnable onStopped){
        activity=a;
        audio=(AudioManager)a.getSystemService(Context.AUDIO_SERVICE);
        this.engine=engine;
        this.onStopped=onStopped;
    }

    // Each start owns its callbacks. A delayed loss from an old session must
    // never stop a new session, even when the same Activity is reused.
    private final class Session extends BroadcastReceiver implements AudioManager.OnAudioFocusChangeListener {
        volatile int step;
        volatile String route="Подготовка…";
        LoopTransport loop;
        boolean registered,focused;
        AudioFocusRequest request;

        @Override public void onReceive(Context context,Intent intent){
            if(current==this&&AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction()))stop();
        }
        @Override public void onAudioFocusChange(int change){
            if(change<0)main.post(()->{if(current==this)stop();});
        }
    }

    boolean playing(){return current!=null;}
    int step(){Session s=current;return s==null?-1:s.step&31;}
    int bar(){Session s=current;return s==null?0:s.step>>>5;}
    String route(){Session s=current;return s==null?"—":s.route;}

    void start(){start(null);}

    @SuppressWarnings("deprecation")
    void start(LoopTransport loop){
        if(current!=null)return;
        Session s=new Session();
        s.loop=loop;
        current=s;
        try{
            IntentFilter noisy=new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
            if(Build.VERSION.SDK_INT>=33)activity.registerReceiver(s,noisy,Context.RECEIVER_NOT_EXPORTED);
            else activity.registerReceiver(s,noisy);
            s.registered=true;
            int result;
            if(Build.VERSION.SDK_INT>=26){
                s.request=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(media).setWillPauseWhenDucked(true)
                    .setOnAudioFocusChangeListener(s,main).build();
                result=audio.requestAudioFocus(s.request);
            }else result=audio.requestAudioFocus(s,AudioManager.STREAM_MUSIC,AudioManager.AUDIOFOCUS_GAIN);
            s.focused=result==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        }catch(RuntimeException e){
            Log.w(TAG,"Cannot start media playback",e);
        }
        if(!s.focused)stop();
        else if(!workerBusy)launch(s);
    }

    @SuppressWarnings("deprecation")
    void stop(){
        Session s=current;
        if(s==null)return;
        current=null;
        if(s.loop!=null)s.loop.cancelled=true;
        if(s.registered)try{activity.unregisterReceiver(s);}
        catch(RuntimeException e){Log.w(TAG,"Unregister noisy receiver",e);}
        if(s.focused)try{
            if(Build.VERSION.SDK_INT>=26)audio.abandonAudioFocusRequest(s.request);
            else audio.abandonAudioFocus(s);
        }catch(RuntimeException e){Log.w(TAG,"Release audio focus",e);}
        onStopped.run();
    }

    // Coalesce repeated restarts while prepare() or release() is finishing.
    // No joins on Main, no unbounded queue of pending playback jobs.
    private void launch(Session s){
        workerBusy=true;
        try{
            new Thread(()->{
                try{
                    try{Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);}
                    catch(SecurityException ignored){}
                    if(current==s)play(s);
                }catch(RuntimeException e){
                    Log.w(TAG,"Drum playback failed",e);
                }finally{
                    if(s.loop!=null)s.loop.close();
                    main.post(()->{
                        workerBusy=false;
                        if(current==s)stop();
                        else if(current!=null)launch(current);
                    });
                }
            },"Frost drums").start();
        }catch(RuntimeException e){
            workerBusy=false;
            Log.w(TAG,"Cannot start drum worker",e);
            stop();
        }
    }

    private void play(Session s){
        LoopTransport loop=s.loop;
        DrumEngine renderer=loop==null?engine:loop.engine;
        renderer.prepare(RATE);
        if(current!=s)return;
        int mask=AudioFormat.CHANNEL_OUT_STEREO, pcm=AudioFormat.ENCODING_PCM_16BIT;
        int min=AudioTrack.getMinBufferSize(RATE,mask,pcm);
        if(min<=0)throw new IllegalStateException("Unsupported stereo PCM: "+min);
        AudioFormat format=new AudioFormat.Builder().setSampleRate(RATE)
            .setChannelMask(mask).setEncoding(pcm).build();
        AudioTrack track=new AudioTrack.Builder().setAudioAttributes(media).setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(Math.max((min+3)&~3,FRAMES*4*4)).build();
        boolean started=false;
        try{
            if(track.getState()!=AudioTrack.STATE_INITIALIZED)throw new IllegalStateException("AudioTrack");
            short[] samples=new short[FRAMES*2];
            int[] steps=new int[256]; // about 3 seconds, indexed by 512-frame block
            int block=0;
            long rendered=0;
            if(loop!=null&&current==s)loop.open();
            long routeAt=0, lastWrite=SystemClock.elapsedRealtime();
            while(current==s){
                int limit=loop==null?renderer.endAfterFrames():0;
                if(limit>0&&rendered>=limit){
                    // A one-shot arrangement ends at its last audible frame.
                    // Do not flush the final partial block while it is queued.
                    long until=SystemClock.elapsedRealtime()+3000;
                    while(current==s&&(track.getPlaybackHeadPosition()&0xffffffffL)<rendered
                            &&SystemClock.elapsedRealtime()<until)SystemClock.sleep(4);
                    return;
                }
                int frames=limit>0?(int)Math.min(FRAMES,limit-rendered):FRAMES;
                if(loop==null)renderer.render(samples,frames);else loop.render(samples,frames);
                rendered+=frames;
                steps[block&255]=Math.max(0,renderer.cursor());
                // Nonblocking writes let stop() cancel even if a Bluetooth
                // sink stops draining the stream. Keep partial writes intact.
                for(int offset=0;offset<frames*2&&current==s;){
                    int n=track.write(samples,offset,frames*2-offset,AudioTrack.WRITE_NON_BLOCKING);
                    if(n<0)throw new IllegalStateException("AudioTrack.write: "+n);
                    if(!started&&current==s){track.play();started=true;}
                    // Match the head in AudioTrack, before any extra BT delay.
                    // int subtraction handles the 32-bit frame counter wrapping.
                    int head=track.getPlaybackHeadPosition();
                    if(loop!=null&&current==s)loop.advance(track,head);
                    int ahead=(block+1)*FRAMES-head;
                    int heard=block;
                    if(ahead>0&&ahead<=steps.length*FRAMES)heard-=(ahead-1)/FRAMES;
                    s.step=steps[heard&255];
                    long now=SystemClock.elapsedRealtime();
                    if(n>0){offset+=n;lastWrite=now;}
                    else if(now-lastWrite>2500)throw new IllegalStateException("Audio output stalled");
                    if(now>=routeAt){s.route=output(track);routeAt=now+400;}
                    if(offset<frames*2)SystemClock.sleep(4);
                }
                block++;
            }
        }finally{
            try{if(started){track.pause();track.flush();}}
            finally{track.release();}
        }
    }

    private static String output(AudioTrack track){
        try{
            AudioDeviceInfo d=track.getRoutedDevice();
            if(d==null)return "Медиа";
            switch(d.getType()){
                case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
                case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:
                case AudioDeviceInfo.TYPE_BLE_HEADSET:
                case AudioDeviceInfo.TYPE_BLE_SPEAKER:
                case AudioDeviceInfo.TYPE_BLE_BROADCAST:
                    String name=String.valueOf(d.getProductName()).trim();
                    return "Frost Audio".equalsIgnoreCase(name)?"Frost Audio":"Bluetooth";
                case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER:
                case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE:return "Динамик";
                case AudioDeviceInfo.TYPE_BUILTIN_EARPIECE:return "Телефон";
                case AudioDeviceInfo.TYPE_WIRED_HEADSET:
                case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:return "Наушники";
                case AudioDeviceInfo.TYPE_USB_HEADSET:
                case AudioDeviceInfo.TYPE_USB_DEVICE:
                case AudioDeviceInfo.TYPE_USB_ACCESSORY:return "USB";
                case AudioDeviceInfo.TYPE_HDMI:return "HDMI";
                default:return "Медиа";
            }
        }catch(RuntimeException ignored){return "Медиа";}
    }
}
