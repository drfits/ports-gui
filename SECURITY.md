# Security policy

## Supported versions

The latest release receives fixes. Older releases are not maintained.

## Reporting a vulnerability

Do not open a public issue. Use GitHub's private vulnerability reporting on this repository
(**Security → Advisories → Report a vulnerability**), and include:

- the affected version and macOS version,
- steps to reproduce,
- the impact you expect.

You get an acknowledgement within a few days. Fixes land in the private upstream repository and
appear in the public mirror at the next release tag, so no public commit is required to start the
work. Credit is given in the release notes unless you ask otherwise.

## Scope

The most sensitive areas are privilege escalation (the `osascript` admin prompt), argv
construction for MacPorts commands, process output parsing, and the SQLite port cache. Reports
about those are especially welcome.

## What the app never does

- It never stores a password.
- It never sends data to a network service.
- It never edits shell startup files or changes PATH precedence.
