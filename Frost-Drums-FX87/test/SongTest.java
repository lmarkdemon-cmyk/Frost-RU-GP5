package ru.frost.remote;
import java.util.*;

public final class SongTest {
    static void check(boolean yes,String s){if(!yes)throw new AssertionError(s);}
    static int hash(DrumBeat b,int chunk,int frames){
        DrumEngine e=new DrumEngine(b);e.prepare(44100);
        int hash=0;short[] pcm=new short[chunk*2];
        for(int f=0;f<frames;f+=chunk){
            int n=Math.min(chunk,frames-f);e.render(pcm,n);
            for(int i=0;i<n*2;i++)hash=hash*31+pcm[i];
        }
        return hash;
    }
    public static void main(String[] args){
        Random rng=new Random(140);
        for(int rate:new int[]{44100,48000}){
            float[][] samples=AcousticKit.get(rate);
            check(samples!=null&&samples.length==16,"samples");
            for(int i=0;i<16;i++){
                float peak=0;for(float x:samples[i])peak=Math.max(peak,Math.abs(x));
                check(peak>.15&&peak<=.99,"peak");
                if(i%2!=0)check(!Arrays.equals(samples[i-1],samples[i]),"velocity");
            }
        }
        int jobs=0;
        for(DrumStyles style:DrumStyles.ALL)for(int bpm:new int[]{40,91,138,240})for(int sec:new int[]{30,90,120,300}){
            DrumBeat b=SongPlanner.create(style,rng.nextInt(12),rng.nextBoolean(),bpm,sec,58,rng);
            check(b.songMode()&&b.band()&&b.acoustic,"song mode");
            check(b.bars()==SongPlanner.countFor(b,sec),"bars");
            check(b.sectionAt(0)==1&&b.finalBar(b.bars()-1),"bookends");
            check(b.chordAt(b.bars()-1)==b.chords[0],"tonic");
            check(b.sameMusic(DrumBeat.decode(b.encode())),"round trip "+b.name);
            double seconds=b.frames(44100)/44100.;
            if(b.bars()>5)check(Math.abs(seconds-sec)<=.501*15*b.steps()/b.bpm,"time "+seconds);
            boolean[] seen=new boolean[6];
            for(int j=0;j<b.bars();j++){
                int type=b.sectionAt(j);seen[type]=true;
                check(b.chordAt(j)>=0&&b.chordAt(j)<=71,"chord");
            }
            for(int j=1;j<=5;j++)check(seen[j],"section missing");
            SongPlanner.progression(b,rng);
            check(DrumBeat.decode(b.encode())!=null,"new chords");
            jobs++;
        }
        DrumBeat rock=SongPlanner.create(DrumStyles.ALL[0],9,true,135,40,84,rng);
        rock.synth=rock.guitar=rock.keys=true;
        int samples=rock.frames(44100);
        int one=hash(rock,512,samples);
        check(one!=0&&one==hash(rock,773,samples),"block invariance");
        DrumBeat live=new DrumBeat(rock);live.bpm=120;live.swing=50;
        DrumEngine transport=new DrumEngine(live);transport.prepare(44100);
        check(transport.endAfterFrames()==live.frames(44100),"initial duration");
        transport.render(new short[44100*2],44100);
        live.bpm=60;transport.publish(live);
        check(transport.endAfterFrames()==live.frames(44100)-44100,"tempo change mid-section");
        DrumBeat b=new DrumBeat(DrumStyles.ALL[0],75);
        b.acoustic=true;
        int a=hash(b,127,44100*10);
        b.fill=4;
        check(hash(b,127,44100*10)!=a,"fill");
        b.fill=0;b.human=68;
        check(hash(b,127,44100*10)!=a,"human");
        b.acoustic=false;b.human=0;
        check(hash(b,127,44100*10)!=a,"sample bank");
        for(int i=0;i<200;i++){
            DrumBeat s=SongPlanner.surprise(70,rng);
            check(s.bars()>0&&s.bars()<=512&&s.band()&&s.volume==70,"surprise");
        }
        System.out.println("SongTest OK "+jobs+" songs, 200 random, 16 acoustic voices, real-time/export PCM equality");
    }
}
