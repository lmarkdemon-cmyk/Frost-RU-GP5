package ru.frost.remote;

import java.io.*;
import java.util.*;

/** Chocolate Plus record layout and Frost channel 16 gestures. See Frost/web/chocolate.js.
 * One draft contains A/B/C/D x (press, double, hold), then the shared B+C action.
 * -1 inherits the controller value. Zero explicitly removes an action. */
final class Chocolate {
    static final int RECORD=417, BASE=0x5d, GROUP=4*RECORD, BANK=80, USED=161, ADVANCED=3;
    static final int PAIR=12, INHERIT=-1;
    static int address(int group) {
        if(group<0 || group>=8) throw new IllegalArgumentException("Группа вне диапазона");
        return BASE+group*GROUP;
    }
    static int[] empty() {
        int[] draft=new int[13]; Arrays.fill(draft,INHERIT); return draft;
    }
    static int action(int kind,int a,int b,int c) {
        if(kind<0||kind>5||(a|b|c)<0||(a|b|c)>127)throw new IllegalArgumentException();
        return kind<<24|a<<16|b<<8|c;
    }
    static int cc(int n,int v){return action(1,n,v,0);}
    static int toggle(int n){return action(3,n,0,0);}
    static int preset(int n){return action(2,n-1,0,0);}
    static int kind(int x){return x>>>24;}
    static int a(int x){return (x>>>16)&255;}
    static int b(int x){return (x>>>8)&255;}
    static int c(int x){return x&255;}
    static boolean valid(int x){
        if(x==INHERIT||x==0)return true;
        if(((a(x)|b(x)|c(x))&128)!=0)return false;
        switch(kind(x)){
            case 1:return c(x)==0;
            case 2:return b(x)==0&&c(x)==0;
            case 3:return b(x)==0&&c(x)==0;
            case 4:return true;
            case 5:return (x&0xffffff)==0;
            default:return false;
        }
    }
    static String describe(int x){return describe(x,false);}
    static String describe(int x,boolean fx131){
        if(x==INHERIT)return "Без изменений";
        if(x==0)return "Нет действия";
        int k=kind(x),n=a(x),v=b(x);
        if(k==5)return "Группа CTL";
        if(fx131&&k==2&&n==100)return "Предыдущий пресет";
        if(fx131&&k==2&&n==101)return "Следующий пресет";
        if(k==2)return n<60?"Пресет "+(n+1):"PC "+n;
        if(k==4)return "CC "+n+" · "+v+" / "+c(x);
        if(k==1&&v==127){
            if(!fx131&&n==88)return "Предыдущий пресет";
            if(!fx131&&n==87)return "Следующий пресет";
            if(n==(fx131?104:85))return "Тап-темпо";
        }
        int lo=fx131?106:89,hi=fx131?107:118;
        if(k==1&&((n==lo&&v<64)||(n==hi&&v<8))){
            int from=n==lo?1:7,len=n==lo?6:3;
            StringBuilder on=new StringBuilder();
            for(int i=0;i<len;i++)if((v&(1<<i))!=0){if(on.length()>0)on.append(", ");on.append(from+i);}
            return "Сцена "+from+"–"+(from+len-1)+" · "+(v==0?"всё выкл.":on.toString());
        }
        if(k==3||v==127||v==0){
            String suffix=k==3?"":v==127?" · вкл.":" · выкл.";
            if(n==(fx131?105:86))return "Тюнер"+suffix;
            if(n==(fx131?0:90))return "Байпас"+suffix;
            int first=fx131?1:20;
            if(n>=first&&n<=first+8)return "Блок "+(n-first+1)+(k==3?" · вкл/выкл":suffix);
        }
        return "CC "+n+(k==3?" · вкл/выкл":" = "+v);
    }
    static int knob(int block,int param){return knob(block,param,false);}
    static int knob(int block,int param,boolean fx131){
        if(fx131)return 10*block+param-1;
        return (block<=6?32+8*(block-1):block==9?12:102+8*(block-7))+param-1;
    }
    private static void put(byte[] r,int offset,int n,int v){
        r[offset]=1;r[offset+1]=15;r[offset+2]=1;r[offset+3]=(byte)n;r[offset+4]=(byte)(v&127);
    }
    private static void encode(byte[] r,int pos,int i,int[] edits,boolean paired){
        Arrays.fill(r,pos,pos+USED,(byte)0);
        r[pos]=2;
        int p=pos+1;
        for(int j=0;j<12;j++,p+=5){
            int x=edits[i*3+j/4];
            put(r,p,16+j, x>>>(24-8*(j%4)));
        }
        if(i==1 && paired){
            int x=edits[PAIR];
            if(b(x)!=0){put(r,p,30,b(x));p+=5;}
            if(c(x)!=0){put(r,p,31,c(x));p+=5;}
            put(r,p,32+kind(x),a(x));p+=5;
        }
        put(r,p,paired&&(i==1||i==2)?38:28,i);
        put(r,pos+1+BANK,29,i);
    }
    private static int count(byte[] r,int pos){
        int n=0;while(n<16&&r[pos+5*n]!=0)n++;return n;
    }
    // Recognize only simple factory/quick assignments that can be shown accurately.
    private static int simple(byte[] r,int pos,int lenA,int lenB,boolean fx131){
        int p=pos+1;
        if(lenA!=1||r[p+1]!=0||r[p+3]<0||r[p+4]<0)return INHERIT;
        int mode=r[pos],type=r[p+2],n=r[p+3],v=r[p+4];
        if(mode==1&&lenB==1&&r[p+BANK+1]==0&&r[p+BANK+2]==type&&r[p+BANK+3]==n){
            int v2=r[p+BANK+4];
            if(v2<0)return INHERIT;
            if(type==1&&v2!=v){
                if(v==127&&v2==0&&(fx131?n==105||n<=9:n==86||n==90||n>=20&&n<=28))return toggle(n);
                return action(4,n,v,v2);
            }
            if(v2!=v)return INHERIT;
        }else if(mode!=0||lenB!=0)return INHERIT;
        if(type==0&&v==0)return preset(n+1);
        return type==1?cc(n,v):INHERIT;
    }
    static final class Layout {
        final byte[] raw;
        final int[] actions=empty();
        final boolean[] frost=new boolean[4];
        final boolean fx131;
        Layout(byte[] data){this(data,false);}
        Layout(byte[] data,boolean fx131){
            this.fx131=fx131;
            if(data.length!=GROUP)throw new IllegalArgumentException();
            raw=data.clone();
            boolean[] join=new boolean[4];
            actions[PAIR]=0;
            for(int i=0;i<4;i++){
                int pos=i*RECORD,base=pos+1,end=base+BANK,na=count(raw,base),nb=count(raw,end);
                int q=simple(raw,pos,na,nb,fx131);
                if(q!=-1){actions[3*i]=q;actions[3*i+1]=actions[3*i+2]=0;continue;}
                if(raw[pos]!=2||na<13||nb!=1||raw[end+3]!=29||raw[end+4]!=i)continue;
                int last=base+(na-1)*5;
                if((raw[last+3]!=28&&raw[last+3]!=38)||raw[last+4]!=i)continue;
                boolean recognized=true;
                for(int j=0;j<=na;j++){
                    int p=j==na?end:base+j*5;
                    if(raw[p]!=1||raw[p+1]!=15||raw[p+2]!=1||raw[p+4]<0||
                        (j<12&&raw[p+3]!=16+j))recognized=false;
                }
                if(!recognized)continue;
                int[] tmp=new int[3];
                for(int j=0;j<12;j++)tmp[j/4]=(tmp[j/4]<<8)|raw[base+5*j+4];
                for(int x:tmp)if(!valid(x))recognized=false;
                if(!recognized)continue;
                if(na>13){
                    if(i!=1||raw[last+3]!=38)continue;
                    int pb=0,pc=0,pk=raw[last-2]-32;
                    if(pk<1||pk>5)continue;
                    for(int p=base+60;p<last-5;p+=5){
                        if(raw[p+3]==30)pb=raw[p+4];
                        else if(raw[p+3]==31)pc=raw[p+4];
                        else recognized=false;
                    }
                    int pair=action(pk,raw[last-1],pb,pc);
                    if(!recognized||!valid(pair))continue;
                    actions[PAIR]=pair;
                }
                System.arraycopy(tmp,0,actions,i*3,3);
                join[i]=raw[last+3]==38;
                frost[i]=true;
            }
            // Don't silently treat proprietary pair definitions as simple assignments.
            for(int i=0;i<4;i++)if(join[i]!=((i==1||i==2)&&actions[PAIR]>0)){
                Arrays.fill(actions,3*i,3*i+3,INHERIT);frost[i]=false;
            }
        }
        int[] overlay(int[] draft){
            if(draft.length!=13)throw new IllegalArgumentException();
            int[] result=actions.clone();
            for(int j=0;j<13;j++){
                if(!valid(draft[j]))throw new IllegalArgumentException();
                if(draft[j]!=INHERIT)result[j]=draft[j];
            }
            return result;
        }
        byte[] build(int[] draft){
            int[] merged=overlay(draft);
            byte[] next=raw.clone();
            boolean pairChange=merged[PAIR]!=actions[PAIR];
            for(int i=0;i<4;i++){
                boolean edit=pairChange&&(i==1||i==2);
                for(int j=i*3;j<i*3+3;j++)
                    edit|=draft[j]!=INHERIT&&(!frost[i]||merged[j]!=actions[j]);
                if(!edit)continue;
                for(int j=i*3;j<i*3+3;j++)if(merged[j]==INHERIT)merged[j]=0;
                if(merged[3*i]==cc(fx131?104:85,127)&&merged[3*i+1]!=0)
                    throw new IllegalArgumentException("Для тап-темпо убери двойное нажатие на кнопке "+"ABCD".charAt(i)+".");
                encode(next,i*RECORD,i,merged,merged[PAIR]>0);
            }
            return next;
        }
    }
}
