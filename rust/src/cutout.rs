//! Finds a person or a thing from a few strokes over it: GrabCut, by Rother, Kolmogorov and Blake (2004). Both sides are described by the
//! colours in them, and the cut goes where neighbours differ most. Its edge is then made as soft as the photo's own.
use crate::flow::Grid;
use crate::photo::{Photo, argb, distance, rgb};
use rayon::prelude::*;

/// The longer side of the copy that is cut: large enough for fingers and ears, small enough to answer at once.
const SIDE: usize = 300;
/// Colours that describe each side.
const KINDS: usize = 5;
const ROUNDS: usize = 4;
/// What it costs to cut between two pixels that are the same.
const HOLD: f32 = 45.0;
const SURE: f32 = 1e5;

/// A stroke of the finger: over what stays, or over what doesn't belong.
pub struct Stroke { pub keep: bool, pub radius: f32, pub spots: Vec<[f32; 2]> }

/// How much of each pixel belongs to what was cut out, from 0 to 255.
pub struct Matte { pub width: usize, pub height: usize, pub much: Vec<u8> }

/// Some colours that lie close together.
#[derive(Clone, Copy, Default)]
struct Kind { share: f32, mean: [f32; 3], back: [[f32; 3]; 3], norm: f32 }

fn describe(colours: &[[f32; 3]]) -> Vec<Kind> {
    if colours.is_empty() { return Vec::new() }
    // Starts far apart, then each colour goes to the nearest middle, a few times over.
    let far = |a: &[f32; 3], b: &[f32; 3]| (0..3).map(|i| (a[i] - b[i]) * (a[i] - b[i])).sum::<f32>();
    let mut middles = vec![colours[colours.len() / 2]];
    let step = (colours.len() / 4000).max(1);
    while middles.len() < KINDS {
        let next = colours.iter().step_by(step).max_by(|a, b| { let d = |c| middles.iter().map(|m| far(c, m)).fold(f32::MAX, f32::min); d(*a).total_cmp(&d(*b)) }).unwrap();
        middles.push(*next);
    }
    let nearest = |c: &[f32; 3], m: &[[f32; 3]]| (0..m.len()).min_by(|a, b| far(c, &m[*a]).total_cmp(&far(c, &m[*b]))).unwrap();
    for _ in 0..8 {
        let mut sums = vec![([0f64; 3], 0f64); KINDS];
        for c in colours.iter().step_by(step) { let k = nearest(c, &middles); for i in 0..3 { sums[k].0[i] += c[i] as f64 } sums[k].1 += 1.0 }
        for (m, (s, n)) in middles.iter_mut().zip(sums) { if n > 0.0 { *m = s.map(|v| (v / n) as f32) } }
    }
    let mut parts = vec![Vec::new(); KINDS];
    for c in colours { parts[nearest(c, &middles)].push(*c) }
    parts.iter().filter(|p| !p.is_empty()).map(|p| {
        let n = p.len() as f64;
        let mean: [f64; 3] = std::array::from_fn(|i| p.iter().map(|c| c[i] as f64).sum::<f64>() / n);
        // A little is added so that a part of one single colour still has a size.
        let m: [[f64; 3]; 3] = std::array::from_fn(|i| std::array::from_fn(|j| p.iter().map(|c| (c[i] as f64 - mean[i]) * (c[j] as f64 - mean[j])).sum::<f64>() / n + if i == j { 12.0 } else { 0.0 }));
        let minor = |i: usize, j: usize| { let (a, b, c, d) = ((i + 1) % 3, (i + 2) % 3, (j + 1) % 3, (j + 2) % 3); m[a][c] * m[b][d] - m[a][d] * m[b][c] };
        let det = (0..3).map(|j| m[0][j] * minor(0, j)).sum::<f64>().max(1e-6);
        Kind { share: (n / colours.len() as f64) as f32, mean: mean.map(|v| v as f32), back: std::array::from_fn(|i| std::array::from_fn(|j| (minor(j, i) / det) as f32)), norm: (1.0 / det.sqrt()) as f32 }
    }).collect()
}

