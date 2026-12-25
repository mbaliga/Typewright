// SPDX-License-Identifier: Apache-2.0
//
// fontc, Google's font compiler, as the iPhone and iPad app calls it (native/fontc-jni/src/lib.rs, `mod c`).

#ifndef CANDLEPUNCH_FONTC_H
#define CANDLEPUNCH_FONTC_H

/// Compiles the UFO at `source` and writes the font to `output`. Answers how it went as lines of text, which
/// `FontcReport.parse` in the `:compile` module reads. Blocks until the build is over; one build runs at a time.
/// Give the answer back to `candlepunch_fontc_free`.
char *_Nullable candlepunch_fontc_compile(const char *_Nonnull source, const char *_Nonnull output);

/// fontc's version, "2.0.1". Give it back to `candlepunch_fontc_free`.
char *_Nullable candlepunch_fontc_version(void);

/// Google Fonts' own checks on the font at `font`, which they are to know by `name`: one line for each finding, then
/// U+0001, then the ids of the checks that broke down. Blocks until they are done. Give it back to `candlepunch_fontc_free`.
char *_Nullable candlepunch_fontc_check(const char *_Nonnull font, const char *_Nonnull name);

/// Asks a run of `candlepunch_fontc_check` to end after the check it is on.
void candlepunch_fontc_stop_checking(void);

/// Frees what the others answered.
void candlepunch_fontc_free(char *_Nullable text);

#endif
