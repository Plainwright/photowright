//! Takes something away that was painted over, and fills in what could have been behind it.
use crate::inpaint::{CompleteParams, Filled, complete};
use crate::photo::{Photo, argb, distances, rgb};
use rayon::prelude::*;

/// The longer side of the piece that is worked on. More would take long and find nothing better.
const SIDE: usize = 520;

/// A filled piece, small: where it lies on the photo it was made for, how many of that one's pixels each of its own stands for, what was there
/// before, and what is there now.
struct Fill { left: f32, top: f32, scale: f32, w: usize, h: usize, before: Vec<f32>, now: Filled }

/// Removes what lies within `radius` of the line through `spots` from `screen`, and in the same way from `whole`, the same photo at its own
/// size. 1 is the longer side. False when there is nothing left to fill it with.
pub fn remove(screen: &mut Photo, whole: Option<&mut Photo>, spots: &[[f32; 2]], radius: f32) -> bool {
    let Some(fill) = find(screen, spots, radius) else { return false };
    let long = screen.long();
    if let Some(whole) = whole { let by = whole.long() / long; put(whole, &fill, spots, radius, by) }
    put(screen, &fill, spots, radius, 1.0);
    true
}

fn find(photo: &Photo, spots: &[[f32; 2]], radius: f32) -> Option<Fill> {
    if spots.is_empty() || !radius.is_finite() || spots.iter().flatten().any(|v| !v.is_finite()) { return None }
    let long = photo.long();
    let line: Vec<[f32; 2]> = spots.iter().map(|s| [s[0] * long, s[1] * long]).collect();
    let r = (radius * long).max(1.5);
    let ends = |i: usize| (line.iter().map(|s| s[i]).fold(f32::MAX, f32::min) - r, line.iter().map(|s| s[i]).fold(f32::MIN, f32::max) + r);
    let ((x0, x1), (y0, y1)) = (ends(0), ends(1));
    // Room to look around in: the more, the bigger the hole.
    let room = ((x1 - x0).max(y1 - y0) * 1.1).max(8.0 * r).max(60.0);
    let (left, top) = ((x0 - room).max(0.0) as usize, (y0 - room).max(0.0) as usize);
    let (right, low) = (((x1 + room).max(0.0) as usize).min(photo.width), ((y1 + room).max(0.0) as usize).min(photo.height));
    if right < left + 16 || low < top + 16 { return None }
    let step = (right - left).max(low - top).div_ceil(SIDE);
    let (w, h) = ((right - left) / step, (low - top) / step);
    let mut img = vec![0f32; w * h * 3];
    img.par_chunks_mut(w * 3).enumerate().for_each(|(y, row)| for (x, o) in row.chunks_exact_mut(3).enumerate() {
        for yy in 0..step { for xx in 0..step { let c = rgb(photo.pixels[(top + y * step + yy) * photo.width + left + x * step + xx]); for i in 0..3 { o[i] += c[i] } } }
        o.iter_mut().for_each(|v| *v /= (255 * step * step) as f32);
    });
    let small: Vec<[f32; 2]> = line.iter().map(|s| [(s[0] - left as f32) / step as f32, (s[1] - top as f32) / step as f32]).collect();
    let r = r / step as f32;
    let hole: Vec<bool> = distances(&small, 0, 0, w, h, r + 1.0).into_iter().map(|d| d <= r + 0.7).collect();
    let now = complete(w, h, 3, &img, &hole, &CompleteParams { patch_radius: 6, em_iters: 14, min_em_iters: 4, pm_iters: 3, refine_extent: 400, seed: 5 })?;
    (now.from.len() == w * h).then_some(Fill { left: left as f32, top: top as f32, scale: step as f32, w, h, before: img, now })
}

fn sample(img: &[f32], w: usize, h: usize, x: f32, y: f32) -> [f32; 3] {
    let (x, y) = (x.clamp(0.0, w as f32 - 1.0), y.clamp(0.0, h as f32 - 1.0));
    let (x0, y0) = (x as usize, y as usize);
    let (x1, y1) = ((x0 + 1).min(w - 1), (y0 + 1).min(h - 1));
    let (tx, ty) = (x - x0 as f32, y - y0 as f32);
    std::array::from_fn(|i| {
        let p = |x: usize, y: usize| img[(y * w + x) * 3 + i];
        let top = p(x0, y0) + (p(x1, y0) - p(x0, y0)) * tx;
        let low = p(x0, y1) + (p(x1, y1) - p(x0, y1)) * tx;
        (top + (low - top) * ty) * 255.0
    })
}

/// Puts `fill` on `photo`, which is `by` times as large as the one it was made for. The fill is small, so what is finer than its pixels is
/// taken from the place each patch came from.
fn put(photo: &mut Photo, fill: &Fill, spots: &[[f32; 2]], radius: f32, by: f32) {
    let long = photo.long();
    let line: Vec<[f32; 2]> = spots.iter().map(|s| [s[0] * long, s[1] * long]).collect();
    let r = (radius * long).max(1.5 * by);
    let ends = |i: usize, most: usize| ((line.iter().map(|s| s[i]).fold(f32::MAX, f32::min) - r).max(0.0) as usize, ((line.iter().map(|s| s[i]).fold(f32::MIN, f32::max) + r).max(0.0) as usize + 1).min(most));
    let ((x0, x1), (y0, y1)) = (ends(0, photo.width), ends(1, photo.height));
    if x1 <= x0 || y1 <= y0 { return }
    let (w, k) = (x1 - x0, fill.scale * by);
    let far = distances(&line, x0, y0, w, y1 - y0, r + 1.0);
    let soft = (r * 0.22).max(by);
    let fine = k > 1.01;
    let from = &*photo;
    let rows: Vec<Vec<u32>> = far.par_chunks(w).enumerate().map(|(y, far)| {
        far.iter().enumerate().map(|(x, d)| {
            let old = from.pixels[(y0 + y) * from.width + x0 + x];
            if *d >= r { return old }
            let (px, py) = (((x0 + x) as f32 + 0.5) / k - fill.left / fill.scale - 0.5, ((y0 + y) as f32 + 0.5) / k - fill.top / fill.scale - 0.5);
            let mut c = sample(&fill.now.img, fill.w, fill.h, px, py);
            if fine {
                let (i, j) = ((px + 0.5).clamp(0.0, fill.w as f32 - 1.0) as usize, (py + 0.5).clamp(0.0, fill.h as f32 - 1.0) as usize);
                let (sx, sy) = fill.now.from[j * fill.w + i];
                let (qx, qy) = (px + (sx - i as i32) as f32, py + (sy - j as i32) as f32);
                let there = from.at((qx + 0.5 + fill.left / fill.scale) * k - 0.5, (qy + 0.5 + fill.top / fill.scale) * k - 0.5);
                let plain = sample(&fill.before, fill.w, fill.h, qx, qy);
                c = std::array::from_fn(|n| c[n] + there[n] - plain[n]);
            }
            let t = ((r - d) / soft).clamp(0.0, 1.0);
            let on = t * t * (3.0 - 2.0 * t);
            let was = rgb(old);
            argb(old >> 24, std::array::from_fn(|n| was[n] + (c[n] - was[n]) * on))
        }).collect()
    }).collect();
    for (y, row) in rows.into_iter().enumerate() { photo.pixels[(y0 + y) * photo.width + x0..][..w].copy_from_slice(&row) }
}
