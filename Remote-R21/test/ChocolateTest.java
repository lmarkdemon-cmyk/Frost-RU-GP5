package ru.frost.remote;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.util.*;
import static ru.frost.remote.Chocolate.*;
import static ru.frost.remote.ChocWire.*;

public class ChocolateTest {
    static void check(boolean q){if(!q)throw new AssertionError();}
    interface Op {void run()throws IOException;}
    static void fails(Op op){try{op.run();throw new AssertionError("unexpected success");}
        catch(IOException|IllegalArgumentException expected){}}
    static byte[] hex(String s){
        byte[] out=new byte[s.length()/2];for(int j=0;j<out.length;j++)out[j]=(byte)Integer.parseInt(s.substring(j*2,j*2+2),16);
        return out;
    }
    static class Sim implements Port {
        byte[] mem;int modeChanges,writes,loss;String id="FootCtrlPlus_012";
        boolean fail,corrupt,mismatch;boolean saved;
        Sim(byte[] data){mem=data.clone();}
        public byte[] exchange(byte[] request,int timeout)throws IOException{
            if(Arrays.equals(request,frame(17,new byte[0])))return frame(17,Arrays.copyOf(id.getBytes("US-ASCII"),26));
            boolean write=(request[3]>>2)==(34&31);
            byte[] payload=decode(request,write?34:35);
            int at=(payload[1]&255)+256*(payload[2]&255),n=(payload[5]&255)+256*(payload[6]&255);
            check(payload[0]==4&&at+n<=mem.length);
            if(write){
                check(saved);writes++;check(n==417||at==0&&n==1);
                if(at==0)modeChanges++;
                System.arraycopy(payload,8,mem,at,n);
                if(corrupt)mem[at+1]^=1;
                if(fail)return null;
                return frame(0,new byte[]{0});
            }
            if(loss-->0)return null;
            byte[] data=Arrays.copyOf(payload,8+n);System.arraycopy(mem,at,data,8,n);
            if(mismatch)data[1]^=1;
            return frame(35,data);
        }
    }
    static void crossCheck(String row)throws IOException{
        String[] f=row.split(" ");int group=Integer.parseInt(f[0]);
        ByteBuffer reader=ByteBuffer.wrap(hex(f[1]));
        int[] actions=empty();for(int i=0;i<13;i++)actions[i]=reader.getInt();
        byte[] raw=hex(f[2]),expected=hex(f[3]);
        byte[] actual=new Layout(raw,true).build(actions);
        check(Arrays.equals(actual,expected));
        check(Arrays.equals(new Layout(actual,true).actions,actions));
        check(Arrays.equals(new Layout(actual,true).build(empty()),actual));
        check(Arrays.equals(frame(17,new byte[0]),hex(f[4])));
        byte[] header=decode(hex(f[5]),35),write=decode(hex(f[6]),34);
        check(header[0]==4&&(header[1]&255)+256*(header[2]&255)==address(group));
        check(Arrays.equals(Arrays.copyOf(write,8),header));
        check(Arrays.equals(Arrays.copyOfRange(write,8,425),Arrays.copyOf(actual,417)));
        byte[] packet=hex(f[6]);check(Arrays.equals(frame(34,write),packet));
        Frames parser=new Frames();
        for(int i=0;i<packet.length;i++){
            check(parser.feed(248)==null);
            byte[] answer=parser.feed(packet[i]);
            if(i==packet.length-1)check(Arrays.equals(answer,packet));else check(answer==null);
        }
        packet[14]^=1;fails(()->decode(packet,34));
        fails(()->decode(Arrays.copyOf(packet,20),34));
    }
    public static void main(String[] args)throws Exception{
        List<String> rows=Files.readAllLines(Paths.get("out/chocolate.txt"));
        check(rows.size()==13);
        for(String s:rows)crossCheck(s);
        System.out.println("Frost Studio: 13 matching groups, 52 exact records, B+C, PC/CC, masks, split SysEx and bad checksum OK");
        byte[] mem=Files.readAllBytes(Paths.get("out/chocolate.bin"));
        int[] stock=new Layout(Arrays.copyOfRange(mem,BASE,BASE+GROUP),true).actions;
        check(stock[0]==action(2,100,0,0)&&stock[3]==action(2,101,0,0)&&stock[6]==cc(104,127)&&stock[9]==toggle(105));
        mem[0]=1;
        for(int g=0;g<8;g++){
            Sim sim=new Sim(mem);
            ChocWire link=new ChocWire(sim);
            sim.loss=1;
            Snapshot start=link.fetch(g);check(start.mode==1);
            int[] draft=empty();draft[0]=preset(33);draft[1]=toggle(28);draft[2]=cc(89,25);
            Snapshot wanted=start.edit(draft);
            check(wanted.changes(start).equals("A"));
            byte[] saved=start.pack();check(Snapshot.unpack(saved).matches(start));
            saved[31]^=1;fails(()->Snapshot.unpack(saved));
            Snapshot done=link.apply(start,wanted,x->sim.saved=true);
            check(sim.writes==2&&sim.modeChanges==1&&sim.mem[0]==3);
            for(int i=1;i<mem.length;i++)if(i<address(g)||i>=address(g)+USED)check(sim.mem[i]==mem[i]);
            link.apply(done,start.restoreOn(done),x->{});
            check(Arrays.equals(mem,sim.mem));
            int[] pair=empty();pair[12]=toggle(90);
            check(start.changes(start.edit(pair)).equals("B, C"));
            sim.mem[address(g)+256]^=2;
            fails(()->link.apply(start,wanted,x->{}));check(sim.writes==4);
            sim.mem[address(g)+256]^=2;
            fails(()->link.apply(start,wanted,x->{throw new IOException("backup failure");}));check(sim.writes==4);
            sim.fail=true;
            fails(()->link.apply(start,wanted,x->{}));check(sim.writes==5&&sim.modeChanges==2);
            sim.fail=false;
            Snapshot interrupted=link.fetch(g);
            link.apply(interrupted,start.restoreOn(interrupted),x->{});
            check(Arrays.equals(mem,sim.mem));
            sim.corrupt=true;
            fails(()->link.apply(start,wanted,x->{}));check(sim.modeChanges==2);
            sim.id="GP-5 Open FW";fails(()->link.fetch(0));
            sim.id="FootCtrlPlus_012";sim.mismatch=true;fails(()->link.fetch(0));
        }
        int[] bad=empty();bad[0]=cc(85,127);bad[1]=toggle(86);
        fails(()->new Layout(new byte[GROUP]).build(bad));
        fails(()->address(-1));fails(()->address(8));
        System.out.println("8 banks: exact backup/restore, changed-only writes, mode last, stale snapshots, wrong device/address, interruption, readback and tap conflict OK");
    }
}
