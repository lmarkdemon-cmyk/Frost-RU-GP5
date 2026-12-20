package ru.frost.remote;

/** Standard tuning in tablature order, looking down at the strings. */
final class FretNotes {
    static final int LAST=24, CHORD=0, SCALE=1, PENTA=2;
    private static final int[] OPEN={64,59,55,50,45,40};
    private static final int[] MAJOR={0,2,4,5,7,9,11}, MINOR={0,2,3,5,7,8,10};
    private static final int[] MAJOR_FIVE={0,2,4,7,9}, MINOR_FIVE={0,3,5,7,10};

    private FretNotes() {}

    static int midi(int row,int fret) {
        return OPEN[row]+fret;
    }
    static int position(int start,int columns) {
        return Math.max(0,Math.min(start,LAST+1-columns));
    }
    static int page(int bar,int total,int count) {
        return Math.max(0,Math.min(bar-(count-1)/2,total-count));
    }
    static int root(int key,int code) {
        return (key+code)%12;
    }
    static int[] scale(boolean minor,int mode) {
        if(mode==PENTA)return minor?MINOR_FIVE:MAJOR_FIVE;
        return minor?MINOR:MAJOR;
    }
    static int mask(int root,int[] intervals) {
        int bits=0;
        for(int offset:intervals)bits|=1<<((root+offset)%12);
        return bits;
    }
    static int chordMask(int key,int code) {
        return mask(root(key,code),Jam.TONES[code/12]);
    }
    static int scaleMask(int key,boolean minor,int mode) {
        return mode==CHORD?0:mask(key,scale(minor,mode));
    }
    static String list(int root,int[] intervals) {
        StringBuilder text=new StringBuilder();
        for(int offset:intervals) {
            if(text.length()>0)text.append("  ");
            text.append(Jam.NOTES[(root+offset)%12]);
        }
        return text.toString();
    }
}
