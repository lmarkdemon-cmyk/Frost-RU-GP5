package ru.frost.remote;

/** Four independent players. The drum engine supplies the frame clock and swing. */
final class JamMixer {
    private static final int BASS=1, PIANO=2, GUITAR=4, PAD=8, BAND=15;
    private static final int INTRO=1, VERSE=2, CHORUS=3, SOLO=4, ENDING=5;
    private static final int BLOCK=128;
    private static final double[] RATIOS=new double[49];
    static {
        for(int i=0;i<RATIOS.length;i++)RATIOS[i]=Math.pow(2,(i-24)/12.0);
    }

    // Four-four positions in sixteenths, ordered by Jam groove. Other meters
    // follow their own beat groups below, including all 24 steps of 12/8.
    private static int hits(int... steps) {
        int result=0;
        for(int s:steps)result|=1<<s;
        return result;
    }
    private static final int[] LOW={
        hits(0,2,8,10), hits(0,8), hits(0,4,8,12), hits(0,6,8,10,13),
        hits(0,2,4,6,8,10,12,14), hits(4,8,13), hits(0,6,8,14), hits(0,2,8,10)
    };
    private static final int[] HAMMER={
        hits(0,8), hits(0), hits(4,12), hits(4,7,10,14),
        hits(0,4,8,12), hits(2,6,10,14), hits(0,5,8,11,14), hits(0,8)
    };
    private static final int[] PICK={
        hits(0,4,6,10,12,14), hits(0,2,4,6,8,10,12,14), hits(0,2,4,8,10,12),
        hits(2,3,6,9,11,14,15), hits(0,2,4,6,8,10,12,14), hits(2,6,10,14),
        hits(0,3,6,10,13), hits(0,2,4,6,8,10,12,14)
    };
    private static final int[] SWELL={
        hits(0), hits(0), hits(0,8), hits(0,10),
        hits(0,6,8,14), hits(0,8), hits(0), hits(0,8)
    };
    private static final int[] PICK_ORDER={0,2,3,4,1,3,4,2};

    private final Part bass,piano,guitar,pad;
    private final float[] left=new float[BLOCK],right=new float[BLOCK],ramp=new float[BLOCK];
    private final int rate;
    private int group,within,span;

    JamMixer(int rate) {
        this.rate=rate;
        float[][] waves=BackingKit.build(rate);
        bass=new Part(waves[0],33,3);
        piano=new Part(waves[1],60,12);
        guitar=new Part(waves[2],52,16);
        pad=new Part(waves[3],60,12);
    }

    void reset(DrumBeat b) {
        bass.reset(b.bass,b.bassLevel);
        piano.reset(b.keys,b.keyLevel);
        guitar.reset(b.guitar,b.guitarLevel);
        pad.reset(b.synth,b.synthLevel);
    }

    boolean active() {
        return bass.active()||piano.active()||guitar.active()||pad.active();
    }

    // Positions 4, 6, 8 and 10 distinguish the three supported seven-beat grids.
    private static int longBeat(int mask) {
        switch(mask&0x550) {
            case 0x440:return 0; // 6, 10
            case 0x410:return 1; // 4, 10
            case 0x110:return 2; // 4, 8
            default:return -1;
        }
    }

    private void locate(DrumBeat b,int step) {
        if(b.meter!=4) {
            span=b.meter==2||b.meter==3?6:4;
            group=step/span;
            within=step%span;
            return;
        }
        // The long group in 7/8 can be first, middle or last. Follow explicit
        // drum accents. Ambiguous or missing accents default to 2+2+3.
        int accents=0,longGroup=-1;
        for(int lane=b.accent.length-1;lane>=0;lane--) {
            accents|=b.accent[lane];
            if(longGroup<0)longGroup=longBeat(b.accent[lane]);
        }
        if(longGroup<0)longGroup=longBeat(accents);
        if(longGroup<0)longGroup=longBeat(b.hit[7]); // sparse ride/click
        if(longGroup<0)longGroup=2;
        group=0;
        within=step;
        span=longGroup==0?6:4;
        while(within>=span) {
            within-=span;
            span=++group==longGroup?6:4;
        }
    }

