//! The way in from Kotlin: Engine.kt. Photos stay here, outside the space Android gives an app for its objects, and Kotlin holds their numbers.
use crate::cutout::{Behind, Matte, Stroke, cut};
use crate::photo::Photo;
use crate::remove::remove;
use jni::JNIEnv;
use jni::objects::{JClass, JFloatArray, JIntArray};
use jni::sys::{jboolean, jfloat, jint, jlong};
use std::panic::{AssertUnwindSafe, catch_unwind};

/// Runs `work`; a strange photo must never take the app down with it.
fn safely<T>(otherwise: T, work: impl FnOnce() -> Option<T>) -> T {
    catch_unwind(AssertUnwindSafe(work)).ok().flatten().unwrap_or(otherwise)
}

/// # Safety
/// `at` is 0 or the number of a `T` that nobody else uses now and that was not let go of. Engine.kt sees to that.
unsafe fn held<'a, T>(at: jlong) -> Option<&'a mut T> {
    unsafe { (at as *mut T).as_mut() }
}

fn floats(env: &JNIEnv, from: &JFloatArray) -> Option<Vec<f32>> {
    let mut to = vec![0f32; env.get_array_length(from).ok()? as usize];
    env.get_float_array_region(from, 0, &mut to).ok()?;
    Some(to)
}

fn rows(photo: &mut Photo, top: jint, rows: jint) -> Option<&mut [u32]> {
    let (top, rows) = (usize::try_from(top).ok()?, usize::try_from(rows).ok()?);
    photo.pixels.get_mut(top.checked_mul(photo.width)?..(top + rows).checked_mul(photo.width)?)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_app_plainwright_photo_image_Engine_blank(_: JNIEnv, _: JClass, width: jint, height: jint) -> jlong {
    safely(0, || {
        let (w, h) = (usize::try_from(width).ok()?, usize::try_from(height).ok()?);
        let mut pixels = Vec::new();
        pixels.try_reserve_exact(w.checked_mul(h).filter(|n| *n > 0)?).ok()?;
        pixels.resize(w * h, 0);
        Some(Box::into_raw(Box::new(Photo { width: w, height: h, pixels })) as jlong)
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_app_plainwright_photo_image_Engine_fill(env: JNIEnv, _: JClass, photo: jlong, from: JIntArray, top: jint, many: jint) -> jboolean {
    safely(0, || {
        // SAFETY: Engine.kt hands in a photo it holds.
        let to = rows(unsafe { held::<Photo>(photo) }?, top, many)?;
        // SAFETY: the same size and alignment, and every value is a valid one.
        env.get_int_array_region(&from, 0, unsafe { std::slice::from_raw_parts_mut(to.as_mut_ptr().cast::<i32>(), to.len()) }).ok()?;
        Some(1)
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_app_plainwright_photo_image_Engine_read(env: JNIEnv, _: JClass, photo: jlong, to: JIntArray, top: jint, many: jint) -> jboolean {
    safely(0, || {
        // SAFETY: Engine.kt hands in a photo it holds.
        let from = rows(unsafe { held::<Photo>(photo) }?, top, many)?;
        // SAFETY: the same size and alignment, and every value is a valid one.
        env.set_int_array_region(&to, 0, unsafe { std::slice::from_raw_parts(from.as_ptr().cast::<i32>(), from.len()) }).ok()?;
        Some(1)
    })
}

/// Removes what lies within `radius` of the line through `spots` from `screen`, and from `whole` unless that is 0.
#[unsafe(no_mangle)]
pub extern "system" fn Java_app_plainwright_photo_image_Engine_remove(env: JNIEnv, _: JClass, screen: jlong, whole: jlong, spots: JFloatArray, radius: jfloat) -> jboolean {
    safely(0, || {
        if screen == whole { return None }
        // SAFETY: Engine.kt hands in two different photos it holds, or 0.
        let (screen, whole) = unsafe { (held::<Photo>(screen)?, held::<Photo>(whole)) };
        let spots: Vec<[f32; 2]> = floats(&env, &spots)?.chunks_exact(2).map(|s| [s[0], s[1]]).collect();
        Some(remove(screen, whole, &spots, radius) as jboolean)
    })
}

/// Cuts out what the strokes lie on; 0 when there is nothing. `strokes` holds, for each: 1 for what stays or 0, the radius, how many spots, and
/// the spots.
#[unsafe(no_mangle)]
pub extern "system" fn Java_app_plainwright_photo_image_Engine_cut(env: JNIEnv, _: JClass, photo: jlong, strokes: JFloatArray) -> jlong {
    safely(0, || {
        let n = floats(&env, &strokes)?;
        let mut all = Vec::new();
        let mut at = 0;
        while let Some(&[keep, radius, many]) = n.get(at..at + 3) {
            let spots = n.get(at + 3..at + 3 + 2 * many as usize)?;
            all.push(Stroke { keep: keep != 0.0, radius, spots: spots.chunks_exact(2).map(|s| [s[0], s[1]]).collect() });
            at += 3 + spots.len();
        }
        // SAFETY: Engine.kt hands in a photo it holds.
        Some(Box::into_raw(Box::new(cut(unsafe { held::<Photo>(photo) }?, &all)?)) as jlong)
    })
}

/// Puts something behind what was cut out: `kind` is the place in Kotlin's `Behind`, and 4 dims it.
#[unsafe(no_mangle)]
pub extern "system" fn Java_app_plainwright_photo_image_Engine_put(_: JNIEnv, _: JClass, photo: jlong, matte: jlong, kind: jint, much: jfloat, colour: jint) -> jboolean {
    safely(0, || {
        // SAFETY: Engine.kt hands in a photo and a matte it holds.
        let (photo, matte) = unsafe { (held::<Photo>(photo)?, held::<Matte>(matte)?) };
        matte.put(photo, match kind { 0 => Behind::Nothing, 1 => Behind::Blur(much), 2 => Behind::Colour(colour as u32), 3 => Behind::Grey, _ => Behind::Dim });
        Some(1)
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_app_plainwright_photo_image_Engine_freePhoto(_: JNIEnv, _: JClass, photo: jlong) {
    // SAFETY: Engine.kt lets go of a photo once.
    if photo != 0 { drop(unsafe { Box::from_raw(photo as *mut Photo) }) }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_app_plainwright_photo_image_Engine_freeMatte(_: JNIEnv, _: JClass, matte: jlong) {
    // SAFETY: Engine.kt lets go of a matte once.
    if matte != 0 { drop(unsafe { Box::from_raw(matte as *mut Matte) }) }
}
