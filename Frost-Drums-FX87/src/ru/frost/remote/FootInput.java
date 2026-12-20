package ru.frost.remote;

import java.util.Locale;

/** A MIDI binding includes the channel. Zero is the unassigned value in both maps. */
final class FootInput {
    static final int NOTE=0x90, CC=0xb0, PC=0xc0;
    static int code(int kind,int channel,int number){
        if((kind!=NOTE&&kind!=CC&&kind!=PC)||channel<0||channel>15||number<0||number>127)return 0;
        return ((kind|channel)<<8)|number;
    }
    static int validMidi(int value){
        return value==code(value>>>8&240,value>>>8&15,value&255)?value:0;
    }
    static int action(int[] map,int value){
        if(value!=0)for(int i=0;i<map.length;i++)if(map[i]==value)return i;
        return -1;
    }
    static void assign(int[] map,int index,int value){
        int old=action(map,value);
        if(old>=0)map[old]=0;
        map[index]=value;
    }
    static boolean excluded(String name){
        if(name==null)return false;
        String n=name.toLowerCase(Locale.ROOT).replace("-","").replace(" ","").replace("_","");
        return n.contains("frost")||n.contains("gp5")||n.contains("valeton");
    }
    static boolean pedal(String name){
        if(name==null)return false;
        String n=name.toLowerCase(Locale.ROOT).replace(" ","");
        return n.contains("chocolate")||n.contains("footctrl");
    }

    interface Sink { void press(int code); }

    // MidiManager supplies a MIDI byte stream, with the BLE timestamps removed.
    // Keep partial messages and running status across calls. Real-time bytes
    // may occur between the data bytes of an otherwise ordinary CC.
    static final class Stream {
        private final Sink sink;
        private int status,first=-1;
        Stream(Sink sink){this.sink=sink;}
        void reset(){status=0;first=-1;}
        void receive(byte[] data,int offset,int length){
            for(int i=offset;i<offset+length;i++){
                int value=data[i]&255;
                if(value>=0xf8)continue;
                if(value>=0x80){
                    status=value<0xf0?value:0;
                    first=-1;
                    continue;
                }
                int kind=status&240;
                if(kind==PC){
                    sink.press((status<<8)|value);
                }else if(kind==NOTE||kind==CC){
                    if(first<0)first=value;
                    else{
                        // Ignore Note On with velocity zero and the CC release.
                        if(value!=0)sink.press((status<<8)|first);
                        first=-1;
                    }
                }
            }
        }
    }
}
