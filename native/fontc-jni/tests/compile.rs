// SPDX-License-Identifier: Apache-2.0

//! The crate against real fontc, with a UFO small enough to read here. The comparison with fontmake on real fonts is
//! `golden-path`'s `FontcParityTest`.

use std::{
    fs,
    path::{Path, PathBuf},
};

use candlepunch_fontc::{Outcome, compile};

struct Folder(PathBuf);

impl Folder {
    fn new(name: &str) -> Self {
        let path =
            std::env::temp_dir().join(format!("candlepunch-fontc-{name}-{}", std::process::id()));
        let _ = fs::remove_dir_all(&path);
        fs::create_dir_all(&path).unwrap();
        Folder(path)
    }
}

impl Drop for Folder {
    fn drop(&mut self) {
        let _ = fs::remove_dir_all(&self.0);
    }
}

fn plist(body: &str) -> String {
    format!("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<plist version=\"1.0\">{body}</plist>\n")
}

/// A UFO 3 with a square A and a space, in the shape core-font writes one.
fn write_ufo(root: &Path) -> PathBuf {
    let ufo = root.join("source.ufo");
    fs::create_dir_all(ufo.join("glyphs")).unwrap();
    let files = [
        (
            "metainfo.plist",
            plist("<dict><key>creator</key><string>test</string><key>formatVersion</key><integer>3</integer></dict>"),
        ),
        (
            "fontinfo.plist",
            plist(
                "<dict><key>familyName</key><string>Seed</string><key>styleName</key><string>Regular</string>\
                 <key>unitsPerEm</key><integer>1000</integer><key>ascender</key><integer>800</integer>\
                 <key>descender</key><integer>-200</integer></dict>",
            ),
        ),
        (
            "layercontents.plist",
            plist("<array><array><string>public.default</string><string>glyphs</string></array></array>"),
        ),
        (
            "lib.plist",
            plist("<dict><key>public.glyphOrder</key><array><string>space</string><string>A</string></array></dict>"),
        ),
        (
            "glyphs/contents.plist",
            plist("<dict><key>space</key><string>space.glif</string><key>A</key><string>A_.glif</string></dict>"),
        ),
        (
            "glyphs/space.glif",
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<glyph name=\"space\" format=\"2\"><advance width=\"250\"/>\
             <unicode hex=\"0020\"/></glyph>\n"
                .to_string(),
        ),
        (
            "glyphs/A_.glif",
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<glyph name=\"A\" format=\"2\"><advance width=\"600\"/>\
             <unicode hex=\"0041\"/><outline><contour><point x=\"50\" y=\"0\" type=\"line\"/>\
             <point x=\"550\" y=\"0\" type=\"line\"/><point x=\"550\" y=\"700\" type=\"line\"/>\
             <point x=\"50\" y=\"700\" type=\"line\"/></contour></outline></glyph>\n"
                .to_string(),
        ),
    ];
    for (name, text) in files {
        fs::write(ufo.join(name), text).unwrap();
    }
    ufo
}

#[test]
fn a_ufo_becomes_a_truetype_font() {
    let folder = Folder::new("ok");
    let ufo = write_ufo(&folder.0);
    let out = folder.0.join("font.ttf");
    let report = compile(&ufo, &out);
    let bytes = fs::read(&out).unwrap_or_else(|_| panic!("no font: {report:?}"));
    assert_eq!(report.outcome, Outcome::Written(bytes.len() as u64));
    assert_eq!(&bytes[..4], &[0, 1, 0, 0], "a TrueType font");
}

#[test]
fn a_broken_glyph_is_named_and_nothing_is_written() {
    let folder = Folder::new("broken");
    let ufo = write_ufo(&folder.0);
    fs::write(
        ufo.join("glyphs/A_.glif"),
        "<glyph name=\"A\" format=\"2\"><outline><contour>",
    )
    .unwrap();
    let out = folder.0.join("font.ttf");
    match compile(&ufo, &out).outcome {
        Outcome::Failed(message) => assert!(message.contains("A_.glif"), "{message}"),
        other => panic!("{other:?}"),
    }
    assert!(!out.exists());
}

#[test]
fn an_error_in_the_feature_file_says_what_and_where() {
    let folder = Folder::new("features");
    let ufo = write_ufo(&folder.0);
    fs::write(
        ufo.join("features.fea"),
        "feature liga {\n    sub nosuchglyph by A;\n} liga;\n",
    )
    .unwrap();
    match compile(&ufo, &folder.0.join("font.ttf")).outcome {
        Outcome::Failed(message) => {
            assert!(message.contains("nosuchglyph"), "{message}");
            assert!(message.contains("features.fea line 2"), "{message}");
        }
        other => panic!("{other:?}"),
    }
}

#[test]
fn a_ufo_that_is_not_there_is_an_error() {
    let folder = Folder::new("missing");
    match compile(&folder.0.join("none.ufo"), &folder.0.join("font.ttf")).outcome {
        Outcome::Failed(message) => assert!(message.contains("none.ufo"), "{message}"),
        other => panic!("{other:?}"),
    }
}
