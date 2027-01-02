//! Fills a hole in a picture with what fits: see patchmatch.rs.
mod membrane;
mod patchmatch;

pub use patchmatch::{CompleteParams, Filled, complete};