/// How unlikely `c` is among `kinds`.
fn unlike(kinds: &[Kind], c: &[f32; 3]) -> f32 {
    let p: f32 = kinds.iter().map(|k| {
        let d: [f32; 3] = std::array::from_fn(|i| c[i] - k.mean[i]);
        let e: f32 = (0..3).map(|i| d[i] * (0..3).map(|j| k.back[i][j] * d[j]).sum::<f32>()).sum();
        k.share * k.norm * (-0.5 * e).exp()
    }).sum();
    -(p.max(1e-20)).ln()
}

/// Cuts out what the strokes lie on. `None` when none of them says what stays.
pub fn cut(photo: &Photo, strokes: &[Stroke]) -> Option<Matte> {
    if !strokes.iter().any(|s| s.keep && !s.spots.is_empty()) { return None }
    let small = photo.shrunk(SIDE);
    let (w, h) = (small.width, small.height);
    let long = small.long();
    let colours: Vec<[f32; 3]> = small.pixels.iter().map(|p| rgb(*p)).collect();
    // What a finger said, the last stroke over a place first.
    let mut said = vec![0i8; w * h];
    let mut away = vec![f32::MAX; w * h];
    for s in strokes {
        let line: Vec<[f32; 2]> = s.spots.iter().map(|p| [p[0] * long, p[1] * long]).collect();
        let r = (s.radius * long).max(0.8);
        // A thing is about as large as the strokes over it. What is much further away needs a better reason than a colour that fits.
        let ends = |c: usize| line.iter().map(|p| p[c]).fold(f32::MIN, f32::max) - line.iter().map(|p| p[c]).fold(f32::MAX, f32::min);
        let reach = 0.6 * ends(0).max(ends(1)) + 0.1 * long;
        for i in 0..w * h {
            let d = distance(&line, (i % w) as f32 + 0.5, (i / w) as f32 + 0.5);
            if d <= r { said[i] = if s.keep { 1 } else { -1 } }
            if s.keep { away[i] = away[i].min((d - r) / reach) }
        }
    }
    let kept: Vec<usize> = (0..w * h).filter(|i| said[*i] > 0).collect();
    if kept.is_empty() { return None }
    // To begin with, everything well away from the strokes is taken for background.
    let (x0, x1) = (kept.iter().map(|i| i % w).min()?, kept.iter().map(|i| i % w).max()?);
    let (y0, y1) = (kept.iter().map(|i| i / w).min()?, kept.iter().map(|i| i / w).max()?);
    let room = ((x1 - x0).max(y1 - y0) as f32 * 0.35).max(long * 0.06) as usize;
    let near = |i: usize| { let (x, y) = (i % w, i / w); x + room >= x0 && x <= x1 + room && y + room >= y0 && y <= y1 + room };
    let mut on: Vec<bool> = said.iter().map(|s| *s > 0).collect();
    let mut off: Vec<bool> = (0..w * h).map(|i| said[i] < 0 || said[i] == 0 && !near(i)).collect();
    if off.iter().filter(|o| **o).count() < w * h / 25 {
        // The strokes go over most of the photo: then its rim is the background.
        for (i, o) in off.iter_mut().enumerate() { let (x, y) = (i % w, i / w); *o = said[i] < 0 || said[i] == 0 && (x < 3 || y < 3 || x + 3 >= w) }
    }
    let differ = |i: usize, j: usize| (0..3).map(|c| (colours[i][c] - colours[j][c]).powi(2)).sum::<f32>();
    let (mut sum, mut n) = (0f64, 0f64);
    for y in 0..h { for x in 1..w { sum += differ(y * w + x, y * w + x - 1) as f64; n += 1.0 } }
    let beta = 1.0 / (2.0 * (sum / n.max(1.0)).max(1.0)) as f32;
    for _ in 0..ROUNDS {
        let pick = |m: &[bool]| colours.iter().zip(m).filter(|(_, m)| **m).map(|(c, _)| *c).collect::<Vec<_>>();
        let (mine, other) = (describe(&pick(&on)), describe(&pick(&off)));
        let costs: Vec<(f32, f32)> = colours.par_iter().zip(&said).zip(&away).map(|((c, s), a)| match s { 1 => (SURE, 0.0), -1 => (0.0, SURE), _ => (unlike(&other, c), unlike(&mine, c) + (5.0 * (a - 0.7)).clamp(0.0, 7.0)) }).collect();
        let low = costs.iter().map(|(a, b)| a.min(*b)).fold(f32::MAX, f32::min);
        let mut grid = Grid::new(w, h, costs.iter().map(|c| c.0 - low.min(0.0)).collect(), costs.iter().map(|c| c.1 - low.min(0.0)).collect());
        grid.join(|i, j, slanted| HOLD * (-beta * differ(i, j)).exp() / if slanted { std::f32::consts::SQRT_2 } else { 1.0 });
        let next = joined(w, h, grid.cut(), &said);
        let same = next == on;
        off = next.iter().map(|v| !v).collect();
        on = next;
        if same { break }
    }
    Some(soften(photo, w, h, &on))
}

