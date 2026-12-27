package ru.frost.remote;
import java.util.*;
import java.io.ByteArrayOutputStream;

final class Wire {
    static int u(byte b){return b&255;}
    static int i16(byte[] b,int i){return (short)(u(b[i])|b[i+1]<<8);}
    static int crc(byte[] b){
        int c=0;
        for(int i=1;i<b.length;i++){
            c^=u(b[i]);
            for(int j=0;j<8;j++)c=((c<<1)^((c&128)!=0?7:0))&255;
        }
        return c;
    }
    static byte[] frame(int... payload){
        byte[] b=new byte[4+payload.length];
        b[1]=1;b[3]=(byte)payload.length;
        for(int i=0;i<payload.length;i++)b[i+4]=(byte)payload[i];
        b[0]=(byte)crc(b);
        byte[] x=new byte[b.length*2+2];x[0]=(byte)240;x[x.length-1]=(byte)247;
        for(int i=0;i<b.length;i++){x[i*2+1]=(byte)(u(b[i])>>4);x[i*2+2]=(byte)(b[i]&15);}
        return x;
    }
    static List<byte[]> packets(int ms,int... payload){
        int h=128|((ms>>7)&63),ts=128|(ms&127);
        List<byte[]> result=new ArrayList<>();
        ByteArrayOutputStream a=new ByteArrayOutputStream();
        a.write(h);
        for(byte b:frame(payload)){
            boolean status=b<0;
            if(a.size()+(status?2:1)>20){result.add(a.toByteArray());a.reset();a.write(h);}
            if(status)a.write(ts);
            a.write(b);
        }
        result.add(a.toByteArray());
        return result;
    }
    private final byte[] buf=new byte[520];
    private int n=-1;
    void reset(){n=-1;}
    byte[] accept(byte[] packet){
        if(packet.length<2||(packet[0]&0xc0)!=0x80)return null;
        boolean timestamp=false;
        for(int i=1;i<packet.length;i++){
            int b=u(packet[i]);
            if(b>=128&&!timestamp){timestamp=true;continue;}
            timestamp=false;
            if(b==240){n=0;continue;}
            if(n<0)continue;
            if(b==247){
                int len=n;n=-1;
                if(len<12||(len&1)!=0)return null;
                byte[] body=new byte[len/2];
                for(int j=0;j<body.length;j++)body[j]=(byte)((buf[j*2]<<4)|buf[j*2+1]);
                if(body.length!=4+u(body[3])||crc(body)!=u(body[0])||body[4]!=126)return null;
                return Arrays.copyOfRange(body,4,body.length);
            }
            if(b>15||n>=buf.length){n=-1;continue;}
            buf[n++]=(byte)b;
        }
        return null;
    }
}
