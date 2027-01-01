// SPDX-License-Identifier: Apache-2.0

//! One UFO in, one TrueType font out, for `FontcNative.kt` in Candlepunch's `:compile` module and the iPhone and iPad app.
//!
//! [`compile`] is the whole of it and knows nothing of Java or Swift; the modules at the end put it behind JNI, for
//! Android and the desktop, and behind three C functions, for iOS (`include/candlepunch_fontc.h`). A build
//! never panics across the boundary: fontc's own jobs report a panic as an error, and everything else runs under
//! [`std::panic::catch_unwind`]. The answer is a [`Report`], written as lines of text ([`Report::to_wire`]) so the
//! boundary carries one string and no Java objects.
//!
//! **A running build cannot be interrupted.** fontc 2.0.1 has no cancel: its job scheduler is private and only stops
//! on an error. The Kotlin side therefore stops waiting when the person cancels, and throws the result away when it
//! arrives; the build works on a temporary copy, so nothing of the person's is touched either way.

use std::{
    fs,
    panic::{AssertUnwindSafe, catch_unwind},
    path::Path,
    sync::{Mutex, Once, PoisonError},
};

use fontc::{Input, Options, SourceOptions};
use log::{Level, LevelFilter, Log, Metadata, Record};

/// How a build ended.
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum Outcome {
    /// The font was written, and is this many bytes long.
    Written(u64),
    /// The build stopped; the words are fontc's own, with the causes it gives.
    Failed(String),
    /// Something in fontc or here panicked. That is a fault in the compiler, not in the font, and is said apart.
    Panicked(String),
}

/// How a build ended and the warnings fontc logged on the way, in order.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Report {
    pub outcome: Outcome,
    pub warnings: Vec<String>,
}

impl Report {
    /// The report as lines of `<word> <text>`: any number of `warn`, then exactly one `ok`, `error` or `panic`.
    /// A backslash or a line break in the text is written `\\`, `\n` or `\r`, so a line is always one record.
    pub fn to_wire(&self) -> String {
        let mut lines: Vec<String> = self
            .warnings
            .iter()
            .map(|w| format!("warn {}", escape(w)))
            .collect();
        lines.push(match &self.outcome {
            Outcome::Written(bytes) => format!("ok {bytes}"),
            Outcome::Failed(message) => format!("error {}", escape(message)),
            Outcome::Panicked(message) => format!("panic {}", escape(message)),
        });
        lines.join("\n")
    }
}

fn escape(text: &str) -> String {
    text.replace('\\', "\\\\")
        .replace('\n', "\\n")
        .replace('\r', "\\r")
}

/// One build at a time, so the warnings collected during a build are that build's.
static BUILD: Mutex<()> = Mutex::new(());

/// Compiles the UFO (or designspace) at `source` and writes the font to `output`, whose folder must exist.
///
/// The settings are fontc's defaults, which are fontmake's: contours are turned to TrueType's direction, cubic curves
/// become quadratic within a thousandth of an em, a glyph that mixes contours and components becomes contours, and
/// production names are used when the UFO asks for them. `output` is written only when the build succeeded.
pub fn compile(source: &Path, output: &Path) -> Report {
    let _one_at_a_time = BUILD.lock().unwrap_or_else(PoisonError::into_inner);
    collector::install();
    collector::drain();
    let outcome = match catch_unwind(AssertUnwindSafe(|| build(source, output))) {
        Ok(Ok(bytes)) => Outcome::Written(bytes),
        Ok(Err(BuildError::Compiler(fontc::Error::Panic(message)))) => Outcome::Panicked(message),
        Ok(Err(error)) => Outcome::Failed(error.to_string()),
        Err(panic) => Outcome::Panicked(panic_message(panic.as_ref())),
    };
    Report {
        outcome,
        warnings: collector::drain(),
    }
}

enum BuildError {
    Compiler(fontc::Error),
    Write(std::io::Error),
}

