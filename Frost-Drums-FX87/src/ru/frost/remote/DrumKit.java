package ru.frost.remote;

/** Acoustic kit rendered once before playback. All time constants below are in ms. */
final class DrumKit {
    private DrumKit() {}

    /** Mono voices in sequencer order. The mixer applies pan, velocity and hi-hat choke. */
    static float[][] build(int sampleRate) {
        return new float[][] {
            kick(sampleRate), snare(sampleRate), hat(sampleRate, false), hat(sampleRate, true),
            tom(sampleRate, false), tom(sampleRate, true), crash(sampleRate), ride(sampleRate)
        };
    }

    private static float[] kick(int rate) {
        Voice v = new Voice(rate, 590, 0x78e1b403);
        // The batter head drops in pitch before the larger resonant head takes over.
        v.mode(55, 74, 13, .93, 91, 1.5, 0);
        v.mode(84, 49, 21, .35, 58, 1.1, .27);
        v.mode(124, 70, 11, .24, 35, .65, 1.1);
        v.mode(188, 36, 8, .14, 22, .7, 2.8);
        v.mode(342, 28, 7, .12, 15, .45, -.7);
        v.mode(711, 0, 1, .062, 7, .2, .4);
        // Beater felt and the short edge of the impact, also audible on small speakers.
        v.band(510, 1.4, .089, 19, .4);
        v.band(2060, 1.2, .13, 7, .12);
        v.band(3860, 2.4, .073, 4, .09);
        return v.finish(.82f, 24, .48, .073);
    }

    private static float[] snare(int rate) {
        Voice v = new Voice(rate, 610, 0x2eb5ac37);
        v.mode(186, 39, 13, .51, 65, .68, .15);
        v.mode(303, 38, 9, .28, 48, .45, 1.35);
        v.mode(349, 15, 17, .15, 77, 1.1, -.35);
        v.mode(479, 41, 14, .19, 37, .45, 2.8);
        v.mode(761, 14, 6, .119, 29, .29, -1.1);
        v.mode(1121, 0, 1, .125, 12, .16, .1);
        v.mode(1780, 0, 1, .084, 9, .12, 1.85);
        v.band(837, 1.6, .104, 24, .31);
        v.band(2780, 1.4, .226, 11, .14);
        // Wires engage a little after the stick. The lower head drives their chatter.
        v.band(1470, 2.2, .169, 76, 2.4);
        v.band(3810, 1.1, .256, 71, 1.35);
        v.band(6920, 1.5, .156, 53, .82);
        v.band(9620, 1.7, .064, 34, .46);
        return v.finish(.80f, 87, .76, .127);
    }

    private static float[] tom(int rate, boolean high) {
        Voice v = new Voice(rate, high ? 800 : 975, high ? 0x512582d7 : 0xbb317799);
        double f = high ? 139 : 94;
        double t = high ? .78 : 1;
        // Coupled heads, then the split, inharmonic modes of an off-centre hit.
        v.mode(f, .29*f, 22, .83, 154*t, 1.15, .3);
        v.mode(1.48*f, .32*f, 16, .30, 127*t, .74, 1.29);
        v.mode(1.61*f, .19*f, 27, .22, 97*t, 1.4, -.84);
        v.mode(2.15*f, .37*f, 19, .19, 89*t, .68, 2.32);
        v.mode(2.32*f, .31*f, 16, .13, 73*t, .58, .67);
        v.mode(3.58*f, .27*f, 12, .093, 37*t, .39, -1.8);
        v.mode(5.11*f, 11, 8, .068, 23*t, .27, .42);
        v.band(4.4*f, 1.8, .085, 33*t, .49);
        v.band(1370, 1.3, .11, 14, .21);
        v.band(3990, 1.2, .091, 8, .13);
        return v.finish(high ? .63f : .67f, 45, .36, .12);
    }

