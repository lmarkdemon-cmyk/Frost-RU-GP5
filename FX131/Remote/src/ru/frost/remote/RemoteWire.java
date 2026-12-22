package ru.frost.remote;

import java.util.zip.CRC32;
import java.util.Arrays;
import static ru.frost.remote.Wire.u;

final class RemoteWire {
    static final int[] limitsV2={40,100,2,1,1,24,24,24,10,3,2,2,10,4,25,1,1,2,1,1,1,1,1};
    static final int[] limits={40,100,1,1,1,24,24,24,10,3,2,1,10,4,25,1,1,2,1,1};
    static boolean goodCRC(byte[] a,int from){
        if(a==null||a.length<from+4)return false;
        CRC32 crc=new CRC32();crc.update(a,from,a.length-from-4);long c=crc.getValue();
        for(int i=0;i<4;i++)if(u(a[a.length-4+i])!=((c>>>(8*i))&255))return false;
        return true;
    }
    // Match the 0.2.1 FCM DSP checks before offering a slot write.
    static boolean modelUsable(byte[] a){
        if(a==null||a.length!=400||!goodCRC(a,0))return false;
        java.nio.ByteBuffer b=java.nio.ByteBuffer.wrap(a).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        for(int i=28;i<396;i+=4)if(Float.isNaN(b.getFloat(i))||Float.isInfinite(b.getFloat(i)))return false;
        for(int c=0;c<3;c++){
            int count=b.getInt(16+c*4);
            if(count<0||count>4)return false;
            for(int i=0;i<count;i++){
                int q=28+80*c+20*i;
                float a1=b.getFloat(q+12),a2=b.getFloat(q+16);
                if(!(a2<1&&a2>-1&&Math.abs(a1)<1+a2))return false;
            }
        }
        for(int i=272;i<304;i+=4)if(b.getFloat(i)<0)return false;
        float env=b.getFloat(304);return env>=0&&env<=1;
    }
    static int[] settings(byte[] a){
        if(a.length<4||!goodCRC(a,4))return null;
        int[] bounds=a[3]==2?limitsV2:limits;
        if((a[3]!=1&&a[3]!=2)||a.length!=bounds.length+8)return null;
        int[] values=new int[bounds.length];
        for(int i=0;i<bounds.length;i++)if((values[i]=u(a[4+i]))>bounds[i])return null;
        return values;
    }
    static int[] save(byte[] original,int[] v){
        if(original.length!=v.length+8||settings(original)==null)throw new IllegalArgumentException();
        int[] q=new int[6+v.length];q[0]=126;q[1]=49;
        for(int i=0;i<4;i++)q[i+2]=u(original[4+v.length+i]);
        System.arraycopy(v,0,q,6,v.length);return q;
    }
    static int[] begin(byte[] slot,int token){
        int[] q={126,51,0,0,0,0,0,0,0,token};
        for(int i=0;i<7;i++)q[2+i]=u(slot[3+i]);return q;
    }
    static int[] chunk(byte[] record,int off,int token){
        int[] q=new int[5+Math.min(32,record.length-off)];q[0]=126;q[1]=52;q[2]=token;q[3]=off&255;q[4]=off>>8;
        for(int i=5;i<q.length;i++)q[i]=u(record[off+i-5]);return q;
    }
    static boolean matches(byte[] slot,byte[] record){
        return slot.length==26&&slot[5]==1&&Arrays.equals(Arrays.copyOfRange(slot,6,10),Arrays.copyOfRange(record,record.length-4,record.length));
    }
}
