// SPDX-License-Identifier: Apache-2.0

//! Google Fonts' own checks on a compiled font: Fontspector's `googlefonts` profile, with the network off.
//!
//! [`Run`] works out which checks apply to a set of files and runs them one at a time, so a caller can show progress,
//! stop between two checks, and carry on past one that breaks down. Each answer is one line of text
//! ([`Line::to_wire`]), so the boundary to Kotlin carries strings and nothing else.
//!
//! Nothing here opens a file or a connection: the font is given as bytes, and [`Context::skip_network`] makes every
//! check that would ask a server answer SKIP instead.

use std::{collections::HashMap, path::PathBuf};

use fontspector_checkapi::{
    CheckResult, Context, Profile, ProfileProvider, Registry, StatusCode, Testable,
    TestableCollection, TestableType,
};

/// The Fontspector profile this runs, by its own name.
pub const PROFILE: &str = "googlefonts";

/// The version of the Google Fonts profile this links, for the page that says what ran.
pub const VERSION: &str = "1.10.4";

/// The checks this never runs, so that every device runs the same ones: whether FreeType can draw the font needs FreeType, which a browser
/// does not have and a phone would need compiled in C (native/vendor/freetype-rs).
const LEFT_OUT: [&str; 1] = ["freetype_rasterizer"];

/// One check's answer: Fontspector's own id, title, word and message. A check with several findings gives one line for
/// each, all with the same id.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Line {
    pub id: String,
    pub status: String,
    pub code: String,
    pub title: String,
    pub message: String,
}

impl Line {
    /// `<status>\t<id>\t<code>\t<title>\t<message>`, where a backslash, a tab or a line break in a field is written
    /// `\\`, `\t`, `\n` or `\r`, so a line is always one record.
    pub fn to_wire(&self) -> String {
        [&self.status, &self.id, &self.code, &self.title, &self.message]
            .map(|field| escape(field))
            .join("\t")
    }
}

fn escape(text: &str) -> String {
    text.replace('\\', "\\\\")
        .replace('\t', "\\t")
        .replace('\n', "\\n")
        .replace('\r', "\\r")
}

/// The files to check and the checks that apply to them, in the profile's order.
pub struct Run {
    registry: Registry<'static>,
    collection: TestableCollection,
}

impl Run {
    /// [files] are names and bytes: the font, and beside it whatever of `OFL.txt`, `METADATA.pb` and
    /// `DESCRIPTION.en_us.html` there is. The name matters, because the profile reads the style from it.
    pub fn new(files: Vec<(String, Vec<u8>)>) -> Result<Run, String> {
        let mut registry = Registry::new();
        let failed = |error| format!("the checks could not be set up: {error}");
        fontspector_profile_opentype::OpenType
            .register(&mut registry)
            .map_err(failed)?;
        fontspector_profile_universal::Universal
            .register(&mut registry)
            .map_err(failed)?;
        fontspector_profile_googlefonts::GoogleFonts
            .register(&mut registry)
            .map_err(failed)?;
        let testables = files
            .into_iter()
            .map(|(name, bytes)| Testable::new_with_contents(PathBuf::from(name), bytes))
            .collect();
        Ok(Run {
            registry,
            collection: TestableCollection::from_testables(testables, Some(".".to_string())),
        })
    }

    /// Runs every check, giving [each] the number done, the number there are and what the check said. It stops when
    /// [each] answers false. [from] leaves out the first checks, for a caller that carries on after one that trapped.
    pub fn run(&self, from: usize, mut each: impl FnMut(usize, usize, &str, &[Line]) -> bool) {
        let Some(profile) = self.profile() else { return };
        let testables: Vec<TestableType> = self.collection.collection_and_files().collect();
        let context = Context {
            skip_network: true,
            ..Default::default()
        };
        let order = profile.check_order(
            &[],
            &LEFT_OUT.map(String::from),
            &self.registry,
            context,
            &HashMap::new(),
            &testables,
        );
        let total = order.len();
        for (index, (section, testable, check, context)) in order.iter().enumerate().skip(from) {
            if !each(index, total, check.id, &[]) {
                return;
            }
            let lines = check
                .run(testable, context, Some(section))
                .map(|result| lines_of(&result))
                .unwrap_or_default();
            if !each(index + 1, total, check.id, &lines) {
                return;
            }
        }
    }

    fn profile(&self) -> Option<&Profile> {
        self.registry.get_profile(PROFILE)
    }
}

fn lines_of(result: &CheckResult) -> Vec<Line> {
    let line = |status: StatusCode, code: &str, message: &str| Line {
        id: result.check_id.clone(),
        status: status.to_string(),
        code: code.to_string(),
        title: result.check_name.clone(),
        message: message.to_string(),
    };
    if result.subresults.is_empty() {
        return vec![line(StatusCode::Pass, "", "")];
    }
    result
        .subresults
        .iter()
        .map(|status| {
            line(
                status.severity,
                status.code.as_deref().unwrap_or_default(),
                status.message.as_deref().unwrap_or_default(),
            )
        })
        .collect()
}

/// Every check's lines at once, for a caller that needs no progress.
pub fn check_all(files: Vec<(String, Vec<u8>)>) -> Result<Vec<Line>, String> {
    let run = Run::new(files)?;
    let mut all = Vec::new();
    run.run(0, |_, _, _, lines| {
        all.extend_from_slice(lines);
        true
    });
    Ok(all)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_line_is_one_record_whatever_its_text_holds() {
        let line = Line {
            id: "a/b".into(),
            status: "FAIL".into(),
            code: "bad".into(),
            title: "One\ttwo".into(),
            message: "C:\\x\nnext".into(),
        };
        assert_eq!(line.to_wire(), "FAIL\ta/b\tbad\tOne\\ttwo\tC:\\\\x\\nnext");
    }
}