    private int rhythm(DrumBeat b,int step,int section,boolean end) {
        if(end)return step==0?BAND:0;
        int groove=b.groove,bit=1<<step,play=0;
        boolean down=within==0,up=within==span-2;
        if(b.meter==0) {
            if((LOW[groove]&bit)!=0)play|=BASS;
            if((HAMMER[groove]&bit)!=0)play|=PIANO;
            if((PICK[groove]&bit)!=0)play|=GUITAR;
            if((SWELL[groove]&bit)!=0)play|=PAD;
        } else {
            boolean triple=b.meter==1;
            if(step==0||down&&(!triple||group==2))play|=BASS;
            if(down&&(triple?group>0:groove!=Jam.SLOW||group%2==0))play|=PIANO;
            if(down||up&&!triple)play|=GUITAR;
            if(step==0||step==12)play|=PAD;
            switch(groove) {
                case Jam.SLOW:
                    if((within&1)==0)play|=GUITAR;
                    break;
                case Jam.DRIVE:
                    if((within&1)==0)play|=BASS|GUITAR;
                    if(down)play|=PAD;
                    break;
                case Jam.FUNK:
                case Jam.REGGAE:
                    play&=~(GUITAR|PIANO);
                    if(up)play|=GUITAR|PIANO;
                    if(groove==Jam.FUNK&&within==span-1)play|=GUITAR|BASS;
                    break;
                case Jam.BOSSA:
                    if(up)play|=BASS;
                    if(within==span-1)play|=PIANO;
                    break;
                case Jam.SHUFFLE:
                    if(down)play|=BASS;
                    if(up)play|=GUITAR;
                    break;
            }
        }
        if(groove==Jam.METAL&&(b.hit[0]&((1<<b.steps())-1))!=0) {
            play&=~(BASS|GUITAR);
            if((b.hit[0]&bit)!=0)play|=BASS|GUITAR;
        }
        switch(section) {
            case INTRO:
                play=step==0?BAND:((step&1)==0?GUITAR:0);
                if(down&&group==2)play|=PIANO;
                break;
            case VERSE:
                if(!down&&!up)play&=~GUITAR;
                if(step!=0)play&=~PAD;
                break;
            case CHORUS:
                if(down)play|=BASS|PIANO|GUITAR;
                if(up)play|=GUITAR;
                if(down&&group==2)play|=PAD;
                break;
            case SOLO:
                if(down)play|=BASS;
                if(!down&&groove!=Jam.REGGAE&&groove!=Jam.FUNK)play&=~PIANO;
                break;
            case ENDING:
                play=down?BAND:0;
                if(group!=0)play&=~PAD;
                break;
        }
        return play;
    }

    void advance(DrumBeat b,int bar,int step) {
        if(step==0) {
            bass.release(); piano.release(); guitar.release(); pad.release();
        }
        if(!b.bass&&!b.keys&&!b.guitar&&!b.synth)return;
        locate(b,step);
        int section=b.sectionAt(bar);
        boolean end=b.finalBar(bar);
        int play=rhythm(b,step,section,end);
        if(play==0)return;
        int code=b.chordAt(bar),root=(b.key+code)%12,groove=b.groove;
        int[] tones=Jam.TONES[code/12];
        int unit=(int)Math.round(rate*15.0/b.bpm);
        int beat=span*unit,hold=(int)((b.steps()-step)*unit*.86);
        float strength=section==INTRO?.74f:section==VERSE?.86f:section==CHORUS?1.08f:
                section==SOLO?.87f:section==ENDING?.92f:1f;
        float accent=strength*(within==0?1f:(within&1)==0?.79f:.66f);
        if(b.bass&&(play&BASS)!=0) {
            int midi=28+(root+8)%12;
            int length=beat*9/10;
            if(end||section==INTRO)length=hold;
            else if(groove==Jam.SHUFFLE||section==SOLO) {
                if(group==1)midi+=tones[1];
                if(group==2)midi+=7;
                if(group==3)midi+=tones.length==4?tones[3]:tones[1];
            } else if(groove==Jam.FUNK||groove==Jam.DRIVE) {
                if(within>0&&(group&1)!=0)midi+=12;
                length=unit*3/2;
            } else if(groove==Jam.METAL)length=unit;
            else if(groove==Jam.SLOW)length=beat*19/10;
            else if(groove==Jam.BOSSA&&(step==6||step==8)||b.meter==1&&group==2)midi+=7;
            else if(within!=0)length=unit*7/4;
            bass.release();
            bass.note(midi,accent,0,0,length);
        }
        if(b.keys&&(play&PIANO)!=0) {
            int length=beat*17/10;
            if(end||section==INTRO||groove==Jam.SLOW)length=hold;
            else if(groove==Jam.FUNK||groove==Jam.REGGAE)length=unit*5/4;
            else if(b.meter==1||groove==Jam.SHUFFLE||groove==Jam.BOSSA)length=beat*2/3;
            else if(groove==Jam.DRIVE||groove==Jam.METAL)length=beat*3/5;
            piano.release();
            int base=55+(root+5)%12;
            for(int j=0;j<tones.length;j++) {
                int midi=base+tones[j];
                if(midi>73)midi-=12;
                float level=accent*(tones.length==4?.398f:.467f);
                piano.note(midi,level,j%2==0?.03f:.31f,j*rate/540,length);
            }
        }
        if(b.guitar&&(play&GUITAR)!=0)
            strum(groove,tones,root,step,section,end,accent,unit,hold);
        if(b.synth&&(play&PAD)!=0) {
            pad.release();
            int low=48+root;
            for(int j=0;j<tones.length;j++) {
                int midi=low+tones[j];
                if(midi<53||section==CHORUS&&j==0)midi+=12;
                float level=strength*(tones.length==4?.31f:.38f);
                int length=end?hold:groove==Jam.DRIVE?beat*3/4:unit*(b.steps()-step);
                pad.note(midi,level,j%2==0?-.33f:.38f,j*rate/250,length);
            }
        }
    }

