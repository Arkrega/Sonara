use std::f32::consts::PI as F32_PI;

pub fn process_eq_pcm16(
    input: &[u8],
    output: &mut [u8],
    frame_count: usize,
    channels: usize,
    coeffs: &[f64],
    states: &mut [f64],
    preamp_gain: f64,
) -> bool {
    if channels != 1 && channels != 2 {
        return false;
    }
    let band_count = coeffs.len() / 5;
    if band_count == 0 || coeffs.len() < band_count * 5 || states.len() < band_count * 8 {
        return false;
    }
    let byte_len = match frame_count.checked_mul(channels).and_then(|n| n.checked_mul(2)) {
        Some(len) => len,
        None => return false,
    };
    if input.len() < byte_len || output.len() < byte_len {
        return false;
    }

    if channels == 1 {
        for frame in 0..frame_count {
            let off = frame * 2;
            let raw = i16::from_le_bytes([input[off], input[off + 1]]) as f64;
            let mut sample = raw / 32768.0;

            for b in 0..band_count {
                let c = b * 5;
                let s = b * 8;
                let y = coeffs[c] * sample
                    + coeffs[c + 1] * states[s]
                    + coeffs[c + 2] * states[s + 1]
                    - coeffs[c + 3] * states[s + 2]
                    - coeffs[c + 4] * states[s + 3];
                states[s + 1] = states[s];
                states[s] = sample;
                states[s + 3] = states[s + 2];
                states[s + 2] = y;
                sample = y;
            }

            let out_sample = ((sample * preamp_gain * 32768.0).clamp(-32768.0, 32767.0) as i32) as i16;
            output[off..off + 2].copy_from_slice(&out_sample.to_le_bytes());
        }
    } else {
        for frame in 0..frame_count {
            let off = frame * 4;
            let raw_l = i16::from_le_bytes([input[off], input[off + 1]]) as f64;
            let raw_r = i16::from_le_bytes([input[off + 2], input[off + 3]]) as f64;
            let mut left = raw_l / 32768.0;
            let mut right = raw_r / 32768.0;

            for b in 0..band_count {
                let c = b * 5;
                let s = b * 8;
                let b0 = coeffs[c];
                let b1 = coeffs[c + 1];
                let b2 = coeffs[c + 2];
                let a1 = coeffs[c + 3];
                let a2 = coeffs[c + 4];

                let out_l = b0 * left
                    + b1 * states[s]
                    + b2 * states[s + 1]
                    - a1 * states[s + 2]
                    - a2 * states[s + 3];
                states[s + 1] = states[s];
                states[s] = left;
                states[s + 3] = states[s + 2];
                states[s + 2] = out_l;
                left = out_l;

                let out_r = b0 * right
                    + b1 * states[s + 4]
                    + b2 * states[s + 5]
                    - a1 * states[s + 6]
                    - a2 * states[s + 7];
                states[s + 5] = states[s + 4];
                states[s + 4] = right;
                states[s + 7] = states[s + 6];
                states[s + 6] = out_r;
                right = out_r;
            }

            let out_l_pcm = ((left * preamp_gain * 32768.0).clamp(-32768.0, 32767.0) as i32) as i16;
            let out_r_pcm = ((right * preamp_gain * 32768.0).clamp(-32768.0, 32767.0) as i32) as i16;
            output[off..off + 2].copy_from_slice(&out_l_pcm.to_le_bytes());
            output[off + 2..off + 4].copy_from_slice(&out_r_pcm.to_le_bytes());
        }
    }

    true
}

pub fn process_gain(
    input: &[u8],
    output: &mut [u8],
    sample_count: usize,
    encoding: i32,
    linear_gain: f64,
) -> bool {
    let bps = match encoding {
        1 => 2usize,
        2 => 3usize,
        3 | 4 => 4usize,
        _ => return false,
    };
    let byte_len = match sample_count.checked_mul(bps) {
        Some(len) => len,
        None => return false,
    };
    if input.len() < byte_len || output.len() < byte_len {
        return false;
    }

    match encoding {
        1 => {
            for i in 0..sample_count {
                let off = i * 2;
                let sample = i16::from_le_bytes([input[off], input[off + 1]]) as f64;
                let out = ((sample * linear_gain).clamp(-32768.0, 32767.0) as i32) as i16;
                output[off..off + 2].copy_from_slice(&out.to_le_bytes());
            }
        }
        2 => {
            for i in 0..sample_count {
                let off = i * 3;
                let b0 = input[off] as i32;
                let b1 = input[off + 1] as i32;
                let b2 = (input[off + 2] as i8) as i32;
                let sample = ((b2 << 16) | (b1 << 8) | b0) as f64;
                let processed = (sample * linear_gain).clamp(-8388608.0, 8388607.0) as i32;
                output[off] = (processed & 0xFF) as u8;
                output[off + 1] = ((processed >> 8) & 0xFF) as u8;
                output[off + 2] = ((processed >> 16) & 0xFF) as u8;
            }
        }
        3 => {
            for i in 0..sample_count {
                let off = i * 4;
                let sample = i32::from_le_bytes([input[off], input[off + 1], input[off + 2], input[off + 3]]) as f64;
                let out = ((sample * linear_gain).clamp(-2147483648.0, 2147483647.0) as i64) as i32;
                output[off..off + 4].copy_from_slice(&out.to_le_bytes());
            }
        }
        4 => {
            let gain_f = linear_gain as f32;
            for i in 0..sample_count {
                let off = i * 4;
                let sample = f32::from_le_bytes([input[off], input[off + 1], input[off + 2], input[off + 3]]);
                let out = (sample * gain_f).clamp(-1.0f32, 1.0f32);
                output[off..off + 4].copy_from_slice(&out.to_le_bytes());
            }
        }
        _ => return false,
    }

    true
}

