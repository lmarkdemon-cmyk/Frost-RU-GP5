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
    final Telemetry.Meter meter=new Telemetry.Meter();
    final Telemetry.Note note=new Telemetry.Note();
    class Extras {void missed(int cmd){throw new AssertionError();} void reply(byte[] b){throw new AssertionError();}}
    Extras extra;
    int repaints;
    void status(String s){}
    void bad(){throw new AssertionError("bad()");}
    void drawTuner(){}
    void finishTuner(){}
    void toast(String s){}
    void paintMeter(){}
    void render(boolean reset){repaints++;later(75);}
    void defaults(int a,int b){throw new AssertionError();}
    final Runnable monitor=this::tick;
    boolean old,loading;
    byte[][][] f=new byte[3][][];
    int index,edits,statuses,drop;
    Link link=new Link();
    class Link {
        boolean occupied;
        boolean idle(){return !occupied;}
        void tuner(boolean on){throw new AssertionError();}
        void ask(int... q){
            check(!occupied);
            occupied=true;
            main.postDelayed(()->{
                occupied=false;
                int cmd=q[1];
                byte[][] b=f[index];
                if(drop==cmd){drop=0;missed(cmd);return;}
                if(cmd==1){missed(1);return;}
                if(cmd==28){
                    statuses++;
                    if(old&&q.length==3){reply(new byte[]{126,28,0});return;}
                    byte[] p=Arrays.copyOf(b[0],old?10:q[2]==2?31:15);
                    if(loading)p[5]=1;
                    reply(p);return;
                }
                if(cmd==24){reply(b[1]);return;}
                if(cmd==20){check(q[2]==0);reply(b[2]);return;}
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
    void run(boolean legacy) throws Exception {
        old=legacy;
        int i=0;
        for(String row:Files.readAllLines(Paths.get("test/presets"+(legacy?84:87)+".txt"))){
            String[] cols=row.split(" ");f[i++]=new byte[][]{PresetSyncTest.packet(cols[0]),PresetSyncTest.packet(cols[1]),PresetSyncTest.packet(cols[2])};
        }
        opened();waitFor(4);
        check(presets.count==(old?84:87));
        for(int k=0;k<21;k++)main.step();
        check(repaints==1&&statuses>2&&edits==0);
        loading=true;index=1;
        for(int k=0;k<11;k++)main.step();
        check(presets.preset==4&&repaints==1&&edits==0);
        loading=false;drop=20;waitFor(5);
        check(repaints==2&&edits==0);
        index=2;drop=28;waitFor(4);
        check(repaints==3&&edits==0);
        // Queue an edit while a telemetry or status request is in flight.
        while(link.idle())main.step();
        set(22,0,0);
        for(int k=0;k<20&&busy;k++)main.step();
        check(edits==1&&!busy);
        if(old){
            index=1;set(22,0,0);waitFor(5);check(edits==1);
        }else{
            // Same preset number and same block types, but a different revision and knob.
            f[2][0][10]++;f[2][1][30]++;f[2][2][8]=42;
            for(int k=0;k<24&&values[0][0]!=42;k++)main.step();
            check(values[0][0]==42&&presets.preset==4&&edits==1);
        }
        System.out.println("PASS FX"+(legacy?84:87)+" 05->06->05, busy, packet loss, queued write, revision protection");
    }
    public static void main(String[] args)throws Exception{
        new MainLoop().run(false);new MainLoop().run(true);
    }
}
'''
tmp=Path("out/test-classes")
tmp.mkdir(parents=True,exist_ok=True)
(tmp/"MainLoop.java").write_text(s,encoding="utf8")
cp=os.pathsep.join(["out/classes",str(tmp)])
subprocess.run(["javac","--release","8","-Xlint:-options","-encoding","UTF-8","-cp",cp,"-d",tmp,"test/PresetSyncTest.java",tmp/"MainLoop.java"],check=True)
subprocess.run(["java","-cp",cp,"ru.frost.remote.MainLoop"],check=True,timeout=15)
