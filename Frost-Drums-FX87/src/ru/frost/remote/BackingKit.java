package ru.frost.remote;

/** Mono one-shots rendered at startup. No external samples or playback state. */
final class BackingKit {
    private static final double A1 = 55.0, C4 = 261.6255653005986, E3 = 164.813778456435;

    private BackingKit() {}

    /** Bass A1 (33), acoustic piano C4 (60), guitar E3 (52), synth pad C4 (60). */
    static float[][] build(int rate) {
        return new float[][] { bass(rate), piano(rate), guitar(rate), synth(rate) };
    }

    private static float[] bass(int rate) {
        Note v = new Note(rate, 2.70);
        // The finger and pickup positions suppress different harmonics. String
        // stiffness stretches the upper partials while leaving A1 in tune.
        double finger = .19 * Math.PI, pickup = .23 * Math.PI;
        double base = StrictMath.sin(finger) * StrictMath.sin(pickup);
        for (int n = 1; n <= 30; n++) {
            double level = StrictMath.sin(finger * n) * StrictMath.sin(pickup * n)
                    / (base * StrictMath.pow(n, 1.87));
            double hz = A1 * n * StrictMath.sqrt(1 + .00011 * (n*n - 1));
            double decay = 2.03 / (1 + .25 * (n-1) + .044 * (n*n - 1));
            v.partial(hz, level, decay, -.16 * n);
        }
        // The second plane of string vibration and a short, woody fret attack.
        v.partial(2 * A1 + .48, .086, .87, 1.21);
        v.partial(6 * A1 + .75, .128, .118, -.9);
        v.partial(8 * A1 + 1.36, .093, .086, .58);
        v.partial(13 * A1 + 6.8, .078, .041, .86);
        v.partial(1217, .043, .022, -.31);
        v.contact(.148, .014, 0x313f7701);
        return v.finish(.62f, .0021, 1.60, .009, .27, 20, 3270);
    }

    private static float[] piano(int rate) {
        Note v = new Note(rate, 3.8);
        // Three strings struck together by one hammer. Their slightly different
        // tensions and decay rates separate the attack from the ringing tail.
        double[] levels = {1, .64, .42, .227, .158, .094, .031, .012,
                -.052, -.061, -.058, -.044, -.033, -.022, -.011};
        for (int i = 0; i < levels.length; ++i) {
            int n = i + 1;
            double f = C4 * n * StrictMath.sqrt(1 + .00021 * (n*n - 1));
            double seconds = 2.18 / (1 + .25*i + .041*i*i);
            double phase = -.36*n + .15*i*i;
            v.partial(f, levels[i] * .63, seconds, phase);
            v.partial(f * .99874, levels[i] * .21, seconds * .77, phase - .13);
            v.partial(f * 1.00165, levels[i] * .16, seconds * .83, phase + .19);
        }
        v.partial(374, .115, .024, .4);
        v.partial(1008, .077, .031, -.8);
        v.partial(2270, .095, .012, -.3);
        v.contact(.148, .012, 0x4619b20d);
        return v.finish(.52f, .0032, 1.95, 0, .05, 95, 4650);
    }

    private static float[] guitar(int rate) {
        Note v = new Note(rate, 2.42);
        // Steel strings, a pick near the bridge and two pickup positions.
        for (int n = 1; n <= 25; n++) {
            double pickup = .69 * StrictMath.sin(.247*Math.PI*n)
                    + .31 * StrictMath.sin(.092*Math.PI*n);
            double level = StrictMath.sin(.139*Math.PI*n)*pickup / StrictMath.pow(n, 1.38);
            double f = E3*n*StrictMath.sqrt(1 + .000064 * (n*n - 1));
            v.partial(f, level * 4.1, 1.21 / (1 + .159*n + .009*n*n), -.39*n);
        }
        // The pick flexes and releases before the bridge resonance dies out.
        v.partial(2*E3 + 1.17, .102, .39, 1.61);
        v.partial(517, .143, .064, .6);
        v.partial(1345, .084, .028, -1.12);
        v.partial(2440, .11, .013, 1.17);
        v.contact(.253, .010, 0x21a0e92b);
        return v.finish(.51f, .0011, 1.31, .0065, .16, 88, 3950);
    }

