package ru.frost.remote;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Offline regression tests. No Android runtime, sound device or test framework. */
public final class DrumTest {
    private static final int RATE = 44100;

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static DrumBeat empty() {
        DrumBeat b = new DrumBeat(DrumStyles.ALL[0], 100);
        b.clear();
        b.bpm = 120;
        b.swing = 50;
        return b;
    }

    private static void roundTrip(DrumBeat b) {
        String text = b.encode();
        DrumBeat saved = DrumBeat.decode(text);
        check(b.sameMusic(saved) && saved.volume == b.volume && b.name.equals(saved.name)
                && text.equals(saved.encode()), "Save/restore " + b.name);
    }

    private static void patterns() {
        DrumStyles[] styles = DrumStyles.ALL;
        check(styles.length >= 100 && styles[0].name.equals("Рок") && styles[0].bpm == 100, "Default");
        Set<String> names = new HashSet<>(), grooves = new HashSet<>();
        int instruments = 0;
        for (DrumStyles s : styles) {
            check(names.add(s.name) && grooves.add(Arrays.toString(s.normal)), "Duplicate " + s.name);
            check(s.bpm >= 40 && s.bpm <= 240 && s.swing >= 50 && s.swing <= 70, s.name);
            check(s.normal.length == 8 && s.accent.length == 8 && (s.normal[2] & s.normal[3]) == 0,
                    "Lanes " + s.name);
            DrumBeat b = new DrumBeat(s, 63), copy = new DrumBeat(b);
            for (int r = 0; r < 8; r++) {
                check((s.normal[r] >>> b.steps()) == 0 && (s.accent[r] & ~s.normal[r]) == 0, s.name);
                if (s.normal[r] != 0) instruments |= 1 << r;
            }
            roundTrip(b);
            b.clear();
            check(Arrays.equals(copy.hit, s.normal) && Arrays.equals(copy.accent, s.accent)
                    && !b.sameMusic(copy), "Shared arrays " + s.name);
        }
        check(instruments == 255 && names.contains("Клик"), "Kit coverage");
        DrumBeat b = empty();
        for (int r = 0; r < 8; r++) for (int i = 0; i < 16; i++) {
            b.toggle(r, i, true);
            check(b.hit[r] == (1 << i) && b.accent[r] == b.hit[r], "Add accent");
            b.toggle(r, i, true);
            check(b.hit[r] == (1 << i) && b.accent[r] == 0, "Remove accent");
            b.toggle(r, i, false);
            check(b.hit[r] == 0 && b.accent[r] == 0, "Remove hit");
        }
        b.toggle(3, 15, true);
        b.toggle(2, 15, false);
        check(b.hit[3] == 0 && b.accent[3] == 0 && b.hit[2] == 0x8000, "Close hat");
        b.toggle(2, 15, true);
        b.toggle(3, 15, true);
        check(b.hit[2] == 0 && b.accent[2] == 0 && b.accent[3] == 0x8000, "Open hat");
    }

    private static void storage() {
        String fixture = "2;40;50;0;0;65535;32769;0;0;1;0;2;2;0;0;0;0;0;0;0;0;"
                + "0;0;0;100;0;0;0,12,24,71;Тест; A";
        DrumBeat b = DrumBeat.decode(fixture);
        check(b != null && b.hit[0] == 65535 && b.accent[0] == 32769 && b.hit[2] == 1
                && b.accent[3] == 2 && b.name.equals("Тест; A") && b.meter == 0 && b.steps() == 16
                && !b.guitar && !b.synth && b.encode().startsWith("3;"), "V2 migration");
        roundTrip(b);
        b.volume = 100;
        b.name = "1234567890123456789012345678901234567890";
        check(b.sameMusic(DrumBeat.decode(fixture)), "Rename/volume changes music");
        b.bpm = 240;
        b.swing = 70;
        b.muted = 255;
        b.hit[7] = b.accent[7] = 65535;
        b.key = 11;
        b.groove = 7;
        b.bass = b.keys = true;
        b.drumLevel = 0;
        b.bassLevel = b.keyLevel = 100;
        b.chords = new int[12];
        Arrays.fill(b.chords, 71);
        roundTrip(b);
        b.clear();
        check(b.muted == 0 && b.bpm == 240 && b.swing == 70 && b.volume == 100
                && !b.bass && !b.keys && b.bars() == 1 && Arrays.equals(b.hit, new int[8])
                && Arrays.equals(b.accent, new int[8]), "Clear");
        for (String bad : new String[]{null, "", "1;120;50", fixture + new String(new char[641])})
            check(DrumBeat.decode(bad) == null, "Missing/oversized record");
        String[] fields = fixture.split(";", 29);
        for (int i = 0; i < fields.length; i++) {
            for (String value : invalidValues(i)) {
                String[] changed = fields.clone();
                changed[i] = value;
                check(DrumBeat.decode(String.join(";", changed)) == null, "Invalid field " + i);
            }
        }
        check(DrumBeat.decode(fixture.replace(";1;0;2;2;", ";3;0;2;2;")) == null, "Two hats");
    }

