package ru.frost.remote;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Desktop Java 8. Tests the byte stream delivered by Android MIDI, not raw BLE packets. */
public final class FootTest {
    private static void check(boolean ok,String what){
        if(!ok)throw new AssertionError(what);
    }
    private static byte[] bytes(int... values){
        byte[] b=new byte[values.length];
        for(int i=0;i<b.length;i++)b[i]=(byte)values[i];
        return b;
    }
    private static void parser(){
        byte[] sequence=bytes(
                0xc0,99, // outside the slice
                0xb0,64,127,64,0,65,0xf8,1,   // running CC, release, clock
                0xc1,0,127,                     // two programs on channel 2
                0x9f,60,100,60,0,61,0xfe,5,    // running notes on channel 16
                0x8f,61,100,0xe0,0,12,0xd0,63, // note off, bend, pressure
                0xf0,0x7e,2,0xf8,0x01,0xf7,3, // SysEx cancels running status
                0xb3,9,0xc4,10,0xf2,44,55,12, // interrupted CC, PC, song position
                0xc0,98);                        // outside the slice
        List<Integer> expect=Arrays.asList(0xb040,0xb041,0xc100,0xc17f,0x9f3c,0x9f3d,0xc40a);
        List<Integer> got=new ArrayList<>();
        FootInput.Stream parser=new FootInput.Stream(got::add);
        int end=sequence.length-2;
        for(int size=1;size<=end;size++){
            parser.reset();got.clear();
            for(int start=2;start<end;start+=size)
                parser.receive(sequence,start,Math.min(size,end-start));
            check(got.equals(expect),"MIDI chunk "+size+" gave "+got);
        }
        got.clear();
        parser.receive(bytes(0xb0,80),0,2);
        parser.reset();
        parser.receive(bytes(127,80,127),0,3);
        check(got.isEmpty(),"Flush left partial or running status");
    }
    private static void maps(){
        for(int type:new int[]{FootInput.CC,FootInput.PC,FootInput.NOTE})
            for(int channel=0;channel<16;channel++)for(int number=0;number<128;number++){
                int c=FootInput.code(type,channel,number);
                check(c==((type|channel)<<8|number)&&FootInput.validMidi(c)==c,"MIDI binding");
            }
        check(FootInput.code(0xb0,16,0)==0&&FootInput.code(0xc0,0,-1)==0
                &&FootInput.code(0x90,0,128)==0&&FootInput.validMidi(0x8001)==0
                &&FootInput.validMidi(0x19f64)==0&&FootInput.validMidi(0xc080)==0,"Invalid binding");
        int[] map={0xb020,0xc020,0x9020};
        FootInput.assign(map,1,0xb020);
        check(map[0]==0&&FootInput.action(map,0xb020)==1&&FootInput.action(map,0xc020)==-1,
                "Reassignment must clear previous binding");
        check(FootInput.action(map,0)==-1&&FootInput.action(map,0xb120)==-1
                &&FootInput.action(map,0x9020)==2,"Channel, type or unassigned");
        FootInput.assign(map,2,0);
        check(FootInput.action(map,0x9020)==-1,"Clear mapping");
    }
    public static void main(String[] args){
        parser();
        maps();
        for(String name:new String[]{"Frost","fRoSt Audio","GP-5","GP5 MIDI","Valeton","GP_5"})
            check(FootInput.excluded(name),"GP-5 offered as pedal: "+name);
        for(String name:new String[]{"Chocolate Plus","CHOCOLATE","FootCtrl","Foot Ctrl"})
            check(FootInput.pedal(name)&&!FootInput.excluded(name),"Missing pedal: "+name);
        check(!FootInput.pedal(null)&&!FootInput.pedal("Bluetooth speaker"),"Unknown controller");
        System.out.println("FootTest OK: 6144 MIDI bindings, fragmented messages, releases, device filters");
    }
}
