package ru.frost.remote;

import java.util.Arrays;

/** Frame-clocked sequencer. No timers, locks or allocations in render(). */
final class DrumEngine {
    private static final int LANES=8, VOICES=LANES*4, BLOCK=128;
    private static final float[] PAN={0,-.04f,-.27f,-.27f,.35f,-.23f,-.39f,.38f};
    private final int[] offset=new int[VOICES], next=new int[LANES];
    private final float[] gains=new float[VOICES], fade=new float[VOICES];
    private final float[] left=new float[BLOCK],right=new float[BLOCK];
    private volatile DrumBeat pending;
    private float[][] kit;
    private float[][] acoustic;
    private final float[][] voices=new float[VOICES][];
    private final int[] wait=new int[VOICES];
    private int patternBar,seed;
    private long written;
    private int finish;
    private DrumBeat timeline;
    private int rate,position,bar;
    private JamMixer accompaniment;
    private float drumLevel;
    private double remaining;
    private float volume;
    private int lastMute;

    DrumEngine(DrumBeat initial){publish(initial);}
    void publish(DrumBeat b){pending=new DrumBeat(b);}
    void prepare(int hz){
        if(kit==null||hz!=rate){kit=DrumKit.build(hz);accompaniment=new JamMixer(hz);}
        rate=hz; position=-1;bar=-1;patternBar=-1;seed=147717;remaining=0;
        written=0;timeline=null;finish=0;
        acoustic=pending.acoustic?AcousticKit.get(hz):null;
        accompaniment.reset(pending);drumLevel=pending.drumLevel*.01f;
        Arrays.fill(next,0); Arrays.fill(gains,0); Arrays.fill(fade,0);
        volume=pending.volume*.01f; lastMute=pending.muted;
    }
    int step(){return position;}
    int cursor(){return bar*32+position;}
    // Only the unplayed steps are retimed when the tempo changes mid-song.
    int endAfterFrames(){
        DrumBeat b=pending;
        if(timeline==b)return finish;
        if(!b.songMode()){timeline=b;return finish=0;}
        if(timeline!=null&&timeline.songMode()&&timeline.bpm==b.bpm&&timeline.swing==b.swing&&
                timeline.meter==b.meter&&timeline.bars()==b.bars()){timeline=b;return finish;}
        timeline=b;
        if(position<0)return finish=b.frames(rate);
        int steps=b.steps();
        double end=written+remaining;
        for(int s=position+1;s<steps;s++)
            end+=duration(rate,b.bpm,(steps==14&&s>=12)?50:b.swing,s);
        end+=(b.bars()-bar-1)*steps*15.0*rate/b.bpm;
        return finish=(int)Math.max(1,Math.round(end));
    }
    private void choke(int lane){
        // Fade an open hat (or a manually muted lane) over ~5 ms.
        for(int v=lane*4;v<lane*4+4;v++)if(gains[v]>0)fade[v]=gains[v]*200f/rate;
    }
    static double duration(int rate,int bpm,int swing,int step){
        // One beat is two eighths. Preserve its length when applying swing.
        return rate*0.3*((step&2)==0?swing:100-swing)/bpm;
    }
    private void trigger(DrumBeat b){
        int total=b.steps();
        if(++position>=total)position=0;
        if(position==0){bar=(bar+1)%b.bars();patternBar++;}
        if(bar>=b.bars())bar%=b.bars();
        accompaniment.advance(b,bar,position);
        int swing=((total&3)==2&&position>=total-2)?50:b.swing;
        remaining+=duration(rate,b.bpm,swing,position);
        int bit=1<<position,section=b.sectionAt(bar);
        boolean end=b.finalBar(bar),first=position==0;
        boolean transition=b.songMode()&&bar+1<b.bars()&&b.partAt(bar)!=b.partAt(bar+1);
        boolean fill=!end&&b.fill>0&&((bar+1)%b.fill==0||transition);
        int toEnd=total-position;
        boolean edge=first&&section!=0&&(bar==0||b.partAt(bar-1)!=b.partAt(bar));
        int variant=(patternBar/Math.max(1,b.fill))%3;
        for(int lane=0;lane<LANES;lane++){
            if((b.muted&(1<<lane))!=0)continue;
            boolean hit=(b.hit[lane]&bit)!=0,strong=(b.accent[lane]&bit)!=0;
            if(section==1&&!transition){
                if(lane==0)hit=first;
                if(lane==1||lane>=3)hit=false;
                if(lane==2)hit=(position%4==0);
            }
            if(section==3&&lane==0&&position==total/2)hit=true;
            if(section==4&&(lane==2||lane==7)&&(position%2==0)){
                hit=lane==7&&(b.hit[3]&bit)==0;
            }
            if(edge&&section!=1&&lane==6)hit=strong=true;
            if(fill&&toEnd<=4){
                int drum=toEnd==4?1:toEnd==3?(variant==1?1:5):toEnd==2?(variant==2?5:4):(variant==1?4:1);
                hit=lane==drum||lane==0&&toEnd==4;
                strong=toEnd==4||toEnd==1;
            }
            if(end){hit=first&&(lane==0||lane==1||lane==6);strong=true;}
            if(!hit)continue;
            if(lane==2||lane==3){choke(2);choke(3);}
            int v=lane*4+(next[lane]++&3);
            offset[v]=0;fade[v]=0;
            voices[v]=b.acoustic&&acoustic!=null?acoustic[2*lane+(strong?1:0)]:kit[lane];
            seed=seed*1664525+1013904223;
            float intensity=b.human*.01f;
            wait[v]=(int)(rate*.012f*intensity*((seed>>>16)/65535f)*(first?.34f:1f));
            float variation=1+intensity*((seed&255)-128)*.0011f;
            gains[v]=(strong?1f:((position&1)==0?.73f:.64f))*variation;
        }
    }
    private static short pcm(float z){
        // Soft knee protects transients when many drums coincide.
        float x=Math.abs(z);
        if(x>.72f)x=.72f+.26f*(x-.72f)/(x-.46f);
        return (short)(z<0?-32767*x:32767*x);
    }
    void render(short[] stereo,int frames){
        DrumBeat b=pending;
        if(lastMute!=b.muted){
            for(int lane=0;lane<LANES;lane++)if((b.muted&~lastMute&(1<<lane))!=0)choke(lane);
            lastMute=b.muted;
        }
        float target=b.volume*.01f;
        int cursor=0;
        while(cursor<frames){
            if(remaining<=0)trigger(b);
            int n=Math.min(Math.min(frames-cursor,BLOCK),(int)Math.ceil(remaining));
            Arrays.fill(left,0,n,0);Arrays.fill(right,0,n,0);
            for(int v=0;v<VOICES;v++){
                float gain=gains[v];
                if(gain<=0)continue;
                int lane=v>>2;
                float[] wave=voices[v];
                float pan=PAN[lane], a=1-Math.max(0,pan), c=1+Math.min(0,pan);
                int skip=Math.min(n,wait[v]);wait[v]-=skip;
                int start=offset[v], count=Math.min(n-skip,wave.length-start);
                float delta=fade[v];
                for(int i=0;i<count;i++){
                    float sample=wave[start+i]*gain;
                    left[skip+i]+=sample*a;right[skip+i]+=sample*c;
                    gain-=delta;
                    if(gain<=0)break;
                }
                offset[v]+=count;
                gains[v]=offset[v]>=wave.length?0:gain;
            }
            float drums=b.drumLevel*.01f;
            for(int i=0;i<n;i++){
                if(drumLevel!=drums)drumLevel+=Math.min(.003f,Math.max(-.003f,drums-drumLevel));
                left[i]*=drumLevel;right[i]*=drumLevel;
            }
            if(b.band()||accompaniment.active())accompaniment.mix(b,left,right,n);
            for(int i=0;i<n;i++){
                if(volume!=target)volume+=Math.min(.003f,Math.max(-.003f,target-volume));
                float g=volume*.74f;
                stereo[cursor*2]=pcm(left[i]*g);
                stereo[cursor*2+1]=pcm(right[i]*g);
                cursor++;
            }
            remaining-=n; // retain fractional samples across blocks and loop points
        }
        written+=frames;
    }
}