    private static String[] invalidValues(int field) {
        switch (field) {
            case 0: return new String[]{"4", ""};
            case 1: return new String[]{"39", "241", "abc", "2147483648"};
            case 2: return new String[]{"49", "71"};
            case 3: case 24: case 25: case 26: return new String[]{"-1", "101"};
            case 4: return new String[]{"-1", "256"};
            case 5: return new String[]{"-1", "65536", "0"}; // accent without a hit
            case 21: return new String[]{"-1", "12"};
            case 22: return new String[]{"-1", "8"};
            case 23: return new String[]{"-1", "4"};
            case 27: return new String[]{"", "0,1,2", "0,1,2,", "0,1,2,3,4", "0,1,2,72", "-1,1,2,3"};
            case 28: return new String[]{"", "   ", new String(new char[41]).replace('\0', 'a')};
            default: return new String[]{"-1", "65536"};
        }
    }

    private static void arrangements() {
        DrumBeat b = empty();
        b.meter = 3;
        b.toggle(7, 23, true);
        b.human = 100;
        b.fill = 8;
        b.guitar = b.synth = b.minor = b.acoustic = true;
        b.guitarLevel = 0;
        b.synthLevel = 100;
        b.form = new int[]{DrumBeat.part(1, 0, 2), DrumBeat.part(2, 1, 4), DrumBeat.part(5, 0, 2)};
        check(b.bars() == 8 && b.steps() == 24 && b.sectionAt(2) == 2 && b.chordIndex(3) == 2
                && b.finalBar(7) && b.chordIndex(7) == 0, "V3 arrangement");
        roundTrip(b);
        DrumBeat copy = new DrumBeat(b);
        copy.form[0]++;
        check(!copy.sameMusic(b) && b.bars() == 8, "Form isolation");
        String[] fields = b.encode().split(";", 31);
        check(fields[28].equals("3,8,100,15,0,100"), "V3 fields");
        for (String bad : new String[]{"5,8,100,15,0,100", "3,2,100,15,0,100", "3,8,101,15,0,100",
                "3,8,100,16,0,100", "3,8,100,15,-1,100", "3,8,100,15,0,101", "3,8,100,15,0"}) {
            fields[28] = bad;
            check(DrumBeat.decode(String.join(";", fields)) == null, "V3 settings " + bad);
        }
        fields[28] = "3,8,100,15,0,100";
        for (String bad : new String[]{"10000", "20065", "21201", "60001", "10001,", "a",
                "10064,10064,10064,10064,10064,10064,10064,10064,10001"}) {
            fields[29] = bad;
            check(DrumBeat.decode(String.join(";", fields)) == null, "V3 section " + bad);
        }
    }

    private static void songs() {
        check(Jam.chord(12, 9).equals("Am") && Jam.chord(31, 9).equals("E7")
                && Jam.chord(71, 1).equals("Cmaj7"), "Relative chord names");
        int grooves = 0, lengths = 0;
        for (Jam song : Jam.ALL) {
            DrumBeat b = song.create(83);
            check(b.bass && b.keys && b.bars() == song.chords.length, "Parts " + song.name);
            check(b.name.equals(song.name) && b.volume == 83 && b.key == song.key
                    && b.groove == song.groove && Arrays.equals(b.hit, DrumStyles.ALL[song.style].normal),
                    "Song settings " + song.name);
            check(Jam.progression(b).split("\n").length == b.bars() / 4, "Progression " + song.name);
            grooves |= 1 << b.groove;
            lengths |= 1 << b.bars();
            roundTrip(b);
            DrumBeat copy = new DrumBeat(b);
            b.chords[0] = (b.chords[0] + 1) % 72;
            check(!b.sameMusic(copy) && Arrays.equals(copy.chords, song.chords), "Chord isolation");
        }
        check(grooves == 255 && lengths == ((1 << 4) | (1 << 8) | (1 << 12)), "Song coverage");
    }

