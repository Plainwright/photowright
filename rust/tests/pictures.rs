//! Whole pictures through the engine, all of them made up here.
use photowright::cutout::{Behind, Stroke, cut};
use photowright::photo::{Photo, argb, rgb};
use photowright::remove::remove;
use std::time::Instant;

fn noise(x: usize, y: usize, seed: u32) -> f32 {
    let mut v = (x as u32).wrapping_mul(0x8da6_b343) ^ (y as u32).wrapping_mul(0xd816_3841) ^ seed.wrapping_mul(0x9E37_79B9);
    v ^= v >> 13; v = v.wrapping_mul(0x5bd1_e995); v ^= v >> 15;
    (v & 0xffff) as f32 / 32768.0 - 1.0
}

fn paint(w: usize, h: usize, f: impl Fn(f32, f32, usize, usize) -> [f32; 3]) -> Photo {
    let long = w.max(h) as f32;
    Photo { width: w, height: h, pixels: (0..w * h).map(|i| argb(255, f((i % w) as f32 / long, (i / w) as f32 / long, i % w, i / w))).collect() }
}

/// A brick wall, with joints every so often: something that has to go on behind what is taken away.
fn wall(x: f32, y: f32, i: usize, j: usize) -> [f32; 3] {
    let row = (y * 16.0).floor();
    let (bx, by) = ((x * 8.0 + row * 0.5).fract(), (y * 16.0).fract());
    let n = noise(i, j, 1) * 7.0;
    if bx < 0.06 || by < 0.12 { [196.0 + n, 190.0 + n, 180.0 + n] } else { [150.0 + n, 74.0 + n, 58.0 + n] }
}

fn save(name: &str, p: &Photo) {
    let Ok(folder) = std::env::var("PHOTOWRIGHT_OUT") else { return };
    let mut b = format!("P6 {} {} 255\n", p.width, p.height).into_bytes();
    for v in &p.pixels { let c = rgb(*v); let a = (v >> 24) as f32 / 255.0; b.extend(c.map(|c| (c * a + 255.0 * (1.0 - a)) as u8)) }
    std::fs::write(format!("{folder}/{name}.ppm"), b).unwrap();
}

fn off(a: &Photo, b: &Photo, inside: impl Fn(f32, f32) -> bool) -> f32 {
    let long = a.long();
    let (mut sum, mut n) = (0.0, 0.0);
    for i in 0..a.pixels.len() {
        if !inside((i % a.width) as f32 / long, (i / a.width) as f32 / long) { continue }
        let (p, q) = (rgb(a.pixels[i]), rgb(b.pixels[i]));
        for c in 0..3 { sum += (p[c] - q[c]).abs(); n += 1.0 }
    }
    sum / n
}

#[test]
fn a_ball_goes_and_the_wall_goes_on() {
    let ball = |x: f32, y: f32| (x - 0.5).hypot(y - 0.36) < 0.06;
    let scene = |x: f32, y: f32, i: usize, j: usize| if ball(x, y) { [30.0, 60.0, 200.0] } else { wall(x, y, i, j) };
    let clean = paint(1024, 768, wall);
    let mut screen = paint(1024, 768, scene);
    let mut whole = paint(3072, 2304, scene);
    let untouched = whole.clone();
    let spots = [[0.47, 0.34], [0.53, 0.34], [0.53, 0.38], [0.47, 0.38]];
    let start = Instant::now();
    assert!(remove(&mut screen, Some(&mut whole), &spots, 0.05));
    println!("removed in {:?}", start.elapsed());
    save("ball", &screen);
    save("ball-whole", &whole);
    // No blue is left, and it is close to what the wall would have been.
    for p in [&screen, &whole] { assert!(p.pixels.iter().all(|p| { let c = rgb(*p); c[2] < c[0] + 25.0 })) }
    assert!(off(&screen, &clean, ball) < 9.0, "{}", off(&screen, &clean, ball));
    // At its own size there is as much grain in the filled part as around it, and nothing else changed.
    let grain = |p: &Photo, x0: f32, y0: f32| { let (mut s, mut n) = (0.0, 0.0); for y in 0..60 { for x in 0..60 { let i = ((y0 * 3072.0) as usize + y) * 3072 + (x0 * 3072.0) as usize + x; s += (rgb(p.pixels[i])[1] - rgb(p.pixels[i + 1])[1]).abs(); n += 1.0 } } s / n };
    let (inside, around) = (grain(&whole, 0.49, 0.35), grain(&whole, 0.7, 0.35));
    assert!(inside > around * 0.55, "{inside} {around}");
    assert_eq!(off(&whole, &untouched, |x, y| (x - 0.5).abs() > 0.09 || (y - 0.36).abs() > 0.08), 0.0);
}