struct CombFilter {
    buffer: Vec<f32>,
    buf_idx: usize,
    filter_store: f32,
}

impl CombFilter {
    fn new(size: usize) -> Self {
        Self {
            buffer: vec![0.0; size],
            buf_idx: 0,
            filter_store: 0.0,
        }
    }

    fn reset(&mut self) {
        self.buffer.fill(0.0);
        self.buf_idx = 0;
        self.filter_store = 0.0;
    }

    #[inline]
    fn process(&mut self, input: f32, fb: f32, dm: f32) -> f32 {
        let output = self.buffer[self.buf_idx];
        self.filter_store = (output * (1.0 - dm)) + (self.filter_store * dm);
        if self.filter_store > -1e-15 && self.filter_store < 1e-15 {
            self.filter_store = 0.0;
        }
        let new_sample = input + (self.filter_store * fb);
        self.buffer[self.buf_idx] = if new_sample.is_finite() { new_sample } else { 0.0 };
        self.buf_idx += 1;
        if self.buf_idx >= self.buffer.len() {
            self.buf_idx = 0;
        }
        output
    }
}

struct AllPassFilter {
    buffer: Vec<f32>,
    buf_idx: usize,
}

impl AllPassFilter {
    fn new(size: usize) -> Self {
        Self {
            buffer: vec![0.0; size],
            buf_idx: 0,
        }
    }

    fn reset(&mut self) {
        self.buffer.fill(0.0);
        self.buf_idx = 0;
    }

    #[inline]
    fn process(&mut self, input: f32) -> f32 {
        let buf_out = self.buffer[self.buf_idx];
        let output = -input + buf_out;
        let new_sample = input + (buf_out * 0.5);
        self.buffer[self.buf_idx] = if new_sample.is_finite() { new_sample } else { 0.0 };
        self.buf_idx += 1;
        if self.buf_idx >= self.buffer.len() {
            self.buf_idx = 0;
        }
        output
    }
}

pub struct NativeReverb {
    combs_l: Vec<CombFilter>,
    combs_r: Vec<CombFilter>,
    allpass_l: Vec<AllPassFilter>,
    allpass_r: Vec<AllPassFilter>,
}

impl NativeReverb {
    pub fn new(sample_rate: i32) -> Self {
        let rate = sample_rate.max(8000) as f64;
        let scale = rate / 44100.0;
        const COMB_TUNINGS: [i32; 8] = [1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617];
        const ALLPASS_TUNINGS: [i32; 4] = [556, 441, 341, 225];
        const STEREO_SPREAD: i32 = 23;

        let combs_l = COMB_TUNINGS
            .iter()
            .map(|&t| CombFilter::new(((t as f64 * scale).round() as usize).max(16)))
            .collect();
        let combs_r = COMB_TUNINGS
            .iter()
            .map(|&t| CombFilter::new((((t + STEREO_SPREAD) as f64 * scale).round() as usize).max(16)))
            .collect();
        let allpass_l = ALLPASS_TUNINGS
            .iter()
            .map(|&t| AllPassFilter::new(((t as f64 * scale).round() as usize).max(8)))
            .collect();
        let allpass_r = ALLPASS_TUNINGS
            .iter()
            .map(|&t| AllPassFilter::new((((t + STEREO_SPREAD) as f64 * scale).round() as usize).max(8)))
            .collect();

        Self {
            combs_l,
            combs_r,
            allpass_l,
            allpass_r,
        }
    }

    pub fn reset(&mut self) {
        for c in &mut self.combs_l {
            c.reset();
        }
        for c in &mut self.combs_r {
            c.reset();
        }
        for a in &mut self.allpass_l {
            a.reset();
        }
        for a in &mut self.allpass_r {
            a.reset();
        }
    }

    pub fn process_pcm16(
        &mut self,
        input: &[u8],
        output: &mut [u8],
        frame_count: usize,
        channels: usize,
        fb: f32,
        damp: f32,
        dry: f32,
        wet: f32,
        wet1: f32,
        wet2: f32,
    ) -> bool {
        if channels != 1 && channels != 2 {
            return false;
        }
        let byte_len = match frame_count.checked_mul(channels).and_then(|n| n.checked_mul(2)) {
            Some(len) => len,
            None => return false,
        };
        if input.len() < byte_len || output.len() < byte_len {
            return false;
        }

        if channels == 1 {
            for frame in 0..frame_count {
                let off = frame * 2;
                let mut in_mono = (i16::from_le_bytes([input[off], input[off + 1]]) as f32) / 32768.0;
                if !in_mono.is_finite() {
                    in_mono = 0.0;
                }

                let mut out_l = 0.0f32;
                let mut out_r = 0.0f32;
                for i in 0..self.combs_l.len() {
                    out_l += self.combs_l[i].process(in_mono, fb, damp);
                    out_r += self.combs_r[i].process(in_mono, fb, damp);
                }
                for j in 0..self.allpass_l.len() {
                    out_l = self.allpass_l[j].process(out_l);
                    out_r = self.allpass_r[j].process(out_r);
                }

                let mut final_mono = dry * in_mono + wet * (out_l + out_r) * 0.5;
                if !final_mono.is_finite() {
                    final_mono = 0.0;
                }
                let pcm = ((final_mono * 32768.0).clamp(-32768.0, 32767.0) as i32) as i16;
                output[off..off + 2].copy_from_slice(&pcm.to_le_bytes());
            }
        } else {
            for frame in 0..frame_count {
                let off = frame * 4;
                let mut in_l = (i16::from_le_bytes([input[off], input[off + 1]]) as f32) / 32768.0;
                let mut in_r = (i16::from_le_bytes([input[off + 2], input[off + 3]]) as f32) / 32768.0;
                if !in_l.is_finite() {
                    in_l = 0.0;
                }
                if !in_r.is_finite() {
                    in_r = 0.0;
                }

                let mixed = (in_l + in_r) * 0.5;
                let mut out_l = 0.0f32;
                let mut out_r = 0.0f32;
                for i in 0..self.combs_l.len() {
                    out_l += self.combs_l[i].process(mixed, fb, damp);
                    out_r += self.combs_r[i].process(mixed, fb, damp);
                }
                for j in 0..self.allpass_l.len() {
                    out_l = self.allpass_l[j].process(out_l);
                    out_r = self.allpass_r[j].process(out_r);
                }

                let mut final_l = dry * in_l + wet1 * out_l + wet2 * out_r;
                let mut final_r = dry * in_r + wet1 * out_r + wet2 * out_l;
                if !final_l.is_finite() {
                    final_l = 0.0;
                }
                if !final_r.is_finite() {
                    final_r = 0.0;
                }

                let pcm_l = ((final_l * 32768.0).clamp(-32768.0, 32767.0) as i32) as i16;
                let pcm_r = ((final_r * 32768.0).clamp(-32768.0, 32767.0) as i32) as i16;
                output[off..off + 2].copy_from_slice(&pcm_l.to_le_bytes());
                output[off + 2..off + 4].copy_from_slice(&pcm_r.to_le_bytes());
            }
        }

        true
    }
}

