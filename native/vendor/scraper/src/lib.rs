// SPDX-License-Identifier: Apache-2.0

//! The part of `scraper`'s surface that Fontspector's description checks name, reading nothing: see Cargo.toml.

/// A document. There is no way to have one.
pub struct Html {
    pub errors: Vec<String>,
}

impl Html {
    pub fn parse_fragment(_html: &str) -> Html {
        panic!("this copy of Fontspector does not read HTML")
    }

    pub fn select<'a>(&'a self, _selector: &Selector) -> std::iter::Empty<ElementRef> {
        std::iter::empty()
    }
}

pub struct Selector;

impl Selector {
    pub fn parse(_selector: &str) -> Result<Selector, std::convert::Infallible> {
        Ok(Selector)
    }
}

pub struct ElementRef(Element);

impl ElementRef {
    pub fn value(&self) -> &'static Element {
        &Element
    }

    pub fn text(&self) -> std::iter::Empty<&'static str> {
        std::iter::empty()
    }
}

pub struct Element;

impl Element {
    pub fn name(&self) -> &'static str {
        ""
    }

    pub fn attr(&self, _name: &str) -> Option<&'static str> {
        None
    }
}