    private static float[] hat(int rate, boolean open) {
        Voice v = new Voice(rate, open ? 973 : 212, open ? 0x5197ca11 : 0xc271525b);
        double t = open ? 1 : .17;
        v.band(4800, 2.7, .105, 8, .11);
        v.band(10340, 1.7, .17, 11, .12);
        // Both articulations use the same plates. Pressure cuts their sustain.
        v.band(3200, 3.1, .046, 132*t, 1.6*t);
        v.band(6330, 2.1, .144, 171*t, 3.2*t);
        v.band(8790, 2.7, .162, 149*t, 1.9*t);
        v.band(11970, 2.3, .112, 93*t, 1.4*t);
        v.metal(new int[] { 3241, 4237, 5363, 5791, 6943, 8192, 9533, 11031 },
                .055, 112*t, .37);
        if (open) {
            v.band(4910, 7.1, .083, 137, 16);
            v.band(7700, 9.5, .096, 169, 24);
        }
        return v.finish(open ? .27f : .24f, 1650, .65, .055);
    }

    private static float[] crash(int rate) {
        Voice v = new Voice(rate, 2480, 0x398faf2d);
        v.band(2400, 1.2, .102, 26, .21);
        v.band(6820, 1.1, .151, 23, .19);
        // Slow onset at the edge, then a wide wash whose upper modes die first.
        v.band(930, 2.8, .061, 431, 30);
        v.band(1930, 2.1, .098, 442, 24);
        v.band(3670, 1.4, .154, 375, 19);
        v.band(5980, 1.6, .171, 325, 11);
        v.band(8400, 1.8, .147, 268, 8);
        v.band(11670, 1.9, .129, 213, 7);
        v.metal(new int[] { 527, 681, 851, 1157, 1289, 1463, 1937, 2261, 2657,
                3077, 3493, 3919, 4493, 5077, 5963, 6653, 7789, 9371 }, .036, 446, 13);
        return v.finish(.45f, 481, .78, .152);
    }

    private static float[] ride(int rate) {
        Voice v = new Voice(rate, 2270, 0x12e03abb);
        // Woody tip, bright ping of the bow, darker bell resonances underneath.
        v.band(2110, 1.8, .119, 12, .12);
        v.band(7190, 1.5, .136, 9, .11);
        v.mode(2173, 6, 14, .157, 66, .33, .2);
        v.mode(3021, 4, 9, .116, 47, .17, 1.45);
        v.mode(4181, 0, 1, .083, 32, .19, -.4);
        v.band(1270, 2.6, .043, 368, 21);
        v.band(3220, 2.3, .076, 282, 14);
        v.band(6240, 1.9, .074, 237, 8);
        v.band(9450, 1.7, .071, 192, 6);
        v.metal(new int[] { 713, 911, 1129, 1367, 1651, 1831, 2311, 2659,
                3389, 3899, 4637, 5581, 6397, 7237 }, .027, 398, 7);
        return v.finish(.35f, 391, .53, .097);
    }

    private static final class Voice {
        private final int rate;
        private final float[] samples;
        private int state;

        Voice(int rate, int duration, int seed) {
            this.rate = rate;
            samples = new float[frames(duration)];
            state = seed;
        }

        private int frames(double ms) {
            return Math.max(1, (int) (rate * ms * .001 + .5));
        }

        private double fall(double ms) {
            return StrictMath.exp(-1000 / (ms * rate));
        }

        private double random() {
            int x = state;
            x ^= x << 13;
            x ^= x >>> 17;
            x ^= x << 5;
            state = x;
            return x * (1.0 / 2147483648.0);
        }