#[test]
fn a_wire_goes() {
    let sky = |_: f32, y: f32, i: usize, j: usize| [90.0 + y * 80.0 + noise(i, j, 2) * 3.0, 140.0 + y * 80.0, 210.0];
    let clean = paint(1200, 900, sky);
    let mut p = paint(1200, 900, |x, y, i, j| if (y - 0.3 - x * 0.1).abs() < 0.002 { [20.0; 3] } else { sky(x, y, i, j) });
    let start = Instant::now();
    assert!(remove(&mut p, None, &[[0.0, 0.3], [0.5, 0.35], [1.0, 0.4]], 0.006));
    println!("wire in {:?}", start.elapsed());
    save("wire", &p);
    assert!(off(&p, &clean, |_, _| true) < 1.2);
}

#[test]
fn what_cannot_be_filled_is_left_alone() {
    let mut p = paint(300, 200, wall);
    let before = p.pixels.clone();
    assert!(!remove(&mut p, None, &[[0.5, 0.3]], 1.0));
    assert!(!remove(&mut p, None, &[], 0.1));
    assert!(!remove(&mut p, None, &[[f32::NAN, 0.3]], 0.1));
    assert_eq!(before, p.pixels);
    for spots in [vec![[0.0, 0.0]], vec![[1.0, 0.66]], vec![[-0.5, 0.2], [1.5, 0.2]]] { let _ = remove(&mut p, None, &spots, 0.03); }
    let _ = remove(&mut paint(5, 3, wall), None, &[[0.5, 0.3]], 0.1);
}

/// Somebody in a red jumper with dark hair, in front of a garden.
fn person(x: f32, y: f32) -> Option<[f32; 3]> {
    if (x - 0.5).hypot((y - 0.24) * 0.85) < 0.085 { return Some(if y < 0.2 { [52.0, 36.0, 28.0] } else { [214.0, 160.0, 130.0] }) }
    ((x - 0.5).abs() < 0.16 * (1.0 - (-(y - 0.31) * 22.0).exp()).max(0.0) && y > 0.31).then_some([176.0, 40.0, 46.0])
}

fn garden(x: f32, y: f32, i: usize, j: usize) -> [f32; 3] {
    let n = noise(i / 6, j / 6, 3) * 22.0;
    if y < 0.3 { [150.0 + n * 0.3, 190.0 + n * 0.3, 225.0] } else { [70.0 + n + x * 30.0, 120.0 + n, 50.0 + n] }
}

