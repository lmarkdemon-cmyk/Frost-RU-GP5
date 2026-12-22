(() => {
  // ../Frost-RU/web/converter/nam.js
  var NamError = class extends Error {
  };
  function loadNam(json, slim = 1) {
    var _a;
    let d = json, info = {};
    if (d.architecture === "SlimmableContainer") {
      const subs = d.config.submodels;
      const pick = subs.find((s) => slim < s.max_value) || subs[subs.length - 1];
      info.container = { submodels: subs.length, picked_max_value: pick.max_value };
      d = pick.model;
    }
    if (d.architecture && d.architecture !== "WaveNet") throw new NamError(`unsupported architecture ${d.architecture} (A2 WaveNet captures only)`);
    const layers = d.config && d.config.layers;
    if (!layers || layers.length !== 1) throw new NamError("unsupported WaveNet layout (one layer array expected: NAM A2)");
    const L = layers[0];
    const acts = L.activation;
    const actList = Array.isArray(acts) ? acts : [acts];
    for (const a of actList) if ((typeof a === "string" ? a : a.type) !== "LeakyReLU") throw new NamError("unsupported activation (A2 LeakyReLU expected; A1 captures cannot be converted)");
    const ch = L.channels;
    if (((_a = L.bottleneck) != null ? _a : ch) !== ch) throw new NamError("unsupported bottleneck");
    const ks = L.kernel_sizes, dil = L.dilations;
    if (!Array.isArray(ks) || ks.length !== dil.length) throw new NamError("unsupported kernel/dilation layout");
    const hk = typeof L.head === "object" && L.head ? L.head.kernel_size : 1;
    const slope = typeof actList[0] === "object" && actList[0].negative_slope != null ? actList[0].negative_slope : 0.01;
    const w = d.weights;
    let p = 0;
    const take = () => {
      if (p >= w.length) throw new NamError("too few weights");
      return w[p++];
    };
    const net = { ch, ks, dil, hk, slope, rechannel: new Float64Array(ch), layers: [], head: new Float64Array(ch * hk), headBias: 0, scale: 1 };
    for (let i = 0; i < ch; i++) net.rechannel[i] = take();
    for (let l = 0; l < ks.length; l++) {
      const k = ks[l], conv = new Float64Array(ch * ch * k), bias = new Float64Array(ch), mix = new Float64Array(ch), l1 = new Float64Array(ch * ch), l1b = new Float64Array(ch);
      for (let i = 0; i < ch; i++) for (let j = 0; j < ch; j++) for (let t = 0; t < k; t++) conv[(i * ch + j) * k + t] = take();
      for (let i = 0; i < ch; i++) bias[i] = take();
      for (let i = 0; i < ch; i++) mix[i] = take();
      for (let i = 0; i < ch; i++) for (let j = 0; j < ch; j++) l1[i * ch + j] = take();
      for (let i = 0; i < ch; i++) l1b[i] = take();
      net.layers.push({ k, d: dil[l], conv, bias, mix, l1, l1b });
    }
    for (let j = 0; j < ch; j++) for (let t = 0; t < hk; t++) net.head[j * hk + t] = take();
    net.headBias = take();
    net.scale = take();
    if (p !== w.length) throw new NamError(`trailing weights (${w.length - p})`);
    info.channels = ch;
    info.layers = ks.length;
    info.weights = w.length;
    info.receptiveField = 1 + ks.reduce((s, k, i) => s + (k - 1) * dil[i], 0) + hk - 1;
    return { net, sampleRate: Number(d.sample_rate || json.sample_rate || 48e3), info };
  }
  function receptiveField(net) {
    return 1 + net.layers.reduce((s, L) => s + (L.k - 1) * L.d, 0) + net.hk - 1;
  }
  function renderNamBlocks(net, x, onProgress, prewarm = true, C2 = 2048) {
    const { ch, hk, slope, layers } = net, warm = prewarm ? receptiveField(net) : 0, total = warm + x.length;
    const lb = layers.map((L) => (L.k - 1) * L.d);
    const hin = layers.map((L, l) => Array.from({ length: ch }, () => new Float64Array(lb[l] + C2)));
    const W = layers.map((L) => Array.from({ length: L.k }, (_, tap) => {
      const m = new Float64Array(ch * ch);
      for (let i = 0; i < ch; i++) for (let j = 0; j < ch; j++) m[i * ch + j] = L.conv[(i * ch + j) * L.k + tap];
      return m;
    }));
    const sh = Array.from({ length: ch }, () => new Float64Array(hk - 1 + C2)), z = Array.from({ length: ch }, () => new Float64Array(C2)), a = Array.from({ length: ch }, () => new Float64Array(C2));
    const xb = new Float64Array(C2), y = new Float64Array(x.length);
    for (let s0 = 0; s0 < total; s0 += C2) {
      const n = Math.min(C2, total - s0);
      for (let t = 0; t < n; t++) {
        const g = s0 + t - warm;
        xb[t] = g >= 0 ? x[g] : 0;
      }
      for (let i = 0; i < ch; i++) {
        const r = net.rechannel[i], b = hin[0][i], o = lb[0];
        for (let t = 0; t < n; t++) b[o + t] = r * xb[t];
        sh[i].fill(0, hk - 1, hk - 1 + n);
      }
      for (let l = 0; l < layers.length; l++) {
        const L = layers[l], k = L.k, d = L.d, o = lb[l], H = hin[l];
        for (let i = 0; i < ch; i++) {
          const zi = z[i], bi = L.bias[i], mi = L.mix[i];
          for (let t = 0; t < n; t++) zi[t] = bi + mi * xb[t];
          for (let tap = 0; tap < k; tap++) {
            const wm = W[l][tap], off = o - (k - 1 - tap) * d;
            for (let j = 0; j < ch; j++) {
              const wv = wm[i * ch + j], hj = H[j];
              if (wv === 0) continue;
              for (let t = 0; t < n; t++) zi[t] += wv * hj[off + t];
            }
          }
        }
        for (let i = 0; i < ch; i++) {
          const zi = z[i], ai = a[i], si = sh[i], so = hk - 1;
          for (let t = 0; t < n; t++) {
            const v = zi[t];
            const q = v > 0 ? v : v * slope;
            ai[t] = q;
            si[so + t] += q;
          }
        }
        const next = l + 1 < layers.length ? hin[l + 1] : null, no = next ? lb[l + 1] : 0;
        for (let i = 0; i < ch; i++) {
          const out = next ? next[i] : null, hi = H[i], b = L.l1b[i];
          if (!out) continue;
          for (let t = 0; t < n; t++) out[no + t] = hi[o + t] + b;
          for (let j = 0; j < ch; j++) {
            const wv = L.l1[i * ch + j], aj = a[j];
            for (let t = 0; t < n; t++) out[no + t] += wv * aj[t];
          }
        }
        if (o) for (let i = 0; i < ch; i++) H[i].copyWithin(0, n, n + o);
      }
      for (let t = 0; t < n; t++) {
        const g = s0 + t - warm;
        if (g < 0) continue;
        let out = net.headBias;
        for (let j = 0; j < ch; j++) {
          const sj = sh[j];
          for (let tap = 0; tap < hk; tap++) out += net.head[j * hk + tap] * sj[t + tap];
        }
        y[g] = net.scale * out;
      }
      if (hk > 1) for (let i = 0; i < ch; i++) sh[i].copyWithin(0, n, n + hk - 1);
      if (onProgress) onProgress(Math.max(0, s0 + n - warm) / x.length);
    }
    return y;
  }

  // ../Frost-RU/web/converter/dsp.js
  var twiddleCache = /* @__PURE__ */ new Map();
  function twiddles(n) {
    let t = twiddleCache.get(n);
    if (!t) {
      t = { cos: new Float64Array(n / 2), sin: new Float64Array(n / 2) };
      for (let i = 0; i < n / 2; i++) {
        t.cos[i] = Math.cos(2 * Math.PI * i / n);
        t.sin[i] = Math.sin(2 * Math.PI * i / n);
      }
      twiddleCache.set(n, t);
    }
    return t;
  }
  function nextPow2(n) {
    let p = 1;
    while (p < n) p <<= 1;
    return p;
  }
  function fft(re, im, inverse = false) {
    const n = re.length;
    if (n & n - 1) throw new Error("fft size must be a power of two");
    for (let i = 1, j = 0; i < n; i++) {
      let bit = n >> 1;
      for (; j & bit; bit >>= 1) j ^= bit;
      j ^= bit;
      if (i < j) {
        let t = re[i];
        re[i] = re[j];
        re[j] = t;
        t = im[i];
        im[i] = im[j];
        im[j] = t;
      }
    }
    const tw = twiddles(n), sg = inverse ? 1 : -1;
    for (let len = 2; len <= n; len <<= 1) {
      const half = len >> 1, step = n / len;
      for (let i = 0; i < n; i += len) {
        for (let k = 0; k < half; k++) {
          const wr = tw.cos[k * step], wi = sg * tw.sin[k * step];
          const a = i + k, b = a + half;
          const xr = re[b] * wr - im[b] * wi, xi = re[b] * wi + im[b] * wr;
          re[b] = re[a] - xr;
          im[b] = im[a] - xi;
          re[a] += xr;
          im[a] += xi;
        }
      }
    }
  }
  function rfft(x, n) {
    const re = new Float64Array(n), im = new Float64Array(n);
    for (let i = 0; i < Math.min(n, x.length); i++) re[i] = x[i];
    fft(re, im);
    return { re: re.subarray(0, n / 2 + 1), im: im.subarray(0, n / 2 + 1) };
  }
  function firFilter(h, x) {
    const n = x.length, m = h.length, y = new Float64Array(n);
    if (m <= 64 || n < 4096) {
      for (let t = 0; t < n; t++) {
        let s = 0;
        const kmax = Math.min(m - 1, t);
        for (let k = 0; k <= kmax; k++) s += h[k] * x[t - k];
        y[t] = s;
      }
      return y;
    }
    const L = nextPow2(Math.max(4 * m, 8192)), B = L - m + 1;
    const hr = new Float64Array(L), hi = new Float64Array(L);
    hr.set(h);
    fft(hr, hi);
    const r = new Float64Array(L), i_ = new Float64Array(L);
    for (let s0 = 0; s0 < n; s0 += B) {
      r.fill(0);
      i_.fill(0);
      const cnt = Math.min(B, n - s0);
      for (let k = 0; k < cnt; k++) r[k] = x[s0 + k];
      fft(r, i_);
      for (let k = 0; k < L; k++) {
        const a = r[k] * hr[k] - i_[k] * hi[k], b = r[k] * hi[k] + i_[k] * hr[k];
        r[k] = a;
        i_[k] = b;
      }
      fft(r, i_, true);
      const lim = Math.min(L, n - s0);
      for (let k = 0; k < lim; k++) y[s0 + k] += r[k] / L;
    }
    return y;
  }
  function firAdjointInput(h, gy) {
    const n = gy.length, m = h.length, gx = new Float64Array(n);
    for (let t = 0; t < n; t++) {
      let s = 0;
      const kmax = Math.min(m - 1, n - 1 - t);
      for (let k = 0; k <= kmax; k++) s += h[k] * gy[t + k];
      gx[t] = s;
    }
    return gx;
  }
  function firAdjointTaps(x, gy, gh) {
    const n = gy.length, m = gh.length;
    for (let k = 0; k < m; k++) {
      let s = 0;
      for (let t = k; t < n; t++) s += gy[t] * x[t - k];
      gh[k] += s;
    }
  }
  function lfilter(b, a, x) {
    const n = x.length, y = new Float64Array(n), a0 = a[0], nb = b.length, na = a.length;
    for (let t = 0; t < n; t++) {
      let s = 0;
      for (let k = 0; k < nb && k <= t; k++) s += b[k] * x[t - k];
      for (let k = 1; k < na && k <= t; k++) s -= a[k] * y[t - k];
      y[t] = s / a0;
    }
    return y;
  }
  function sinc(x) {
    if (x === 0) return 1;
    const p = Math.PI * x;
    return Math.sin(p) / p;
  }
  function besselI0(x) {
    let s = 1, t = 1;
    for (let k = 1; k < 60; k++) {
      t *= (x / (2 * k)) ** 2;
      s += t;
      if (t < 1e-17 * s) break;
    }
    return s;
  }
  function firwin(numtaps, cutoff, window = "hamming") {
    const h = new Float64Array(numtaps), alpha = (numtaps - 1) / 2;
    for (let i = 0; i < numtaps; i++) {
      const m = i - alpha;
      let w;
      if (window === "hamming") w = 0.54 - 0.46 * Math.cos(2 * Math.PI * i / (numtaps - 1));
      else {
        const beta = window.kaiser, r = 2 * i / (numtaps - 1) - 1;
        w = besselI0(beta * Math.sqrt(Math.max(0, 1 - r * r))) / besselI0(beta);
      }
      h[i] = cutoff * sinc(cutoff * m) * w;
    }
    let s = 0;
    for (const v of h) s += v;
    for (let i = 0; i < numtaps; i++) h[i] /= s;
    return h;
  }
  function butterHighpass2(fc, fs) {
    const K = Math.tan(Math.PI * fc / fs), r2 = Math.SQRT2, n = 1 / (1 + r2 * K + K * K);
    return { b: [n, -2 * n, n], a: [1, 2 * (K * K - 1) * n, (1 - r2 * K + K * K) * n] };
  }
  function gcd(a, b) {
    while (b) [a, b] = [b, a % b];
    return a;
  }
  var resampleCache = /* @__PURE__ */ new Map();
  function resamplePoly(x, up, down) {
    const g = gcd(up, down);
    up /= g;
    down /= g;
    if (up === 1 && down === 1) return Float64Array.from(x);
    const key = up + "/" + down;
    let h = resampleCache.get(key);
    const maxRate = Math.max(up, down), halfLen = 10 * maxRate;
    if (!h) {
      h = firwin(2 * halfLen + 1, 1 / maxRate, { kaiser: 5 });
      for (let i = 0; i < h.length; i++) h[i] *= up;
      resampleCache.set(key, h);
    }
    const nPrePad = (down - halfLen % down) % down, nPreRemove = Math.floor((halfLen + nPrePad) / down);
    const hp = new Float64Array(nPrePad + h.length);
    hp.set(h, nPrePad);
    const nOut = Math.ceil(x.length * up / down), y = new Float64Array(nOut), L = hp.length;
    for (let m = 0; m < nOut; m++) {
      const p = (m + nPreRemove) * down;
      let nHi = Math.floor(p / up);
      if (nHi > x.length - 1) nHi = x.length - 1;
      let s = 0;
      for (let n = nHi; n >= 0; n--) {
        const k = p - n * up;
        if (k >= L) break;
        s += hp[k] * x[n];
      }
      y[m] = s;
    }
    return y;
  }
  function transfer(a, b, nf = 4096) {
    const hop = nf / 4, win = new Float64Array(nf);
    for (let i = 0; i < nf; i++) win[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / nf);
    const nb = nf / 2 + 1, Pr = new Float64Array(nb), Pi = new Float64Array(nb), Paa = new Float64Array(nb);
    const ar = new Float64Array(nf), ai = new Float64Array(nf), br = new Float64Array(nf), bi = new Float64Array(nf);
    let segs = 0;
    for (let s = 0; s + nf <= a.length; s += hop) {
      let ma = 0, mb = 0;
      for (let i = 0; i < nf; i++) {
        ma += a[s + i];
        mb += b[s + i];
      }
      ma /= nf;
      mb /= nf;
      for (let i = 0; i < nf; i++) {
        ar[i] = (a[s + i] - ma) * win[i];
        br[i] = (b[s + i] - mb) * win[i];
        ai[i] = 0;
        bi[i] = 0;
      }
      fft(ar, ai);
      fft(br, bi);
      for (let k = 0; k < nb; k++) {
        Pr[k] += ar[k] * br[k] + ai[k] * bi[k];
        Pi[k] += ar[k] * bi[k] - ai[k] * br[k];
        Paa[k] += ar[k] * ar[k] + ai[k] * ai[k];
      }
      segs++;
    }
    let mx = 0;
    for (const v of Paa) if (v > mx) mx = v;
    const out = new Float64Array(nb);
    for (let k = 0; k < nb; k++) out[k] = Math.hypot(Pr[k], Pi[k]) / (Paa[k] + 1e-20 * mx + 1e-30 * segs);
    return out;
  }

  // ../Frost-RU/web/converter/signals.js
  function rng(seed) {
    let s0, s1, s2, s3, z = seed >>> 0;
    const sm = () => {
      z = z + 2654435769 >>> 0;
      let t = z;
      t = Math.imul(t ^ t >>> 16, 569420461);
      t = Math.imul(t ^ t >>> 15, 1935289751);
      return (t ^ t >>> 15) >>> 0;
    };
    s0 = sm();
    s1 = sm();
    s2 = sm();
    s3 = sm();
    const next = () => {
      const r = Math.imul(Math.imul(s1, 5) << 7 | Math.imul(s1, 5) >>> 25, 9) >>> 0, t = s1 << 9 >>> 0;
      s2 ^= s0;
      s3 ^= s1;
      s1 ^= s2;
      s0 ^= s3;
      s2 ^= t;
      s3 = (s3 << 11 | s3 >>> 21) >>> 0;
      return r;
    };
    let spare = null;
    const random = () => (next() * 2 ** -32 + next()) * 2 ** -32;
    return {
      random,
      uniform: (lo, hi) => lo + (hi - lo) * random(),
      integers: (lo, hi) => lo + Math.floor(random() * (hi - lo)),
      normal(mu = 0, sd = 1) {
        if (spare !== null) {
          const v2 = spare;
          spare = null;
          return mu + sd * v2;
        }
        let u, v, s;
        do {
          u = 2 * random() - 1;
          v = 2 * random() - 1;
          s = u * u + v * v;
        } while (s >= 1 || s === 0);
        const m = Math.sqrt(-2 * Math.log(s) / s);
        spare = v * m;
        return mu + sd * u * m;
      }
    };
  }
  var clip = (x, c = 0.99) => {
    for (let i = 0; i < x.length; i++) x[i] = Math.max(-c, Math.min(c, x[i]));
    return x;
  };
  function pluck(rate, f, dur, amp, damp, r) {
    const L = Math.max(2, Math.floor(rate / f)), buf = new Float64Array(L), y = new Float64Array(dur);
    for (let i = 0; i < L; i++) buf[i] = r.uniform(-1, 1) * amp;
    for (let i = 0, k = 0; i < dur; i++) {
      y[i] = buf[k];
      const nk = (k + 1) % L;
      buf[k] = damp * 0.5 * (buf[k] + buf[nk]);
      k = nk;
    }
    return y;
  }
  function probes(rate) {
    const n5 = Math.round(rate * 5), ramp = new Float64Array(n5), sweep = new Float64Array(n5), r = rng(3);
    for (let i = 0; i < n5; i++) {
      const t = i / rate;
      ramp[i] = Math.sin(2 * Math.PI * 300 * t) * 10 ** ((-90 + 90 * t / 5) / 20);
      sweep[i] = 0.5623 * Math.sin(2 * Math.PI * 20 * 5 * ((1e4 / 20) ** (t / 5) - 1) / Math.log(1e4 / 20));
    }
    const noise = new Float64Array(Math.round(rate * 15)), sd = 10 ** (-70 / 20);
    for (let i = 0; i < noise.length; i++) noise[i] = r.normal(0, sd);
    return { ramp, noise, sweep };
  }
  function guitarish(seconds, rate, seed = 1) {
    const r = rng(seed), n = Math.round(seconds * rate), x = new Float64Array(n);
    let t = 0;
    while (t < n) {
      const kind = r.random(), dur = Math.floor(rate * r.uniform(0.25, 1.6));
      let seg = new Float64Array(dur);
      if (kind < 0.6) {
        const notes = r.integers(1, 4);
        for (let q = 0; q < notes; q++) {
          const f = 82.4 * 2 ** (r.integers(0, 30) / 12), amp = r.uniform(0.3, 1);
          const damp = r.random() > 0.25 ? r.uniform(0.99, 0.9995) : r.uniform(0.95, 0.985);
          const y = pluck(rate, f, dur, amp, damp, r);
          for (let i = 0; i < dur; i++) seg[i] += y[i] / notes;
        }
      } else if (kind < 0.8) {
        const f0 = r.uniform(40, 200), f1 = r.uniform(800, 9e3), T = dur / rate;
        for (let i = 0; i < dur; i++) {
          const tt = i / rate, ph = 2 * Math.PI * f0 * T * ((f1 / f0) ** (tt / T) - 1) / Math.log(f1 / f0);
          seg[i] = Math.sin(ph) * (0.5 - 0.5 * Math.cos(2 * Math.PI * i / (dur - 1)));
        }
      } else {
        const tau = rate * r.uniform(0.05, 0.5);
        for (let i = 0; i < dur; i++) seg[i] = r.normal(0, 0.3) * Math.exp(-i / tau);
      }
      const level = 10 ** (r.uniform(-30, 0) / 20) * 0.7, m = Math.min(dur, n - t);
      for (let i = 0; i < m; i++) x[t + i] += seg[i] * level;
      t += Math.floor(dur * r.uniform(0.6, 1.1));
    }
    return clip(x);
  }

  // ../Frost-RU/web/converter/sb.js
  var FS = 44100;
  var NF = 4096;
  var OSV = 2;
  var fgrid = Float64Array.from({ length: NF / 2 + 1 }, (_, k) => k * FS / NF);
  var HP = butterHighpass2(40, FS);
  function satFn(u, A, K) {
    return u > 0 ? A[0] * (1 - Math.exp(-K[0] * u)) : A[1] * (Math.exp(K[1] * u) - 1);
  }
  var SBModel = class {
    constructor(npre = 128, npost = 128) {
      this.pre = new Float64Array(npre);
      this.pre[0] = 1;
      this.post = new Float64Array(npost);
      this.post[0] = 1;
      this.g = 1;
      this.A = [0.7, 0.7];
      this.K = [10, 10];
    }
    mid(x) {
      const u = firFilter(this.pre, x);
      for (let i = 0; i < u.length; i++) u[i] *= this.g;
      const up = resamplePoly(u, OSV, 1);
      for (let i = 0; i < up.length; i++) up[i] = satFn(up[i], this.A, this.K);
      return resamplePoly(up, 1, OSV).subarray(0, x.length);
    }
    run(x) {
      return firFilter(this.post, lfilter(HP.b, HP.a, this.mid(x)));
    }
  };
  function smoothLog(h, frac = 1 / 6) {
    const n = h.length, l = new Float64Array(n), cs = new Float64Array(n + 1), o = new Float64Array(n);
    for (let i = 0; i < n; i++) {
      l[i] = Math.log(h[i] + 1e-12);
      cs[i + 1] = cs[i] + l[i];
    }
    const df = FS / NF;
    for (let i = 0; i < n; i++) {
      const f = fgrid[i];
      if (f < 20) {
        o[i] = l[i];
        continue;
      }
      const lo = f * 2 ** (-frac / 2), hi = f * 2 ** (frac / 2);
      const a = Math.ceil(lo / df - 1e-12), b = Math.min(n - 1, Math.floor(hi / df + 1e-12));
      o[i] = (cs[b + 1] - cs[a]) / (b - a + 1);
    }
    for (let i = 0; i < n; i++) o[i] = Math.exp(o[i]);
    return o;
  }
  function minphase(mag, n) {
    const re = new Float64Array(NF), im = new Float64Array(NF);
    for (let k = 0; k <= NF / 2; k++) re[k] = Math.log(Math.max(mag[k], 1e-6));
    for (let k = NF / 2 + 1; k < NF; k++) re[k] = re[NF - k];
    fft(re, im, true);
    for (let i = 0; i < NF; i++) {
      re[i] /= NF;
      im[i] = 0;
    }
    for (let i = 1; i < NF / 2; i++) re[i] *= 2;
    for (let i = NF / 2 + 1; i < NF; i++) re[i] = 0;
    fft(re, im);
    for (let k = 0; k < NF; k++) {
      const m = Math.exp(re[k]);
      re[k] = m * Math.cos(im[k]);
      im[k] = m * Math.sin(im[k]);
    }
    fft(re, im, true);
    const h = new Float64Array(n), kk = Math.max(8, Math.floor(n / 8));
    for (let i = 0; i < n; i++) h[i] = re[i] / NF;
    for (let i = 0; i < kk; i++) h[n - kk + i] *= 0.5 * (1 + Math.cos(Math.PI * i / kk));
    return h;
  }
  function magOf(h) {
    const { re, im } = rfft(h, NF);
    const m = new Float64Array(NF / 2 + 1);
    for (let k = 0; k < m.length; k++) m[k] = Math.hypot(re[k], im[k]);
    return m;
  }
  function melErr(y, t) {
    const s = smoothLog(transfer(y, t));
    let e = 0, c = 0;
    for (let k = 0; k < s.length; k++) if (fgrid[k] >= 80 && fgrid[k] <= 1e4) {
      e += Math.abs(20 * Math.log10(s[k]));
      c++;
    }
    return e / c;
  }
  function fitSaturation(m, xr, yr) {
    const b = Math.floor(0.1 * FS), P = [], N = [], U = [];
    for (let i = 0; i < xr.length - b; i += b) {
      let mx = -Infinity, mn = Infinity, u = 0;
      for (let k = i; k < i + b; k++) {
        if (yr[k] > mx) mx = yr[k];
        if (yr[k] < mn) mn = yr[k];
        if (Math.abs(xr[k]) > u) u = Math.abs(xr[k]);
      }
      P.push(Math.max(mx, 0));
      N.push(Math.min(mn, 0));
      U.push(u);
    }
    const Ap = Math.max(Math.max(...P), 1e-4), An = Math.max(-Math.min(...N), 1e-4), Umax = Math.max(...U);
    let su = 0, sp = 0, sn = 0;
    for (let i = 0; i < U.length; i++) if (U[i] < Umax * 10 ** (-60 / 20)) {
      su += U[i] * U[i];
      sp += U[i] * P[i];
      sn += U[i] * N[i];
    }
    let Kp = sp / su / Ap, Kn = -sn / su / An;
    const S = (u, kp, kn) => u > 0 ? Ap * (1 - Math.exp(-kp * u)) : An * (Math.exp(kn * u) - 1);
    for (const which of [0, 1]) {
      let best = null;
      for (let sc = 0.5; sc <= 2.001; sc += 0.05) {
        const kp = which === 0 ? Kp * sc : Kp, kn = which === 0 ? Kn : Kn * sc;
        let e = 0;
        for (let i = 0; i < U.length; i++) e += (P[i] - S(U[i], kp, kn)) ** 2 + (N[i] - S(-U[i], kp, kn)) ** 2;
        if (!best || e < best[0]) best = [e, kp, kn];
      }
      Kp = best[1];
      Kn = best[2];
    }
    m.A = [Ap, An];
    m.K = [Kp, Kn];
  }
  function fitSB(sig2, log = () => {
  }) {
    const { xr, yr, xn, yn, xs, ys, xa, ya } = sig2, m = new SBModel();
    fitSaturation(m, xr, yr);
    m.post = minphase(smoothLog(transfer(lfilter(HP.b, HP.a, m.mid(xn)), yn)), m.post.length);
    const a20x = xa.subarray(0, FS * 20), a20y = ya.subarray(0, FS * 20), a30x = xa.subarray(0, FS * 30), a30y = ya.subarray(0, FS * 30);
    const segs = [["sweep", xs, ys, "post", 3], ["noise", xn, yn, "pre", 2], ["audio", a30x, a30y, "post", 5], ["noise", xn, yn, "pre", 2]];
    let best = [1e9, null];
    for (const [name, x, y2, which, iters] of segs) {
      let step = 1;
      for (let it = 0; it < iters; it++) {
        const C2 = smoothLog(transfer(m.run(x), y2));
        for (let k = 0; k < C2.length; k++) C2[k] = Math.min(5, Math.max(0.2, C2[k])) ** step;
        const tgt = which === "post" ? m.post : m.pre, cur = smoothLog(magOf(tgt));
        for (let k = 0; k < cur.length; k++) cur[k] *= C2[k];
        if (which === "post") m.post = minphase(cur, m.post.length);
        else m.pre = minphase(cur, m.pre.length);
        const e = melErr(m.run(a20x), a20y);
        log(`SB ${name} ${it} ${e.toFixed(3)}`);
        if (e < best[0]) best = [e, [Float64Array.from(m.pre), Float64Array.from(m.post)]];
        else if (e > 1.2 * best[0]) {
          m.pre = Float64Array.from(best[1][0]);
          m.post = Float64Array.from(best[1][1]);
          step *= 0.5;
        }
        step *= 0.9;
      }
    }
    [m.pre, m.post] = best[1];
    const y = m.run(a30x);
    let p = 0, q = 0;
    for (let i = 0; i < y.length; i++) {
      p += a30y[i] ** 2;
      q += y[i] ** 2;
    }
    const sc = Math.sqrt(p / y.length / (q / y.length));
    for (let i = 0; i < m.post.length; i++) m.post[i] *= sc;
    return m;
  }

  // ../Frost-RU/web/converter/refine.js
  var OS = 2;
  var NAA = 20;
  var AA = firwin(NAA, 0.9 / OS);
  var NPRE = 128;
  var NMID = 32;
  function makeParams(sb) {
    const npost = sb.post.length;
    const L = { pre: [0, NPRE], g: [NPRE, 1], ea: [NPRE + 1, 1], ek: [NPRE + 2, 2], lA0: [NPRE + 4, 2], lK0: [NPRE + 6, 2], lA1: [NPRE + 8, 2], lK1: [NPRE + 10, 2], mid: [NPRE + 12, NMID] };
    L.post = [NPRE + 12 + NMID, npost];
    const n = L.post[0] + npost, v = new Float64Array(n), view = (k) => v.subarray(L[k][0], L[k][0] + L[k][1]);
    view("pre").set(sb.pre);
    view("g")[0] = sb.g;
    view("ea")[0] = -5;
    view("lA0").set([Math.log(sb.A[0]), Math.log(sb.A[1])]);
    view("lK0").set([Math.log(sb.K[0]), Math.log(sb.K[1])]);
    view("lA1").set([Math.log(8), Math.log(8)]);
    view("lK1").set([Math.log(1 / 8), Math.log(1 / 8)]);
    view("mid")[0] = 1;
    const imp = new Float64Array(npost);
    imp[0] = 1;
    view("post").set(firFilter(sb.post, lfilter(HP.b, HP.a, imp)));
    return { v, L, view, rf: NPRE + npost + NMID + 2 * NAA / OS };
  }
  var sig = (z) => 1 / (1 + Math.exp(-z));
  function forward(P, x, keep = true) {
    const { view } = P, N = x.length, pre = view("pre"), g = view("g")[0], a = sig(view("ea")[0]), ek = view("ek");
    const u0 = firFilter(pre, x), u = new Float64Array(N);
    for (let t = 0; t < N; t++) u[t] = g * u0[t];
    const e = new Float64Array(N);
    let s = 0;
    for (let t = 0; t < N; t++) {
      s = a * Math.abs(u[t]) + (1 - a) * s;
      e[t] = s;
    }
    const tape = { x, u0, u, e, a, stages: [] };
    let cur = u;
    for (let i = 0; i < 2; i++) {
      const A = [Math.exp(view("lA" + i)[0]), Math.exp(view("lA" + i)[1])], K = [Math.exp(view("lK" + i)[0]), Math.exp(view("lK" + i)[1])];
      const up = new Float64Array(2 * N);
      for (let t = 0; t < N; t++) up[2 * t] = OS * (cur[t] - ek[i] * e[t]);
      const c1 = firFilter(AA, up), w = new Float64Array(2 * N);
      for (let t = 0; t < 2 * N; t++) {
        const v = c1[t];
        w[t] = v > 0 ? A[0] * (1 - Math.exp(-K[0] * v)) : A[1] * (Math.exp(K[1] * v) - 1);
      }
      const c2 = firFilter(AA, w), dn = new Float64Array(N);
      for (let t = 0; t < N; t++) dn[t] = c2[2 * t];
      const st = { A, K, c1, dn };
      tape.stages.push(st);
      cur = i === 0 ? firFilter(view("mid"), dn) : dn;
    }
    tape.last = cur;
    const y = firFilter(view("post"), cur);
    return keep ? { y, tape } : { y };
  }
  function backward(P, tape, gy) {
    const { view, L } = P, G = new Float64Array(P.v.length), gv = (k) => G.subarray(L[k][0], L[k][0] + L[k][1]);
    const N = gy.length, ek = view("ek");
    firAdjointTaps(tape.last, gy, gv("post"));
    let gcur = firAdjointInput(view("post"), gy);
    const ge = new Float64Array(N);
    for (let i = 1; i >= 0; i--) {
      const st = tape.stages[i];
      let gdn = gcur;
      if (i === 0) {
        firAdjointTaps(st.dn, gcur, gv("mid"));
        gdn = firAdjointInput(view("mid"), gcur);
      }
      const gc2 = new Float64Array(2 * N);
      for (let t = 0; t < N; t++) gc2[2 * t] = gdn[t];
      const gw = firAdjointInput(AA, gc2), gc1 = new Float64Array(2 * N), { A, K, c1 } = st;
      let dlA0 = 0, dlA1 = 0, dlK0 = 0, dlK1 = 0;
      for (let t = 0; t < 2 * N; t++) {
        const v = c1[t], g2 = gw[t];
        if (g2 === 0) continue;
        if (v > 0) {
          const ex = Math.exp(-K[0] * v);
          gc1[t] = g2 * A[0] * K[0] * ex;
          dlA0 += g2 * A[0] * (1 - ex);
          dlK0 += g2 * K[0] * A[0] * v * ex;
        } else {
          const ex = Math.exp(K[1] * v);
          gc1[t] = g2 * A[1] * K[1] * ex;
          dlA1 += g2 * A[1] * (ex - 1);
          dlK1 += g2 * K[1] * A[1] * v * ex;
        }
      }
      gv("lA" + i)[0] += dlA0;
      gv("lA" + i)[1] += dlA1;
      gv("lK" + i)[0] += dlK0;
      gv("lK" + i)[1] += dlK1;
      const gup = firAdjointInput(AA, gc1), gin = new Float64Array(N);
      let dek = 0;
      for (let t = 0; t < N; t++) {
        const q = OS * gup[2 * t];
        gin[t] = q;
        dek -= q * tape.e[t];
        ge[t] -= ek[i] * q;
      }
      gv("ek")[i] += dek;
      gcur = gin;
    }
    const { u, u0, e, a, x } = tape, gu = gcur;
    let lam = 0, da = 0;
    for (let t = N - 1; t >= 0; t--) {
      lam = ge[t] + (1 - a) * lam;
      const au = Math.abs(u[t]);
      da += lam * (au - (t ? e[t - 1] : 0));
      gu[t] += (u[t] > 0 ? 1 : u[t] < 0 ? -1 : 0) * a * lam;
    }
    gv("ea")[0] += da * a * (1 - a);
    let dg = 0;
    const gu0 = new Float64Array(N), g = view("g")[0];
    for (let t = 0; t < N; t++) {
      dg += gu[t] * u0[t];
      gu0[t] = g * gu[t];
    }
    gv("g")[0] += dg;
    firAdjointTaps(x, gu0, gv("pre"));
    return G;
  }
  var winCache = /* @__PURE__ */ new Map();
  function hann(n) {
    let w = winCache.get(n);
    if (!w) {
      w = Float64Array.from({ length: n }, (_, i) => 0.5 - 0.5 * Math.cos(2 * Math.PI * i / n));
      winCache.set(n, w);
    }
    return w;
  }
  function reflectPad(x, p) {
    const M = x.length, o = new Float64Array(M + 2 * p);
    for (let j = 0; j < p; j++) o[j] = x[p - j];
    o.set(x, p);
    for (let j = 0; j < p; j++) o[p + M + j] = x[M - 2 - j];
    return o;
  }
  function reflectFold(g, p, M) {
    const o = g.slice(p, p + M);
    for (let j = 0; j < p; j++) {
      o[p - j] += g[j];
      o[M - 2 - j] += g[p + M + j];
    }
    return o;
  }
  function stftMag(x, n) {
    const hop = n / 4, pad = reflectPad(x, n / 2), F = 1 + Math.floor(x.length / hop), K = n / 2 + 1, w = hann(n);
    const mag = new Float64Array(F * K), Re = new Float64Array(F * K), Im = new Float64Array(F * K), re = new Float64Array(n), im = new Float64Array(n);
    for (let f = 0; f < F; f++) {
      for (let i = 0; i < n; i++) {
        re[i] = pad[f * hop + i] * w[i];
        im[i] = 0;
      }
      fft(re, im);
      for (let k = 0; k < K; k++) {
        const o = f * K + k;
        Re[o] = re[k];
        Im[o] = im[k];
        mag[o] = Math.hypot(re[k], im[k]);
      }
    }
    return { mag, Re, Im, F, K, padLen: pad.length };
  }
  function specLoss(p, t, withGrad = true) {
    const M = p.length;
    let loss = 0;
    const grad = withGrad ? new Float64Array(M) : null;
    for (const n of [512, 2048]) {
      const P = stftMag(p, n), T = stftMag(t, n), cnt = P.F * P.K;
      let l = 0;
      const gpad = withGrad ? new Float64Array(P.padLen) : null;
      const re = new Float64Array(n), im = new Float64Array(n), w = hann(n), hop = n / 4;
      for (let f = 0; f < P.F; f++) {
        if (withGrad) {
          re.fill(0);
          im.fill(0);
        }
        for (let k = 0; k < P.K; k++) {
          const o = f * P.K + k, d = Math.log(P.mag[o] + 1e-4) - Math.log(T.mag[o] + 1e-4);
          l += Math.abs(d);
          if (withGrad && P.mag[o] > 0) {
            const gm = (d > 0 ? 1 : d < 0 ? -1 : 0) / (P.mag[o] + 1e-4) / cnt;
            re[k] = gm * P.Re[o] / P.mag[o];
            im[k] = gm * P.Im[o] / P.mag[o];
          }
        }
        if (withGrad) {
          fft(re, im, true);
          for (let i = 0; i < n; i++) gpad[f * hop + i] += re[i] * w[i];
        }
      }
      loss += l / cnt;
      if (withGrad) {
        const gf = reflectFold(gpad, n / 2, M);
        for (let i = 0; i < M; i++) grad[i] += gf[i];
      }
    }
    let pp = 0, tt = 0;
    for (let i = 0; i < M; i++) {
      pp += p[i] * p[i];
      tt += t[i] * t[i];
    }
    pp /= M;
    tt /= M;
    const dl = Math.log(pp + 1e-9) - Math.log(tt + 1e-9);
    loss += Math.abs(dl);
    if (withGrad) {
      const c = (dl > 0 ? 1 : dl < 0 ? -1 : 0) / (pp + 1e-9) * 2 / M;
      for (let i = 0; i < M; i++) grad[i] += c * p[i];
    }
    return { loss, grad };
  }
  function batchGrad(P, xa, ya, starts, seg) {
    const w = P.rf, G = new Float64Array(P.v.length);
    let loss = 0;
    for (const s of starts) {
      const x = xa.subarray(s, s + seg + w), t = ya.subarray(s + w, s + seg + w);
      const { y, tape } = forward(P, x), r = specLoss(y.subarray(w), t);
      const gy = new Float64Array(seg + w);
      gy.set(r.grad, w);
      const g = backward(P, tape, gy);
      for (let i = 0; i < G.length; i++) G[i] += g[i] / starts.length;
      loss += r.loss / starts.length;
    }
    return { loss, grad: G };
  }
  async function train(P, xa, ya, { steps = 1500, seg = 16384, batch = 8, lr = 1e-3, seed = 0, gradFn = null, onStep = null } = {}) {
    const r = rng(1e3 + seed), n = P.v.length, m = new Float64Array(n), v = new Float64Array(n), b1 = 0.9, b2 = 0.999, eps = 1e-8;
    const hi = xa.length - seg - P.rf - 1;
    let t = 0;
    for (let s = 0; s < steps; s++) {
      const starts = Array.from({ length: batch }, () => r.integers(0, hi));
      const { loss, grad } = gradFn ? await gradFn(P.v, starts, seg) : batchGrad(P, xa, ya, starts, seg);
      if (!Number.isFinite(loss) || grad.some((x) => !Number.isFinite(x))) {
        if (onStep) onStep(s, NaN);
        continue;
      }
      let norm = 0;
      for (const x of grad) norm += x * x;
      norm = Math.sqrt(norm);
      const clip2 = Math.min(1, 1 / (norm + 1e-6)), lrS = 0.5 * lr * (1 + Math.cos(Math.PI * s / steps));
      t++;
      for (let i = 0; i < n; i++) {
        const g = grad[i] * clip2;
        m[i] = b1 * m[i] + (1 - b1) * g;
        v[i] = b2 * v[i] + (1 - b2) * g * g;
        P.v[i] -= lrS * (m[i] / (1 - b1 ** t)) / (Math.sqrt(v[i] / (1 - b2 ** t)) + eps);
      }
      if (onStep) onStep(s, loss);
    }
    return P;
  }
  function exportModel(P) {
    const { view } = P, ex = (k) => [Math.exp(view(k)[0]), Math.exp(view(k)[1])];
    return {
      pre: Float64Array.from(view("pre")),
      mid: Float64Array.from(view("mid")),
      post: Float64Array.from(view("post")),
      g: view("g")[0],
      A: [ex("lA0"), ex("lA1")],
      K: [ex("lK0"), ex("lK1")],
      ea: sig(view("ea")[0]),
      ek: [view("ek")[0], view("ek")[1]]
    };
  }

  // ../Frost-RU/web/converter/iir.js
  var FS2 = 44100;
  var NW = 4096;
  var C = class {
    constructor(re, im = 0) {
      this.re = re;
      this.im = im;
    }
  };
  var cadd = (a, b) => new C(a.re + b.re, a.im + b.im);
  var csub = (a, b) => new C(a.re - b.re, a.im - b.im);
  var cmul = (a, b) => new C(a.re * b.re - a.im * b.im, a.re * b.im + a.im * b.re);
  var cdiv = (a, b) => {
    const d = b.re * b.re + b.im * b.im;
    return new C((a.re * b.re + a.im * b.im) / d, (a.im * b.re - a.re * b.im) / d);
  };
  var cabs = (a) => Math.hypot(a.re, a.im);
  function roots(p) {
    let q = Array.from(p);
    while (q.length > 1 && q[0] === 0) q.shift();
    const n = q.length - 1;
    if (n < 1) return [];
    const c = q.map((v) => v / q[0]);
    const ev = (z2) => {
      let v = new C(1), d = new C(0);
      for (let k = 1; k <= n; k++) {
        d = cadd(cmul(d, z2), v);
        v = cadd(cmul(v, z2), new C(c[k]));
      }
      return [v, d];
    };
    let R = 0;
    for (let k = 1; k <= n; k++) R = Math.max(R, Math.abs(c[k]) ** (1 / k));
    R = 2 * R + 1e-3;
    let z = Array.from({ length: n }, (_, k) => new C(R * Math.cos(2 * Math.PI * k / n + 0.4), R * Math.sin(2 * Math.PI * k / n + 0.4)));
    for (let it = 0; it < 500; it++) {
      let moved = 0;
      const nz = z.map((zi, i) => {
        const [v, d] = ev(zi);
        if (cabs(v) === 0) return zi;
        const ratio = cdiv(v, d);
        let s = new C(0);
        for (let j = 0; j < n; j++) if (j !== i) s = cadd(s, cdiv(new C(1), csub(zi, z[j])));
        const w = cdiv(ratio, csub(new C(1), cmul(ratio, s)));
        moved = Math.max(moved, cabs(w) / Math.max(1, cabs(zi)));
        return csub(zi, w);
      });
      z = nz;
      if (moved < 1e-15) break;
    }
    return z.map((zi) => {
      for (let k = 0; k < 3; k++) {
        const [v, d] = ev(zi);
        if (cabs(d) > 0) zi = csub(zi, cdiv(v, d));
      }
      return zi;
    });
  }
  function poly(rs) {
    let c = [new C(1)];
    for (const r of rs) {
      const o = Array(c.length + 1).fill(0).map(() => new C(0));
      for (let k = 0; k < c.length; k++) {
        o[k] = cadd(o[k], c[k]);
        o[k + 1] = csub(o[k + 1], cmul(c[k], r));
      }
      c = o;
    }
    return c.map((v) => v.re);
  }
  function lstsq(M, b, rows, cols) {
    const A = M.map((r) => Float64Array.from(r)), y = Float64Array.from(b);
    for (let k = 0; k < cols; k++) {
      let nrm = 0;
      for (let i = k; i < rows; i++) nrm += A[i][k] ** 2;
      nrm = Math.sqrt(nrm);
      if (nrm === 0) continue;
      const alpha = A[k][k] > 0 ? -nrm : nrm, v = new Float64Array(rows);
      for (let i = k; i < rows; i++) v[i] = A[i][k];
      v[k] -= alpha;
      let vv = 0;
      for (let i = k; i < rows; i++) vv += v[i] * v[i];
      if (vv === 0) continue;
      for (let j = k; j < cols; j++) {
        let s2 = 0;
        for (let i = k; i < rows; i++) s2 += v[i] * A[i][j];
        s2 = 2 * s2 / vv;
        for (let i = k; i < rows; i++) A[i][j] -= s2 * v[i];
      }
      let s = 0;
      for (let i = k; i < rows; i++) s += v[i] * y[i];
      s = 2 * s / vv;
      for (let i = k; i < rows; i++) y[i] -= s * v[i];
    }
    const x = new Float64Array(cols);
    for (let k = cols - 1; k >= 0; k--) {
      let s = y[k];
      for (let j = k + 1; j < cols; j++) s -= A[k][j] * x[j];
      x[k] = A[k][k] !== 0 ? s / A[k][k] : 0;
    }
    return x;
  }
  var grid = (() => {
    const W = new Float64Array(NW), wt = new Float64Array(NW);
    let s = 0;
    for (let i = 0; i < NW; i++) {
      W[i] = Math.PI * (i + 1) / NW;
      const f = W[i] * FS2 / (2 * Math.PI);
      wt[i] = f > 30 && f < 18e3 ? 1 / f : 0;
      s += wt[i];
    }
    for (let i = 0; i < NW; i++) wt[i] /= s;
    return { W, wt };
  })();
  function freqz(b, a, W) {
    return Array.from(W, (w) => {
      let nr = 0, ni = 0, dr = 0, di = 0;
      for (let k = 0; k < b.length; k++) {
        nr += b[k] * Math.cos(w * k);
        ni -= b[k] * Math.sin(w * k);
      }
      for (let k = 0; k < a.length; k++) {
        dr += a[k] * Math.cos(w * k);
        di -= a[k] * Math.sin(w * k);
      }
      return cdiv(new C(nr, ni), new C(dr, di));
    });
  }
  function fitCascade(h, K, iters = 12) {
    const n = 2 * K, { W, wt } = grid, H = freqz(h, [1], W);
    const w = H.map((hv, i) => Math.sqrt(wt[i]) / (cabs(hv) + 1e-9));
    const Zr = Array.from(W, (x) => Float64Array.from({ length: n + 1 }, (_, k) => Math.cos(x * k)));
    const Zi = Array.from(W, (x) => Float64Array.from({ length: n + 1 }, (_, k) => -Math.sin(x * k)));
    let a = new Float64Array(n + 1);
    a[0] = 1;
    let b = new Float64Array(n + 1);
    for (let it = 0; it < iters; it++) {
      const rows = [], rhs = [];
      for (let i = 0; i < NW; i++) {
        let ar = 0, ai = 0;
        for (let k = 0; k <= n; k++) {
          ar += Zr[i][k] * a[k];
          ai += Zi[i][k] * a[k];
        }
        const sw = w[i] / Math.max(Math.hypot(ar, ai), 1e-6), hr = H[i].re, hi = H[i].im;
        const re = new Float64Array(2 * n + 1), im = new Float64Array(2 * n + 1);
        for (let k = 0; k <= n; k++) {
          re[k] = Zr[i][k] * sw;
          im[k] = Zi[i][k] * sw;
        }
        for (let k = 1; k <= n; k++) {
          re[n + k] = -(hr * Zr[i][k] - hi * Zi[i][k]) * sw;
          im[n + k] = -(hr * Zi[i][k] + hi * Zr[i][k]) * sw;
        }
        rows.push(re);
        rhs.push(hr * sw);
        rows.push(im);
        rhs.push(hi * sw);
      }
      const sol = lstsq(rows, rhs, rows.length, 2 * n + 1);
      b = sol.subarray(0, n + 1);
      a = new Float64Array(n + 1);
      a[0] = 1;
      a.set(sol.subarray(n + 1), 1);
      let r = roots(a);
      if (r.some((z) => cabs(z) > 0.999)) {
        r = r.map((z) => cabs(z) > 0.999 ? cdiv(new C(0.999), new C(z.re, -z.im)) : z);
        a = Float64Array.from(poly(r));
      }
    }
    const Hf = freqz(b, a, W);
    let err = 0;
    for (let i = 0; i < NW; i++) {
      const d = csub(Hf[i], H[i]);
      err += wt[i] * (d.re ** 2 + d.im ** 2) / (cabs(H[i]) ** 2 + 1e-12);
    }
    return { sos: toSos(b, a), err };
  }
  function quadratics(rs) {
    const cpx = rs.filter((z) => Math.abs(z.im) > 1e-9 * Math.max(1, cabs(z)) && z.im > 0), real = rs.filter((z) => Math.abs(z.im) <= 1e-9 * Math.max(1, cabs(z))).map((z) => z.re);
    const q = cpx.map((z) => ({ c1: -2 * z.re, c2: z.re * z.re + z.im * z.im, r: cabs(z) }));
    real.sort((x, y) => Math.abs(y) - Math.abs(x));
    for (let i = 0; i < real.length; i += 2) {
      if (i + 1 < real.length) q.push({ c1: -(real[i] + real[i + 1]), c2: real[i] * real[i + 1], r: Math.max(Math.abs(real[i]), Math.abs(real[i + 1])) });
      else q.push({ c1: -real[i], c2: 0, r: Math.abs(real[i]) });
    }
    return q;
  }
  function toSos(b, a) {
    let lead = 0;
    while (lead < b.length - 1 && Math.abs(b[lead]) < 1e-300) lead++;
    const k = b[lead] / a[0], zs = quadratics(roots(b.slice(lead))), ps = quadratics(roots(a));
    ps.sort((x, y) => x.r - y.r);
    const used = /* @__PURE__ */ new Set(), sec = [];
    for (let s = ps.length - 1; s >= 0; s--) {
      let best = -1, bd = Infinity;
      zs.forEach((z2, i) => {
        if (used.has(i)) return;
        const d = Math.abs(z2.c1 - ps[s].c1) + Math.abs(z2.c2 - ps[s].c2);
        if (d < bd) {
          bd = d;
          best = i;
        }
      });
      const z = best >= 0 ? zs[best] : { c1: 0, c2: 0 };
      if (best >= 0) used.add(best);
      sec[s] = [1, z.c1, z.c2, 1, ps[s].c1, ps[s].c2];
    }
    sec[0][0] *= k;
    sec[0][1] *= k;
    sec[0][2] *= k;
    return sec;
  }

  // ../Frost-RU/web/converter/record.js
  var RECORD_BYTES = 400;
  var SOS = 4;
  var AA_TAPS = 20;
  var CRC = (() => {
    const t = new Uint32Array(256);
    for (let n = 0; n < 256; n++) {
      let c = n;
      for (let k = 0; k < 8; k++) c = c & 1 ? 3988292384 ^ c >>> 1 : c >>> 1;
      t[n] = c >>> 0;
    }
    return t;
  })();
  function crc32(bytes) {
    let c = 4294967295;
    for (const b of bytes) c = CRC[(c ^ b) & 255] ^ c >>> 8;
    return (c ^ 4294967295) >>> 0;
  }
  function packRecord(name, m) {
    const out = new Uint8Array(RECORD_BYTES), v = new DataView(out.buffer);
    const raw = new TextEncoder().encode(name.replace(/[^\x20-\x7e]/g, "?")).subarray(0, 15);
    out.set(raw, 0);
    let o = 16;
    const u32 = (x) => {
      v.setUint32(o, x, true);
      o += 4;
    }, f32 = (x) => {
      if (!Number.isFinite(x)) throw new Error("non-finite model value");
      v.setFloat32(o, x, true);
      o += 4;
    };
    for (const k of ["pre", "mid", "post"]) {
      if (m[k].length > SOS) throw new Error(`${k}: at most ${SOS} sections`);
      u32(m[k].length);
    }
    for (const k of ["pre", "mid", "post"]) for (let s = 0; s < SOS; s++) {
      const r = m[k][s];
      if (r && Math.abs(r[3] - 1) > 1e-12) throw new Error("sections must have a0 = 1");
      for (const x of r ? [r[0], r[1], r[2], r[4], r[5]] : [0, 0, 0, 0, 0]) f32(x);
    }
    [m.g, m.A[0][0], m.A[1][0], m.A[0][1], m.A[1][1], m.K[0][0], m.K[1][0], m.K[0][1], m.K[1][1], m.ea, m.ek[0], m.ek[1]].forEach(f32);
    if (m.aa.length !== AA_TAPS) throw new Error("aa must have 20 taps");
    m.aa.forEach(f32);
    if (o !== RECORD_BYTES - 4) throw new Error("record layout");
    v.setUint32(o, crc32(out.subarray(0, o)), true);
    return out;
  }

  // ../Frost-RU/web/converter/convert.js
  var DEFAULTS = { trainSeconds: 90, steps: 1500, sections: [3, 1, 3] };
  var GP5_INPUT_DBU = 8;
  function inputCalibration(namJson, opts = {}) {
    var _a, _b;
    const dbu = Number((_a = namJson == null ? void 0 : namJson.metadata) == null ? void 0 : _a.input_level_dbu);
    if (opts.matchInput === false || !Number.isFinite(dbu)) return { gain: 1, db: 0, captureDbu: Number.isFinite(dbu) ? dbu : null, applied: false };
    const db = ((_b = opts.gp5InputDbu) != null ? _b : GP5_INPUT_DBU) - dbu;
    return { gain: 10 ** (db / 20), db, captureDbu: dbu, applied: true };
  }
  var to44 = (x, rate) => rate === FS ? Float64Array.from(x) : resamplePoly(x, FS, rate);
  function renderTeacher(namJson, opts = {}, log = () => {
  }) {
    var _a;
    const { net, sampleRate, info } = loadNam(namJson);
    const rate = Math.round(sampleRate), p = probes(rate), out = {}, cal = inputCalibration(namJson, opts);
    info.input = cal;
    const ta = opts.trainAudio, tr = ta && Math.round(ta.rate);
    const train2 = ta ? tr === rate ? Float64Array.from(ta.x) : resamplePoly(ta.x, rate, tr) : guitarish((_a = opts.trainSeconds) != null ? _a : DEFAULTS.trainSeconds, rate, 1);
    let done = 0;
    const total = p.ramp.length + p.noise.length + p.sweep.length + train2.length;
    const run = (k, x) => {
      const y = renderNamBlocks(net, cal.applied ? x.map((v) => v * cal.gain) : x, (f) => log({ stage: "teacher", progress: (done + f * x.length) / total }));
      done += x.length;
      out["x" + k] = to44(x, rate);
      out["y" + k] = to44(y, rate);
    };
    run("r", p.ramp);
    run("n", p.noise);
    run("s", p.sweep);
    run("a", train2);
    return { sig: out, info, rate, inputGain: cal.gain };
  }
  async function fitRecord(sig2, name, opts = {}, log = () => {
  }) {
    var _a, _b;
    const sb = fitSB(sig2, (s) => log({ stage: "baseline", note: s }));
    const P = makeParams(sb), steps = (_a = opts.steps) != null ? _a : DEFAULTS.steps;
    await train(P, sig2.xa, sig2.ya, { steps, gradFn: opts.gradFn, onStep: (s, loss) => log({ stage: "refine", step: s, steps, loss }) });
    const m = exportModel(P), [kp, km, ko] = (_b = opts.sections) != null ? _b : DEFAULTS.sections, fit = {};
    const cas = (k, K) => {
      const r = fitCascade(m[k], K);
      fit[k] = r.err;
      return r.sos;
    };
    const model = { pre: cas("pre", kp), mid: cas("mid", km), post: cas("post", ko), g: m.g, A: m.A, K: m.K, ea: m.ea, ek: m.ek, aa: Array.from(AA) };
    log({ stage: "iir", fit });
    return { record: packRecord(name, model), model, fir: m, sb, fitError: fit };
  }
  async function convert(namJson, name, opts = {}, log = () => {
  }) {
    const { sig: sig2, info } = renderTeacher(namJson, opts, log);
    return { ...await fitRecord(sig2, name, opts, log), info };
  }

  // ../Frost-RU/web/pedal.js?v=1.12.0
  var CRC32 = (() => {
    const t = new Uint32Array(256);
    for (let n = 0; n < 256; n++) {
      let c = n;
      for (let k = 0; k < 8; k++) c = c & 1 ? 3988292384 ^ c >>> 1 : c >>> 1;
      t[n] = c >>> 0;
    }
    return t;
  })();
  function crc322(b) {
    let c = 4294967295;
    for (const x of b) c = CRC32[(c ^ x) & 255] ^ c >>> 8;
    return (c ^ 4294967295) >>> 0;
  }

  // ../Frost-RU/web/ir.js
  function irResponseGain(h) {
    const re = new Float64Array(1024), im = new Float64Array(1024);
    re.set(h);
    for (let i = 1, j = 0; i < 1024; i++) {
      let bit = 512;
      while (j & bit) {
        j ^= bit;
        bit >>= 1;
      }
      j ^= bit;
      if (i < j) {
        const t = re[i];
        re[i] = re[j];
        re[j] = t;
      }
    }
    for (let n = 2; n <= 1024; n *= 2) {
      const cr = Math.cos(2 * Math.PI / n), ci = -Math.sin(2 * Math.PI / n);
      for (let start = 0; start < 1024; start += n) {
        let wr = 1, wi = 0;
        for (let k = 0; k < n / 2; k++) {
          const a = start + k, b = a + n / 2, tr = wr * re[b] - wi * im[b], ti = wr * im[b] + wi * re[b], ar = re[a], ai = im[a];
          re[a] = ar + tr;
          im[a] = ai + ti;
          re[b] = ar - tr;
          im[b] = ai - ti;
          const next = wr * cr - wi * ci;
          wi = wr * ci + wi * cr;
          wr = next;
        }
      }
    }
    let peak = 0, l1 = 0;
    for (let i = 0; i <= 512; i++) peak = Math.max(peak, Math.hypot(re[i], im[i]));
    for (const v of h) l1 += Math.abs(v);
    if (!(peak > 0) || !Number.isFinite(peak)) throw new Error("IR response is invalid");
    return Math.min(1 / peak, 7.999 / l1);
  }
  function readWav(bytes, maxSeconds = 10, what = "IR") {
    const b = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes), d = new DataView(b.buffer, b.byteOffset, b.byteLength);
    const str = (o, n) => String.fromCharCode(...b.subarray(o, o + n));
    if (b.length < 12 || str(0, 4) !== "RIFF" || str(8, 4) !== "WAVE") throw new Error("Not a RIFF/WAVE file");
    let fmt, data;
    for (let p = 12; p + 8 <= b.length; ) {
      const n = d.getUint32(p + 4, true), o = p + 8, id = str(p, 4);
      if (o + n > b.length) throw new Error("Truncated WAV chunk");
      if (id === "fmt ") {
        if (n < 16) throw new Error("Short WAV format");
        let tag2 = d.getUint16(o, true);
        if (tag2 === 65534) {
          if (n < 40) throw new Error("Short extensible WAV format");
          tag2 = d.getUint16(o + 24, true);
        }
        fmt = { tag: tag2, channels: d.getUint16(o + 2, true), rate: d.getUint32(o + 4, true), align: d.getUint16(o + 12, true), bits: d.getUint16(o + 14, true) };
      } else if (id === "data") data = [o, n];
      p = o + n + (n & 1);
    }
    if (!fmt || !data) throw new Error("WAV needs format and data");
    const { tag, channels, rate, align, bits } = fmt, width = bits / 8;
    if (!channels || channels > 256 || rate < 1e3 || rate > 768e3 || align !== channels * width || !(tag === 1 && [8, 16, 24, 32].includes(bits) || tag === 3 && [32, 64].includes(bits))) throw new Error("Unsupported WAV encoding");
    const frames = data[1] / align;
    if (!Number.isInteger(frames) || frames < 1 || frames > rate * maxSeconds) throw new Error(`${what} must be 1 sample to ${maxSeconds} seconds`);
    const x = new Float64Array(frames);
    for (let f = 0; f < frames; f++) {
      let sum = 0;
      for (let c = 0; c < channels; c++) {
        const o = data[0] + f * align + c * width;
        let v;
        if (tag === 3) v = bits === 32 ? d.getFloat32(o, true) : d.getFloat64(o, true);
        else if (bits === 8) v = (b[o] - 128) / 128;
        else if (bits === 16) v = d.getInt16(o, true) / 32768;
        else if (bits === 24) v = ((b[o] | b[o + 1] << 8 | b[o + 2] << 16) << 8 >> 8) / 8388608;
        else v = d.getInt32(o, true) / 2147483648;
        if (!Number.isFinite(v)) throw new Error("Non-finite IR sample");
        sum += v;
      }
      x[f] = sum / channels;
    }
    return { rate, x };
  }
  function resample(x, rate) {
    if (rate === 44100) return Float64Array.from(x);
    const ratio = 44100 / rate, cut = Math.min(1, ratio) * 0.95, half = 32 / cut, y = new Float64Array(Math.ceil(x.length * ratio));
    for (let i = 0; i < y.length; i++) {
      const t = i / ratio;
      for (let k = Math.max(0, Math.floor(t - half)); k <= Math.min(x.length - 1, Math.ceil(t + half)); k++) {
        const d = t - k, u = d / half;
        if (Math.abs(u) >= 1) continue;
        const w = 0.42 + 0.5 * Math.cos(Math.PI * u) + 0.08 * Math.cos(2 * Math.PI * u);
        y[i] += x[k] * cut * (d === 0 ? 1 : Math.sin(Math.PI * cut * d) / (Math.PI * cut * d)) * w;
      }
    }
    return y;
  }
  function convertIr(bytes, name = "CAB") {
    const { rate, x } = readWav(bytes), y = resample(x, rate);
    let peak = 0;
    for (const v of y) peak = Math.max(peak, Math.abs(v));
    if (!(peak > 1e-6)) throw new Error("IR is silent");
    const start = Math.max(0, y.findIndex((v) => Math.abs(v) >= 0.1 * peak) - 2), h = new Float32Array(512);
    const a = Array.from({ length: 512 }, (_, i) => y[start + i] || 0);
    for (let i = 0; i < 24; i++) a[488 + i] *= 0.5 * (1 + Math.cos(Math.PI * (i + 1) / 24));
    const l1 = a.reduce((s, v) => s + Math.abs(v), 0);
    if (!(l1 > 1e-9)) throw new Error("IR has no energy in kept window");
    const gain = irResponseGain(a);
    for (let i = 0; i < 512; i++) h[i] = a[i] * gain;
    let pk = 0;
    for (const v of h) pk = Math.max(pk, Math.abs(v));
    let scale = Math.fround(pk / 32767), q = Int16Array.from(h, (v) => Math.max(-32768, Math.min(32767, Math.round(v / scale))));
    const sum = Array.from(q).reduce((s, v) => s + Math.abs(v), 0);
    scale = Math.min(scale, Math.fround(7.999 / sum));
    const record = new Uint8Array(1048), d = new DataView(record.buffer);
    record.set(new TextEncoder().encode(name.replace(/[^A-Za-z0-9 ._-]/g, " ").toUpperCase()).subarray(0, 15));
    d.setFloat32(16, scale, true);
    for (let i = 0; i < 512; i++) {
      d.setInt16(20 + 2 * i, q[i], true);
      h[i] = q[i] * scale;
    }
    d.setUint32(1044, crc322(record.subarray(0, 1044)), true);
    return { record, h, info: { sourceRate: rate, sourceFrames: x.length, trimmed: start, taps: 512, fade: 24, l1: Array.from(h).reduce((s, v) => s + Math.abs(v), 0) } };
  }

  // converter/worker.js
  var last = -1;
  function progress(v) {
    v = Math.floor(v);
    if (v !== last) {
      last = v;
      self.postMessage({ progress: v });
    }
  }
  self.onmessage = async ({ data: { file, ext, name, full } }) => {
    var _a, _b, _c, _d, _e, _f, _g, _h;
    try {
      const raw = atob(file), bytes = new Uint8Array(raw.length);
      for (let i = 0; i < raw.length; i++) bytes[i] = raw.charCodeAt(i);
      let r;
      if (ext === "wav") {
        if (bytes.length < 44) throw Error("\u041D\u0435\u0432\u0435\u0440\u043D\u044B\u0439 \u0444\u043E\u0440\u043C\u0430\u0442 WAV");
        r = convertIr(bytes, name).record;
      } else if (ext === "nam") {
        let d = JSON.parse(new TextDecoder().decode(bytes));
        let model = d;
        if (d.architecture === "SlimmableContainer") {
          let subs = d.config.submodels;
          model = (subs.find((s) => s.max_value > 1) || subs[subs.length - 1]).model;
        }
        const l = (_b = (_a = model.config) == null ? void 0 : _a.layers) == null ? void 0 : _b[0], rate = model.sample_rate || d.sample_rate || 48e3;
        if (!l || !Number.isInteger(l.channels) || l.channels < 1 || l.channels > 32 || !Array.isArray(l.dilations) || l.dilations.length > 64 || l.dilations.some((x) => !Number.isInteger(x) || x < 1 || x > 32768) || !Array.isArray(l.kernel_sizes) || l.kernel_sizes.some((x) => !Number.isInteger(x) || x < 1 || x > 64) || !Number.isFinite(rate) || !(rate >= 8e3 && rate <= 96e3) || !Number.isInteger((_d = (_c = l.head) == null ? void 0 : _c.kernel_size) != null ? _d : 1) || ((_f = (_e = l.head) == null ? void 0 : _e.kernel_size) != null ? _f : 1) < 1 || ((_h = (_g = l.head) == null ? void 0 : _g.kernel_size) != null ? _h : 1) > 64 || l.dilations.reduce((n, d2, j) => n + d2 * ((l.kernel_sizes[j] || 1) - 1), 0) * l.channels > 2e6 || !(model.weights || []).every(Number.isFinite)) throw Error("\u041D\u0443\u0436\u0435\u043D \u0441\u043E\u0432\u043C\u0435\u0441\u0442\u0438\u043C\u044B\u0439 NAM A2 WaveNet.");
        r = (await convert(d, name, { steps: full ? 1500 : 120, trainSeconds: full ? 90 : 18 }, (e) => progress(e.stage === "teacher" ? 40 * e.progress : e.stage === "baseline" ? 41 : e.stage === "refine" ? 42 + 56 * e.step / e.steps : 99))).record;
      } else if (ext === "fcm") {
        if (bytes.length !== 400 || crc32(bytes.subarray(0, 396)) !== new DataView(bytes.buffer).getUint32(396, true)) throw Error("\u041F\u043E\u0432\u0440\u0435\u0436\u0434\u0451\u043D FCM \u0438\u043B\u0438 \u043D\u0435\u0432\u0435\u0440\u043D\u0430\u044F \u0434\u043B\u0438\u043D\u0430 \u0444\u0430\u0439\u043B\u0430.");
        r = bytes;
      } else throw Error("\u0412\u044B\u0431\u0435\u0440\u0438 .nam, .fcm \u0438\u043B\u0438 .wav");
      const dv = new DataView(r.buffer, r.byteOffset, r.length);
      if (r.length === 400) {
        for (let i = 16; i < 28; i += 4) if (dv.getUint32(i, true) > 4) throw Error("\u041D\u0435\u0432\u0435\u0440\u043D\u0430\u044F \u0441\u0442\u0440\u0443\u043A\u0442\u0443\u0440\u0430 FCM");
        for (let i = 28; i < 396; i += 4) if (!Number.isFinite(dv.getFloat32(i, true))) throw Error("\u041D\u0435\u0432\u0435\u0440\u043D\u044B\u0435 \u043A\u043E\u044D\u0444\u0444\u0438\u0446\u0438\u0435\u043D\u0442\u044B FCM");
      }
      r.fill(0, 0, 16);
      r.set(new TextEncoder().encode(name).subarray(0, 15));
      dv.setUint32(r.length - 4, crc32(r.subarray(0, -4)), true);
      self.postMessage({ record: btoa(String.fromCharCode(...r)) });
    } catch (e) {
      self.postMessage({ error: (ext === "nam" ? "\u041E\u0436\u0438\u0434\u0430\u0435\u0442\u0441\u044F NAM A2 WaveNet. " : "") + String(e.message || e).slice(0, 190) });
    }
  };
})();