    // Independent rational clock: 200 ticks per quarter, with the offbeat at 2*swing.
    private static long ticks(int step, int swing) {
        int i = step % 4;
        return 200L * (step / 4) + (i < 3 ? i * swing : 100 + swing);
    }

    private static void timings(int rate) {
        for (int bpm = 40; bpm <= 240; bpm++) for (int swing = 50; swing <= 70; swing++) {
            double elapsed = 0;
            for (int i = 0; i < 16; i++) {
                elapsed += DrumEngine.duration(rate, bpm, swing, i);
                double target = ticks(i + 1, swing) * rate * 60.0 / (200 * bpm);
                if (Math.abs(elapsed - target) > 1e-7 || !Double.isFinite(elapsed))
                    throw new AssertionError("Duration " + rate + "/" + bpm + "/" + swing + "/" + i);
            }
        }
    }

    private static void clock(DrumEngine engine, int rate, int bpm, int swing, int bars, int meter) {
        DrumBeat b = empty();
        b.meter = meter;
        int length = b.steps();
        b.bpm = bpm;
        b.swing = swing;
        engine.publish(b);
        engine.prepare(rate);
        short[] buffer = new short[4096];
        long frames = 0, denominator = 200L * bpm;
        for (int step = 0; step <= bars * length; step++) {
            // The unpaired final eighth of 7/8 stays straight, even with swing.
            int within = step % length;
            long barTicks = 50L * length * (step / length);
            long pos = ticks(within, meter == 4 && within >= 12 ? 50 : swing);
            long num = (barTicks + pos) * rate * 60L;
            long boundary = (num + denominator - 1) / denominator;
            while (frames < boundary) {
                int n = (int)Math.min(buffer.length / 2, boundary - frames);
                engine.render(buffer, n);
                frames += n;
            }
            int previous = step == 0 ? -1 : (step - 1) % length;
            check(engine.step() == previous, "Early step " + step + " at " + bpm);
            // At an exact integer boundary fractional carry may round up by one frame.
            int probe = num % denominator == 0 ? 2 : 1;
            engine.render(buffer, probe);
            frames += probe;
            check(engine.step() == within, "Late step " + step + " at " + bpm);
        }
    }

    private static short[] render(DrumEngine engine, DrumBeat b, int frames) {
        engine.publish(b);
        engine.prepare(RATE);
        short[] data = new short[2 * frames];
        engine.render(data, frames);
        return data;
    }

    private static int peak(short[] data, int fromFrame, int endFrame) {
        int max = 0;
        for (int i = 2 * fromFrame; i < 2 * endFrame; i++) max = Math.max(max, Math.abs((int)data[i]));
        return max;
    }

    private static void kit(int rate) {
        float[][] voices = DrumKit.build(rate);
        check(voices.length == 8 && voices[3].length > voices[2].length, "Kit and hat sustain");
        checkWaves(voices);
        float[][] backing = BackingKit.build(rate);
        check(backing.length == 4, "Bass, piano, guitar and synth");
        checkWaves(backing);
        double[] freqs = {55.0, 261.625565, 164.813778, 261.625565};
        for (int r = 0; r < freqs.length; r++) {
            double hz = freqs[r];
            double pitch = energyAt(backing[r], rate, hz);
            check(pitch > 4 * energyAt(backing[r], rate, hz * Math.pow(2, 1.0 / 12))
                    && pitch > 4 * energyAt(backing[r], rate, hz * Math.pow(2, -1.0 / 12)),
                    "Reference pitch " + hz);
        }
    }