pub fn compute_spectrum_bars(
    input: &[u8],
    channels: usize,
    sample_rate: i32,
    out_bars: &mut [f32],
) -> bool {
    const N: usize = 256;
    if (channels != 1 && channels != 2) || sample_rate <= 0 || out_bars.is_empty() {
        return false;
    }

    let frame_bytes = channels * 2;
    let available_frames = input.len() / frame_bytes;
    if available_frames == 0 {
        out_bars.fill(0.0);
        return true;
    }
    let count = available_frames.min(N);

    let mut re = [0.0f32; N];
    let mut im = [0.0f32; N];

    for i in 0..count {
        let off = i * frame_bytes;
        let mono = if channels == 1 {
            (i16::from_le_bytes([input[off], input[off + 1]]) as f32) / 32768.0
        } else {
            let l = i16::from_le_bytes([input[off], input[off + 1]]) as f32;
            let r = i16::from_le_bytes([input[off + 2], input[off + 3]]) as f32;
            (l + r) * (0.5 / 32768.0)
        };
        let win = 0.5 * (1.0 - (2.0 * F32_PI * (i as f32) / ((N - 1) as f32)).cos());
        re[i] = mono * win;
    }

    let mut j = 0usize;
    for i in 1..N {
        let mut bit = N >> 1;
        while (j & bit) != 0 {
            j ^= bit;
            bit >>= 1;
        }
        j ^= bit;
        if i < j {
            re.swap(i, j);
            im.swap(i, j);
        }
    }

    let mut len = 2usize;
    while len <= N {
        let half = len >> 1;
        let ang = -F32_PI / (half as f32);
        let w_base_re = ang.cos();
        let w_base_im = ang.sin();
        let mut i = 0usize;
        while i < N {
            let mut w_re = 1.0f32;
            let mut w_im = 0.0f32;
            for k in 0..half {
                let u = i + k;
                let v = u + half;
                let even_re = re[u];
                let even_im = im[u];
                let odd_re = re[v] * w_re - im[v] * w_im;
                let odd_im = re[v] * w_im + im[v] * w_re;
                re[u] = even_re + odd_re;
                im[u] = even_im + odd_im;
                re[v] = even_re - odd_re;
                im[v] = even_im - odd_im;
                let next_w_re = w_re * w_base_re - w_im * w_base_im;
                w_im = w_re * w_base_im + w_im * w_base_re;
                w_re = next_w_re;
            }
            i += len;
        }
        len <<= 1;
    }

    let mut mag = [0.0f32; 128];
    for bin in 1..128 {
        mag[bin] = (re[bin] * re[bin] + im[bin] * im[bin]).sqrt() / 64.0;
    }

    let sr = sample_rate as f32;
    let hi_limit = (sr * 0.48).min(14000.0).max(120.0);
    let lo_limit = 60.0f32.min(hi_limit * 0.5);
    let ratio = hi_limit / lo_limit;
    let bar_count = out_bars.len() as f32;
    let norm_denom = 13.0f32.ln();

    for (idx, bar) in out_bars.iter_mut().enumerate() {
        let f_lo = lo_limit * ratio.powf((idx as f32) / bar_count);
        let f_hi = lo_limit * ratio.powf(((idx + 1) as f32) / bar_count);
        let b_lo = ((f_lo * (N as f32) / sr).floor() as isize).clamp(1, 127) as usize;
        let b_hi = ((f_hi * (N as f32) / sr).ceil() as isize).clamp(b_lo as isize, 127) as usize;
        let mut peak = 0.0f32;
        for bin in b_lo..=b_hi {
            if mag[bin] > peak {
                peak = mag[bin];
            }
        }
        let compressed = (1.0 + peak * 12.0).ln() / norm_denom;
        *bar = compressed.clamp(0.0, 1.0);
    }

    true
}