impl std::fmt::Display for BuildError {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            BuildError::Compiler(error) => {
                if let fontc::Error::Backend(fontbe::error::Error::FeaCompileError(features)) =
                    error
                    && let Some(found) = features.diagnostics()
                {
                    // The error itself says only how many there are. The set's Debug is its printed form, uncoloured.
                    return write!(f, "{}", feature_errors(&format!("{found:?}")));
                }
                write!(f, "{}", error.display_with_causes())
            }
            BuildError::Write(error) => {
                write!(f, "the compiled font could not be written: {error}")
            }
        }
    }
}

/// fea-rs prints each thing it found in a feature file as `error: <what>`, then `in <path> at <line>:<column>`, then
/// a gutter, the line itself behind `<line> | `, and carets under the place. A message in an app has no fixed-width
/// lines to point into, so this keeps what, where and the line, which holds the name fea-rs leaves out of "glyph not
/// in font", for the first few errors.
fn feature_errors(printed: &str) -> String {
    const SHOWN: usize = 3;
    let lines: Vec<&str> = printed.lines().collect();
    let found: Vec<String> = lines
        .iter()
        .enumerate()
        .filter_map(|(i, line)| {
            let (_, what) = line.split_once("error: ")?;
            let place = lines.get(i + 1)?.strip_prefix("in ")?;
            let (path, at) = place.rsplit_once(" at ")?;
            let (row, _column) = at.trim().split_once(':')?;
            let text = lines
                .get(i + 3)
                .and_then(|line| line.split_once(" | "))
                .map(|(_, text)| text.trim())
                .filter(|text| !text.is_empty());
            Some(match text {
                Some(text) => format!("{path} line {row}: {what} (\u{201c}{text}\u{201d})"),
                None => format!("{path} line {row}: {what}"),
            })
        })
        .collect();
    if found.is_empty() {
        return printed.to_string();
    }
    let more = match found.len().saturating_sub(SHOWN) {
        0 => String::new(),
        more => format!("; and {more} more"),
    };
    format!("{}{more}", found[..found.len().min(SHOWN)].join("; "))
}

fn build(source: &Path, output: &Path) -> Result<u64, BuildError> {
    let source = Input::new(source)
        .and_then(|input| input.create_source(&SourceOptions::default()))
        .map_err(BuildError::Compiler)?;
    let font = fontc::generate_font(source, Options::default()).map_err(BuildError::Compiler)?;
    fs::write(output, &font).map_err(BuildError::Write)?;
    Ok(font.len() as u64)
}

fn panic_message(panic: &(dyn std::any::Any + Send)) -> String {
    if let Some(text) = panic.downcast_ref::<&'static str>() {
        (*text).to_string()
    } else if let Some(text) = panic.downcast_ref::<String>() {
        text.clone()
    } else {
        "no message".to_string()
    }
}

/// Keeps what fontc logs at warning level or above, from whichever of its threads says it.
mod collector {
    use super::*;

    struct Collector;

    static COLLECTOR: Collector = Collector;
    static LINES: Mutex<Vec<String>> = Mutex::new(Vec::new());
    static INSTALL: Once = Once::new();

    impl Log for Collector {
        fn enabled(&self, metadata: &Metadata<'_>) -> bool {
            metadata.level() <= Level::Warn
        }

        fn log(&self, record: &Record<'_>) {
            if self.enabled(record.metadata()) {
                LINES
                    .lock()
                    .unwrap_or_else(PoisonError::into_inner)
                    .push(record.args().to_string());
            }
        }

        fn flush(&self) {}
    }

    pub(super) fn install() {
        INSTALL.call_once(|| {
            if log::set_logger(&COLLECTOR).is_ok() {
                log::set_max_level(LevelFilter::Warn);
            }
        });
    }

    pub(super) fn drain() -> Vec<String> {
        std::mem::take(&mut *LINES.lock().unwrap_or_else(PoisonError::into_inner))
    }
}

/// fontc's own version, which it also writes in the font's version string.
pub fn version() -> String {
    fontc::version()
}

/// Google Fonts' own checks on a font (native/gf-check), run one at a time on the thread that asks.
#[cfg(feature = "check")]
pub mod checks {
    use super::*;
    use std::sync::atomic::{AtomicBool, Ordering};

    static STOP: AtomicBool = AtomicBool::new(false);

