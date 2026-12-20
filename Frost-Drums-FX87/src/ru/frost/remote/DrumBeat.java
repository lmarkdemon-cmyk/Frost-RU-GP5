package ru.frost.remote;

/** Main thread edits a draft. The audio thread only sees published copies. */
final class DrumBeat {
    static final int COUNT=8, STEPS=16;
    static final String[] METERS={"4/4","3/4","6/8","12/8","7/8"};
    static final int[] LENGTH={16,12,12,24,14};
    static final String[] SECTIONS={"Круг","Вступление","Куплет","Припев","Соло","Финал"};
    int meter,fill,human,guitarLevel=48,synthLevel=36;
    boolean guitar,synth,acoustic,minor=true;
    int[] form={};
    int steps(){return LENGTH[meter];}
    boolean band(){return bass||keys||guitar||synth;}
    boolean songMode(){return form.length!=0;}
    // Each section stores role, offset in the chord progression and bar count.
    static int part(int role,int offset,int count){return role*10000+offset*100+count;}
    static int role(int part){return part/10000;}
    static int offset(int part){return (part/100)%100;}
    static int size(int part){return part%100;}
    int partAt(int bar){
        for(int i=0;i<form.length;i++){
            if(bar<size(form[i]))return i;
            bar-=size(form[i]);
        }
        return -1;
    }
    int sectionAt(int bar){int i=partAt(bar);return i<0?0:role(form[i]);}
    int chordIndex(int bar){
        if(finalBar(bar))return 0;
        for(int p:form){
            if(bar<size(p))return (bar+offset(p))%chords.length;
            bar-=size(p);
        }
        return Math.max(0,bar)%chords.length;
    }
    int chordAt(int bar){return chords[chordIndex(bar)];}
    boolean finalBar(int bar){return form.length>0&&role(form[form.length-1])==5&&bar==bars()-1;}
    int frames(int hz){return (int)Math.round(15.0*hz*steps()*bars()/bpm);}
    final int[] hit=new int[COUNT], accent=new int[COUNT];
    int bpm, swing, volume, muted;
    int key=9,groove=0;
    boolean bass,keys;
    int[] chords={12,8,3,10};
    int drumLevel=85,bassLevel=76,keyLevel=54;
    int bars(){
        int n=0;for(int p:form)n+=size(p);if(n>0)return n;
        int period=band()?chords.length:1;
        n=period;while(fill>0&&n%fill!=0)n+=period;
        return n;
    }
    String name;