const ENHANCER_BASS_FREQ_HZ: f32 = 110.0;
const ENHANCER_CLARITY_FREQ_HZ: f32 = 5200.0;
const ENHANCER_SHELF_SLOPE: f32 = 0.9;
const ENHANCER_MAX_SHELF_DB: f32 = 12.0;
const ENHANCER_MAX_WIDTH: f32 = 1.5;
const ENHANCER_COMP_THRESHOLD_DB: f32 = -14.0;
const ENHANCER_COMP_RATIO: f32 = 3.0;
const ENHANCER_COMP_ATTACK_MS: f32 = 12.0;
const ENHANCER_COMP_RELEASE_MS: f32 = 140.0;
const ENHANCER_ACTIVE_EPSILON: f32 = 0.01;

#[derive(Clone, Copy)]
struct EnhancerBiquad {
    b0: f32,
    b1: f32,
    b2: f32,
    a1: f32,
    a2: f32,
    z1: f32,
    z2: f32,
}

impl EnhancerBiquad {
    fn identity() -> Self {
        Self {
            b0: 1.0,
            b1: 0.0,
            b2: 0.0,
            a1: 0.0,
            a2: 0.0,
            z1: 0.0,
            z2: 0.0,
        }
    }

    fn sanitize(mut self) -> Self {
        let values = [self.b0, self.b1, self.b2, self.a1, self.a2];
        if values.iter().any(|v| !v.is_finite()) {
            self.b0 = 1.0;
            self.b1 = 0.0;
            self.b2 = 0.0;
            self.a1 = 0.0;
            self.a2 = 0.0;
        }
        self
    }