/// Leaves out islands that no stroke lies on, and closes small holes.
fn joined(w: usize, h: usize, cut: Vec<bool>, said: &[i8]) -> Vec<bool> {
    let mut out = cut;
    let mut seen = vec![false; w * h];
    for start in 0..w * h {
        if seen[start] { continue }
        let side = out[start];
        let mut part = vec![start];
        seen[start] = true;
        let (mut at, mut asked, mut rim) = (0, false, false);
        while at < part.len() {
            let i = part[at];
            at += 1;
            let (x, y) = (i % w, i / w);
            asked |= said[i] == if side { 1 } else { -1 };
            rim |= x == 0 || y == 0 || x + 1 == w || y + 1 == h;
            for j in [(x > 0).then(|| i - 1), (x + 1 < w).then_some(i + 1), (y > 0).then(|| i - w), (y + 1 < h).then_some(i + w)].into_iter().flatten() {
                if !seen[j] && out[j] == side { seen[j] = true; part.push(j) }
            }
        }
        if !asked && (side || !rim && part.len() < w * h / 250) { part.iter().for_each(|i| out[*i] = !side) }
    }
    out
}

/// The mean of the square of 2r + 1 pixels around each one.
pub fn boxed(p: &[f32], w: usize, h: usize, r: usize) -> Vec<f32> {
    let share = 1.0 / (2 * r + 1) as f32;
    let mut across = vec![0f32; p.len()];
    across.par_chunks_mut(w).zip(p.par_chunks(w)).for_each(|(to, from)| {
        let at = |i: isize| from[i.clamp(0, w as isize - 1) as usize] as f64;
        let mut sum: f64 = (-(r as isize)..=r as isize).map(at).sum();
        for (x, o) in to.iter_mut().enumerate() { *o = sum as f32 * share; sum += at((x + r + 1) as isize) - at(x as isize - r as isize) }
    });
    let row = |i: isize| { let y = i.clamp(0, h as isize - 1) as usize; &across[y * w..][..w] };
    let mut sum = vec![0f64; w];
    for i in -(r as isize)..=r as isize { sum.iter_mut().zip(row(i)).for_each(|(s, v)| *s += *v as f64) }
    let mut out = vec![0f32; p.len()];
    for y in 0..h {
        out[y * w..][..w].iter_mut().zip(&sum).for_each(|(o, s)| *o = *s as f32 * share);
        let (next, last) = (row((y + r + 1) as isize), row(y as isize - r as isize));
        for x in 0..w { sum[x] += (next[x] - last[x]) as f64 }
    }
    out
}

