package ru.frost.remote;

import java.nio.file.*;
import java.util.Arrays;
import static ru.frost.remote.PresetSync.Action.*;

public final class PresetSyncTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static byte[] decode(String s){
        byte[] v=new byte[s.length()/2];
        for(int i=0;i<v.length;i++)v[i]=(byte)Integer.parseInt(s.substring(2*i,2*i+2),16);
        return v;
    }
    static byte[] packet(String hex){
        byte[] b=decode(hex);
        int[] p=new int[b.length];
        for(int i=0;i<p.length;i++)p[i]=Wire.u(b[i]);
        byte[] r=null;
        Wire w=new Wire();
        for(byte[] f:Wire.packets(8188,p))r=w.accept(f);
        check(Arrays.equals(b,r));return r;
    }
    static byte[] prefix(byte[] p,int n){return Arrays.copyOf(p,n);}
    static void attach(PresetSync s,byte[][] b){
        s.pending=new PresetSync.Snapshot(b[1],0);check(s.pending.attach(b[2]));
    }
    public static void main(String[] args)throws Exception{
        byte[][][] f=new byte[3][][];
        int i=0;
        for(String row:Files.readAllLines(Paths.get("test/presets87.txt"))){
            String[] v=row.split(" ");
            f[i++]=new byte[][]{packet(v[0]),packet(v[1]),packet(v[2])};
        }
        // Command 24 can be captured while the editor is busy. Command 28
        // may already report ready even when the revision did not change.
        PresetSync transientLock=new PresetSync();
        byte[][] locked={f[0][0].clone(),f[0][1].clone(),f[0][2]};
        locked[1][34]=0;
        attach(transientLock,locked);
        check(transientLock.status(locked[0])==PUBLISH&&!transientLock.shown.editable);
        check(transientLock.status(prefix(f[0][0],15))==READ);
        attach(transientLock,f[0]);
        check(transientLock.status(f[0][0])==PUBLISH&&transientLock.shown.editable);
        check(transientLock.status(prefix(f[0][0],15))==NONE);
        // The permanent revision sentinel must not force repeated board rebuilds.
        Arrays.fill(locked[0],10,14,(byte)-1);
        Arrays.fill(locked[1],30,34,(byte)-1);
        attach(transientLock,locked);
        check(transientLock.status(locked[0])==PUBLISH&&!transientLock.shown.editable);
        check(transientLock.status(prefix(locked[0],15))==NONE);
        check(transientLock.status(prefix(f[0][0],15))==READ);
        PresetSync s=new PresetSync();
        attach(s,f[0]);check(s.request()[2]==2);check(s.status(f[0][0])==PUBLISH);
        check(s.label().contains("05")&&s.preset==4&&s.shown.enabled[0]&&s.count==87);
        check(s.status(prefix(f[0][0],15))==NONE);
        check(s.status(new byte[]{126,28,0})==RETRY&&!s.legacy()); // delayed meter rejection
        check(Arrays.equals(s.edit(126,22,0,0),new int[]{126,22,0,0,4,1,0,0,0}));
        byte[] moving=prefix(f[1][0],15);moving[5]=1;
        check(s.status(moving)==RETRY&&s.preset==4);
        check(s.status(prefix(f[1][0],15))==READ);
        attach(s,f[1]);check(s.status(f[1][0])==PUBLISH);
        check(s.label().contains("06")&&s.preset==5&&!s.shown.enabled[0]);
        check(s.status(prefix(f[2][0],15))==READ);
        attach(s,f[2]);check(s.status(f[2][0])==PUBLISH);
        check(s.shown.enabled[0]&&s.preset==4);
        check(s.status(prefix(f[0][0],15))==READ); // same number, new revision
        attach(s,f[0]);check(s.status(f[2][0])==RETRY); // recall between reads
        check(s.shown.revision==3);
        s.invalidate();check(s.status(prefix(f[2][0],15))==READ);
        byte[] wrong=f[2][2].clone();wrong[4]=44;
        check(!new PresetSync.Snapshot(f[2][1],0).attach(wrong));
        byte[] unordered=f[0][1].clone();unordered[12]=1;
        try{new PresetSync.Snapshot(unordered,0);throw new AssertionError();}catch(IllegalArgumentException ok){}
        attach(s,f[2]);byte[] noPreset=f[2][0].clone();noPreset[3]=(byte)255;
        check(s.status(noPreset)==PUBLISH&&s.label().equals("Без пресета"));
        PresetSync old=new PresetSync();
        attach(old,f[0]);check(old.status(new byte[]{126,28,0})==REQUEST_LEGACY);
        check(old.request().length==2&&old.status(prefix(f[0][0],10))==RETRY);
        old.invalidate();attach(old,f[0]);check(old.status(prefix(f[0][0],10))==PUBLISH);
        check(old.count==84&&old.edit(126,22,0,1).length==4);
        check(old.status(prefix(f[1][0],10))==READ);
        attach(old,f[1]);check(old.status(prefix(f[1][0],10))==PUBLISH&&old.preset==5);
        check(old.status(prefix(f[2][0],10))==READ);
        attach(old,f[2]);check(old.status(prefix(f[0][0],10))==PUBLISH&&old.preset==4);
        int count=0;
        for(String row:Files.readAllLines(Paths.get("test/modelcases.txt"))){
            check(RemoteWire.modelUsable(decode(row.substring(2)))==(row.charAt(0)=='1'));count++;
        }
        check(RemoteWire.modelUsable(Files.readAllBytes(Paths.get("out/check.nam"))));
        System.out.println("OK FX84/FX87, BLE framing, 05-06-05, stale/mixed replies, revision, guarded edits, "+count+" FCM validation cases");
    }
}
