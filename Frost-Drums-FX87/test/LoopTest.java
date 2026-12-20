package ru.frost.remote;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.util.Arrays;
import static ru.frost.remote.LoopMix.RATE;

/** Pure JVM checks. No Android classes, device or microphone required. */
public final class LoopTest {
    private static void check(boolean ok,String name){
        if(!ok)throw new AssertionError(name);
    }
    private static DrumBeat drums(){
        DrumBeat b=new DrumBeat(DrumStyles.ALL[0],100);
        b.clear();b.bpm=120;b.meter=0;b.fill=0;b.form=new int[0];
        return b;
    }
    private static LoopMix.Layer constant(int length,int sample){
        short[] data=new short[length+RATE];Arrays.fill(data,(short)sample);
        return new LoopMix.Layer(ShortBuffer.wrap(data),RATE/2,true);
    }
    private static void timing(){
        DrumBeat b=drums();
        check(LoopMix.frames(b,4)==RATE*8,"4 bars");
        for(int i=0;i<DrumBeat.METERS.length;i++){
            b.meter=i;
            check(LoopMix.frames(b,1)==Math.round(RATE*15.0*b.steps()/120),"meter "+i);
        }
        b.meter=0;b.form=new int[]{DrumBeat.part(1,0,2),DrumBeat.part(2,0,8),DrumBeat.part(5,0,2)};
        check(LoopMix.frames(b,2)==RATE*48,"two passes over arrangement");
        try{LoopMix.frames(b,16);throw new AssertionError("overrun");}catch(IllegalArgumentException ok){}
        check(LoopMix.alignment(44100,1000000000L,44100,1100000000L)==4410,"different timestamp origins");
        check(LoopMix.alignment(44100,1000000000L,48510,1100000000L)==0,"synchronous devices");
        check(LoopMix.alignment(44100,1000000000L,44100,3000000000L)==Integer.MIN_VALUE,"bad timestamp");
    }
    private static void layers(){
        int n=2048;
        LoopMix.Layer a=constant(n,1500),b=constant(n,2000);
        a.level=200;b.level=50;
        LoopMix m=new LoopMix(n,50,new LoopMix.Layer[]{a,b});
        short[] pcm=new short[n*2];
        for(int i=0;i<n;i++){pcm[2*i]=600;pcm[2*i+1]=-600;}
        m.mix(pcm,0,n,0);
        check(pcm[1024]==4300&&pcm[1025]==3700,"stereo + mono overdub");
        check(pcm[0]==300&&pcm[pcm.length-1]==-300,"loop seam fades guitar only");
        a.muted=true;b.muted=true;
        Arrays.fill(pcm,(short)0);m.mix(pcm,0,n,0);
        check(pcm[1024]==0,"mute ramp");
        a=constant(n,32767);a.level=200;
        LoopMix.Layer c=constant(n,-32768);c.level=200;
        for(LoopMix.Layer l:new LoopMix.Layer[]{a,c}){
            m=new LoopMix(n,0,new LoopMix.Layer[]{l,l,l,l});m.mix(pcm,0,n,0);
            check(Math.abs(pcm[1024])>30000&&Math.abs(pcm[1024])<32767,"four layers saturate without wrap");
        }
    }
    private static void wave()throws IOException{
        DrumBeat b=drums();int length=LoopMix.frames(b,1);
        ShortBuffer raw=ShortBuffer.allocate(length+RATE);
        int pos=RATE/2+1000;
        raw.put(pos+LoopMix.shift(120),(short)12345);
        LoopMix.Layer take=new LoopMix.Layer(raw,RATE/2,false);
        take.advanceMs=120;
        LoopMix.Layer frozen=take.copy();take.muted=true;take.advanceMs=0;
        ByteArrayOutputStream stream=new ByteArrayOutputStream();
        int[] last={0};
        LoopMix.wav(stream,b,length,0,new LoopMix.Layer[]{frozen},v->{
            check(v>=last[0]&&v<100,"progress");last[0]=v;
        });
        ByteBuffer wav=ByteBuffer.wrap(stream.toByteArray()).order(ByteOrder.LITTLE_ENDIAN);
        check(wav.remaining()==44+length*4&&wav.getInt(4)==length*4+36&&wav.getInt(40)==length*4,"RIFF sizes");
        check(wav.getInt(0)==0x46464952&&wav.getInt(8)==0x45564157&&wav.getShort(20)==1
            &&wav.getShort(22)==2&&wav.getInt(24)==RATE&&wav.getShort(34)==16,"PCM16 stereo");
        check(wav.getShort(4044)==12345&&wav.getShort(4046)==12345,"advance and snapshot");
        check(wav.getInt(44+(1000+LoopMix.shift(120))*4)==0,"no live signal copy");
        stream.reset();
        try{
            LoopMix.wav(stream,b,length,100,new LoopMix.Layer[0],v->{if(v>=5)throw new IOException("cancel");});
            throw new AssertionError("did not cancel");
        }catch(IOException expected){check(stream.size()>44&&stream.size()<44+length*4,"partial WAV");}
    }
    public static void main(String[] args)throws Exception{
        timing();layers();wave();System.out.println("LoopTest OK: meters, song, sync, levels, mute, WAV, cancellation");
    }
}
