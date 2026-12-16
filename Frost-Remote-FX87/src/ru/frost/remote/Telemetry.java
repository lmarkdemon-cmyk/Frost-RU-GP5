package ru.frost.remote;

/** GP-5 controller stats and the read-only tuner query. The pedal's normal
 * MIDI CC controls its tuner screen and owns the DSP start/stop sequence. */
final class Telemetry {
    static final int BUDGET=278494;
    static final String[] NOTES={"C","C♯","D","D♯","E","F","F♯","G","G♯","A","A♯","B"};
    static int word(byte[] p,int i){
        return Wire.u(p[i])|(Wire.u(p[i+1])<<8)|(Wire.u(p[i+2])<<16)|(p[i+3]<<24);
    }
    static int dsp(byte[] p){
        // 7E 01, 16-byte controller state, then the last FRX1 report.
        if(p==null||p.length!=40||p[0]!=126||p[1]!=1||word(p,16)!=0x00184001||word(p,20)!=0x31585246)return -1;
        int code=((Wire.u(p[35])>>>6)<<7)|(p[36]&127);
        return code==0?-1:((code-1)*2048*100+BUDGET/2)/BUDGET;
    }
    static final class Meter {
        private int frames=-1,peak=-1,shown=-1;
        private long fresh=-1,mark=-1;
        void accept(byte[] data,long now){
            int v=dsp(data);
            if(v<0)return;
            int frame=Wire.i16(data,4)&65535;
            if(frame==frames)return;
            frames=frame;
            if(fresh<0||now-fresh>6000){shown=v;mark=now;peak=v;}
            fresh=now;peak=Math.max(peak,v);
            if(now-mark>=2500){shown=peak;peak=-1;mark=now;}
        }
        int value(long now){return fresh<0||now-fresh>6000?-1:shown;}
    }
    static int[] stage(int token){
        return new int[]{126,3,0,0,75,127,16,0,1,0,0,0,token&255,(token>>>8)&255,(token>>>16)&255,(token>>>24)&255,0,0,0,0};
    }
    static int[] read(){return new int[]{126,4,16,0,6};}
    static byte[] cc(int time,boolean on){
        return new byte[]{(byte)(128|((time>>>7)&63)),(byte)(128|(time&127)),(byte)176,86,(byte)(on?127:0)};
    }
    static final class Pitch {
        final boolean active;
        final int sequence;
        final float hz,clarity;
        Pitch(boolean a,int seq,float f,float c){active=a;sequence=seq;hz=f;clarity=c;}
        boolean audible(){return active&&hz>=20&&hz<=5000&&clarity>=.5f;}
    }
    static Pitch decode(byte[] b,int token){
        if(b==null||b.length!=36||b[0]!=126||b[1]!=4||b[2]!=1||b[3]!=32||word(b,4)!=0x00207f4b||
           word(b,8)!=1||word(b,12)!=token||word(b,16)!=0)return null;
        int a=word(b,20);float f=Float.intBitsToFloat(word(b,28)),c=Float.intBitsToFloat(word(b,32));
        if((a!=0&&a!=1)||!(f>=0&&f<=24000&&c>=0&&c<=1.01f))return null;
        return new Pitch(a==1,word(b,24),f,c);
    }
    static final class Note {
        int midi;
        float cents,hz;
        private boolean have;
        private int lastSeq;
        private long lastAt;
        void clear(){have=false;lastAt=-1;}
        void update(Pitch p,int ref,long now){
            if(!p.audible()){clear();return;}
            if(have&&lastSeq==p.sequence)return;
            double semis=69+12*Math.log(p.hz/ref)/Math.log(2);
            int k=(int)Math.round(semis);
            float target=(float)((semis-k)*100);
            if(!valid(now)||midi!=k||Math.abs(target-cents)>30)cents=target;
            else cents+=.35f*(target-cents);
            have=true;midi=k;hz=p.hz;lastAt=now;lastSeq=p.sequence;
        }
        String name(){return NOTES[midi%12]+(midi/12-1);}
        boolean valid(long now){return have&&now-lastAt<=1100;}
    }
}