        // Coupled quadrature oscillator, with an exponential tension drop. The
        // half-step phase offset keeps the two state variables in quadrature.
        void mode(double hz, double bend, double glide, double amp,
                  double decay, double attack, double phase) {
            if (hz + bend >= .46 * rate) return;
            double half = Math.PI * (hz + bend) / rate;
            double k = 2 * StrictMath.sin(Math.PI * hz / rate);
            double sweep = 2 * StrictMath.sin(half) - k, slide = fall(glide);
            double s = StrictMath.sin(phase), c = StrictMath.cos(phase + half);
            double slow = fall(decay), fast = slow * fall(attack), start = amp;
            int n = Math.min(samples.length, frames(10 * decay));
            for (int i = 0; i < n; i++) {
                samples[i] += (float) ((amp - start) * s);
                double step = k + sweep;
                s += step * c;
                c -= step * s;
                if (sweep > 1e-12) sweep *= slide;
                amp *= slow;
                // Stop short attack envelopes from reaching subnormal numbers.
                if (start > 1e-12) start *= fast;
            }
        }

        // A band-pass biquad excited by independent noise. Energy compensation
        // keeps level independent of bandwidth and output sample rate.
        void band(double hz, double q, double amp, double decay, double attack) {
            double w = 2 * Math.PI * Math.min(.43, hz / rate);
            double a = StrictMath.sin(w) / (2 * q);
            double b = StrictMath.sqrt(3 * a / (1 + a));
            double c1 = 2 * StrictMath.cos(w) / (1 + a), c2 = (a - 1) / (1 + a);
            double slow = fall(decay), fast = slow * fall(attack), start = amp;
            double d1 = 0, d2 = 0;
            int n = Math.min(samples.length, frames(10 * decay));
            for (int i = 0; i < n; i++) {
                double in = b * random();
                double y = in + d1;
                d1 = c1 * y + d2;
                d2 = c2 * y - in;
                samples[i] += (float) ((amp - start) * y);
                amp *= slow;
                if (start > 1e-12) start *= fast;
            }
        }

        // Slight detuning and unequal damping let partials drift in and out of the wash.
        void metal(int[] modes, double amp, double decay, double attack) {
            for (int hz : modes) {
                double sustain = decay * (1 + .16 * random()) / (1 + hz * .000088);
                mode(hz, hz * .004, 39, amp * (1 + .21 * random()),
                        sustain, attack, Math.PI * random());
            }
        }

        // Low-cut, soft compression and a small four-path diffuse room. The
        // orthogonal feedback matrix preserves decay time without periodic taps.
        float[] finish(float peak, double cutoff, double drive, double room) {
            double hp = StrictMath.exp(-2 * Math.PI * cutoff / rate), lp = 0;
            float[] a = new float[frames(8.73)], b = new float[frames(13.31)];
            float[] c = new float[frames(19.19)], d = new float[frames(27.41)];
            int ia = 0, ib = 0, ic = 0, id = 0;
            int head = frames(.16), tail = frames(28);
            float max = 0;
            for (int i = 0; i < samples.length; i++) {
                double x = samples[i] - lp;
                lp += (1 - hp) * x;
                x /= 1 + drive * Math.abs(x);
                double p = a[ia], q = b[ib], r = c[ic], s = d[id];
                a[ia] = (float) (x + .203 * (p + q + r + s));
                b[ib] = (float) (x + .203 * (p - q + r - s));
                c[ic] = (float) (x + .203 * (p + q - r - s));
                d[id] = (float) (x + .203 * (p - q - r + s));
                if (++ia == a.length) ia = 0;
                if (++ib == b.length) ib = 0;
                if (++ic == c.length) ic = 0;
                if (++id == d.length) id = 0;
                x += room * (.66 * p - .50 * q + .44 * r - .35 * s);
                if (i < head) x *= (double) i / head;
                int remaining = samples.length - 1 - i;
                if (remaining < tail) x *= (double) remaining / tail;
                samples[i] = (float) x;
                max = Math.max(max, Math.abs(samples[i]));
            }
            float gain = max > 0 ? peak / max : 0;
            for (int i = 0; i < samples.length; i++) samples[i] *= gain;
            return samples;
        }
    }
}