    // Root, fifth, octave (or seventh), third, fifth, octave. Upstrokes
    // start at the treble strings. Slow songs pick through the chord instead.
    private void strum(int groove,int[] tones,int root,int step,int section,boolean end,
                       float accent,int unit,int hold) {
        int low=40+(root+8)%12;
        boolean power=tones.length==2||groove==Jam.METAL;
        boolean chop=groove==Jam.REGGAE||groove==Jam.FUNK;
        boolean picking=!end&&(section==INTRO||groove==Jam.SLOW&&section!=CHORUS);
        boolean up=within!=0;
        int count=power?3:6;
        int first=power||end?0:chop?2:up?1:0;
        int spacing=rate/(chop?320:power?380:up?245:155);
        int length=end?hold:chop?unit:power?unit*5/4:unit*span;
        if(!picking)guitar.release();
        for(int j=0;j<(picking?1:count-first);j++) {
            int string=picking?PICK_ORDER[(step/2)%8]%count:up?count-1-j:first+j;
            int interval;
            switch(string) {
                case 0:interval=0;break;
                case 1:interval=7;break;
                case 2:interval=!power&&tones.length==4?tones[3]:12;break;
                case 3:interval=12+tones[1];break;
                case 4:interval=19;break;
                default:interval=24;break;
            }
            float level=accent*(picking?.61f:power?.48f:chop?.395f:.324f);
            if(!picking)level*=1-.044f*j;
            guitar.note(low+interval,level,-.34f+.061f*string,j*spacing,picking?unit*9:length);
        }
    }

    void mix(DrumBeat b,float[] l,float[] r,int n) {
        for(int start=0;start<n;start+=BLOCK) {
            int size=Math.min(n-start,BLOCK);
            java.util.Arrays.fill(left,0,size,0);
            java.util.Arrays.fill(right,0,size,0);
            bass.render(b.bass,b.bassLevel,size);
            piano.render(b.keys,b.keyLevel,size);
            guitar.render(b.guitar,b.guitarLevel,size);
            pad.render(b.synth,b.synthLevel,size);
            for(int i=0;i<size;i++) {
                l[start+i]+=limit(left[i]);
                r[start+i]+=limit(right[i]);
            }
        }
    }

    // Leave the existing drum bus untouched. DrumEngine limits the final sum.
    private static float limit(float value) {
        float x=Math.abs(value)-.78f;
        if(x<=0)return value;
        float y=.78f+.20f*x/(.20f+x);
        return value<0?-y:y;
    }

    private final class Part {
        final float[] wave;
        final int reference;
        final Voice[] voices;
        int next;
        float level;

        Part(float[] wave,int reference,int polyphony) {
            this.wave=wave;
            this.reference=reference;
            voices=new Voice[polyphony];
            for(int i=0;i<polyphony;i++)voices[i]=new Voice();
        }
        void reset(boolean on,int volume) {
            level=on?volume*.01f:0;
            next=0;
            for(Voice v:voices)v.gain=0;
        }
        boolean active() {
            if(level>0)return true;
            for(Voice v:voices)if(v.gain>0)return true;
            return false;
        }
        void release() {
            for(Voice v:voices)if(v.gain>0) {
                if(v.delay>0)v.gain=0;
                else if(v.fall==0)v.fall=v.gain/(rate*.016f);
            }
        }
        void note(int midi,float velocity,float pan,int delay,int frames) {
            Voice v=voices[next];
            next=(next+1)%voices.length;
            v.position=0;
            v.speed=RATIOS[midi-reference+24];
            v.gain=velocity;
            v.pan=pan;
            v.delay=delay;
            v.life=frames;
            v.fall=0;
        }
        void render(boolean on,int volume,int n) {
            if(!on) {
                if(level==0) { reset(false,0);return; }
                release();
            }
            float target=on?volume*.01f:0;
            for(int i=0;i<n;i++) {
                level+=Math.max(-.002f,Math.min(.002f,target-level));
                ramp[i]=level;
            }
            for(Voice v:voices)if(v.gain>0) {
                int i=Math.min(n,v.delay);
                v.delay-=i;
                for(;i<n;i++) {
                    int p=(int)v.position;
                    if(p+1>=wave.length) { v.gain=0;break; }
                    float x=wave[p]+(float)(v.position-p)*(wave[p+1]-wave[p]);
                    x*=v.gain*ramp[i];
                    left[i]+=x*(1-v.pan);
                    right[i]+=x*(1+v.pan);
                    v.position+=v.speed;
                    if(--v.life==0&&v.fall==0)v.fall=v.gain/(rate*.030f);
                    v.gain-=v.fall;
                    if(v.gain<=0)break;
                }
            }
            if(!on&&level==0)reset(false,0);
        }
    }

    private static final class Voice {
        double position,speed;
        float gain,fall,pan;
        int delay,life;
    }
}