    /// Asks a run under way to end after the check it is on.
    pub fn stop() {
        STOP.store(true, Ordering::Relaxed);
    }

    /// Every check's findings on the font at `font`, which the checks are to know by `name`: the lines of
    /// `candlepunch_gf_check::Line::to_wire`, then `\u{0}`, then the ids of the checks that broke down, one a line. A run that
    /// could not start, or was stopped, answers `\u{0}error ` and why. `each` is told how many checks are done, of how many.
    pub fn check(font: &Path, name: &str, mut each: impl FnMut(usize, usize)) -> String {
        STOP.store(false, Ordering::Relaxed);
        let run = fs::read(font)
            .map_err(|error| format!("the font could not be read: {error}"))
            .and_then(|bytes| candlepunch_gf_check::Run::new(vec![(name.to_string(), bytes)]));
        let run = match run {
            Ok(run) => run,
            Err(error) => return format!("\0error {error}"),
        };
        let mut said: Vec<String> = Vec::new();
        let mut broken: Vec<String> = Vec::new();
        let mut from = 0;
        loop {
            // The check that was begun and has not answered: a panic in it is its own fault, so the ones after it still run.
            let mut begun: Option<(usize, String)> = None;
            let ended = catch_unwind(AssertUnwindSafe(|| {
                run.run(from, |done, total, id, lines| {
                    if begun.as_ref().is_some_and(|(_, open)| open == id) {
                        said.extend(lines.iter().map(candlepunch_gf_check::Line::to_wire));
                        begun = None;
                    } else {
                        begun = Some((done, id.to_string()));
                    }
                    each(done, total);
                    !STOP.load(Ordering::Relaxed)
                });
            }));
            if STOP.load(Ordering::Relaxed) {
                return "\0error stopped".to_string();
            }
            match (ended, begun) {
                (Err(_), Some((at, id))) => {
                    broken.push(id);
                    from = at + 1;
                }
                _ => break,
            }
        }
        format!("{}\0{}", said.join("\n"), broken.join("\n"))
    }
}

/// The functions `FontcNative.kt` declares.
#[cfg(not(any(target_os = "ios", target_family = "wasm")))]
mod java {
    use super::*;
    use jni::{
        JNIEnv,
        objects::{JObject, JString},
        sys::jstring,
    };

    /// `external fun compile(source: String, output: String): String` of `com.asoc.candlepunch.compile.FontcNative`.
    /// Answers [`Report::to_wire`]; null only when Java could not make the string, with its exception pending.
    #[unsafe(no_mangle)]
    pub extern "system" fn Java_com_asoc_candlepunch_compile_FontcNative_compile<'local>(
        mut env: JNIEnv<'local>,
        _this: JObject<'local>,
        source: JString<'local>,
        output: JString<'local>,
    ) -> jstring {
        let paths = env
            .get_string(&source)
            .map(String::from)
            .and_then(|source| {
                env.get_string(&output)
                    .map(|output| (source, String::from(output)))
            });
        let report = match paths {
            Ok((source, output)) => compile(Path::new(&source), Path::new(&output)),
            Err(error) => Report {
                outcome: Outcome::Failed(format!("the paths could not be read: {error}")),
                warnings: Vec::new(),
            },
        };
        new_string(&env, &report.to_wire())
    }

    /// `external fun version(): String`: fontc's own version, which it also writes in the font's version string.
    #[unsafe(no_mangle)]
    pub extern "system" fn Java_com_asoc_candlepunch_compile_FontcNative_version<'local>(
        env: JNIEnv<'local>,
        _this: JObject<'local>,
    ) -> jstring {
        new_string(&env, &fontc::version())
    }

    /// `external fun check(font: String, name: String): String?` of `com.asoc.candlepunch.compile.FontcNative`: [`checks::check`].
    #[cfg(feature = "check")]
    #[unsafe(no_mangle)]
    pub extern "system" fn Java_com_asoc_candlepunch_compile_FontcNative_check<'local>(
        mut env: JNIEnv<'local>,
        _this: JObject<'local>,
        font: JString<'local>,
        name: JString<'local>,
    ) -> jstring {
        let given = env
            .get_string(&font)
            .map(String::from)
            .and_then(|font| env.get_string(&name).map(|name| (font, String::from(name))));
        let answer = match given {
            Ok((font, name)) => checks::check(Path::new(&font), &name, |_, _| {}),
            Err(error) => format!("\0error the font's path could not be read: {error}"),
        };
        new_string(&env, &answer)
    }

    /// `external fun stopChecking()`: [`checks::stop`].
    #[cfg(feature = "check")]
    #[unsafe(no_mangle)]
    pub extern "system" fn Java_com_asoc_candlepunch_compile_FontcNative_stopChecking<'local>(
        _env: JNIEnv<'local>,
        _this: JObject<'local>,
    ) {
        checks::stop();
    }

    fn new_string(env: &JNIEnv<'_>, text: &str) -> jstring {
        env.new_string(text)
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut())
    }
}

