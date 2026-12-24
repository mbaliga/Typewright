// SPDX-License-Identifier: Apache-2.0

//! The part of reqwest's surface that Fontspector's profiles call, with no network behind it: every request is an [`Error`].

use std::fmt;

/// Why a request failed: always because there is no network here.
#[derive(Debug)]
pub struct Error;

impl fmt::Display for Error {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        f.write_str("Candlepunch's checks do not use the network")
    }
}

impl std::error::Error for Error {}

impl Error {
    /// The answer's status, of which there is never one.
    pub fn status(&self) -> Option<StatusCode> {
        None
    }

    pub fn is_timeout(&self) -> bool {
        false
    }
}

/// An HTTP status.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct StatusCode(u16);

impl StatusCode {
    pub const OK: StatusCode = StatusCode(200);
    pub const NOT_FOUND: StatusCode = StatusCode(404);
    pub const TOO_MANY_REQUESTS: StatusCode = StatusCode(429);

    pub fn is_success(&self) -> bool {
        (200..300).contains(&self.0)
    }
}

impl fmt::Display for StatusCode {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        write!(f, "{}", self.0)
    }
}

pub mod blocking {
    use super::{Error, StatusCode};
    use std::convert::Infallible;
    use std::time::Duration;

    /// An answer, which nothing can make.
    #[derive(Debug)]
    pub struct Response(Infallible);

    impl Response {
        pub fn status(&self) -> StatusCode {
            match self.0 {}
        }

        pub fn text(self) -> Result<String, Error> {
            match self.0 {}
        }

        pub fn bytes(self) -> Result<Vec<u8>, Error> {
            match self.0 {}
        }

        pub fn error_for_status(self) -> Result<Response, Error> {
            match self.0 {}
        }
    }

    pub fn get(_url: impl AsRef<str>) -> Result<Response, Error> {
        Err(Error)
    }

    #[derive(Clone, Debug, Default)]
    pub struct Client;

    impl Client {
        pub fn new() -> Client {
            Client
        }

        pub fn builder() -> ClientBuilder {
            ClientBuilder
        }

        pub fn get(&self, _url: impl AsRef<str>) -> RequestBuilder {
            RequestBuilder
        }

        pub fn head(&self, _url: impl AsRef<str>) -> RequestBuilder {
            RequestBuilder
        }

        pub fn post(&self, _url: impl AsRef<str>) -> RequestBuilder {
            RequestBuilder
        }
    }

    #[derive(Debug, Default)]
    pub struct ClientBuilder;

    impl ClientBuilder {
        pub fn user_agent(self, _value: &str) -> ClientBuilder {
            self
        }

        pub fn timeout(self, _limit: impl Into<Option<Duration>>) -> ClientBuilder {
            self
        }

        pub fn build(self) -> Result<Client, Error> {
            Ok(Client)
        }
    }

    #[derive(Debug)]
    pub struct RequestBuilder;

    impl RequestBuilder {
        pub fn timeout(self, _limit: Duration) -> RequestBuilder {
            self
        }

        pub fn query<T: ?Sized>(self, _query: &T) -> RequestBuilder {
            self
        }

        pub fn send(self) -> Result<Response, Error> {
            Err(Error)
        }
    }
}

#[cfg(test)]
mod tests {
    use super::blocking::{get, Client};

    #[test]
    fn every_request_fails_and_says_why() {
        let why = get("https://example.org").unwrap_err();
        assert_eq!(
            why.to_string(),
            "Candlepunch's checks do not use the network"
        );
        assert!(why.status().is_none());
        assert!(Client::new().head("x").send().is_err());
    }
}