    private static double energyAt(float[] wave, int rate, double hz) {
        double real = 0, imaginary = 0;
        for (int i = rate / 10; i < rate + rate / 10; i++) {
            double phase = 2 * Math.PI * hz * i / rate;
            real += wave[i] * Math.cos(phase);
            imaginary += wave[i] * Math.sin(phase);
        }
        return real * real + imaginary * imaginary;
    }

    private static void checkWaves(float[][] voices) {
        for (int r = 0; r < voices.length; r++) {
            float[] wave = voices[r];
            check(wave.length > 0 && wave[0] == 0 && wave[wave.length - 1] == 0, "Edges " + r);
            float max = 0;
            for (float sample : wave) max = Math.max(max, Math.abs(sample));
            check(max > 0 && max <= 1, "Silent, non-finite or clipped voice " + r);
            for (int other = 0; other < r; other++)
                check(!Arrays.equals(wave, voices[other]), "Duplicate voice " + r);
        }
    }

    private static void mixer(DrumEngine engine) {
        DrumBeat b = empty();
        for (int lane = 0; lane < 8; lane++) {
            b.clear();
            b.toggle(lane, 0, false);
            int soft = peak(render(engine, b, 4096), 0, 4096);
            b.toggle(lane, 0, true);
            int loud = peak(render(engine, b, 4096), 0, 4096);
            check(soft > 100 && loud > soft * 1.1, "Accent lane " + lane);
            b.volume = 50;
            int half = peak(render(engine, b, 4096), 0, 4096);
            check(Math.abs(half * 2 - loud) <= 2, "Volume lane " + lane);
            b.volume = 100;
            b.muted = 1 << lane;
            check(peak(render(engine, b, 4096), 0, 4096) == 0, "Mute lane " + lane);
        }
        b.clear();
        b.toggle(0, 0, true);
        short[] kick = render(engine, b, 4096);
        b.toggle(1, 0, true);
        b.muted = 2;
        check(Arrays.equals(kick, render(engine, b, 4096)), "Mute isolation");
        b.volume = 0;
        check(peak(render(engine, b, 4096), 0, 4096) == 0, "Zero volume");
        b.volume = 100;
        render(engine, b, 512);
        b.muted = 3;
        engine.publish(b);
        short[] fade = new short[2048];
        engine.render(fade, 1024);
        check(peak(fade, 0, 100) > 0 && peak(fade, 300, 1024) == 0, "Live mute fade");

        b.muted = 0;
        render(engine, b, 512);
        b.volume = 0;
        engine.publish(b);
        engine.render(fade, 1024);
        check(peak(fade, 0, 100) > 0 && peak(fade, 512, 1024) == 0, "Live level fade");
        b.volume = 100;
        engine.publish(b);
        engine.render(fade, 1024);
        check(peak(fade, 512, 1024) > 0, "Restore level");

        b = empty();
        b.bpm = 150;
        b.swing = 65;
        b.toggle(2, 2, true);
        int offbeat = 11466; // 44100 * 60 / 150 * 65%
        short[] closed = render(engine, b, offbeat + 4096);
        check(peak(closed, 0, offbeat) == 0 && peak(closed, offbeat, offbeat + 100) > 0, "Swung hit");
        b.toggle(3, 0, true);
        short[] choked = render(engine, b, offbeat + 4096);
        check(peak(choked, 0, offbeat) > 0, "Open hat missing");
        for (int i = (offbeat + 300) * 2; i < closed.length; i++)
            if (closed[i] != choked[i]) throw new AssertionError("Open hat leaked into closed hat");
    }

