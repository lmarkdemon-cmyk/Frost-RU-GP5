package ru.frost.remote;

import java.util.Arrays;
import java.util.Locale;
import static ru.frost.remote.Wire.u;

/** Read-only monitor, also compatible with the 10-byte status of FX84.
 * A chain and a slot become visible together only after a matching status. */
final class PresetSync {
    static final int STATUS=28, CHAIN=24, SLOT=20;
    // The wire count includes the two deprecated but readable effects.
    static final int FX131_COUNT=133, FX134_COUNT=136;
    enum Action { UNSUPPORTED, NONE, REQUEST_LEGACY, RETRY, READ, PUBLISH }
    static final class Snapshot {
        final int n, selected, revision, refusals, reason;
        final boolean editable;
        int parameters;
        final int[] type, order, values=new int[10];
        final boolean[] enabled;
        private boolean complete;
        Snapshot(byte[] b,int pick) {
            if((b.length!=37&&b.length!=28)||b[0]!=126||b[1]!=CHAIN||b[2]!=1)
                throw new IllegalArgumentException("chain");
            n=(b.length-10)/3;
            selected=pick>=0&&pick<n?pick:0;
            type=new int[n];order=new int[n];enabled=new boolean[n];
            int mask=0;
            for(int i=0;i<n;i++){
                type[i]=u(b[3+i]);order[i]=u(b[3+n+i]);enabled[i]=b[3+2*n+i]!=0;
                if(order[i]>=n||(mask&(1<<order[i]))!=0||u(b[3+2*n+i])>1)throw new IllegalArgumentException("chain");
                mask|=1<<order[i];
            }
            int at=3+n*3;
            revision=Telemetry.word(b,at);editable=b[at+4]!=0;
            refusals=u(b[at+5]);reason=u(b[at+6]);
        }
        boolean attach(byte[] b){
            complete=(b.length==24||b.length==28)&&b[0]==126&&b[1]==SLOT&&b[2]==1&&u(b[3])==selected
                &&u(b[4])==type[selected]&&u(b[5])==(enabled[selected]?1:0)
                &&u(b[6])<n&&order[u(b[6])]==selected&&u(b[7])<=10&&b.length==(u(b[7])>8?28:24);
            if(complete){
                parameters=u(b[7]);Arrays.fill(values,0);
                for(int i=0;i<parameters;i++)values[i]=Wire.i16(b,8+2*i);
            }
            return complete;
        }
    }
    private boolean legacy, dirty;
    boolean legacy(){return legacy;}
    private static boolean extended(int size){return size==FX131_COUNT||size==FX134_COUNT;}
    boolean fx131(){return extended(count);}
    boolean fx134(){return count==FX134_COUNT;}
    // Existing files may still refer to hidden LOWPASS and BOOST slots.
    static boolean known(int id,int limit){return id==255||id>=0&&id<limit;}
    static boolean allowed(int id,int limit){
        return known(id,limit)&&(!extended(limit)||id!=38&&id!=57);
    }
    private int observed=-1,observedCount=-1;
    int preset=-1, count=84;
    String name="";
    Snapshot shown, pending;
    int[] request(){
        return legacy?new int[]{126,STATUS}:new int[]{126,STATUS,pending==null?1:2};
    }
    boolean busyRead(){return pending!=null;}
    void invalidate(){dirty=true;pending=null;}
    Action status(byte[] p){
        boolean verify=pending!=null;
        if(p==null||p.length<3||p[0]!=126||p[1]!=STATUS)return Action.RETRY;
        // Once FX87 has been verified, a delayed meter rejection cannot turn
        // off guarded edits for this connection.
        if(!legacy&&observedCount<0&&p.length==3&&p[2]==0){legacy=true;return Action.REQUEST_LEGACY;}
        if(p[2]!=1||p.length!=(legacy?10:verify?31:15))return Action.RETRY;
        int id=u(p[3]);
        if(id!=255&&id>=60)return Action.RETRY;
        if(p[5]!=0||p[9]!=1){
            dirty=true;
            return Action.RETRY;
        }
        int previous=observed;
        observed=id;
        int rev=legacy?0:Telemetry.word(p,10);
        int reported=legacy?84:u(p[14]);
        if((!legacy&&reported!=87&&!extended(reported))||(observedCount>=0&&reported!=observedCount))return Action.UNSUPPORTED;
        observedCount=reported;
        if(!verify){
            if(dirty||shown==null||id!=preset||(!legacy&&rev!=shown.revision))return Action.READ;
            // A transient editor lock may clear without a revision change. UINT32_MAX is permanent.
            if(!shown.editable&&(legacy||shown.revision!=-1))return Action.READ;
            return Action.NONE;
        }
        if(!pending.complete||(!legacy&&rev!=pending.revision)
            ||(legacy&&previous!=id))return Action.RETRY;
        if(!extended(reported)&&pending.parameters>8)return Action.UNSUPPORTED;
        for(int idInChain:pending.type)if(!known(idInChain,reported))return Action.UNSUPPORTED;
        name="";
        if(!legacy){
            int end=15;
            while(end<31&&u(p[end])>=32&&u(p[end])<127)end++;
            name=new String(p,15,end-15,java.nio.charset.StandardCharsets.US_ASCII).trim();
        }
        count=reported;
        preset=id;shown=pending;pending=null;dirty=false;
        return Action.PUBLISH;
    }
    String label(){
        if(preset<0)return "Цепочка";
        if(preset==255)return "Без пресета";
        String number=String.format(Locale.ROOT,"%02d",preset+1);
        return "Пресет "+number+(name.isEmpty()||name.equalsIgnoreCase("PRESET "+number)?"":"  ·  "+name);
    }
    int[] edit(int... data){
        if(legacy||shown==null)return data;
        int n=data.length;
        int[] out=Arrays.copyOf(data,n+5);
        out[n]=preset;
        for(int i=0;i<4;i++)out[n+1+i]=(shown.revision>>>(8*i))&255;
        return out;
    }
}
