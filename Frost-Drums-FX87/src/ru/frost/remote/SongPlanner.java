package ru.frost.remote;

import java.util.*;

/** Harmony is relative to the selected tonic. BPM always counts quarters. */
final class SongPlanner {
    private static final int[][] MAJOR={
        {0,7,21,5},{0,5,21,7},{0,21,5,7},{0,16,5,7},{0,14,5,7},
        {0,5,0,7,21,5,7,0},{0,7,5,0,21,14,5,7}};
    private static final int[][] MINOR={
        {12,8,3,10},{12,10,8,10},{12,17,10,3},{12,3,8,10},{12,17,19,8},
        {12,10,3,8,17,10,19,12},{12,19,17,8,3,10,17,19}};
    static int[] harmony(int groove,boolean minor,Random rng){
        if(groove==Jam.SHUFFLE&&rng.nextBoolean()){
            return minor?new int[]{36,41,36,36,41,41,36,36,43,41,36,43}
                        :new int[]{24,29,24,24,29,29,24,24,31,29,24,31};
        }
        int[][] library=minor?MINOR:MAJOR;
        int[] c=library[rng.nextInt(library.length)].clone();
        for(int j=0;j<c.length;j++){
            if(groove==Jam.METAL)c[j]=c[j]%12+48;
            else if(groove==Jam.BOSSA||groove==Jam.FUNK||groove==Jam.SHUFFLE)
                c[j]=c[j]>=12?c[j]+24:c[j]+(c[j]==7?24:60);
        }
        return c;
    }
    static void progression(DrumBeat b,Random rng){
        int[] updated=null;
        for(int n=0;n<12;n++){
            updated=harmony(b.groove,b.minor,rng);
            if(!Arrays.equals(b.chords,updated))break;
        }
        b.chords=updated;
        for(int i=0;i<b.form.length;i++){
            int p=b.form[i];
            b.form[i]=DrumBeat.part(DrumBeat.role(p),DrumBeat.offset(p)%updated.length,DrumBeat.size(p));
        }
    }
    static int groove(String genre){
        switch(genre){
            case "Джаз":case "Блюз":return Jam.SHUFFLE;
            case "Фанк и соул":return Jam.FUNK;
            case "Хип-хоп":case "Фолк":return Jam.SLOW;
            case "Металл":return Jam.METAL;
            case "Поп":case "Панк":case "Электроника":return Jam.DRIVE;
            case "Латина":return Jam.BOSSA;
            case "Регги и ска":return Jam.REGGAE;
            default:return Jam.ROCK;
        }
    }
    static int countFor(DrumBeat b,int seconds){
        return Math.max(5,Math.min(512,(int)Math.round(seconds*b.bpm/(15.0*b.steps()))));
    }
    static void arrange(DrumBeat b,int seconds){
        int target=countFor(b,seconds);
        int ends=target>=40?4:target>=16?2:1;
        int[] plan=target>=64?new int[]{2,3,2,3,4,3}:target>=24?new int[]{2,3,4,3}:new int[]{2,3,4};
        int left=target-ends*2;
        ArrayList<Integer> parts=new ArrayList<>();
        parts.add(DrumBeat.part(1,0,ends));
        for(int j=0;j<plan.length;j++){
            int n=plan.length-j;
            int total=n==1?left:Math.max(1,Math.min(left-(n-1),Math.round(left/(n*4f))*4));
            left-=total;
            int offset=plan[j]==3?b.chords.length/2:0;
            while(total>0){
                parts.add(DrumBeat.part(plan[j],offset,Math.min(64,total)));
                total-=64;
            }
        }
        parts.add(DrumBeat.part(5,0,ends));
        b.form=new int[parts.size()];for(int i=0;i<b.form.length;i++)b.form[i]=parts.get(i);
    }
    static DrumBeat create(DrumStyles style,int tonic,boolean minor,int bpm,int seconds,int volume,Random rng){
        DrumBeat b=new DrumBeat(style,volume);
        b.key=tonic;b.minor=minor;b.groove=groove(style.genre);
        b.bpm=Math.min(240,Math.max(40,bpm));
        b.fill=8;b.human=33;b.acoustic=true;b.bass=true;
        b.synth=style.genre.equals("Электроника")||style.genre.equals("Хип-хоп");
        b.guitar=b.groove==Jam.ROCK||b.groove==Jam.METAL||b.groove==Jam.REGGAE||style.genre.equals("Панк");
        b.keys=!b.guitar&&!b.synth||b.groove==Jam.ROCK;
        if(b.guitar&&b.keys){b.keyLevel=39;b.guitarLevel=45;}
        b.chords=harmony(b.groove,b.minor,rng);
        if(seconds>0)arrange(b,seconds);
        return b;
    }
    static DrumBeat surprise(int volume,Random r){
        DrumStyles style;
        do{style=DrumStyles.ALL[r.nextInt(DrumStyles.ALL.length)];}while(style.genre.equals("Практика"));
        int[] keys={0,2,4,5,7,9,11};
        return create(style,keys[r.nextInt(keys.length)],r.nextBoolean(),style.bpm,120,volume,r);
    }
    static String time(DrumBeat b){
        int s=(int)Math.round(b.frames(44100)/44100.0);
        return String.format(Locale.ROOT,"%d:%02d",s/60,s%60);
    }
}
