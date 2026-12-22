"""Replay compiled GP-5 controller fixtures through the app's real polling methods.
Build an isolated JVM harness with a virtual clock, BLE queue and view callbacks.
Run after build.py. No production phone or pedal is needed."""
import subprocess,os
from pathlib import Path
os.chdir(Path(__file__).resolve().parents[1])
activity=Path("src/ru/frost/remote/MainActivity.java").read_text(encoding="utf8")
def section(a,b):
    start=activity.index(a)
    return activity[start:activity.index(b,start)].replace('@Override ','')
s='''package ru.frost.remote;
import java.nio.file.*;
import java.util.*;
public class MainLoop {
    static long clock;
    static long now(){return clock;}
    static class EventQueue {
        Map<Runnable,Long> at=new HashMap<>();
        void postDelayed(Runnable r,long dt){at.put(r,now()+dt);}
        void removeCallbacks(Runnable r){at.remove(r);}
        void step(){
            Runnable r=Collections.min(at.entrySet(),Comparator.comparingLong(Map.Entry::getValue)).getKey();
            clock=at.remove(r); r.run();
        }
    }
    static class View {void setText(String s){}}
    static void check(boolean ok){if(!ok)throw new AssertionError("t="+clock);}
    EventQueue main=new EventQueue();
    View connect=new View();
    boolean foreground=true,tunerPage,activeTuner,knownTuner,ownTuner,leaving,closing;
    int demand=-1,attempts,token,reference=440;
    long nextDsp,nextPitch,switchAt,lastPitch;
    Runnable waitingEdit,legacyEdit;
    static class SpectrumPage {
        byte[] packet;
        int calls;
        void receive(byte[] b){calls++;packet=b;}
    }
    SpectrumPage spectrum,spectrumPending;
    final Telemetry.Meter meter=new Telemetry.Meter();
    final Telemetry.Levels levels=new Telemetry.Levels();
    final Runnable expireLevels=this::paintLevels;
    void paintLevels(){}
    boolean focus=true,hasLevels,r13;
    int ctlReads;
    boolean hasWindowFocus(){return focus;}
    int probes,dsp;
    final Telemetry.Note note=new Telemetry.Note();
    class Extras {void missed(int cmd){throw new AssertionError();} void reply(byte[] b){throw new AssertionError();}}
    Extras extra;
    int repaints;
    void status(String s){}
    boolean compatible(PresetSync.Snapshot s){return true;}
    void unsupported(){throw new AssertionError();}
    void bad(){throw new AssertionError("bad()");}
    void drawTuner(){}
    void finishTuner(){}
    void toast(String s){}
    void paintMeter(){}
    void render(boolean reset){repaints++;later(75);}
    int demoCtl;
    void defaults(int slot,int id){check(demo);type[slot]=id;}
    final Runnable monitor=this::tick;
    boolean old,loading;
    byte[][][] f=new byte[3][][];
    int index,edits,statuses,drop;
    Link link=new Link();
    class Link {
        boolean occupied;
        boolean idle(){return !occupied;}
        void tuner(boolean on,boolean fx131){throw new AssertionError();}
        void ask(int... q){
            check(!occupied);
            occupied=true;
            main.postDelayed(()->{
                occupied=false;
                int cmd=q[1];
                byte[][] b=f[index];
                if(drop==cmd){drop=0;missed(cmd);return;}
                if(cmd==1){reply(TelemetryTest.stats(++dsp,69));return;}
                if(cmd==54){
                    check(!old&&!r13);ctlReads++;
                    byte[] ctl=new byte[29];ctl[0]=126;ctl[1]=54;ctl[2]=1;ctl[3]=8;
                    ctl[4]=b[0][3];System.arraycopy(b[0],10,ctl,5,4);ctl[9]=2;
                    reply(ctl);return;
                }
                if(cmd==28){
                    if(q.length==3&&q[2]==4){
                        check(r13);probes++;
                        byte[] levels={126,28,1,2,13,7,96,116,2,0,8,0,b[0][3],0,0,0,0,0};
                        System.arraycopy(b[0],10,levels,13,4);reply(levels);return;
                    }
                    if(q.length==3&&q[2]==3){
                        probes++;check(!old);
                        reply(hasLevels?new byte[]{126,28,1,1,(byte)(r13?13:11),1,96,116}:new byte[]{126,28,0});
                        return;
                    }
                    statuses++;
                    if(old&&q.length==3){reply(new byte[]{126,28,0});return;}
                    byte[] p=Arrays.copyOf(b[0],old?10:q[2]==2?31:15);
                    if(loading)p[5]=1;
                    reply(p);return;
                }
                if(cmd==24){reply(b[1]);return;}
                if(cmd==20){check(q[2]==0);reply(b[2]);return;}
                if(cmd==23){
                    check(Arrays.equals(q,presets.edit(126,23,0,255)));
                    edits++;reply(new byte[]{126,23,1});return;
                }
                if(cmd==22){
                    if(old)check(q.length==4);
                    else check(q.length==9&&q[4]==presets.preset);
                    edits++;reply(new byte[]{126,22,1});return;
                }
                throw new AssertionError(cmd);
            },30);
        }
    }
''' + section('    int selected=','    // Telemetry') + section('    void later(','    void resetMonitor') + section('    void edit(Runnable','    void meterRow') + section('    @Override public void opened()', '    @Override protected void onDestroy') + section('    @Override public void reply(byte[]','    void render(boolean reset)') + '''
    void waitFor(int id){
        long until=clock+3000;
        while(presets.preset!=id&&clock<until)main.step();
        check(!busy&&presets.preset==id&&enabled[0]==(id==4));
        check(values[0][0]==25);
    }
    void advance(long ms){
        long until=clock+ms;
        while(clock<until)main.step();
    }
    void run(boolean legacy,boolean support) throws Exception {
        hasLevels=support;
        old=legacy;
        int i=0;
        for(String row:Files.readAllLines(Paths.get("test/presets"+(legacy?84:87)+".txt"))){
            String[] cols=row.split(" ");f[i++]=new byte[][]{PresetSyncTest.packet(cols[0]),PresetSyncTest.packet(cols[1]),PresetSyncTest.packet(cols[2])};
        }
        opened();waitFor(4);
        check(presets.count==(old?84:87));
        advance(5000);
        check(repaints==1&&statuses>2&&edits==0);
        check(presets.legacy()==old&&statuses>=7&&dsp>=4&&meter.value(now())==50);
        if(hasLevels){
            check(probes>=30&&probes<=45&&statuses>=9&&dsp>=5&&levels.input(now())==96&&levels.output(now())==116);
            check(levels.ctl(4,presets.shown.revision)==2);
            check(levels.clips(4,presets.shown.revision,now())==(r13?8:-1));
            check(r13?ctlReads==0:ctlReads>=2);
            System.out.println("PASS "+(r13?"R13":"R11")+" in 5s: "+probes+" levels, "+statuses+" statuses, "+dsp+" DSP polls, "+ctlReads+" CTL polls");
            while(!link.idle())main.step();
            int before=probes;
            dragging=true;advance(900);check(probes==before&&!levels.fresh(now()));
            dragging=false;focus=false;advance(900);check(probes==before);
            focus=true;advance(800);check(probes>before&&levels.fresh(now()));
        }else check(probes==(old?0:1)&&levels.unsupported==!old);
        loading=true;index=1;
        for(int k=0;k<11;k++)main.step();
        check(presets.preset==4&&repaints==1&&edits==0);
        loading=false;drop=20;waitFor(5);
        check(repaints==2&&edits==0);
        index=2;drop=28;waitFor(4);
        check(repaints==3&&edits==0);
        // Queue an edit while a telemetry or status request is in flight.
        long until=clock+2000;
        while((link.idle()||(hasLevels&&!levels.pending))&&clock<until)main.step();
        check(!link.idle()&&(!hasLevels||levels.pending));
        if(hasLevels)drop=28; // timeout must hand the link to the queued edit
        set(22,0,0);
        for(int k=0;k<20&&busy;k++)main.step();
        check(edits==1&&!busy&&!levels.pending);
        if(hasLevels){
            check(!levels.fresh(now())&&!levels.unsupported);
            advance(1600);check(levels.fresh(now()));
        }
        if(old){
            index=1;set(22,0,0);waitFor(5);check(edits==1);
        }else{
            // Same preset number and same block types, but a different revision and knob.
            f[2][0][10]++;f[2][1][30]++;f[2][2][8]=42;
            for(int k=0;k<24&&values[0][0]!=42;k++)main.step();
            check(values[0][0]==42&&presets.preset==4&&edits==1);
        }
        int count=edits;
        set(23,0,255);
        for(int k=0;k<30&&busy;k++)main.step();
        check(edits==count+1&&!busy);
        System.out.println("PASS FX"+(legacy?84:87)+" 05->06->05, busy, packet loss, queued write, revision protection, remove request");
    }
    void demoRemove(){
        demo=editable=true;selected=2;demoCtl=7;
        type[0]=30;type[2]=3;order[0]=2;order[2]=0;
        set(23,0,255);
        check(type[2]==255&&demoCtl==3&&type[0]==30&&order[0]==2&&order[2]==0&&edits==0);
        System.out.println("PASS demo removal after reordering, CTL and no transmission");
    }
    public static void main(String[] args)throws Exception{
        MainLoop sp=new MainLoop();SpectrumPage plot=new SpectrumPage();
        sp.spectrum=sp.spectrumPending=plot;
        sp.tick();sp.missed(28);
        check(sp.spectrumPending==null&&plot.calls==1&&plot.packet==null);
        sp.spectrumPending=plot;
        byte[] reply={126,28,0};
        sp.reply(reply);check(plot.calls==2&&plot.packet==reply&&sp.spectrumPending==null);
        sp.spectrumPending=plot;sp.spectrum=null;sp.reply(reply);
        check(plot.calls==2&&sp.spectrumPending==null);
        new MainLoop().demoRemove();
        MainLoop r13=new MainLoop();r13.r13=true;r13.run(false,true);
        new MainLoop().run(false,true);new MainLoop().run(false,false);new MainLoop().run(true,false);
    }
}
'''
tmp=Path("out/test-classes")
tmp.mkdir(parents=True,exist_ok=True)
(tmp/"MainLoop.java").write_text(s,encoding="utf8")
cp=os.pathsep.join(["out/classes",str(tmp)])
subprocess.run(["javac","--release","8","-Xlint:-options","-encoding","UTF-8","-cp",cp,"-d",tmp,"test/PresetSyncTest.java","test/TelemetryTest.java",tmp/"MainLoop.java"],check=True)
subprocess.run(["java","-cp",cp,"ru.frost.remote.MainLoop"],check=True,timeout=15)
