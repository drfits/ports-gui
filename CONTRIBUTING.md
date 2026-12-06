# Contributing

Thanks for helping. This is a macOS app written in Java 25 and JavaFX; the build
needs JDK 25.

## Before you start

- Read the issue you want to work on. For a larger change, open an issue first so
  the approach is agreed before code exists.
- Keep changes small and focused. One behaviour per change.

## Build and test

```bash
./mvnw -q -DskipTests compile
./mvnw -q -Dtest=SomeTest test
./mvnw -q verify
```

UI tests run headless (TestFX + Monocle) on macOS, so they must not depend on a
display, real screen coordinates or `Thread.sleep`.

## Rules of the codebase

- JavaFX application thread only for UI reads and writes; background work returns
  through `Platform.runLater`.
- `port` output is human text: parse tolerantly, never fail a whole list on one
  bad line.
- Mutating MacPorts commands need privileges; the password never enters this
  process.
- Bounded collections and streamed process output; no unbounded growth.
- CSS only, no SCSS. JavaFX CSS: no `calc()`, no `var()`.
- No new runtime dependency without a stated purpose and a size check.
- UI strings live in `locales/messages.tsv`; regenerate with
  `python3 scripts/locales.py generate`. Never edit `messages*.properties` by hand.

## Sending changes

This repository is a read-only mirror generated from the upstream development
repository at release time. Pull requests are disabled here.

1. Open an issue describing the bug or the change.
2. Fork this repository, commit the change on a branch in your fork, run
   `./mvnw -q verify`, and link the branch in the issue.
3. Alternatively, attach a patch (`git format-patch`) or link the commit
   (`.patch` URL) in the issue.

A maintainer reviews the change, applies it upstream and it appears in the next
release. Expect the commit to be re-authored in the mirror; the mirror history
is one snapshot commit per release.

Add a test for every behaviour change; happy path plus the error branch where
the logic branches.

## License

By contributing you agree that your contribution is licensed under the
[Apache License 2.0](LICENSE), and that you follow the
[Code of Conduct](CODE_OF_CONDUCT.md).
