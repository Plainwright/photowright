//! The cheapest way to cut a grid of pixels in two: the largest flow from one side to the other, by Dinic's method (1970).

/// The eight neighbours, each next to the one opposite it.
const STEPS: [(i32, i32); 8] = [(1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (-1, -1), (-1, 1), (1, -1)];

pub struct Grid {
    w: usize,
    h: usize,
    /// What still fits through to each neighbour, and into and out of the grid at each pixel.
    room: Vec<[f32; 8]>,
    into: Vec<f32>,
    out: Vec<f32>,
}

const LEAST: f32 = 1e-4;

impl Grid {
    /// `keep` is what it costs to put a pixel on the far side, and `drop` what it costs to keep it.
    pub fn new(w: usize, h: usize, keep: Vec<f32>, drop: Vec<f32>) -> Self {
        // What both have in common flows straight through.
        let (into, out) = keep.iter().zip(&drop).map(|(k, d)| { let both = k.min(*d); (k - both, d - both) }).unzip();
        Grid { w, h, room: vec![[0.0; 8]; w * h], into, out }
    }

    /// Pixels apart by a step cost `cost(i, j)` to cut between; asked once for each pair.
    pub fn join(&mut self, cost: impl Fn(usize, usize, bool) -> f32) {
        for i in 0..self.w * self.h {
            for d in [0, 2, 4, 6] {
                if let Some(j) = self.next(i, d) { let c = cost(i, j, d >= 4); self.room[i][d] = c; self.room[j][d + 1] = c }
            }
        }
    }

    #[inline]
    fn next(&self, i: usize, d: usize) -> Option<usize> {
        let (x, y) = ((i % self.w) as i32 + STEPS[d].0, (i / self.w) as i32 + STEPS[d].1);
        (x >= 0 && y >= 0 && x < self.w as i32 && y < self.h as i32).then(|| y as usize * self.w + x as usize)
    }

    /// Which pixels are on the near side of the cheapest cut.
    pub fn cut(mut self) -> Vec<bool> {
        let n = self.w * self.h;
        let mut level = vec![-1i32; n];
        let mut line = Vec::with_capacity(n);
        loop {
            level.fill(-1);
            line.clear();
            for i in 0..n { if self.into[i] > LEAST { level[i] = 0; line.push(i) } }
            let mut at = 0;
            let mut reached = false;
            while at < line.len() {
                let i = line[at];
                at += 1;
                if self.out[i] > LEAST { reached = true }
                for d in 0..8 {
                    if self.room[i][d] <= LEAST { continue }
                    if let Some(j) = self.next(i, d) && level[j] < 0 { level[j] = level[i] + 1; line.push(j) }
                }
            }
            if !reached { return level.into_iter().map(|l| l >= 0).collect() }
            let mut tried = vec![0u8; n];
            let mut path: Vec<(usize, usize)> = Vec::new();
            for start in 0..n {
                if level[start] != 0 { continue }
                while self.into[start] > LEAST {
                    path.clear();
                    let mut i = start;
                    let found = loop {
                        if self.out[i] > LEAST { break true }
                        let d = tried[i] as usize;
                        if d == 8 {
                            // A dead end: back one step, and don't come here again.
                            let Some((p, _)) = path.pop() else { break false };
                            tried[p] += 1;
                            i = p;
                            continue;
                        }
                        match self.next(i, d) {
                            Some(j) if self.room[i][d] > LEAST && level[j] == level[i] + 1 => { path.push((i, d)); i = j }
                            _ => tried[i] += 1,
                        }
                    };
                    if !found { break }
                    let much = path.iter().map(|(p, d)| self.room[*p][*d]).fold(self.into[start].min(self.out[i]), f32::min);
                    self.into[start] -= much;
                    self.out[i] -= much;
                    for (p, d) in &path {
                        self.room[*p][*d] -= much;
                        if let Some(j) = self.next(*p, *d) { self.room[j][d ^ 1] += much }
                    }
                }
            }
        }
    }
}
