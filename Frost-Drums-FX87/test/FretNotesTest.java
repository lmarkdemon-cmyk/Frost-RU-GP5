package ru.frost.remote;
final class FretNotesTest {
    static int count;
    static void check(boolean ok){count++;if(!ok)throw new AssertionError("case "+count);}
    public static void main(String[] args){
        int[] tuning={64,59,55,50,45,40};
        for(int string=0;string<6;string++)for(int fret=0;fret<=24;fret++) {
            check(FretNotes.midi(string,fret)==tuning[string]+fret);
        }
        check(FretNotes.midi(5,5)==45);
        check(FretNotes.midi(1,1)==60);
        check(FretNotes.midi(0,24)==88);
        for(int columns=5;columns<=13;columns++)for(int start=-50;start<=50;start++){
            int i=FretNotes.position(start,columns);
            check(i>=0&&i+columns-1<=24);
            if(start>=0&&start+columns<=25)check(i==start);
        }
        for(int bars=1;bars<=512;bars++)for(int bar=0;bar<bars;bar++)for(int n=3;n<=4;n++){
            int page=FretNotes.page(bar,bars,Math.min(bars,n));
            check(page>=0&&page<=bar&&page+n>bar&&page+Math.min(bars,n)<=bars);
        }
        check(FretNotes.list(9,FretNotes.scale(true,2)).equals("A  C  D  E  G"));
        check(FretNotes.list(0,FretNotes.scale(false,1)).equals("C  D  E  F  G  A  B"));
        int[] major={0,2,4,5,7,9,11},minor={0,2,3,5,7,8,10};
        for(int key=0;key<12;key++) {
            for(boolean m:new boolean[]{true,false}) {
                int scale=FretNotes.scaleMask(key,m,1),penta=FretNotes.scaleMask(key,m,2);
                check(Integer.bitCount(penta)==5&&Integer.bitCount(scale)==7&&(penta&~scale)==0);
                check(FretNotes.scaleMask(key,m,0)==0);
                for(int step:m?minor:major)check((scale&(1<<((step+key)%12)))!=0);
            }
            for(int chord=0;chord<72;chord++) {
                int mask=FretNotes.chordMask(key,chord);
                check(FretNotes.root(key,chord)==(key+chord%12)%12);
                check(Integer.bitCount(mask)==Jam.TONES[chord/12].length);
                for(int interval:Jam.TONES[chord/12])
                    check((mask&(1<<((key+chord+interval)%12)))!=0);
            }
        }
        check(FretNotes.chordMask(9,12)==((1<<9)|(1<<0)|(1<<4)));
        check(FretNotes.chordMask(9,31)==((1<<4)|(1<<8)|(1<<11)|(1<<2)));
        System.out.println("FretNotesTest OK, "+count+" checks");
    }
}