    DrumBeat(DrumStyles style,int level){
        name=style.name; bpm=style.bpm; swing=style.swing; volume=level;meter=style.meter;
        System.arraycopy(style.normal,0,hit,0,COUNT);
        System.arraycopy(style.accent,0,accent,0,COUNT);
    }
    DrumBeat(DrumBeat from){
        name=from.name; bpm=from.bpm; swing=from.swing; volume=from.volume; muted=from.muted;
        meter=from.meter;fill=from.fill;human=from.human;acoustic=from.acoustic;minor=from.minor;
        guitar=from.guitar;synth=from.synth;guitarLevel=from.guitarLevel;synthLevel=from.synthLevel;
        form=from.form.clone();
        key=from.key;groove=from.groove;chords=from.chords.clone();bass=from.bass;keys=from.keys;
        drumLevel=from.drumLevel;bassLevel=from.bassLevel;keyLevel=from.keyLevel;
        System.arraycopy(from.hit,0,hit,0,COUNT);
        System.arraycopy(from.accent,0,accent,0,COUNT);
    }
    void toggle(int row,int col,boolean strong){
        int mask=1<<col;
        if(strong){
            hit[row]|=mask;
            accent[row]^=mask;
        }else{
            hit[row]^=mask;
            accent[row]&=~mask;
        }
        if((row==2||row==3)&&(hit[row]&mask)!=0){
            hit[5-row]&=~mask;
            accent[5-row]&=~mask;
        }
    }
    void clear(){
        name="Мой ритм"; muted=0;bass=keys=guitar=synth=false;fill=0;human=0;form=new int[0];
        for(int r=0;r<COUNT;r++)hit[r]=accent[r]=0;
    }
    boolean sameMusic(DrumBeat b){
        return b!=null&&bpm==b.bpm&&swing==b.swing&&muted==b.muted&&
            meter==b.meter&&fill==b.fill&&human==b.human&&acoustic==b.acoustic&&minor==b.minor&&
            guitar==b.guitar&&synth==b.synth&&guitarLevel==b.guitarLevel&&synthLevel==b.synthLevel&&
            java.util.Arrays.equals(form,b.form)&&
            key==b.key&&groove==b.groove&&bass==b.bass&&keys==b.keys&&
            drumLevel==b.drumLevel&&bassLevel==b.bassLevel&&keyLevel==b.keyLevel&&
            java.util.Arrays.equals(chords,b.chords)&&
            java.util.Arrays.equals(hit,b.hit)&&java.util.Arrays.equals(accent,b.accent);
    }
    String encode(){
        StringBuilder b=new StringBuilder("3;");
        b.append(bpm).append(';').append(swing).append(';').append(volume).append(';').append(muted);
        for(int i=0;i<COUNT;i++)b.append(';').append(hit[i]).append(';').append(accent[i]);
        b.append(';').append(key).append(';').append(groove).append(';').append((bass?1:0)+(keys?2:0));
        b.append(';').append(drumLevel).append(';').append(bassLevel).append(';').append(keyLevel).append(';');
        for(int i=0;i<chords.length;i++){if(i>0)b.append(',');b.append(chords[i]);}
        b.append(';').append(meter).append(',').append(fill).append(',').append(human).append(',')
            .append((guitar?1:0)+(synth?2:0)+(acoustic?4:0)+(minor?8:0))
            .append(',').append(guitarLevel).append(',').append(synthLevel).append(';');
        for(int i=0;i<form.length;i++){if(i>0)b.append(',');b.append(form[i]);}
        return b.append(';').append(name).toString();
    }
    private static int read(String s,int min,int max){
        int n=Integer.parseInt(s);
        if(n<min||n>max)throw new IllegalArgumentException();
        return n;
    }
    static DrumBeat decode(String text){
        if(text==null||text.length()>640)return null;
        try{
            boolean old=text.startsWith("2;");
            int last=old?28:30;
            String[] a=text.split(";",last+1);
            if(a.length!=last+1||(!old&&!a[0].equals("3"))||a[last].trim().isEmpty()||a[last].length()>40)return null;
            DrumBeat b=new DrumBeat(DrumStyles.ALL[0],read(a[3],0,100));
            if(!old){
                String[] x=a[28].split(",",-1);if(x.length!=6)return null;
                b.meter=read(x[0],0,4);b.fill=read(x[1],0,8);b.human=read(x[2],0,100);
                if(b.fill!=0&&b.fill!=4&&b.fill!=8)return null;
                int f=read(x[3],0,15);
                b.guitar=(f&1)!=0;b.synth=(f&2)!=0;b.acoustic=(f&4)!=0;b.minor=(f&8)!=0;
                b.guitarLevel=read(x[4],0,100);b.synthLevel=read(x[5],0,100);
                if(!a[29].isEmpty()){
                    String[] list=a[29].split(",",-1);if(list.length>32)return null;
                    b.form=new int[list.length];
                    for(int i=0;i<list.length;i++){
                        int p=read(list[i],10001,51164);
                        if(offset(p)>11||size(p)<1||size(p)>64)return null;
                        b.form[i]=p;
                    }
                    if(b.bars()>512)return null;
                }
            }
            b.bpm=read(a[1],40,240);b.swing=read(a[2],50,70);b.muted=read(a[4],0,255);
            for(int r=0;r<COUNT;r++){
                b.hit[r]=read(a[5+r*2],0,(1<<b.steps())-1);
                b.accent[r]=read(a[6+r*2],0,(1<<b.steps())-1);
                if((b.accent[r]&~b.hit[r])!=0)return null;
            }
            if((b.hit[2]&b.hit[3])!=0)return null;
            b.key=read(a[21],0,11);b.groove=read(a[22],0,7);int parts=read(a[23],0,3);
            b.bass=(parts&1)!=0;b.keys=(parts&2)!=0;
            b.drumLevel=read(a[24],0,100);b.bassLevel=read(a[25],0,100);b.keyLevel=read(a[26],0,100);
            String[] codes=a[27].split(",",-1);
            if(codes.length!=4&&codes.length!=8&&codes.length!=12)return null;
            b.chords=new int[codes.length];
            for(int i=0;i<codes.length;i++)b.chords[i]=read(codes[i],0,71);
            if(old)b.minor=b.chords[0]/12==1||b.chords[0]/12==3;
            b.name=a[last];return b;
        }catch(IllegalArgumentException e){return null;}
    }
}
