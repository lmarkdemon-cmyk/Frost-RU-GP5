package ru.frost.remote;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.nio.charset.StandardCharsets;

/** The live and WAV paths share identical layer, gain and alignment math. */
final class LoopMix {
    static final int RATE=44100, MAX_FRAMES=RATE*300, MAX_LAYERS=4;
    static final int EARLY=450, LATE=200, EDGE=RATE/400;

    static int frames(DrumBeat b,int cycles){
        long count=(long)b.frames(RATE)*cycles;
        if(cycles<1||count<=0||count>MAX_FRAMES)throw new IllegalArgumentException("Loop length");
        return (int)count;
    }

    // Both timestamps use CLOCK_MONOTONIC. Index of the first output frame
    // within the captured stream, independent of how far the writer is ahead.
    static int alignment(long inFrame,long inTime,long outFrame,long outTime){
        long offset=inFrame-outFrame+Math.round((outTime-inTime)*(RATE/1e9));
        return offset< -RATE/4||offset>RATE/2?Integer.MIN_VALUE:(int)offset;
    }
    static int shift(int ms){return Math.round(ms*(RATE/1000f));}

    static final class Layer {
        final ShortBuffer raw;
        final int zero;
        final boolean synced;
        volatile int level=100, advanceMs;
        volatile boolean muted;
        Layer(ShortBuffer data,int zero,boolean synced){
            raw=data.asReadOnlyBuffer();
            raw.clear();
            this.zero=zero;
            this.synced=synced;
        }
        Layer copy(){
            Layer t=new Layer(raw,zero,synced);
            t.level=level;t.advanceMs=advanceMs;t.muted=muted;
            return t;
        }
    }

    final int length;
    volatile int backing;
    private final Layer[] layers=new Layer[MAX_LAYERS];
    private final float[] gain=new float[MAX_LAYERS];
    private final float[] mono=new float[2048];
    private float music;
    private int count;

    LoopMix(int frames,int backing,Layer[] tracks){
        length=frames;this.backing=backing;music=backing*.01f;
        for(Layer l:tracks)add(l);
    }
    void add(Layer l){
        if(l.zero<shift(LATE)||l.zero+length+shift(EARLY)>l.raw.capacity())
            throw new IllegalArgumentException("Layer too short");
        layers[count]=l;
        gain[count++]=l.muted?0:l.level*.01f;
    }
    private static short limit(float sample){
        float v=Math.abs(sample);
        if(v>26500)v=26500+6000*(v-26500)/(v-20500);
        return (short)(sample<0?-v:v);
    }

    /** One contiguous piece of a cycle, at most 2048 stereo frames. */
    void mix(short[] pcm,int first,int n,int pos){
        java.util.Arrays.fill(mono,0,n,0);
        for(int k=0;k<count;k++){
            Layer l=layers[k];
            float target=l.muted?0:l.level*.01f,v=gain[k];
            if(v==0&&target==0)continue;
            int at=l.zero+shift(l.advanceMs)+pos;
            for(int i=0;i<n;i++){
                if(v!=target)v+=Math.min(.008f,Math.max(-.008f,target-v));
                mono[i]+=l.raw.get(at+i)*v;
            }
            gain[k]=v;
        }
        float target=backing*.01f;
        for(int i=0;i<n;i++){
            if(music!=target)music+=Math.min(.008f,Math.max(-.008f,target-music));
            int edge=Math.min(pos+i,length-1-pos-i);
            float guitar=edge>=EDGE?mono[i]:mono[i]*edge/EDGE;
            int j=(first+i)*2;
            pcm[j]=limit(pcm[j]*music+guitar);
            pcm[j+1]=limit(pcm[j+1]*music+guitar);
        }
    }

    interface Progress {void update(int percent)throws IOException;}

    /** The caller owns the stream. Write exactly the selected number of cycles. */
    static void wav(OutputStream out,DrumBeat b,int length,int backing,Layer[] layers,Progress progress)throws IOException{
        if(length<1||length>MAX_FRAMES)throw new IllegalArgumentException("Loop length");
        LoopMix mix=new LoopMix(length,backing,layers);
        DrumEngine engine=new DrumEngine(b);
        progress.update(0);
        engine.prepare(RATE);
        ByteBuffer h=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        h.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36+length*4)
            .put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16)
            .putShort((short)1).putShort((short)2).putInt(RATE).putInt(RATE*4)
            .putShort((short)4).putShort((short)16)
            .put("data".getBytes(StandardCharsets.US_ASCII)).putInt(length*4);
        out.write(h.array());
        short[] pcm=new short[4096];
        byte[] bytes=new byte[8192];
        for(int pos=0;pos<length;){
            progress.update((int)(pos*100L/length));
            int n=Math.min(length-pos,2048);
            engine.render(pcm,n);
            mix.mix(pcm,0,n,pos);
            for(int j=0;j<n*2;j++){
                int remain=length-pos-j/2-1;
                int value=remain<EDGE?pcm[j]*remain/EDGE:pcm[j];
                bytes[j*2]=(byte)value;bytes[j*2+1]=(byte)(value>>8);
            }
            out.write(bytes,0,n*4);pos+=n;
        }
    }
}
