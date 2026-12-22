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
    // Command 28 is shared with preset sync. A rejected meter probe must never
    // be delivered to PresetSync, which treats rejection as an FX84 controller.
    static final class Levels {
        // Half dB from -60. Code 72 (-24 dBFS) starts the green section.
        static final int MODE=3, BLOCKS=4, BLUE_END=71, AMBER_AT=96, RED_AT=114, FULL=120;
        static final int IN_LOW=84, IN_HIGH=102, OUT_LOW=96, OUT_HIGH=108;
        static boolean quiet(int value){return value>0&&value<=BLUE_END;}
        static int pixel(int code,int width){return (code*width+FULL/2)/FULL;}
        static final long PERIOD=130, STALE=600;
        boolean pending,unsupported,ctlPending;
        private boolean extended,classic,blocksRejected;
        private long nextCtl,clipAt=-1;
        private int preset=-1,revision,assigned=-1,peaks=-1;
        long next;
        private int input,output,misses;
        private long received=-1;
        private boolean valid;

        static boolean matches(int mode,byte[] b){
            // Ignore late replies for the other mode before cancelling its timeout.
            if(b.length<3)return false;
            if(b[2]!=1)return true;
            if(mode==5)return b.length==37&&b[3]==5;
            if(b.length==37&&b[3]==5)return false;
            if(mode==BLOCKS)return b.length==18;
            if(mode==MODE)return b.length==8;
            return b.length!=8&&b.length!=18;
        }
        int[] request(long t){
            pending=true;next=t+PERIOD;
            return new int[]{126,28,extended?BLOCKS:MODE};
        }
        // R8..R12 report assignments in the editor snapshot (54). R13
        // piggybacks them on the meter response, including revision and preset.
        boolean ctlDue(long t){return classic&&!ctlPending&&t>=nextCtl;}
        int[] ctlRequest(long t){
            ctlPending=true;nextCtl=t+1500;
            return new int[]{126,54};
        }
        void ctlReply(byte[] b,long t){
            ctlPending=false;
            if(b==null||b.length!=29||b[0]!=126||b[1]!=54||b[2]!=1||(b[3]!=8&&b[3]!=9)||Wire.u(b[10])>1){
                assigned=-1;nextCtl=t+4000;return;
            }
            preset=Wire.u(b[4]);revision=word(b,5);
            assigned=Wire.i16(b,9);
        }
        void published(int id,int rev){
            if(preset==id&&revision==rev)return;
            assigned=peaks=-1;nextCtl=next=0;
        }
        int ctl(int id,int rev){return preset==id&&revision==rev?assigned:-1;}
        int clips(int id,int rev,long t){
            return preset==id&&revision==rev&&clipAt>=0&&t-clipAt<STALE?peaks:-1;
        }
        private void fallback(){
            extended=false;blocksRejected=classic=true;
            assigned=peaks=-1;nextCtl=next=0;
        }
        void missed(long t){
            pending=false;valid=false;peaks=-1;
            next=t+(++misses>=3?10000:1000);
            if(extended&&misses>=3)fallback();
        }
        void accept(byte[] b,long t){
            pending=false;
            if(b.length==3&&b[0]==126&&b[1]==28&&b[2]==0){
                if(extended){fallback();return;}
                classic=unsupported=true;valid=false;return;
            }
            if(b.length!=(extended?18:8)||b[0]!=126||b[1]!=28||b[2]!=1||
               b[3]!=(extended?2:1)||Wire.u(b[4])<(extended?13:11)||
               Wire.u(b[5])>(extended?7:1)||Wire.u(b[6])>FULL||Wire.u(b[7])>FULL){
                missed(t);return;
            }
            if(extended){
                int id=Wire.u(b[12]);
                if((id>=60&&id!=255)||Wire.u(b[9])>1||Wire.u(b[11])>1||b[17]!=0){
                    missed(t);return;
                }
                preset=id;revision=word(b,13);
                assigned=(b[5]&2)!=0?Wire.i16(b,8):-1;
                peaks=(b[5]&4)!=0?Wire.i16(b,10):-1;clipAt=t;
            }else{
                extended=Wire.u(b[4])>=13&&!blocksRejected;
                classic=!extended;
            }
            misses=0;valid=(b[5]&1)!=0;
            if(valid){received=t;input=b[6];output=b[7];}
            else next=t+(extended?450:1000);
        }
        boolean visible(){return received>=0&&!unsupported;}
        boolean fresh(long t){return valid&&t-received<STALE;}
        int input(long t){return fresh(t)?input:-1;}
        int output(long t){return fresh(t)?output:-1;}
        static String label(int value){
            if(value<0)return "—";
            if(value==0)return "≤−60 dBFS";
            int attenuation=FULL-value;
            return (attenuation==0?"":"−")+(attenuation/2)+(attenuation%2==0?"":",5")+" dBFS";
        }
    }
    static int[] stage(int token){
        return new int[]{126,3,0,0,75,127,16,0,1,0,0,0,token&255,(token>>>8)&255,(token>>>16)&255,(token>>>24)&255,0,0,0,0};
    }
    static int[] read(){return new int[]{126,4,16,0,6};}
    static byte[] cc(int time,boolean on){return cc(time,on,false);}
    static byte[] cc(int time,boolean on,boolean fx131){
        return new byte[]{(byte)(128|((time>>>7)&63)),(byte)(128|(time&127)),(byte)176,(byte)(fx131?105:86),(byte)(on?127:0)};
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