#[test]
fn a_person_is_cut_out() {
    let mut p = paint(1600, 1200, |x, y, i, j| person(x, y).map_or_else(|| garden(x, y, i, j), |c| c.map(|v| v + noise(i, j, 5) * 8.0)));
    let strokes = [Stroke { keep: true, radius: 0.025, spots: vec![[0.5, 0.18], [0.5, 0.27], [0.5, 0.45], [0.42, 0.6], [0.58, 0.6]] }];
    let start = Instant::now();
    let matte = cut(&p, &strokes).unwrap();
    println!("cut in {:?}", start.elapsed());
    let (mut wrong, mut n) = (0, 0);
    for y in 0..matte.height { for x in 0..matte.width {
        let on = person(x as f32 / matte.width as f32, y as f32 / matte.width as f32).is_some();
        n += 1;
        if on != (matte.much[y * matte.width + x] > 127) { wrong += 1 }
    } }
    assert!(wrong * 100 < n * 2, "{wrong} of {n}");
    for (name, behind) in [("blur", Behind::Blur(0.6)), ("grey", Behind::Grey), ("colour", Behind::Colour(0xFFFFD060)), ("dim", Behind::Dim)] { let mut q = p.clone(); matte.put(&mut q, behind); assert!(q.pixels.iter().all(|p| p >> 24 == 255)); save(name, &q) }
    matte.put(&mut p, Behind::Nothing);
    save("nothing", &p);
    let at = |x: f32, y: f32| p.pixels[(y * 1600.0) as usize * 1600 + (x * 1600.0) as usize];
    assert_eq!(at(0.1, 0.1) >> 24, 0);
    assert_eq!(at(0.5, 0.5) >> 24, 255);
}

#[test]
fn a_stroke_takes_a_part_back() {
    // Two red balls on green. The strokes keep one, and the other is an island no stroke lies on.
    let p = paint(600, 400, |x, y, _, _| if (x - 0.25).hypot(y - 0.33) < 0.1 || (x - 0.7).hypot(y - 0.33) < 0.1 { [200.0, 40.0, 40.0] } else { [40.0, 120.0, 50.0] });
    let keep = |x: f32| Stroke { keep: true, radius: 0.02, spots: vec![[x, 0.33]] };
    let at = |m: &photowright::cutout::Matte, x: f32| m.much[(0.33 * m.width as f32) as usize * m.width + (x * m.width as f32) as usize];
    let one = cut(&p, &[keep(0.25)]).unwrap();
    assert!(at(&one, 0.25) > 250 && at(&one, 0.7) < 5, "{} {}", at(&one, 0.25), at(&one, 0.7));
    let both = cut(&p, &[keep(0.25), keep(0.7)]).unwrap();
    assert!(at(&both, 0.25) > 250 && at(&both, 0.7) > 250);
    let less = cut(&p, &[keep(0.25), keep(0.7), Stroke { keep: false, radius: 0.09, spots: vec![[0.25, 0.33]] }]).unwrap();
    assert!(at(&less, 0.25) < 5 && at(&less, 0.7) > 250);
    assert!(cut(&p, &[]).is_none());
    assert!(cut(&p, &[Stroke { keep: false, radius: 0.1, spots: vec![[0.5, 0.3]] }]).is_none());
}

/// A stroke that slips off a house onto the hill behind it keeps some of the hill there, but not all of it across the photo.
#[test]
fn a_slip_of_the_finger_stays_small() {
    let hill = |y: f32| (0.3..0.45).contains(&y);
    let p = paint(1200, 900, |x, y, i, j| {
        let n = noise(i, j, 9) * 3.0;
        if (x - 0.3).abs() < 0.05 && (0.38..0.48).contains(&y) { [180.0 + n, 60.0 + n, 50.0 + n] } else if hill(y) { [60.0 + n, 90.0 + n, 85.0 + n] } else { [120.0 + n, 140.0 + n, 190.0 + n] }
    });
    let strokes = [Stroke { keep: true, radius: 0.01, spots: vec![[0.27, 0.43], [0.33, 0.43]] }, Stroke { keep: true, radius: 0.01, spots: vec![[0.27, 0.4], [0.37, 0.4]] }];
    let m = cut(&p, &strokes).unwrap();
    let at = |x: f32, y: f32| m.much[(y * m.width as f32) as usize * m.width + (x * m.width as f32) as usize];
    assert!(at(0.3, 0.43) > 250);
    assert!(at(0.8, 0.37) < 5 && at(0.95, 0.37) < 5, "{} {}", at(0.8, 0.37), at(0.95, 0.37));
}
