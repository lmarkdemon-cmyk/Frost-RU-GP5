package ru.frost.remote;
import java.io.*;
import java.util.*;
import java.util.zip.*;

public class CabinetBankTest {
    static void check(boolean b){if(!b)throw new AssertionError();}
    static void rejects(byte[] bytes) throws Exception{
        try{new CabinetBank(new ByteArrayInputStream(bytes));throw new AssertionError("invalid bank accepted");}
        catch(IOException expected){}
    }
    public static void main(String[] args)throws Exception{
        byte[] bytes=new byte[9*1048];
        try(ZipFile zip=new ZipFile(args[0])){
            ZipEntry entry=zip.getEntry("assets/ir2.bin");check(entry!=null&&entry.getSize()==bytes.length);
            try(DataInputStream in=new DataInputStream(zip.getInputStream(entry))){in.readFully(bytes);}
        }
        CabinetBank bank=new CabinetBank(new ByteArrayInputStream(bytes));
        Set<Integer> seen=new HashSet<>();
        for(byte[] record:bank.records){
            check(record.length==1048&&RemoteWire.goodCRC(record,0));
            check(seen.add(R8.crc(record,16,1028)));
            float[] curve=CabinetBank.response(record);
            float max=-36,min=0;
            for(float db:curve){
                check(db>=-36&&db<=0);max=Math.max(max,db);min=Math.min(min,db);
            }
            check(max==0&&min< -3);
            R8.Entry[] entries=new R8.Entry[42];
            byte[] slot=new byte[26];slot[3]=2;slot[5]=1;
            for(int i=0;i<entries.length;i++)entries[i]=new R8.Entry(i+1,slot,5);
            check(CabinetBank.preferred(entries,record)==0);
            slot[5]=0;entries[2]=new R8.Entry(3,slot,5);
            check(CabinetBank.preferred(entries,record)==3);
            slot[4]=42;
            int[] start=RemoteWire.begin(slot,7);check(start[2]==2&&start[3]==42&&start[4]==0);
            ByteArrayOutputStream copy=new ByteArrayOutputStream();
            for(int offset=0;offset<record.length;){
                int[] block=RemoteWire.chunk(record,offset,7);
                check(block[1]==52&&block[2]==7&&block[3]+block[4]*256==offset);
                for(int j=5;j<block.length;j++)copy.write(block[j]);
                offset+=block.length-5;
            }
            check(Arrays.equals(record,copy.toByteArray()));
            slot[5]=1;System.arraycopy(record,1044,slot,6,4);System.arraycopy(record,0,slot,10,16);
            check(RemoteWire.matches(slot,record));entries[41]=new R8.Entry(42,slot,5);
            check(CabinetBank.preferred(entries,record)==42);
            check(entries[41].name.equals(R8.text(record,0)));
            System.out.println(entries[41].name+" OK");
        }
        rejects(Arrays.copyOf(bytes,9431));rejects(Arrays.copyOf(bytes,9433));
        byte[] invalid=bytes.clone();invalid[46]^=1;rejects(invalid);
        invalid=bytes.clone();R8.put(invalid,16,0x7fc00000);R8.put(invalid,1044,R8.crc(invalid,0,1044));rejects(invalid);
        invalid=bytes.clone();System.arraycopy(bytes,1048,invalid,0,1048);rejects(invalid);
        System.out.println("PASS 9 IRs: CRC, frequency response, slot selection, transfer, invalid records");
    }
}
