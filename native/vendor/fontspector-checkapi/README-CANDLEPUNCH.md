# fontspector-checkapi 1.10.2, with one change

This is the crates.io release of `fontspector-checkapi` 1.10.2 (Apache-2.0, https://github.com/fonttools/fontspector),
unchanged except that its build script is gone. That script downloaded the OpenType script and language tag lists from
Microsoft's documentation on every build, so a build needed the network and could change from one day to the next.

The two lists are files here instead, `src/script_tags.rs` and `src/language_tags.rs`, taken from the `opentypespec`
Python package 1.9.2 (the list Fontbakery uses). `src/constants.rs` includes them; nothing else differs.

Moving to another release: copy the crate again, make the same change, and drop this folder when upstream no longer
downloads anything while building.
