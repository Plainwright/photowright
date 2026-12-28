//! A photo in memory: 0xAARRGGBB, as Android keeps a picture, with the colours not yet multiplied by how see-through they are.
use rayon::prelude::*;

#[derive(Clone)]
pub struct Photo {
    pub width: usize,
    pub height: usize,
    pub pixels: Vec<u32>,
}

#[inline]
pub fn rgb(p: u32) -> [f32; 3] {
    [(p >> 16 & 255) as f32, (p >> 8 & 255) as f32, (p & 255) as f32]
}

#[inline]
pub fn argb(alpha: u32, c: [f32; 3]) -> u32 {
    let b = c.map(|v| (v + 0.5).clamp(0.0, 255.0) as u32);
    alpha << 24 | b[0] << 16 | b[1] << 8 | b[2]
}

impl Photo {
    pub fn long(&self) -> f32 { self.width.max(self.height) as f32 }

    /// The colour at (x, y), where (0, 0) is the middle of the first pixel, blended from the four around it.
    pub fn at(&self, x: f32, y: f32) -> [f32; 3] {
        let (x, y) = (x.clamp(0.0, self.width as f32 - 1.0), y.clamp(0.0, self.height as f32 - 1.0));
        let (x0, y0) = (x as usize, y as usize);
        let (x1, y1) = ((x0 + 1).min(self.width - 1), (y0 + 1).min(self.height - 1));
        let (tx, ty) = (x - x0 as f32, y - y0 as f32);
        let p = |x: usize, y: usize| rgb(self.pixels[y * self.width + x]);
        let (a, b, c, d) = (p(x0, y0), p(x1, y0), p(x0, y1), p(x1, y1));
        std::array::from_fn(|i| { let top = a[i] + (b[i] - a[i]) * tx; let low = c[i] + (d[i] - c[i]) * tx; top + (low - top) * ty })
    }

    /// A copy with its longer side at most `side`, each pixel the mean of those it stands for.
    pub fn shrunk(&self, side: usize) -> Photo {
        let k = self.long() / side as f32;
        if k <= 1.0 { return self.clone() }
        let (w, h) = (((self.width as f32 / k).round() as usize).max(1), ((self.height as f32 / k).round() as usize).max(1));
        let mut pixels = vec![0u32; w * h];
        pixels.par_chunks_mut(w).enumerate().for_each(|(y, row)| {
            let (y0, y1) = (y * self.height / h, ((y + 1) * self.height / h).max(y * self.height / h + 1));
            for (x, o) in row.iter_mut().enumerate() {
                let (x0, x1) = (x * self.width / w, ((x + 1) * self.width / w).max(x * self.width / w + 1));
                let mut sum = [0f32; 3];
                for yy in y0..y1 { for p in &self.pixels[yy * self.width + x0..yy * self.width + x1] { let c = rgb(*p); for i in 0..3 { sum[i] += c[i] } } }
                let n = ((y1 - y0) * (x1 - x0)) as f32;
                *o = argb(255, sum.map(|v| v / n));
            }
        });
        Photo { width: w, height: h, pixels }
    }
}

/// How far (x, y) is from a line through `spots`.
pub fn distance(spots: &[[f32; 2]], x: f32, y: f32) -> f32 {
    let mut best = f32::MAX;
    for i in 0..spots.len().max(1) {
        let Some(a) = spots.get(i) else { break };
        let b = spots.get(i + 1).unwrap_or(a);
        if i > 0 && i + 1 == spots.len() { break }
        let (dx, dy) = (b[0] - a[0], b[1] - a[1]);
        let long = dx * dx + dy * dy;
        let t = if long == 0.0 { 0.0 } else { (((x - a[0]) * dx + (y - a[1]) * dy) / long).clamp(0.0, 1.0) };
        best = best.min((x - a[0] - t * dx).hypot(y - a[1] - t * dy));
    }
    best
}

/// How far each pixel of the `w` by `h` piece at (left, top) is from the line, or far more than `reach` when it is further than that.
pub fn distances(spots: &[[f32; 2]], left: usize, top: usize, w: usize, h: usize, reach: f32) -> Vec<f32> {
    let mut out = vec![f32::MAX; w * h];
    out.par_chunks_mut(w).enumerate().for_each(|(y, row)| {
        let py = (top + y) as f32 + 0.5;
        // Only the parts of the line that come near this row.
        for (i, a) in spots.iter().enumerate() {
            let b = spots.get(i + 1).unwrap_or(a);
            if (i > 0 && i + 1 == spots.len()) || py < a[1].min(b[1]) - reach || py > a[1].max(b[1]) + reach { continue }
            let from = (a[0].min(b[0]) - reach - left as f32).max(0.0) as usize;
            let to = ((a[0].max(b[0]) + reach - left as f32).max(0.0) as usize + 1).min(w);
            for x in from..to.max(from) { let d = distance(&[*a, *b], (left + x) as f32 + 0.5, py); if d < row[x] { row[x] = d } }
        }
    });
    out
}
