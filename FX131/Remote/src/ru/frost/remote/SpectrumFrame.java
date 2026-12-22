package ru.frost.remote;

/** Read-only R17 telemetry. No microphone, playback or tuner commands. */
final class SpectrumFrame {
    static final int MODE=5, BYTES=37, N=25;
    static final int[] HZ={63,80,100,125,160,200,250,315,400,500,630,800,1000,1250,1600,2000,2500,3150,4000,5000,6300,8000,10000,12500,16000};
    final int[] db=new int[N];
    boolean valid,wetDry;
    int channel,seq,hz,level;
    static int[] request(int ch){return new int[]{126,28,MODE,ch};}
    static SpectrumFrame parse(byte[] b){
        if(b==null||b.length!=BYTES||b[0]!=126||b[1]!=28||b[2]!=1||b[3]!=MODE||b[4]!=1||
           (b[5]&~7)!=0||b[11]!=0)return null;
        SpectrumFrame f=new SpectrumFrame();
        f.valid=(b[5]&1)!=0;f.wetDry=(b[5]&2)!=0;f.channel=(b[5]>>2)&1;
        f.seq=Wire.i16(b,6)&65535;
        f.hz=Wire.i16(b,8)&65535;f.level=-Wire.u(b[10]);
        if(f.level< -90||f.hz>18000||(f.hz!=0&&f.hz<50))return null;
        int peak=-90;
        for(int i=0;i<N;i++){
            f.db[i]=-Wire.u(b[12+i]);
            if(f.db[i]< -90)return null;
            peak=Math.max(peak,f.db[i]);
        }
        if(peak!=f.level||(peak==-90)!=(f.hz==0)||(!f.valid&&peak> -90))return null;
        return f;
    }
    static SpectrumFrame sample(long ms,int ch){
        SpectrumFrame f=new SpectrumFrame();
        f.valid=true;f.channel=ch;f.wetDry=true;f.seq=(int)(ms/100)&65535;
        final int[] pattern={-54,-37,-13,-27,-39,-17,-36,-20,-34,-27,-31,-38,-32,-37,-34,-36,-38,-47,-45,-48,-56,-57,-63,-69,-76};
        f.level=-90;
        for(int i=0;i<N;i++){
            int boost=ch==0&&i>=9&&i<19?8:0;
            f.db[i]=pattern[i]+boost+(int)(3*Math.sin(ms*.0024+i*.73)+2*Math.sin(ms*.0067-i*.28));
            if(f.db[i]>f.level){f.level=f.db[i];f.hz=HZ[i];}
        }
        return f;
    }
}