    fn low_shelf(sample_rate: f32, freq_hz: f32, gain_db: f32, slope: f32) -> Self {
        let a = 10.0f32.powf(gain_db / 40.0);
        let w0 = 2.0 * F32_PI * (freq_hz.clamp(20.0, sample_rate * 0.45) / sample_rate);
        let cos_w0 = w0.cos();
        let sin_w0 = w0.sin();
        let alpha_arg = ((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0).max(0.0);
        let alpha = sin_w0 * 0.5 * alpha_arg.sqrt();
        let two_sqrt_a_alpha = 2.0 * a.sqrt() * alpha;
        let a0 = (a + 1.0) + (a - 1.0) * cos_w0 + two_sqrt_a_alpha;
        if a0.abs() < 1.0e-9 {
            return Self::identity();
        }
        Self {
            b0: a * ((a + 1.0) - (a - 1.0) * cos_w0 + two_sqrt_a_alpha) / a0,
            b1: 2.0 * a * ((a - 1.0) - (a + 1.0) * cos_w0) / a0,
            b2: a * ((a + 1.0) - (a - 1.0) * cos_w0 - two_sqrt_a_alpha) / a0,
            a1: -2.0 * ((a - 1.0) + (a + 1.0) * cos_w0) / a0,
            a2: ((a + 1.0) + (a - 1.0) * cos_w0 - two_sqrt_a_alpha) / a0,
            z1: 0.0,
            z2: 0.0,
        }
        .sanitize()
    }

    fn high_shelf(sample_rate: f32, freq_hz: f32, gain_db: f32, slope: f32) -> Self {
        let a = 10.0f32.powf(gain_db / 40.0);
        let w0 = 2.0 * F32_PI * (freq_hz.clamp(20.0, sample_rate * 0.45) / sample_rate);
        let cos_w0 = w0.cos();
        let sin_w0 = w0.sin();
        let alpha_arg = ((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0).max(0.0);
        let alpha = sin_w0 * 0.5 * alpha_arg.sqrt();
        let two_sqrt_a_alpha = 2.0 * a.sqrt() * alpha;
        let a0 = (a + 1.0) - (a - 1.0) * cos_w0 + two_sqrt_a_alpha;
        if a0.abs() < 1.0e-9 {
            return Self::identity();
        }
        Self {
            b0: a * ((a + 1.0) + (a - 1.0) * cos_w0 + two_sqrt_a_alpha) / a0,
            b1: -2.0 * a * ((a - 1.0) + (a + 1.0) * cos_w0) / a0,
            b2: a * ((a + 1.0) + (a - 1.0) * cos_w0 - two_sqrt_a_alpha) / a0,
            a1: 2.0 * ((a - 1.0) - (a + 1.0) * cos_w0) / a0,
            a2: ((a + 1.0) + (a - 1.0) * cos_w0 - two_sqrt_a_alpha) / a0,
            z1: 0.0,
            z2: 0.0,
        }
        .sanitize()
    }

    #[inline]
    fn process(&mut self, x: f32) -> f32 {
        let y = self.b0 * x + self.z1;
        let z1 = self.b1 * x - self.a1 * y + self.z2;
        let z2 = self.b2 * x - self.a2 * y;
        self.z1 = if z1.is_finite() { z1 } else { 0.0 };
        self.z2 = if z2.is_finite() { z2 } else { 0.0 };
        if y.is_finite() {
            y
        } else {
            0.0
        }
    }

    fn reset(&mut self) {
        self.z1 = 0.0;
        self.z2 = 0.0;
    }
}

struct EnhancerCompressor {
    enabled: bool,
    threshold_lin: f32,
    slope: f32,
    attack_coeff: f32,
    release_coeff: f32,
    detector: f32,
}

impl EnhancerCompressor {
    fn new(sample_rate: f32) -> Self {
        let threshold_lin = 10.0f32.powf(ENHANCER_COMP_THRESHOLD_DB / 20.0);
        let slope = 1.0 - 1.0 / ENHANCER_COMP_RATIO;
        Self {
            enabled: false,
            threshold_lin,
            slope,
            attack_coeff: Self::coefficient(ENHANCER_COMP_ATTACK_MS, sample_rate),
            release_coeff: Self::coefficient(ENHANCER_COMP_RELEASE_MS, sample_rate),
            detector: 0.0,
        }
    }

    fn coefficient(ms: f32, sample_rate: f32) -> f32 {
        let samples = (ms * 0.001 * sample_rate).max(1.0);
        1.0 - (-1.0 / samples).exp()
    }

    #[inline]
    fn update_detector(&mut self, level: f32) {
        let coeff = if level > self.detector {
            self.attack_coeff
        } else {
            self.release_coeff
        };
        let next = self.detector + (level - self.detector) * coeff;
        self.detector = if next.is_finite() { next.max(0.0) } else { 0.0 };
    }

    #[inline]
    fn gain(&self) -> f32 {
        if self.detector > self.threshold_lin {
            (self.threshold_lin / self.detector).powf(self.slope)
        } else {
            1.0
        }
    }

    #[inline]
    fn process_mono(&mut self, x: f32) -> f32 {
        self.update_detector(x.abs());
        let y = x * self.gain();
        if y.is_finite() {
            y
        } else {
            0.0
        }
    }

    #[inline]
    fn process_stereo(&mut self, l: f32, r: f32) -> (f32, f32) {
        self.update_detector(l.abs().max(r.abs()));
        let gain = self.gain();
        let out_l = l * gain;
        let out_r = r * gain;
        (
            if out_l.is_finite() { out_l } else { 0.0 },
            if out_r.is_finite() { out_r } else { 0.0 },
        )
    }

    fn reset(&mut self) {
        self.detector = 0.0;
    }
}

/// Native sound enhancer: low shelf (bass), high shelf (clarity), M/S stereo
/// width, balance, and a feed-forward RMS-style compressor with soft timing.
pub struct NativeEnhancer {
    sample_rate: f32,
    bass: EnhancerBiquad,
    clarity: EnhancerBiquad,
    compressor: EnhancerCompressor,
    bass_db: f32,
    clarity_db: f32,
    width: f32,
    balance: f32,
    bass_active: bool,
    clarity_active: bool,
}

impl NativeEnhancer {
    pub fn new(sample_rate: i32) -> Self {
        let sr = (sample_rate.max(8000)) as f32;
        let mut enhancer = Self {
            sample_rate: sr,
            bass: EnhancerBiquad::identity(),
            clarity: EnhancerBiquad::identity(),
            compressor: EnhancerCompressor::new(sr),
            bass_db: 0.0,
            clarity_db: 0.0,
            width: 1.0,
            balance: 0.0,
            bass_active: false,
            clarity_active: false,
        };
        enhancer.rebuild_filters();
        enhancer
    }

    fn rebuild_filters(&mut self) {
        if self.bass_db.abs() > ENHANCER_ACTIVE_EPSILON {
            self.bass = EnhancerBiquad::low_shelf(
                self.sample_rate,
                ENHANCER_BASS_FREQ_HZ,
                self.bass_db,
                ENHANCER_SHELF_SLOPE,
            );
            self.bass_active = true;
        } else {
            self.bass = EnhancerBiquad::identity();
            self.bass_active = false;
        }
        if self.clarity_db.abs() > ENHANCER_ACTIVE_EPSILON {
            self.clarity = EnhancerBiquad::high_shelf(
                self.sample_rate,
                ENHANCER_CLARITY_FREQ_HZ,
                self.clarity_db,
                ENHANCER_SHELF_SLOPE,
            );
            self.clarity_active = true;
        } else {
            self.clarity = EnhancerBiquad::identity();
            self.clarity_active = false;
        }
    }

    pub fn set_parameters(
        &mut self,
        bass_db: f32,
        clarity_db: f32,
        width: f32,
        balance: f32,
        compressor: bool,
    ) {
        let bass_db = if bass_db.is_finite() {
            bass_db.clamp(0.0, ENHANCER_MAX_SHELF_DB)
        } else {
            0.0
        };
        let clarity_db = if clarity_db.is_finite() {
            clarity_db.clamp(0.0, ENHANCER_MAX_SHELF_DB)
        } else {
            0.0
        };
        let width = if width.is_finite() {
            width.clamp(0.0, ENHANCER_MAX_WIDTH)
        } else {
            1.0
        };
        let balance = if balance.is_finite() {
            balance.clamp(-1.0, 1.0)
        } else {
            0.0
        };

        let filters_dirty =
            (bass_db - self.bass_db).abs() > 1.0e-4 || (clarity_db - self.clarity_db).abs() > 1.0e-4;
        self.bass_db = bass_db;
        self.clarity_db = clarity_db;
        if filters_dirty {
            self.rebuild_filters();
        }
        self.width = width;
        self.balance = balance;
        self.compressor.enabled = compressor;
    }

    pub fn reset(&mut self) {
        self.bass.reset();
        self.clarity.reset();
        self.compressor.reset();
    }

    fn bypass(&self) -> bool {
        !self.bass_active
            && !self.clarity_active
            && (self.width - 1.0).abs() <= 1.0e-4
            && self.balance.abs() <= 1.0e-4
            && !self.compressor.enabled
    }

    pub fn process_pcm16(
        &mut self,
        input: &[u8],
        output: &mut [u8],
        frame_count: usize,
        channels: usize,
    ) -> bool {
        if channels != 1 && channels != 2 {
            return false;
        }
        let byte_len = match frame_count.checked_mul(channels).and_then(|n| n.checked_mul(2)) {
            Some(len) => len,
            None => return false,
        };
        if input.len() < byte_len || output.len() < byte_len {
            return false;
        }
        if byte_len == 0 {
            return true;
        }
        if self.bypass() {
            output[..byte_len].copy_from_slice(&input[..byte_len]);
            return true;
        }

        if channels == 1 {
            for frame in 0..frame_count {
                let off = frame * 2;
                let mut x = (i16::from_le_bytes([input[off], input[off + 1]]) as f32) / 32768.0;
                if !x.is_finite() {
                    x = 0.0;
                }
                if self.bass_active {
                    x = self.bass.process(x);
                }
                if self.clarity_active {
                    x = self.clarity.process(x);
                }
                if self.compressor.enabled {
                    x = self.compressor.process_mono(x);
                }
                if self.balance > 0.0 {
                    x *= 1.0 - self.balance;
                } else if self.balance < 0.0 {
                    x *= 1.0 + self.balance;
                }
                let pcm = ((x * 32768.0).clamp(-32768.0, 32767.0) as i32) as i16;
                output[off..off + 2].copy_from_slice(&pcm.to_le_bytes());
            }
        } else {
            for frame in 0..frame_count {
                let off = frame * 4;
                let mut l = (i16::from_le_bytes([input[off], input[off + 1]]) as f32) / 32768.0;
                let mut r = (i16::from_le_bytes([input[off + 2], input[off + 3]]) as f32) / 32768.0;
                if !l.is_finite() {
                    l = 0.0;
                }
                if !r.is_finite() {
                    r = 0.0;
                }
                if self.bass_active {
                    l = self.bass.process(l);
                    r = self.bass.process(r);
                }
                if self.clarity_active {
                    l = self.clarity.process(l);
                    r = self.clarity.process(r);
                }
                if (self.width - 1.0).abs() > 1.0e-4 {
                    let mid = 0.5 * (l + r);
                    let side = 0.5 * (l - r) * self.width;
                    l = mid + side;
                    r = mid - side;
                }
                if self.balance > 0.0 {
                    r *= 1.0 - self.balance;
                } else if self.balance < 0.0 {
                    l *= 1.0 + self.balance;
                }
                if self.compressor.enabled {
                    let (out_l, out_r) = self.compressor.process_stereo(l, r);
                    l = out_l;
                    r = out_r;
                }
                let pcm_l = ((l * 32768.0).clamp(-32768.0, 32767.0) as i32) as i16;
                let pcm_r = ((r * 32768.0).clamp(-32768.0, 32767.0) as i32) as i16;
                output[off..off + 2].copy_from_slice(&pcm_l.to_le_bytes());
                output[off + 2..off + 4].copy_from_slice(&pcm_r.to_le_bytes());
            }
        }
        true
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sine_pcm16(frames: usize, channels: usize, sample_rate: f32, freq: f32, amp: f32) -> Vec<u8> {
        let mut out = Vec::with_capacity(frames * channels * 2);
        for i in 0..frames {
            let v = (2.0 * F32_PI * freq * i as f32 / sample_rate).sin() * amp * 32767.0;
            let s = v as i16;
            for _ in 0..channels {
                out.extend_from_slice(&s.to_le_bytes());
            }
        }
        out
    }

    fn rms(bytes: &[u8], channel: usize, channels: usize, skip_frames: usize, frames: usize) -> f32 {
        let mut sum = 0.0f64;
        let count = frames - skip_frames;
        for f in skip_frames..frames {
            let off = (f * channels + channel) * 2;
            let s = i16::from_le_bytes([bytes[off], bytes[off + 1]]) as f64 / 32768.0;
            sum += s * s;
        }
        (sum / count as f64).sqrt() as f32
    }

    #[test]
    fn enhancer_neutral_passthrough_is_bit_exact() {
        let input = sine_pcm16(2048, 2, 48000.0, 440.0, 0.5);
        let mut output = vec![0u8; input.len()];
        let mut enhancer = NativeEnhancer::new(48000);
        enhancer.set_parameters(0.0, 0.0, 1.0, 0.0, false);
        assert!(enhancer.process_pcm16(&input, &mut output, 2048, 2));
        assert_eq!(input, output);
    }

    #[test]
    fn enhancer_bass_shelf_boosts_lows_and_leaves_highs_alone() {
        let frames = 48_000;
        let low = sine_pcm16(frames, 2, 48_000.0, 60.0, 0.2);
        let high = sine_pcm16(frames, 2, 48_000.0, 6000.0, 0.2);
        let mut low_out = vec![0u8; low.len()];
        let mut high_out = vec![0u8; high.len()];

        let mut enhancer = NativeEnhancer::new(48_000);
        enhancer.set_parameters(12.0, 0.0, 1.0, 0.0, false);
        assert!(enhancer.process_pcm16(&low, &mut low_out, frames, 2));
        enhancer.reset();
        assert!(enhancer.process_pcm16(&high, &mut high_out, frames, 2));

        let low_ratio = rms(&low_out, 0, 2, 12_000, frames) / rms(&low, 0, 2, 12_000, frames);
        let high_ratio = rms(&high_out, 0, 2, 12_000, frames) / rms(&high, 0, 2, 12_000, frames);
        assert!(low_ratio > 2.5 && low_ratio < 4.5, "low ratio = {low_ratio}");
        assert!((high_ratio - 1.0).abs() < 0.12, "high ratio = {high_ratio}");
    }

    #[test]
    fn enhancer_clarity_shelf_boosts_highs() {
        let frames = 48_000;
        let high = sine_pcm16(frames, 2, 48_000.0, 10_000.0, 0.15);
        let mut out = vec![0u8; high.len()];
        let mut enhancer = NativeEnhancer::new(48_000);
        enhancer.set_parameters(0.0, 12.0, 1.0, 0.0, false);
        assert!(enhancer.process_pcm16(&high, &mut out, frames, 2));
        let ratio = rms(&out, 0, 2, 12_000, frames) / rms(&high, 0, 2, 12_000, frames);
        assert!(ratio > 2.5, "clarity ratio = {ratio}");
    }

    #[test]
    fn enhancer_width_mono_and_balance_follow_stereo_math() {
        let frames = 9_600;
        let both = sine_pcm16(frames, 2, 48_000.0, 1000.0, 0.3);
        let mut left_only = Vec::with_capacity(frames * 4);
        for f in 0..frames {
            let off = f * 4;
            left_only.extend_from_slice(&both[off..off + 2]);
            left_only.extend_from_slice(&[0u8, 0u8]);
        }

        let mut out = vec![0u8; left_only.len()];
        let mut enhancer = NativeEnhancer::new(48_000);
        enhancer.set_parameters(0.0, 0.0, 1.5, 0.0, false);
        assert!(enhancer.process_pcm16(&left_only, &mut out, frames, 2));
        let in_rms = rms(&left_only, 0, 2, 2_000, frames);
        let left_ratio = rms(&out, 0, 2, 2_000, frames) / in_rms;
        let right_ratio = rms(&out, 1, 2, 2_000, frames) / in_rms;
        assert!((left_ratio - 1.25).abs() < 0.02, "width left ratio = {left_ratio}");
        assert!((right_ratio - 0.25).abs() < 0.02, "width right ratio = {right_ratio}");

        let mut mono_out = vec![0u8; left_only.len()];
        enhancer.set_parameters(0.0, 0.0, 0.0, 0.0, false);
        assert!(enhancer.process_pcm16(&left_only, &mut mono_out, frames, 2));
        let mut max_diff = 0i32;
        for f in 0..frames {
            let off = f * 4;
            let l = i16::from_le_bytes([mono_out[off], mono_out[off + 1]]) as i32;
            let r = i16::from_le_bytes([mono_out[off + 2], mono_out[off + 3]]) as i32;
            max_diff = max_diff.max((l - r).abs());
        }
        assert!(max_diff <= 1, "max diff = {max_diff}");

        let mut bal_out = vec![0u8; both.len()];
        enhancer.set_parameters(0.0, 0.0, 1.0, 1.0, false);
        assert!(enhancer.process_pcm16(&both, &mut bal_out, frames, 2));
        for f in 0..frames {
            let off = f * 4;
            assert_eq!(i16::from_le_bytes([bal_out[off + 2], bal_out[off + 3]]), 0);
        }
    }

    #[test]
    fn enhancer_compressor_tames_loud_audio_and_ignores_quiet_audio() {
        let frames = 48_000;
        let loud = sine_pcm16(frames, 2, 48_000.0, 2000.0, 0.8);
        let quiet = sine_pcm16(frames, 2, 48_000.0, 2000.0, 0.05);
        let mut loud_out = vec![0u8; loud.len()];
        let mut quiet_out = vec![0u8; quiet.len()];

        let mut enhancer = NativeEnhancer::new(48_000);
        enhancer.set_parameters(0.0, 0.0, 1.0, 0.0, true);
        assert!(enhancer.process_pcm16(&loud, &mut loud_out, frames, 2));
        enhancer.reset();
        assert!(enhancer.process_pcm16(&quiet, &mut quiet_out, frames, 2));

        let loud_ratio = rms(&loud_out, 0, 2, 12_000, frames) / rms(&loud, 0, 2, 12_000, frames);
        let quiet_ratio = rms(&quiet_out, 0, 2, 12_000, frames) / rms(&quiet, 0, 2, 12_000, frames);
        assert!(loud_ratio > 0.25 && loud_ratio < 0.75, "loud ratio = {loud_ratio}");
        assert!((quiet_ratio - 1.0).abs() < 0.02, "quiet ratio = {quiet_ratio}");
        assert!(loud_ratio < quiet_ratio - 0.2);
    }

    #[test]
    fn enhancer_limits_extreme_boost_without_wrap_around() {
        let frames = 4_800;
        let input = sine_pcm16(frames, 2, 48_000.0, 80.0, 0.99);
        let mut out = vec![0u8; input.len()];
        let mut enhancer = NativeEnhancer::new(48_000);
        enhancer.set_parameters(12.0, 12.0, 1.5, 0.0, true);
        assert!(enhancer.process_pcm16(&input, &mut out, frames, 2));

        let mut prev_max = 0.0f32;
        for f in 0..frames {
            let off = f * 4;
            for c in 0..2 {
                let s = i16::from_le_bytes([out[off + c * 2], out[off + c * 2 + 1]]) as f32 / 32768.0;
                assert!(s.abs() <= 1.0);
            }
            let peak = i16::from_le_bytes([out[off], out[off + 1]]).abs() as f32;
            prev_max = prev_max.max(peak);
        }
        assert!(prev_max > 10_000.0, "output collapsed to silence");
    }

    #[test]
    fn enhancer_reset_restores_initial_state_and_rejects_bad_input() {
        let frames = 4_800;
        let loud = sine_pcm16(frames, 1, 48_000.0, 1500.0, 0.9);
        let quiet = sine_pcm16(frames, 1, 48_000.0, 1500.0, 0.04);

        let mut a = NativeEnhancer::new(48_000);
        a.set_parameters(0.0, 0.0, 1.0, 0.0, true);
        let mut scratch = vec![0u8; loud.len()];
        assert!(a.process_pcm16(&loud, &mut scratch, frames, 1));
        a.reset();
        let mut out_a = vec![0u8; quiet.len()];
        assert!(a.process_pcm16(&quiet, &mut out_a, frames, 1));

        let mut b = NativeEnhancer::new(48_000);
        b.set_parameters(0.0, 0.0, 1.0, 0.0, true);
        let mut out_b = vec![0u8; quiet.len()];
        assert!(b.process_pcm16(&quiet, &mut out_b, frames, 1));
        assert_eq!(out_a, out_b);

        let mut bad_out = vec![0u8; 16];
        assert!(!a.process_pcm16(&quiet, &mut bad_out, 2, 3));
        let mut short_out = vec![0u8; 2];
        assert!(!a.process_pcm16(&quiet, &mut short_out, 4, 1));
    }

    #[test]
    fn eq_unity_filter_matches_preamp_gain() {
        let coeffs = [1.0, 0.0, 0.0, 0.0, 0.0];
        let mut states = [0.0; 8];
        let mut input = Vec::new();
        for s in [1000i16, -2000i16, 4000i16, -4000i16] {
            input.extend_from_slice(&s.to_le_bytes());
        }
        let mut output = vec![0u8; input.len()];
        assert!(process_eq_pcm16(&input, &mut output, 2, 2, &coeffs, &mut states, 0.5));
        assert_eq!(i16::from_le_bytes([output[0], output[1]]), 500);
        assert_eq!(i16::from_le_bytes([output[2], output[3]]), -1000);
        assert_eq!(i16::from_le_bytes([output[4], output[5]]), 2000);
        assert_eq!(i16::from_le_bytes([output[6], output[7]]), -2000);
    }

    #[test]
    fn gain_scales_and_clamps_all_encodings() {
        let pcm16: Vec<u8> = [10000i16, -30000i16]
            .iter()
            .flat_map(|s| s.to_le_bytes())
            .collect();
        let mut out16 = vec![0u8; 4];
        assert!(process_gain(&pcm16, &mut out16, 2, 1, 2.0));
        assert_eq!(i16::from_le_bytes([out16[0], out16[1]]), 20000);
        assert_eq!(i16::from_le_bytes([out16[2], out16[3]]), -32768);

        let val24_neg = -5_000_000i32;
        let pcm24 = vec![
            (val24_neg & 0xFF) as u8,
            ((val24_neg >> 8) & 0xFF) as u8,
            ((val24_neg >> 16) & 0xFF) as u8,
        ];
        let mut out24 = vec![0u8; 3];
        assert!(process_gain(&pcm24, &mut out24, 1, 2, 2.0));
        let clamped = ((out24[2] as i8 as i32) << 16) | ((out24[1] as i32) << 8) | (out24[0] as i32);
        assert_eq!(clamped, -8_388_608);

        let pcm32: Vec<u8> = [1_000_000_000i32, -1_500_000_000i32]
            .iter()
            .flat_map(|s| s.to_le_bytes())
            .collect();
        let mut out32 = vec![0u8; 8];
        assert!(process_gain(&pcm32, &mut out32, 2, 3, 2.0));
        assert_eq!(i32::from_le_bytes([out32[0], out32[1], out32[2], out32[3]]), 2_000_000_000);
        assert_eq!(i32::from_le_bytes([out32[4], out32[5], out32[6], out32[7]]), i32::MIN);

        let pcm_f: Vec<u8> = [0.25f32, -0.8f32]
            .iter()
            .flat_map(|s| s.to_le_bytes())
            .collect();
        let mut out_f = vec![0u8; 8];
        assert!(process_gain(&pcm_f, &mut out_f, 2, 4, 2.0));
        assert!((f32::from_le_bytes([out_f[0], out_f[1], out_f[2], out_f[3]]) - 0.5).abs() < 1e-6);
        assert_eq!(f32::from_le_bytes([out_f[4], out_f[5], out_f[6], out_f[7]]), -1.0);
    }

    #[test]
    fn reverb_produces_finite_stereo_output() {
        let mut rev = NativeReverb::new(48_000);
        let mut input = vec![0u8; 4096 * 4];
        input[0..2].copy_from_slice(&16000i16.to_le_bytes());
        input[2..4].copy_from_slice(&(-16000i16).to_le_bytes());
        let mut output = vec![0u8; input.len()];
        assert!(rev.process_pcm16(&input, &mut output, 4096, 2, 0.84, 0.2, 1.0, 0.35, 0.35, 0.0));
        assert_eq!(i16::from_le_bytes([output[0], output[1]]), 16000);
        rev.reset();
    }

    #[test]
    fn spectrum_bars_detect_low_vs_high_frequency() {
        let sr = 48_000.0f32;
        let mut low_pcm = Vec::with_capacity(256 * 2);
        let mut high_pcm = Vec::with_capacity(256 * 2);
        for i in 0..256 {
            let t = i as f32 / sr;
            let low = ((2.0 * F32_PI * 220.0 * t).sin() * 24000.0) as i16;
            let high = ((2.0 * F32_PI * 6000.0 * t).sin() * 24000.0) as i16;
            low_pcm.extend_from_slice(&low.to_le_bytes());
            high_pcm.extend_from_slice(&high.to_le_bytes());
        }
        let mut low_bars = [0.0f32; 24];
        let mut high_bars = [0.0f32; 24];
        assert!(compute_spectrum_bars(&low_pcm, 1, 48_000, &mut low_bars));
        assert!(compute_spectrum_bars(&high_pcm, 1, 48_000, &mut high_bars));

        let low_peak_idx = low_bars
            .iter()
            .enumerate()
            .max_by(|a, b| a.1.partial_cmp(b.1).unwrap())
            .unwrap()
            .0;
        let high_peak_idx = high_bars
            .iter()
            .enumerate()
            .max_by(|a, b| a.1.partial_cmp(b.1).unwrap())
            .unwrap()
            .0;
        assert!(low_peak_idx < 10);
        assert!(high_peak_idx > 14);
    }
}
