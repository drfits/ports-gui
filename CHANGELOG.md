# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project
adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

Released entries are generated from the commit history at tag time; the
Unreleased section is maintained by hand.

## [Unreleased]

### Added

- Installed-ports view with active/inactive versions, name filter and sorting.
- Port search with categories and a details inspector (dependencies, variants,
  install preview).
- Install, uninstall, upgrade, activate/deactivate and variant selection through
  macOS privilege escalation; password never enters the app process.
- Outdated list and update-all flow with bounded operation console.
- `port select` group management.
- Diagnostics and Homebrew `PATH` guard with guided repair.
- Tray menu, startup settings, theme (light/dark/system) and window-state
  persistence.
- Port database cache with a bounded on-disk store.
- Eight UI locales, generated from `locales/messages.tsv`.
- macOS `.app` and `.dmg` packaging with a jlink runtime image.

[Unreleased]: https://github.com/drfits/ports-gui/commits/main