/// Stretches the cut over the photo and lets its edge follow the photo's: the guided filter of He and others (2010).
fn soften(photo: &Photo, w: usize, h: usize, on: &[bool]) -> Matte {
    let copy = photo.shrunk(1400);
    let (cw, ch) = (copy.width, copy.height);
    let sharp = |x: usize, y: usize| if on[y * w + x] { 1f32 } else { 0.0 };
    let mut rough = vec![0f32; cw * ch];
    rough.par_chunks_mut(cw).enumerate().for_each(|(y, row)| for (x, o) in row.iter_mut().enumerate() {
        let (fx, fy) = (((x as f32 + 0.5) * w as f32 / cw as f32 - 0.5).clamp(0.0, w as f32 - 1.0), ((y as f32 + 0.5) * h as f32 / ch as f32 - 0.5).clamp(0.0, h as f32 - 1.0));
        let (x0, y0) = (fx as usize, fy as usize);
        let (x1, y1) = ((x0 + 1).min(w - 1), (y0 + 1).min(h - 1));
        let (tx, ty) = (fx - x0 as f32, fy - y0 as f32);
        let top = sharp(x0, y0) + (sharp(x1, y0) - sharp(x0, y0)) * tx;
        let low = sharp(x0, y1) + (sharp(x1, y1) - sharp(x0, y1)) * tx;
        *o = top + (low - top) * ty;
    });
    let r = ((copy.long() * 0.006).round() as usize).max(2);
    // Each colour on its own, as an edge may show in only one of them, and the one that follows best counts most.
    let mut sum = vec![0f32; cw * ch];
    let mut all = vec![1e-6f32; cw * ch];
    let mp = boxed(&rough, cw, ch, r);
    for i in 0..3 {
        let g: Vec<f32> = copy.pixels.iter().map(|p| rgb(*p)[i] / 255.0).collect();
        let times = |a: &[f32], b: &[f32]| a.par_iter().zip(b).map(|(a, b)| a * b).collect::<Vec<_>>();
        let mg = boxed(&g, cw, ch, r);
        let both = boxed(&times(&g, &rough), cw, ch, r);
        let square = boxed(&times(&g, &g), cw, ch, r);
        let a: Vec<f32> = (0..g.len()).map(|n| (both[n] - mg[n] * mp[n]) / ((square[n] - mg[n] * mg[n]).max(0.0) + 0.0006)).collect();
        let b: Vec<f32> = (0..g.len()).map(|n| mp[n] - a[n] * mg[n]).collect();
        let trust: Vec<f32> = (0..g.len()).map(|n| (both[n] - mg[n] * mp[n]).powi(2) / ((square[n] - mg[n] * mg[n]).max(0.0) + 0.0006) + 1e-5).collect();
        let (a, b, trust) = (boxed(&a, cw, ch, r), boxed(&b, cw, ch, r), boxed(&trust, cw, ch, r));
        for n in 0..g.len() { sum[n] += (a[n] * g[n] + b[n]) * trust[n]; all[n] += trust[n] }
    }
    let much = sum.iter().zip(&all).map(|(s, a)| {
        let t = ((s / a - 0.18) / 0.64).clamp(0.0, 1.0);
        (t * t * (3.0 - 2.0 * t) * 255.0 + 0.5) as u8
    }).collect();
    Matte { width: cw, height: ch, much }
}

/// What goes behind what was cut out.
#[derive(Clone, Copy, PartialEq)]
pub enum Behind { Nothing, Colour(u32), Blur(f32), Grey, Dim }

