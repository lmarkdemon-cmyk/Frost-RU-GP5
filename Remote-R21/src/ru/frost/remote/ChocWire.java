package ru.frost.remote;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import static ru.frost.remote.Chocolate.*;

/** FootCtrlPlus USB MIDI. One outstanding request. Reads are retryable, writes never retried. */
final class ChocWire {
    interface Port { byte[] exchange(byte[] frame,int timeoutMs) throws IOException; }
    interface Save { void persist(Snapshot original) throws IOException; }
    final Port port;
    ChocWire(Port p){port=p;}
    static final class Frames {
        private final ByteArrayOutputStream bytes=new ByteArrayOutputStream(520);
        private boolean receiving;
        // Android delivers short messages, fragmented SysEx and MIDI clocks on one stream.
        byte[] feed(int v){
            v&=255;
            if(v>=248)return null;
            if(v==240){bytes.reset();receiving=true;}
            else if(!receiving)return null;
            else if(v==247){
                receiving=false;bytes.write(v);
                byte[] packet=bytes.toByteArray();
                return packet.length>4&&packet[1]==0&&packet[2]==50?packet:null;
            }else if(v>=128||bytes.size()>2048){receiving=false;return null;}
            bytes.write(v);return null;
        }
    }
    static void le(byte[] b,int at,int v,int n){
        for(int i=0;i<n;i++)b[at+i]=(byte)(v>>>(8*i));
    }
    static byte[] frame(int cmd,byte[] data){
        byte[] raw=new byte[5+data.length];
        raw[0]=(byte)cmd;le(raw,1,data.length,3);
        System.arraycopy(data,0,raw,4,data.length);
        int crc=255;for(byte v:data)crc-=v;
        raw[raw.length-1]=(byte)crc;
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        out.write(240);out.write(0);out.write(50);
        int acc=1,bits=2;
        for(byte v:raw){
            acc|=(v&255)<<bits;bits+=8;
            while(bits>=7){out.write(acc&127);acc>>>=7;bits-=7;}
        }
        if(bits>0)out.write(acc);
        out.write(247);return out.toByteArray();
    }
    static byte[] decode(byte[] packet,int command)throws IOException{
        if(packet==null)throw new IOException("Нет ответа по USB. Проверь режим U и кабель OTG.");
        if(packet.length<10||packet.length>2048||packet[0]!=(byte)240||packet[1]!=0||packet[2]!=50||
           packet[packet.length-1]!=(byte)247||(packet[3]&3)!=1)throw new IOException("Неверный заголовок MIDI.");
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        int acc=packet[3]>>>2,bits=5;
        for(int i=4;i<packet.length-1;i++){
            if(packet[i]<0)throw new IOException("Неверный байт MIDI.");
            acc|=packet[i]<<bits;bits+=7;
            if(bits>=8){out.write(acc&255);acc>>>=8;bits-=8;}
        }
        byte[] raw=out.toByteArray();
        if(raw.length<5||(raw[0]&255)!=command)throw new IOException("Неожиданный ответ MIDI.");
        byte[] data=Arrays.copyOfRange(raw,4,raw.length-1);
        // Re-encode to check advertised length, payload checksum and zero padding.
        if(!Arrays.equals(packet,frame(command,data)))throw new IOException("Повреждённый пакет MIDI.");
        return data;
    }
    private static byte[] header(int at,int n){
        byte[] h=new byte[8];h[0]=4;le(h,1,at,4);le(h,5,n,3);return h;
    }
    private byte[] read(int address,int len)throws IOException{
        byte[] h=header(address,len);
        for(int i=0;i<2;i++){
            byte[] response=port.exchange(frame(0x23,h),1800);
            if(response==null&&i==0)continue;
            byte[] raw=decode(response,0x23);
            if(raw.length!=8+len||!Arrays.equals(h,Arrays.copyOf(raw,8)))
                throw new IOException("Адрес или размер ответа не совпал. Прочитай группу заново.");
            return Arrays.copyOfRange(raw,8,raw.length);
        }
        throw new IOException("Контроллер не отвечает.");
    }
    private void write(int at,byte[] values)throws IOException{
        byte[] data=Arrays.copyOf(header(at,values.length),8+values.length);
        System.arraycopy(values,0,data,8,values.length);
        byte[] ack=decode(port.exchange(frame(0x22,data),3500),0);
        if(ack.length!=1||ack[0]!=0)throw new IOException("Контроллер не подтвердил запись.");
        if(!Arrays.equals(read(at,values.length),values))throw new IOException("Данные после записи отличаются.");
    }
    static final class Snapshot {
        final String id;
        final int group,mode;
        final byte[] bytes;
        Snapshot(String name,int g,int m,byte[] data)throws IOException{
            if(!name.matches("FootCtrlPlus([_ -][a-zA-Z0-9. -]{1,40})?"))
                throw new IOException("Устройство не подтвердило модель FootCtrlPlus.");
            if(data.length!=GROUP||g<0||g>7||m<0||m>255)throw new IOException("Неверный формат группы.");
            id=name;group=g;mode=m;bytes=data.clone();
        }
        boolean matches(Snapshot other){
            return group==other.group&&mode==other.mode&&id.equals(other.id)&&Arrays.equals(bytes,other.bytes);
        }
        Snapshot edit(int[] draft)throws IOException{return edit(draft,false);}
        Snapshot edit(int[] draft,boolean fx131)throws IOException{
            return new Snapshot(id,group,ADVANCED,new Layout(bytes,fx131).build(draft));
        }
        String changes(Snapshot next){
            StringBuilder s=new StringBuilder();
            for(int i=0;i<4;i++)if(!Arrays.equals(record(i),next.record(i))){
                if(s.length()>0)s.append(", ");
                s.append("ABCD".charAt(i));
            }
            return s.toString();
        }
        private byte[] record(int i){return Arrays.copyOfRange(bytes,i*RECORD,(i+1)*RECORD);}
        private static byte[] digest(byte[] data)throws IOException{
            try{return MessageDigest.getInstance("SHA-256").digest(data);}
            catch(Exception e){throw new IOException(e);}
        }
        byte[] pack()throws IOException{
            ByteArrayOutputStream b=new ByteArrayOutputStream();
            DataOutputStream d=new DataOutputStream(b);
            d.writeUTF(id);d.writeByte(group);d.writeByte(mode);d.write(bytes);d.write(digest(b.toByteArray()));
            return b.toByteArray();
        }
        static Snapshot unpack(byte[] blob)throws IOException{
            if(blob.length<GROUP+36||blob.length>GROUP+128)throw new IOException("Неизвестная копия.");
            DataInputStream in=new DataInputStream(new ByteArrayInputStream(blob));
            String id=in.readUTF();int g=in.readUnsignedByte(),m=in.readUnsignedByte();
            byte[] raw=new byte[GROUP];in.readFully(raw);
            Snapshot s=new Snapshot(id,g,m,raw);
            if(!MessageDigest.isEqual(s.pack(),blob))throw new IOException("Копия повреждена.");
            return s;
        }
        Snapshot restoreOn(Snapshot current)throws IOException{
            if(!current.id.equals(id)||current.group!=group)
                throw new IOException("Копия от другой группы или версии Chocolate.");
            byte[] target=current.bytes.clone();
            for(int i=0;i<4;i++)System.arraycopy(bytes,i*RECORD,target,i*RECORD,USED);
            return new Snapshot(id,group,mode,target);
        }
    }
    Snapshot fetch(int group)throws IOException{
        int base=address(group);
        byte[] name=decode(port.exchange(frame(17,new byte[0]),2000),17);
        int end=0;while(end<name.length&&name[end]!=0)end++;
        String id=new String(name,0,end,StandardCharsets.US_ASCII);
        if(!id.startsWith("FootCtrlPlus"))throw new IOException("Нужен M-VAVE Chocolate Plus в режиме U.");
        int mode=read(0,1)[0]&255;
        byte[] data=new byte[GROUP];
        for(int i=0;i<4;i++)System.arraycopy(read(base+i*RECORD,RECORD),0,data,i*RECORD,RECORD);
        return new Snapshot(id,group,mode,data);
    }
    Snapshot apply(Snapshot old,Snapshot wanted,Save save)throws IOException{
        if(!old.id.equals(wanted.id)||wanted.group!=old.group)throw new IOException("Другая группа или модель.");
        for(int j=0;j<GROUP;j++)if(j%RECORD>=USED&&old.bytes[j]!=wanted.bytes[j])
            throw new IOException("Неизвестные данные кнопки изменены.");
        if(!old.matches(fetch(old.group)))throw new IOException("Настройки изменились. Ещё раз прочитай USB.");
        if(old.matches(wanted))return old;
        save.persist(old);
        int base=address(old.group);
        for(int i=0;i<4;i++){
            byte[] target=wanted.record(i);
            if(!Arrays.equals(old.record(i),target))write(base+i*RECORD,target);
        }
        if(old.mode!=wanted.mode)write(0,new byte[]{(byte)wanted.mode});
        Snapshot checked=fetch(old.group);
        if(!wanted.matches(checked))throw new IOException("Не удалось подтвердить всю группу.");
        return checked;
    }
}