    private static void backing(DrumEngine engine) {
        for (Jam song : Jam.ALL) {
            DrumBeat b = song.create(100);
            b.bpm = 225; // exactly 2940 samples per straight sixteenth at 44.1 kHz
            b.muted = 255;
            int barLength = 2940 * b.steps();
            short[] loop = render(engine, b, b.bars() * barLength);
            check(engine.cursor() == (b.bars() - 1) * 32 + b.steps() - 1, "Last chord " + song.name);
            for (int bar = 0; bar < b.bars(); bar++)
                check(peak(loop, bar * barLength, (bar + 1) * barLength) > 100, "Silent bar " + song.name);
            engine.render(loop, 2);
            check(engine.cursor() == 0, "Loop " + song.name);
        }
        DrumBeat b = empty();
        b.groove = Jam.SLOW;
        b.bass = true;
        b.bassLevel = 100;
        short[] bass = render(engine, b, 4096);
        b.key = (b.key + 1) % 12;
        check(!Arrays.equals(bass, render(engine, b, 4096)), "Transpose bass");
        b.bass = false;
        b.keys = true;
        short[] keys = render(engine, b, 4096);
        check(peak(bass, 0, 4096) > 100 && peak(keys, 0, 4096) > 100
                && !Arrays.equals(bass, keys), "Isolated parts");
        b.bass = true;
        b.toggle(0, 0, true);
        b.drumLevel = b.bassLevel = b.keyLevel = 0;
        check(peak(render(engine, b, 4096), 0, 4096) == 0, "Silent submixes");

        // Disable and re-enable a part before the next note. The release must
        // finish while silent, otherwise an old voice can return mid-beat.
        for (int part = 1; part <= 3; part++) for (int level : new int[]{100, 0}) {
            b = empty();
            b.groove = Jam.SLOW;
            b.bass = (part & 1) != 0;
            b.keys = (part & 2) != 0;
            b.bassLevel = b.keyLevel = level;
            render(engine, b, 512);
            short[] data = new short[4096];
            b.bass = b.keys = false;
            engine.publish(b);
            engine.render(data, 2048);
            check(peak(data, 1024, 2048) == 0, "Backing mute");
            b.bass = (part & 1) != 0;
            b.keys = (part & 2) != 0;
            b.bassLevel = b.keyLevel = 100;
            engine.publish(b);
            engine.render(data, 1024);
            check(peak(data, 0, 1024) == 0, "Old note resumed after mute: " + part + "/" + level);
        }
    }

    private static void buffers(DrumEngine engine, boolean withBacking) {
        DrumBeat b = empty();
        b.bpm = 137;
        b.swing = 63;
        Arrays.fill(b.hit, 0xffff);
        b.hit[2] = 0x5555;
        b.hit[3] = 0xaaaa;
        System.arraycopy(b.hit, 0, b.accent, 0, 8);
        b.bass = b.keys = withBacking;
        int frames = RATE * 4 + 37;
        short[] expected = render(engine, b, frames);
        int level = peak(expected, 0, frames);
        check(level > 20000 && level < 32767, "Dense mix headroom");
        int last = engine.step();
        engine.publish(b);
        b.clear();
        b.chords[0] = 71;
        b.volume = 0;
        engine.prepare(RATE);
        int[] sizes = {1, 7, 127, 128, 129, 512, 1021, 193};
        short[] block = new short[2048];
        int cursor = 0;
        for (int i = 0; cursor < frames; i++) {
            int n = Math.min(sizes[i % sizes.length], frames - cursor);
            block[2 * n] = 123;
            engine.render(block, 0);
            engine.render(block, n);
            check(block[2 * n] == 123, "Buffer overrun");
            for (int j = 0; j < n * 2; j++)
                if (block[j] != expected[2 * cursor + j])
                    throw new AssertionError("PCM depends on buffer size at frame " + (cursor + j / 2));
            cursor += n;
        }
        check(engine.step() == last, "Buffer-dependent position");
    }

    public static void main(String[] args) {
        patterns();
        storage();
        arrangements();
        songs();
        for (int rate : new int[]{RATE, 48000}) {
            timings(rate);
            kit(rate);
        }
        DrumEngine engine = new DrumEngine(empty());
        clock(engine, RATE, 40, 50, 2, 0);
        clock(engine, RATE, 137, 66, 512, 0);
        clock(engine, 48000, 173, 57, 384, 0);
        clock(engine, 48000, 240, 70, 2, 0);
        clock(engine, RATE, 121, 62, 10, 1);
        clock(engine, RATE, 108, 50, 10, 2);
        clock(engine, RATE, 141, 50, 40, 3);
        clock(engine, RATE, 133, 66, 40, 4);
        mixer(engine);
        buffers(engine, false);
        buffers(engine, true);
        backing(engine);
        System.out.println("DrumTest OK: " + DrumStyles.ALL.length + " styles, " + Jam.ALL.length
                + " songs, 1000 bars, 44100/48000 Hz");
    }
}
