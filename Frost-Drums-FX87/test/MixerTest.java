package ru.frost.remote;

import java.util.Arrays;
import java.util.HashSet;

/** Offline only. From the app root:
 * javac -encoding UTF-8 --release 8 -sourcepath src -d out/test test/MixerTest.java
 * java -cp out/test ru.frost.remote.MixerTest
 */
public final class MixerTest {
    private static int checks;
    private static float loudest;
    private static final float[] LEFT=new float[1025],RIGHT=new float[1025];

    private static void check(boolean condition,String name) {
        checks++;
        if(!condition)throw new AssertionError(name);
    }
    private static DrumBeat beat(int meter,int groove,int parts,int level) {
        DrumBeat b=new DrumBeat(DrumStyles.ALL[0],100);
        b.clear(); b.bpm=240; b.swing=50; b.key=9;
        b.meter=meter; b.groove=groove;
        b.bass=(parts&1)!=0; b.keys=(parts&2)!=0;
        b.guitar=(parts&4)!=0; b.synth=(parts&8)!=0;
        b.bassLevel=b.keyLevel=b.guitarLevel=b.synthLevel=level;
        return b;
    }
    private static final class Record {
        long hash=17;
        double power;
        float peak;
        void add(float x) {
            if(!Float.isFinite(x)||Math.abs(x)>.981f)throw new AssertionError("range "+x);
            peak=Math.max(peak,Math.abs(x));
            loudest=Math.max(peak,loudest);
            power+=x*x;
            hash=31*hash+Float.floatToIntBits(x);
        }
    }
    private static void mix(JamMixer m,DrumBeat b,Record out,int frames,int chunk) {
        while(frames>0) {
            int n=Math.min(chunk,frames);
            Arrays.fill(LEFT,0,n,0);
            Arrays.fill(RIGHT,0,n,0);
            LEFT[n]=RIGHT[n]=7;
            m.mix(b,LEFT,RIGHT,n);
            if(LEFT[n]!=7||RIGHT[n]!=7)throw new AssertionError("buffer overrun");
            for(int i=0;i<n;i++) { out.add(LEFT[i]); out.add(RIGHT[i]); }
            frames-=n;
        }
    }
    private static Record bar(JamMixer m,DrumBeat b,int index,int rate,int chunk) {
        m.reset(b);
        Record out=new Record();
        int previous=0;
        for(int step=0;step<b.steps();step++) {
            m.advance(b,index,step);
            int next=(int)Math.round((step+1)*rate*15.0/b.bpm);
            mix(m,b,out,next-previous,chunk);
            previous=next;
        }
        return out;
    }
    // Isolate each step, distinguishing a new trigger from a sustained sample.
    private static int triggers(JamMixer m,DrumBeat b,int bar) {
        int result=0;
        for(int i=0;i<b.steps();i++) {
            Record out=new Record();
            m.reset(b);
            m.advance(b,bar,i);
            mix(m,b,out,192,128);
            if(out.peak>0)result|=1<<i;
        }
        return result;
    }
    private static void levels(JamMixer m,int rate) {
        for(int part=1;part<=8;part*=2) {
            DrumBeat b=beat(0,Jam.ROCK,part,100);
            Record full=bar(m,b,0,rate,128);
            DrumBeat half=beat(0,Jam.ROCK,part,50);
            Record quiet=bar(m,half,0,rate,1019);
            check(full.power>0&&Math.abs(4*quiet.power/full.power-1)<.01,"linear part level "+part);
            check(bar(m,beat(0,Jam.ROCK,part,0),0,rate,67).peak==0,"zero level "+part);
            for(int level:new int[]{0,100}) {
                b=beat(0,Jam.ROCK,part,level);
                m.reset(b); m.advance(b,0,0);
                mix(m,b,new Record(),128,128);
                DrumBeat mute=beat(0,Jam.ROCK,0,100);
                mix(m,mute,new Record(),1024,137);
                check(!m.active(),"drained "+part);
                Record silence=new Record();
                mix(m,beat(0,Jam.ROCK,part,100),silence,4096,128);
                check(silence.peak==0,"delayed notes returned "+part);
            }
            b=beat(0,Jam.ROCK,part,100);
            m.reset(b); m.advance(b,0,0);
            mix(m,b,new Record(),2048,64);
            DrumBeat zero=beat(0,Jam.ROCK,part,0);
            mix(m,zero,new Record(),640,128);
            Record silence=new Record(),again=new Record();
            mix(m,zero,silence,512,128);
            mix(m,b,again,1200,128);
            check(silence.peak==0&&again.peak>0,"live level "+part);
        }
        DrumBeat muted=beat(0,0,0,0);
        m.reset(muted);
        LEFT[0]=.6f; RIGHT[0]=-.7f;
        m.mix(muted,LEFT,RIGHT,1);
        check(LEFT[0]==.6f&&RIGHT[0]==-.7f,"drum bus changed");
    }
    private static void sections(JamMixer m,int rate) {
        for(int meter=0;meter<5;meter++) {
            DrumBeat b=beat(meter,Jam.ROCK,15,100);
            b.form=new int[]{DrumBeat.part(1,1,1),DrumBeat.part(2,1,1),DrumBeat.part(3,1,1),
                    DrumBeat.part(4,1,1),DrumBeat.part(5,1,2)};
            HashSet<Long> music=new HashSet<>();
            for(int i=0;i<b.bars();i++) {
                Record out=bar(m,b,i,rate,137);
                check(out.power>0&&music.add(out.hash),"distinct section "+meter+"/"+i);
                if(b.finalBar(i)) {
                    check(triggers(m,b,i)==1,"one ending chord");
                    bar(m,b,i,rate,256);
                    Record tail=new Record();
                    mix(m,b,tail,4096,128);
                    check(tail.peak==0,"ending release "+meter);
                }
            }
            b.bassLevel=18;b.guitarLevel=33;b.keyLevel=94;b.synthLevel=0;
            DrumBeat copy=DrumBeat.decode(b.encode());
            check(copy!=null&&b.sameMusic(copy)&&b.sameMusic(new DrumBeat(b)),"saved levels");
            check(bar(m,b,2,rate,128).hash==bar(m,copy,2,rate,37).hash,"round-trip audio");
            copy.clear();
            check(!copy.band()&&bar(m,copy,0,rate,41).peak==0,"cleared");
        }
        DrumBeat b=beat(4,Jam.ROCK,1,100);
        for(int mask:new int[]{0x111,0x441,0x411}) {
            b.accent[7]=b.hit[7]=mask;
            check(triggers(m,b,0)==mask,"7/8 groups "+mask);
            b.accent[7]=1;
            check(triggers(m,b,0)==mask,"7/8 click "+mask);
        }
        b=beat(3,Jam.METAL,5,100);
        b.hit[0]=1|(1<<19)|(1<<23);
        check(triggers(m,b,0)==b.hit[0],"high steps of 12/8");
    }
    public static void main(String[] args) {
        for(int rate:new int[]{44100,48000}) {
            JamMixer m=new JamMixer(rate);
            levels(m,rate);
            sections(m,rate);
            for(int meter=0;meter<5;meter++)for(int groove=0;groove<8;groove++) {
                HashSet<Long> hashes=new HashSet<>();
                for(int part:new int[]{1,2,4,8,15}) {
                    DrumBeat b=beat(meter,groove,part,100);
                    Record out=bar(m,b,0,rate,1024);
                    check(out.power>0&&hashes.add(out.hash),"part "+meter+"/"+groove+"/"+part);
                    if(part==15)check(out.hash==bar(m,b,0,rate,77).hash,"block size");
                }
            }
            DrumBeat b=beat(0,Jam.ROCK,15,100);
            b.bpm=40;
            for(int chord=0;chord<72;chord++)for(int key=0;key<12;key++) {
                b.key=key;b.chords[0]=chord;
                m.reset(b);m.advance(b,0,0);
                mix(m,b,new Record(),512,128);
            }
            for(int part=1;part<=8;part*=2) {
                b=beat(0,Jam.ROCK,part,100);
                Record a=bar(m,b,0,rate,128);
                b.key++;
                check(a.hash!=bar(m,b,0,rate,128).hash,"transpose "+part);
                b.key--;b.form=new int[]{DrumBeat.part(2,1,1)};
                long offset=bar(m,b,0,rate,128).hash;
                b.chords[0]=b.chords[1];b.form[0]=DrumBeat.part(2,0,1);
                check(offset==bar(m,b,0,rate,128).hash,"form offset "+part);
            }
        }
        System.out.println("MixerTest OK, "+checks+" checks, peak "+loudest);
    }
}