impl Matte {
    fn at(&self, u: f32, v: f32) -> f32 {
        let (x, y) = ((u * self.width as f32 - 0.5).clamp(0.0, self.width as f32 - 1.0), (v * self.height as f32 - 0.5).clamp(0.0, self.height as f32 - 1.0));
        let (x0, y0) = (x as usize, y as usize);
        let (x1, y1) = ((x0 + 1).min(self.width - 1), (y0 + 1).min(self.height - 1));
        let (tx, ty) = (x - x0 as f32, y - y0 as f32);
        let p = |x: usize, y: usize| self.much[y * self.width + x] as f32;
        let top = p(x0, y0) + (p(x1, y0) - p(x0, y0)) * tx;
        let low = p(x0, y1) + (p(x1, y1) - p(x0, y1)) * tx;
        (top + (low - top) * ty) / 255.0
    }

    /// Puts `behind` behind what was cut out of `photo`, which may be larger than the one it was cut from.
    pub fn put(&self, photo: &mut Photo, behind: Behind) {
        let (w, h) = (photo.width, photo.height);
        // Small copies of both sides without the other's colours: an edge must not carry a rim of the old background with it, and a blurred
        // background no ghost of the person in front.
        let copy = photo.shrunk(700);
        let (cw, ch) = (copy.width, copy.height);
        let share: Vec<f32> = (0..cw * ch).map(|i| self.at(((i % cw) as f32 + 0.5) / cw as f32, ((i / cw) as f32 + 0.5) / ch as f32)).collect();
        let only = |weight: &dyn Fn(f32) -> f32, r: usize, times: usize| -> Photo {
            let mut parts: Vec<Vec<f32>> = (0..4).map(|c| (0..cw * ch).map(|i| { let a = weight(share[i]); if c == 3 { a } else { a * rgb(copy.pixels[i])[c] } }).collect()).collect();
            for p in &mut parts { for _ in 0..times { *p = boxed(p, cw, ch, r) } }
            Photo { width: cw, height: ch, pixels: (0..cw * ch).map(|i| { let a = parts[3][i]; if a < 1e-4 { copy.pixels[i] | 0xFF00_0000 } else { argb(255, [0, 1, 2].map(|c| parts[c][i] / a)) } }).collect() }
        };
        let front = only(&|a| ((a - 0.6) / 0.4).max(0.0), 3, 2);
        let blurred = if let Behind::Blur(much) = behind { Some(only(&|a| (1.0 - a * 1.15).max(0.0), ((much * 0.03 * copy.long()) as usize).max(1), 3)) } else { None };
        photo.pixels.par_chunks_mut(w).enumerate().for_each(|(y, row)| {
            let v = (y as f32 + 0.5) / h as f32;
            for (x, p) in row.iter_mut().enumerate() {
                let u = (x as f32 + 0.5) / w as f32;
                let a = self.at(u, v);
                if a >= 0.999 { continue }
                let c = rgb(*p);
                let (sx, sy) = (u * cw as f32 - 0.5, v * ch as f32 - 0.5);
                let mine = if a > 0.0 { let f = front.at(sx, sy); std::array::from_fn(|i| f[i] + (c[i] - f[i]) * a) } else { c };
                let grey = c[0] * 0.2126 + c[1] * 0.7152 + c[2] * 0.0722;
                let back = match behind {
                    Behind::Nothing => { *p = if a <= 0.004 { 0 } else { argb(((*p >> 24) as f32 * a + 0.5) as u32, mine) }; continue }
                    Behind::Colour(c) => rgb(c),
                    Behind::Blur(_) => blurred.as_ref().map_or(c, |b| b.at(sx, sy)),
                    Behind::Grey => [grey; 3],
                    // Only to show what is out while it is being chosen.
                    Behind::Dim => [grey * 0.22 + 60.0, grey * 0.2, grey * 0.2],
                };
                let mine = if matches!(behind, Behind::Grey | Behind::Dim) { c } else { mine };
                *p = argb(*p >> 24, std::array::from_fn(|i| back[i] + (mine[i] - back[i]) * a));
            }
        });
    }
}
