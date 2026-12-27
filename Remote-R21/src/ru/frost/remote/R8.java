package ru.frost.remote;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.CRC32;
import static ru.frost.remote.Wire.u;

/** Strict wire and flash formats for FX87, FX131 and FX134. Preset IDs are zero-based. */
final class R8 {
    static int word(byte[] v,int i){return Telemetry.word(v,i);}
    static int pair(byte[] v,int i){return u(v[i])|(u(v[i+1])<<8);}
    static void put(byte[] b,int off,int value){for(int k=0;k<4;k++)b[off+k]=(byte)(value>>>(8*k));}
    static void require(boolean cond){if(!cond)throw new IllegalArgumentException("Данные не прошли проверку.");}
    static int[] cat(int[] a,int... b){
        int[] q=Arrays.copyOf(a,a.length+b.length);
        for(int i=0;i<b.length;i++)q[a.length+i]=b[i]&255;
        return q;
    }
    static int[] join(int[] a,byte[] b){int[] q=Arrays.copyOf(a,a.length+b.length);for(int j=0;j<b.length;j++)q[a.length+j]=u(b[j]);return q;}
    static int[] append(int[] a,int w){return cat(a,w,w>>>8,w>>>16,w>>>24);}
    static int hash(byte[] data){int h=0x811c9dc5;for(byte v:data)h=(h^u(v))*16777619;return h;}
    static int crc(byte[] data,int start,int len){CRC32 c=new CRC32();c.update(data,start,len);return (int)c.getValue();}
    static String text(byte[] b,int start){
        int n=0;while(n<16&&b[start+n]!=0)n++;
        return new String(b,start,n,StandardCharsets.US_ASCII).trim();
    }
    static byte[] name(String s){
        if(!s.matches("[ -~]{1,16}")||s.trim().isEmpty())throw new IllegalArgumentException("Имя на GP-5 — 1–16 символов латиницей.");
        return s.getBytes(StandardCharsets.US_ASCII);
    }
    static String num(int i){return String.format(Locale.ROOT,"%02d",i);}
    static final class State {
        int id,rev,ctl,epoch,ref;final boolean fx131;boolean changed,bypass,ready,override;
        final int[] cab=new int[9];
        State(byte[] v){
            require(v.length==29&&v[0]==126&&v[1]==54&&v[2]==1&&(v[3]==8||v[3]==9));fx131=v[3]==9;
            id=u(v[4]);rev=word(v,5);ctl=pair(v,9);changed=v[11]!=0;bypass=v[12]!=0;
            for(int k=0;k<9;k++)cab[k]=u(v[13+k]);
            epoch=word(v,22);ready=v[26]!=0;ref=u(v[27])+425;override=v[28]!=0;
            require((id<60||id==255)&&ctl<512&&ref<=450);
        }
        int[] op(int operation,int... args){return cat(cat(append(new int[]{126,55,id},rev),operation),args);}
        boolean matches(PresetSync sync){return sync!=null&&sync.fx131()==fx131&&sync.shown!=null&&sync.preset==id&&sync.shown.revision==rev;}
    }
    static final class Entry {
        final int id;final boolean used;final int crc;final String name;
        Entry(int i,byte[] b,int p){id=i;used=b[p]!=0;crc=word(b,p+1);name=text(b,p+5);}
        int[] add(int[] q){return append(cat(q,id,used?1:0),crc);}
        String title(){return num(id+1)+"   "+(used?name:"Свободно");}
    }
    static final class Storage {
        final int version,amp,ir,global,groups,presetBytes,effectCount;
        Storage(int version){this(version,version==4?PresetSync.FX131_COUNT:87);}
        private Storage(int version,int effectCount){
            require(version==3&&effectCount==87||version==4&&(effectCount==PresetSync.FX131_COUNT||effectCount==PresetSync.FX134_COUNT));
            this.effectCount=effectCount;
            this.version=version;
            amp=version==4?7:6;ir=amp+7;global=ir+14;groups=global+1;
            presetBytes=version==4?436:364;
        }
        int size(int id){
            require(id>=0&&id<groups);
            return id<amp?(version==4?3924:4004):id<ir?4000:id<global?3144:4032;
        }
        int record(int id){return id<amp?presetBytes:id<ir?400:id<global?1048:4032;}
        int bank(int kind,int slot){
            require((kind==1||kind==2)&&slot>0&&slot<=(kind==1?63:42));
            return kind==1?amp+slot/10:ir+(slot-1)/3;
        }
        String tag(int g){return g<amp?"pst":g<ir?"amp":g<global?"ir":"glb";}
        int index(int g){return g<amp?g:g<ir?g-amp:g<global?g-ir:0;}
        int group(String tag,int index){
            int g=(tag.equals("pst")?0:tag.equals("amp")?amp:tag.equals("ir")?ir:global)+index;
            require(g>=0&&g<groups&&tag(g).equals(tag)&&index(g)==index);return g;
        }
        void validate(int g,byte[] data){
            require(data.length==size(g));
            if(g==global){
                require(word(data,0)==0x14746&&word(data,60)==crc(data,0,60)&&u(data[13])<2);
                if(version==4)require(u(data[27])<=2&&u(data[28])<=2&&u(data[29])<=1&&u(data[30])<=60&&u(data[31])<=2&&u(data[32])<2);
                SetSongs.read(data);return;
            }
            int n=record(g),stride=version==4?44:36,markers=version==4?0x09035046:0x09025046;
            for(int off=0;off<data.length;off+=n){
                if(zero(data,off,off+n))continue;
                require(crc(data,off,n-4)==word(data,off+n-4));
                if(g<amp){
                    require(word(data,off)==markers&&u(data[off+20])<=9&&pair(data,off+30)<512);
                    for(int i=off+4;i<off+20;i++)require(data[i]==0||data[i]>=32&&data[i]<=126);
                    int mask=0;
                    for(int i=0;i<9;i++){
                        int pos=u(data[off+21+i]);require(pos<9);mask|=1<<pos;
                        int j=off+32+stride*i;
                        require(PresetSync.known(u(data[j]),effectCount)&&u(data[j+1])<=1&&u(data[j+3])<=(version==4?10:8));
                        // Unused words and bypass-policy high bits may encode R21's CP1 groups.
                        // Validate only the declared floats, leaving all other bytes untouched.
                        for(int z=0;z<u(data[j+3]);z++)require((word(data,j+4+4*z)&0x7f800000)!=0x7f800000);
                    }
                    require(mask==511);for(int j=n-8;j<n-4;j+=2)require(pair(data,off+j)==65535||pair(data,off+j)<42);
                }else if(g<ir)require(RemoteWire.modelUsable(Arrays.copyOfRange(data,off,off+n)));
                else require(word(data,off+16)>0&&word(data,off+16)<0x7f800000);
            }
        }
    }
    // Storage 4 + protocol 9 can mean either FX131 or FX134. The live catalog
    // determines whether effects 133..135 may be sent to this controller.
    static final Storage V3=new Storage(3),V4=new Storage(4),V4_FX134=new Storage(4,PresetSync.FX134_COUNT);
    static int offset(int kind,int slot){return kind==1?(slot%10)*400:((slot-1)%3)*1048;}
    static int recordSize(int kind){return kind==1?400:1048;}
    static boolean zero(byte[] b,int start,int end){for(int i=start;i<end;i++)if(b[i]!=0)return false;return true;}
    static void validate(int id,byte[] data){V3.validate(id,data);}
    static final class Block {
        final Storage storage; final int id; final byte[] data; int key,offset; boolean exists;
        Block(int id){this(id,V3);}
        Block(int id,Storage storage){this.id=id;this.storage=storage;data=new byte[storage.size(id)];}
        int[] ask(){return new int[]{126,58,id,offset&255,offset>>>8};}
        boolean accept(byte[] v){
            require(v.length>=11&&v[0]==126&&v[1]==58&&v[2]==1&&u(v[3])==id&&pair(v,9)==offset&&u(v[4])<=1);
            if(offset==0){exists=v[4]==1;key=word(v,5);}
            if(key!=word(v,5)||exists!=(v[4]==1))throw new IllegalArgumentException("Память изменилась во время чтения.");
            if(!exists){require(v.length==11);return true;}
            int n=Math.min(64,data.length-offset);require(v.length==11+n);
            System.arraycopy(v,11,data,offset,n);offset+=n;
            return offset==data.length;
        }
        int[] begin(int token,byte[] bytes){
            require(token>0&&token<=255&&(offset==0||offset==data.length));
            storage.validate(id,bytes);
            return append(append(new int[]{126,59,id,token,exists?1:0},key),hash(bytes));
        }
    }
    static final class Song {
        String name; final ArrayList<String> parts=new ArrayList<>();final ArrayList<Integer> presets=new ArrayList<>();
        Song(String name){this.name=name;}
        void add(String label,int slot){require(parts.size()<16&&slot>=0&&slot<60);parts.add(label);presets.add(slot);}
        void remove(int idx){parts.remove(idx);presets.remove(idx);}
    }
    static final class SetSongs {
        String title="LIVE";ArrayList<Song> songs=new ArrayList<>(),order=new ArrayList<>();
        static String label(byte[] b,int at){for(int i=at;i<at+16;i++)require(b[i]==0||b[i]>=32&&b[i]<=126);return text(b,at);}
        static SetSongs read(byte[] data){
            SetSongs s=new SetSongs();
            if(zero(data,64,4032))return s;
            require(word(data,64)==0x54455346&&data[68]==1&&crc(data,64,3964)==word(data,4028));
            int n=u(data[69]),m=u(data[70]),off=160;require(n<=64&&m<=64);s.title=label(data,72);
            Song[] map=new Song[64];
            for(int i=0;i<n;i++){
                require(off+18<=4028);int id=u(data[off]),count=u(data[off+1]);
                require(id<64&&map[id]==null&&count>=1&&count<=16&&off+18+count*17<=4028);
                Song z=map[id]=new Song(label(data,off+2));s.songs.add(z);off+=18;
                for(int j=0;j<count;j++,off+=17)z.add(label(data,off),u(data[off+16]));
            }
            for(int j=0;j<m;j++){int id=u(data[96+j]);require(id<64&&map[id]!=null);s.order.add(map[id]);}
            return s;
        }
        static void label(byte[] data,int at,String s){if(!s.isEmpty()){byte[] v=name(s);System.arraycopy(v,0,data,at,v.length);}}
        byte[] build(byte[] original){
            byte[] data=original.clone();Arrays.fill(data,64,data.length,(byte)0);
            require(songs.size()<=64&&order.size()<=64);
            put(data,64,0x54455346);data[68]=1;data[69]=(byte)songs.size();data[70]=(byte)order.size();
            label(data,72,title);
            for(int i=0;i<order.size();i++){int j=songs.indexOf(order.get(i));require(j>=0);data[96+i]=(byte)j;}
            int pos=160;
            for(int i=0;i<songs.size();i++){
                Song s=songs.get(i);int count=s.parts.size();require(count>0&&count<=16);
                if(pos+18+count*17>4028)throw new IllegalArgumentException("Сет-лист не помещается в память. Удали часть или песню.");
                data[pos]=(byte)i;data[pos+1]=(byte)count;label(data,pos+2,s.name);pos+=18;
                for(int j=0;j<count;j++,pos+=17){label(data,pos,s.parts.get(j));data[pos+16]=s.presets.get(j).byteValue();}
            }
            put(data,4028,crc(data,64,3964));return data;
        }
    }
}