/// The functions `include/candlepunch_fontc.h` declares, which the iPhone and iPad app calls from Swift. Built for the
/// tests as well, so they are tried on every machine.
#[cfg(any(target_os = "ios", test))]
mod c {
    use super::*;
    use std::ffi::{CStr, CString, c_char};

    /// Compiles the UFO at `source` and writes the font to `output`, both UTF-8 paths. Answers [`Report::to_wire`],
    /// which the caller gives back to [`candlepunch_fontc_free`]; null only when the answer could not be made.
    ///
    /// # Safety
    /// `source` and `output` must each be null or a NUL-terminated string that lives until this returns.
    #[unsafe(no_mangle)]
    pub unsafe extern "C" fn candlepunch_fontc_compile(
        source: *const c_char,
        output: *const c_char,
    ) -> *mut c_char {
        let path = |text: *const c_char| {
            if text.is_null() {
                return Err("a path is missing".to_string());
            }
            // SAFETY: not null, and NUL-terminated as the caller promises.
            let text = unsafe { CStr::from_ptr(text) };
            text.to_str()
                .map(str::to_string)
                .map_err(|error| error.to_string())
        };
        let report = match path(source).and_then(|source| Ok((source, path(output)?))) {
            Ok((source, output)) => compile(Path::new(&source), Path::new(&output)),
            Err(error) => Report {
                outcome: Outcome::Failed(format!("the paths could not be read: {error}")),
                warnings: Vec::new(),
            },
        };
        give(report.to_wire())
    }

    /// fontc's own version, to be given back to [`candlepunch_fontc_free`].
    #[unsafe(no_mangle)]
    pub extern "C" fn candlepunch_fontc_version() -> *mut c_char {
        give(fontc::version())
    }

    /// Google Fonts' own checks on the font at `font`, which they are to know by `name`: [`checks::check`], with each NUL
    /// between the findings and the checks that broke down written as U+0001, since C text ends at a NUL.
    ///
    /// # Safety
    /// `font` and `name` must each be null or a NUL-terminated string that lives until this returns.
    #[cfg(feature = "check")]
    #[unsafe(no_mangle)]
    pub unsafe extern "C" fn candlepunch_fontc_check(
        font: *const c_char,
        name: *const c_char,
    ) -> *mut c_char {
        let read = |text: *const c_char| {
            if text.is_null() {
                return Err("it is missing".to_string());
            }
            // SAFETY: not null, and NUL-terminated as the caller promises.
            let text = unsafe { CStr::from_ptr(text) };
            text.to_str()
                .map(str::to_string)
                .map_err(|error| error.to_string())
        };
        let answer = match read(font).and_then(|font| Ok((font, read(name)?))) {
            Ok((font, name)) => checks::check(Path::new(&font), &name, |_, _| {}),
            Err(error) => format!("\0error the font's path could not be read: {error}"),
        };
        give(answer.replace('\0', "\u{1}"))
    }

    /// Asks a run of [`candlepunch_fontc_check`] to end after the check it is on.
    #[cfg(feature = "check")]
    #[unsafe(no_mangle)]
    pub extern "C" fn candlepunch_fontc_stop_checking() {
        checks::stop();
    }

