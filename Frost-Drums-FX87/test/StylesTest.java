package ru.frost.remote;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Offline catalog and meter checks. Compile with DrumStyles and DrumBeat. */
public final class StylesTest {
    private static final int[] LENGTHS = {16, 12, 12, 24, 14};

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    // Golden masks from the original 16 styles. Existing songs use these indices.
    private static void legacy(int index, String name, int bpm, int swing, int[] normal, int[] accent) {
        DrumStyles s = DrumStyles.ALL[index];
        check(s.meter == 0 && s.name.equals(name) && s.bpm == bpm && s.swing == swing
                && Arrays.equals(normal, s.normal) && Arrays.equals(accent, s.accent), "Changed " + name);
    }

    private static void originals() {
        legacy(0, "Рок", 100, 50,
                new int[]{1281,4112,21845,0,0,0,0,0}, new int[]{257,4112,4369,0,0,0,0,0});
        legacy(1, "Поп", 112, 50,
                new int[]{33089,4112,5589,16384,0,0,0,0}, new int[]{257,4112,1028,0,0,0,0,0});
        legacy(2, "Блюз-шаффл", 92, 66,
                new int[]{4369,4112,0,0,0,0,0,21845}, new int[]{257,4112,0,0,0,0,0,4369});
        legacy(3, "Фанк", 104, 50,
                new int[]{34377,4240,59375,2048,0,0,0,0}, new int[]{1089,4112,16705,0,0,0,0,0});
        legacy(4, "Диско", 122, 50,
                new int[]{4369,4112,4369,17476,0,0,0,0}, new int[]{4369,4112,0,17476,0,0,0,0});
        legacy(5, "Регги", 78, 56,
                new int[]{256,256,5461,16384,0,0,0,0}, new int[]{256,256,1092,0,0,0,0,0});
        legacy(6, "Ска", 152, 50,
                new int[]{257,4112,17476,0,0,0,0,0}, new int[]{257,4112,17476,0,0,0,0,0});
        legacy(7, "Панк", 184, 50,
                new int[]{16709,4112,5461,16384,0,0,0,0}, new int[]{257,4112,4369,16384,0,0,0,0});
        legacy(8, "Металл", 146, 50,
                new int[]{53199,4112,0,0,0,0,0,4369}, new int[]{1281,4112,0,0,0,0,0,257});
        legacy(9, "Баллада", 68, 50,
                new int[]{321,4112,0,0,0,0,0,21845}, new int[]{257,0,0,0,0,0,0,257});
        legacy(10, "Свинг", 144, 66,
                new int[]{257,64,4112,0,0,0,0,20817}, new int[]{0,0,0,0,0,0,0,4112});
        legacy(11, "Кантри", 120, 50,
                new int[]{4369,65535,0,0,0,0,0,0}, new int[]{257,17476,0,0,0,0,0,0});
        legacy(12, "Боса-нова", 84, 50,
                new int[]{39321,9289,21845,0,0,0,0,0}, new int[]{4369,8256,17476,0,0,0,0,0});
        legacy(13, "Хип-хоп", 88, 54,
                new int[]{33825,256,62933,0,0,0,0,0}, new int[]{1025,256,257,0,0,0,0,0});
        legacy(14, "Томы", 110, 50,
                new int[]{16705,4112,0,0,34117,16512,1,0}, new int[]{257,4112,0,0,257,16384,1,0});
        legacy(15, "Клик", 100, 50,
                new int[]{0,0,4369,0,0,0,0,0}, new int[]{0,0,1,0,0,0,0,0});
    }

    private static void validate(DrumStyles s, int steps) {
        check(s.name.length() <= 40 && !s.name.trim().isEmpty() && !s.genre.trim().isEmpty(), "Label");
        check(s.bpm >= 40 && s.bpm <= 240 && s.swing >= 50 && s.swing <= 70, "Tempo " + s.name);
        check(s.normal.length == 8 && s.accent.length == 8, "Track count " + s.name);
        int accented = 0;
        for (int lane = 0; lane < 8; lane++) {
            check((s.normal[lane] >>> steps) == 0 && (s.accent[lane] & ~s.normal[lane]) == 0,
                    "Mask " + s.name + " lane " + lane);
            accented |= s.accent[lane];
        }
        check(accented != 0 && (s.normal[2] & s.normal[3]) == 0, "Dynamics or hats " + s.name);
        for (int i = 0; i < steps; i++) {
            int hands = 0;
            for (int r = 1; r < 8; r++) hands += (s.normal[r] >>> i) & 1;
            check(hands <= 2, "Overlapping hand strokes " + s.name + " step " + i);
        }
        DrumBeat beat = new DrumBeat(s, 70);
        check(beat.steps() == steps && beat.meter == s.meter && beat.bars() == 1, "Meter " + s.name);
        check(beat.sameMusic(DrumBeat.decode(beat.encode())), "Restore " + s.name);
    }

    private static void editing(int meter, int steps) {
        DrumBeat b = new DrumBeat(DrumStyles.ALL[0], 50);
        b.meter = meter;
        b.clear();
        for (int i = 0; i < steps; i++) b.toggle(0, i, true);
        check(b.hit[0] == (1 << steps) - 1 && b.accent[0] == b.hit[0], "Full mask " + meter);
        b.toggle(3, steps - 1, true);
        b.toggle(2, steps - 1, true);
        check(b.hit[3] == 0 && b.accent[3] == 0 && b.accent[2] == 1 << (steps - 1), "Hat " + meter);
        check(b.sameMusic(DrumBeat.decode(b.encode())), "Highest bit " + meter);
        b.hit[0] |= 1 << steps;
        check(DrumBeat.decode(b.encode()) == null, "Out-of-bar hit " + meter);
    }

    public static void main(String[] args) {
        check(DrumStyles.ALL.length >= 100, "Catalog size");
        originals();
        Set<String> names = new HashSet<>(), genres = new HashSet<>(), masks = new HashSet<>();
        int[] count = new int[LENGTHS.length];
        for (DrumStyles s : DrumStyles.ALL) {
            check(s.meter >= 0 && s.meter < count.length, "Invalid meter " + s.name);
            validate(s, LENGTHS[s.meter]);
            check(names.add(s.name), "Duplicate name " + s.name);
            // Ignore tempo, accents, swing and even the meter for this comparison.
            check(masks.add(Arrays.toString(s.normal)), "Duplicate pattern " + s.name);
            genres.add(s.genre);
            count[s.meter]++;
        }
        for (int meter = 0; meter < count.length; meter++) {
            check(count[meter] > 0, "Missing meter " + meter);
            editing(meter, LENGTHS[meter]);
        }
        System.out.println("StylesTest OK: " + masks.size() + " patterns, " + genres.size()
                + " genres, meters " + Arrays.toString(count));
    }
}
