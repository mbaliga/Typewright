// SPDX-License-Identifier: Apache-2.0

//! The part of freetype-rs that Fontspector's one FreeType check calls, with no FreeType behind it: opening the library is an [`Error`].

use std::{convert::Infallible, fmt};

#[derive(Clone, Copy, Debug)]
pub struct Error;

impl fmt::Display for Error {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        f.write_str("Candlepunch's checks have no FreeType")
    }
}

impl std::error::Error for Error {}

/// A FreeType library, which nothing can open.
#[derive(Debug)]
pub struct Library(Infallible);

impl Library {
    pub fn init() -> Result<Library, Error> {
        Err(Error)
    }

    pub fn new_memory_face(
        &self,
        _font: impl Into<Vec<u8>>,
        _index: isize,
    ) -> Result<face::Face, Error> {
        match self.0 {}
    }
}

pub mod face {
    use super::Error;
    use std::convert::Infallible;

    #[derive(Clone, Copy, Debug)]
    pub struct LoadFlag;

    impl LoadFlag {
        pub const RENDER: LoadFlag = LoadFlag;
    }

    /// A font FreeType has read, of which there is none.
    #[derive(Debug)]
    pub struct Face(Infallible);

    impl Face {
        pub fn set_char_size(
            &self,
            _width: isize,
            _height: isize,
            _across: u32,
            _up: u32,
        ) -> Result<(), Error> {
            match self.0 {}
        }

        pub fn load_char(&self, _character: usize, _flags: LoadFlag) -> Result<(), Error> {
            match self.0 {}
        }
    }
}