    /// Frees what the others answered. Null is allowed.
    ///
    /// # Safety
    /// `text` must be null or come from one of the other functions, and be given back once.
    #[unsafe(no_mangle)]
    pub unsafe extern "C" fn candlepunch_fontc_free(text: *mut c_char) {
        if !text.is_null() {
            // SAFETY: made by `CString::into_raw` in `give`, and not freed before.
            drop(unsafe { CString::from_raw(text) });
        }
    }

    /// C text ends at its first NUL, so one inside the text, which no message of fontc's has, is written as a space.
    fn give(text: String) -> *mut c_char {
        CString::new(text.replace('\0', " ")).map_or(std::ptr::null_mut(), CString::into_raw)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_report_is_one_record_a_line_whatever_the_text_holds() {
        let report = Report {
            outcome: Outcome::Failed("glyph A\nC:\\fonts\r".to_string()),
            warnings: vec!["one\ntwo".to_string(), "three".to_string()],
        };
        assert_eq!(
            report.to_wire(),
            "warn one\\ntwo\nwarn three\nerror glyph A\\nC:\\\\fonts\\r"
        );
        let written = Report {
            outcome: Outcome::Written(12),
            warnings: Vec::new(),
        };
        assert_eq!(written.to_wire(), "ok 12");
    }

    #[test]
    fn a_feature_error_keeps_what_where_and_the_line() {
        let one = "error: glyph not in font\nin features.fea at 2:8\n  | \n2 |     sub x by A;\n  |         ^\n";
        assert_eq!(
            feature_errors(one),
            "features.fea line 2: glyph not in font (\u{201c}sub x by A;\u{201d})"
        );
        let four = feature_errors(&one.repeat(4));
        assert!(four.ends_with("; and 1 more"), "{four}");
        assert_eq!(feature_errors("something else"), "something else");
    }

    #[test]
    fn the_c_functions_answer_text_and_take_it_back() {
        use std::ffi::{CStr, CString};
        let read = |text: *mut std::ffi::c_char| {
            assert!(!text.is_null());
            // SAFETY: from one of the functions under test, read once and then given back.
            unsafe {
                let owned = CStr::from_ptr(text).to_str().unwrap().to_string();
                c::candlepunch_fontc_free(text);
                owned
            }
        };
        assert_eq!(read(c::candlepunch_fontc_version()), fontc::version());
        let nowhere = CString::new("/nowhere/at/all.ufo").unwrap();
        // SAFETY: a NUL-terminated string that outlives the calls, and null, which is allowed.
        let (missing, null) = unsafe {
            (
                c::candlepunch_fontc_compile(nowhere.as_ptr(), nowhere.as_ptr()),
                c::candlepunch_fontc_compile(std::ptr::null(), nowhere.as_ptr()),
            )
        };
        assert!(read(missing).starts_with("error "));
        assert_eq!(
            read(null),
            "error the paths could not be read: a path is missing"
        );
        // SAFETY: null is allowed.
        unsafe { c::candlepunch_fontc_free(std::ptr::null_mut()) };
    }

    #[cfg(feature = "check")]
    #[test]
    fn a_real_font_is_checked_and_a_missing_one_says_so() {
        let font = Path::new(env!("CARGO_MANIFEST_DIR")).join("../../fonts/HyleDeco-Regular.ttf");
        let mut last = (0, 0);
        let answer = checks::check(&font, "HyleDeco-Regular.ttf", |done, total| {
            last = (done, total)
        });
        let (lines, _broken) = answer.split_once('\0').unwrap();
        assert!(lines.lines().count() > 100, "{answer}");
        assert!(lines.lines().all(|line| line.split('\t').count() == 5));
        assert_eq!(last.0, last.1, "every check was run");
        let missing = checks::check(Path::new("/nowhere.ttf"), "nowhere.ttf", |_, _| {});
        assert!(
            missing.starts_with("\0error the font could not be read"),
            "{missing}"
        );
    }

    #[test]
    fn a_panic_keeps_its_words() {
        let caught = catch_unwind(|| panic!("glyph {}", "A")).unwrap_err();
        assert_eq!(panic_message(caught.as_ref()), "glyph A");
    }
}
