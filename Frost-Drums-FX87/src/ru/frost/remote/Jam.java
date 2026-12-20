package ru.frost.remote;

/** Short, transposable accompaniments. Each chord fills one 4/4 bar. */
final class Jam {
    static final String[] NOTES={"C","C♯","D","E♭","E","F","F♯","G","A♭","A","B♭","B"};
    static final String[] QUALITY={"","m","7","m7","5","maj7"};
    static final int[][] TONES={{0,4,7},{0,3,7},{0,4,7,10},{0,3,7,10},{0,7},{0,4,7,11}};
    static final int ROCK=0,SLOW=1,SHUFFLE=2,FUNK=3,DRIVE=4,REGGAE=5,BOSSA=6,METAL=7;
    // Relative pitch class + 12 * quality. Tonic stored separately.
    static final Jam[] ALL={
        new Jam("Гитарный рок",0,ROCK,9, 12,8,3,10),
        new Jam("Поп",1,DRIVE,0, 0,7,21,5),
        new Jam("Блюз • 12 тактов",2,SHUFFLE,9, 24,29,24,24,29,29,24,24,31,29,24,31),
        new Jam("Фанк",3,FUNK,4, 36,36,29,29),
        new Jam("Диско",4,DRIVE,9, 36,41,34,63),
        new Jam("Регги",5,REGGAE,7, 0,5,0,7),
        new Jam("Ска",6,REGGAE,0, 0,21,5,7),
        new Jam("Панк",7,DRIVE,4, 48,55,57,53),
        new Jam("Металл",8,METAL,4, 48,48,51,50,48,56,51,50),
        new Jam("Баллада",9,SLOW,7, 0,16,21,5,0,7,5,7),
        new Jam("Джазовый свинг",10,SHUFFLE,0, 38,31,60,33,38,31,60,60),
        new Jam("Кантри",11,ROCK,2, 0,0,5,0,7,5,0,7),
        new Jam("Боса-нова",12,BOSSA,5, 60,45,38,31),
        new Jam("Хип-хоп",13,SLOW,2, 36,36,68,70),
        new Jam("Минорный джем",0,SLOW,9, 12,12,17,12,8,10,12,12),
        new Jam("Один аккорд",0,ROCK,4, 12,12,12,12)
    };
    final String name;
    final int style,groove,key;
    final int[] chords;
    Jam(String name,int style,int groove,int key,int... chords){
        this.name=name;this.style=style;this.groove=groove;this.key=key;this.chords=chords;
    }
    DrumBeat create(int volume){
        DrumBeat b=new DrumBeat(DrumStyles.ALL[style],volume);
        b.name=name;b.key=key;b.groove=groove;b.chords=chords.clone();
        b.bass=true;b.keys=true;b.acoustic=true;
        b.minor=chords[0]/12==1||chords[0]/12==3||groove==METAL;
        return b;
    }
    static String chord(int code,int key){
        return NOTES[(key+code)%12]+QUALITY[code/12];
    }
    static String progression(DrumBeat b){
        StringBuilder text=new StringBuilder();
        for(int j=0;j<b.chords.length;j++){
            if(j>0)text.append(j%4==0?"\n":"   ·   ");
            text.append(chord(b.chords[j],b.key));
        }
        return text.toString();
    }
}