    private static float[] synth(int rate) {
        Note v = new Note(rate, 4.9);
        // Soft saw and triangle layers. Upper harmonics fade earlier, like a
        // low-pass filter closing after the initial swell.
        for (int n = 1; n <= 10; n++) {
            double f = C4 * n;
            double level = 1.0 / StrictMath.pow(n, 1.52);
            double decay = 6.4 / (1 + .12*n*n);
            v.partial(f, level * .71, decay, -.31*n);
            v.partial(f * .9975, level * .18, decay, 1.44*n);
            v.partial(f * 1.0034, level * .14, decay, -1.27*n);
            if ((n & 1) != 0) v.partial(f * 1.0012, .21 / (n*n), 4.1 / n, .88*n);
        }
        return v.finish(.42f, .083, 3.13, 0, .084, 118, 1980);
    }

    private static final class Note {
        final int rate;
        final float[] pcm;

        Note(int rate, double seconds) {
            this.rate = rate;
            pcm = new float[(int) Math.round(rate * seconds)];
        }

        // Damped two-pole oscillator. Only the initial state needs trigonometry.
        void partial(double hz, double level, double seconds, double phase) {
            if (hz >= .46 * rate) return;
            double w = 2 * Math.PI * hz / rate;
            double r = StrictMath.exp(-1 / (seconds * rate));
            double a = 2 * r * StrictMath.cos(w), b = r * r;
            double y = level * StrictMath.sin(phase);
            double prev = level * StrictMath.sin(phase - w) / r;
            int end = Math.min(pcm.length, (int) (10 * seconds * rate));
            for (int i = 0; i < end; i++) {
                pcm[i] += (float) y;
                double next = a * y - b * prev;
                prev = y;
                y = next;
            }
        }

        void contact(double level, double seconds, int seed) {
            double fall = StrictMath.exp(-1 / (seconds * rate));
            int end = Math.min(pcm.length, (int) (10 * seconds * rate));
            for (int i = 0; i < end; i++) {
                seed ^= seed << 13;
                seed ^= seed >>> 17;
                seed ^= seed << 5;
                pcm[i] += (float) (seed * (1.0 / 2147483648.0) * level);
                level *= fall;
            }
        }

        // All times in seconds. Advance the read position briefly for the extra
        // tension of a fresh pluck, then settle at the exact reference pitch.
        float[] finish(float peak, double attack, double releaseAt, double tension,
                       double drive, double lowCut, double highCut) {
            double offset = 0, relax = StrictMath.exp(-1 / (.037 * rate));
            double rise = (Math.PI * .5) / (attack * rate);
            double hp = 1 - StrictMath.exp(-2 * Math.PI * lowCut / rate);
            double lp = 1 - StrictMath.exp(-2 * Math.PI * highCut / rate);
            double dc = 0, filtered = 0;
            int fade = (int) (releaseAt * rate), last = pcm.length - 1;
            float max = 0;
            for (int i = 0; i <= last; i++) {
                // The source index stays ahead of the in-place write cursor.
                int whole = (int) offset, j = i + whole;
                double x = j < last ? pcm[j] + (offset - whole) * (pcm[j+1] - pcm[j]) : 0;
                offset += tension;
                tension *= relax;
                x /= StrictMath.sqrt(1 + drive * x * x);
                dc += hp * (x - dc);
                filtered += lp * (x - dc - filtered);
                double value = filtered;
                if (i < attack * rate) {
                    double g = StrictMath.sin(i * rise);
                    value *= g * g;
                } else if (i > fade) {
                    double t = (double) (last - i) / (last - fade);
                    value *= t * t * (3 - 2 * t);
                }
                pcm[i] = (float) value;
                max = Math.max(max, Math.abs(pcm[i]));
            }
            float gain = peak / max;
            for (int i = 0; i <= last; i++) pcm[i] *= gain;
            return pcm;
        }
    }
}
