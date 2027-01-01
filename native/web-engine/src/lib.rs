// SPDX-License-Identifier: Apache-2.0

//! What `engine-worker.js` calls. Files go in and come out through WASI's file system, which the worker keeps in memory:
//! the source and the answer are files under `/work`, and each function answers how long its answer file is.

/// Compiles `/work/source.designspace`, or `/work/source.ufo` where there is none, to `/work/font.ttf` and writes the report (`Report::to_wire`) to `/work/report.txt`.
#[cfg(feature = "compile")]
#[unsafe(no_mangle)]
pub extern "C" fn candlepunch_compile() {
    use std::path::Path;
    let family = Path::new("/work/source.designspace");
    let source = if family.exists() {
        family
    } else {
        Path::new("/work/source.ufo")
    };
    let report = candlepunch_fontc::compile(source, Path::new("/work/font.ttf"));
    let _ = std::fs::write("/work/report.txt", report.to_wire());
}

/// Writes fontc's version to `/work/version.txt`.
#[cfg(feature = "compile")]
#[unsafe(no_mangle)]
pub extern "C" fn candlepunch_compiler_version() {
    let _ = std::fs::write("/work/version.txt", candlepunch_fontc::version());
}

#[cfg(feature = "check")]
#[link(wasm_import_module = "candlepunch")]
unsafe extern "C" {
    /// Tells the worker which check is about to run (or has run), out of how many, so it can show progress and knows
    /// where to carry on if this one traps. `text` is the check's id, then its lines, one a line; empty before it ran.
    fn progress(done: u32, total: u32, text: *const u8, length: usize);
}

/// Checks every file in `/work/fonts`, leaving out the first `from` checks.
#[cfg(feature = "check")]
#[unsafe(no_mangle)]
pub extern "C" fn candlepunch_check(from: u32) -> i32 {
    let mut files = Vec::new();
    let Ok(folder) = std::fs::read_dir("/work/fonts") else {
        return 1;
    };
    for entry in folder.flatten() {
        if let (Ok(name), Ok(bytes)) =
            (entry.file_name().into_string(), std::fs::read(entry.path()))
        {
            files.push((name, bytes));
        }
    }
    files.sort_by(|a, b| a.0.cmp(&b.0));
    let run = match candlepunch_gf_check::Run::new(files) {
        Ok(run) => run,
        Err(error) => {
            let _ = std::fs::write("/work/error.txt", error);
            return 2;
        }
    };
    run.run(from as usize, |done, total, id, lines| {
        let mut text = id.to_string();
        for line in lines {
            text.push('\n');
            text.push_str(&line.to_wire());
        }
        // SAFETY: the pointer and length describe `text`, which lives until the call returns.
        unsafe { progress(done as u32, total as u32, text.as_ptr(), text.len()) };
        true
    });
    0
}
