<p align="center">
  <img src="images/icon.png" width="112" alt="Ports GUI app icon">
</p>

<h1 align="center">Ports GUI</h1>

<p align="center"><strong>MacPorts, without the terminal.</strong></p>

<p align="center">
  Browse, search, install, update and inspect macOS ports in a native app that<br>
  stays out of your way – and out of your RAM.
</p>

<p align="center">
  <a href="https://github.com/drfits/ports-gui/releases/latest">
    <img src="https://img.shields.io/badge/download-latest_release-2563EB?style=for-the-badge&logo=apple&logoColor=white" alt="Download the latest release">
  </a>
  <img src="https://img.shields.io/badge/macOS-11%2B-111827?style=for-the-badge&logo=apple&logoColor=white" alt="macOS 11 or newer">
  <img src="https://img.shields.io/badge/license-Apache--2.0-2563EB?style=for-the-badge" alt="Apache License 2.0">
</p>

![Ports GUI showing installed ports with update markers and an inspector pane](images/app.png)

---

## MacPorts, minus the command syntax

MacPorts is powerful and honest. Remembering `port installed`, `port search`,
`port upgrade outdated` and the right flags is not.

Ports GUI puts the same database in a clean macOS window: every installed build,
the version you run, the update waiting for you, the variants and dependencies
behind it – all one click away.

- **See everything installed** – active and inactive builds side by side, with updates counted.
- **Search and preview first** – description, size, license, variants and dependencies before you install.
- **Act from the UI** – install, uninstall, upgrade, reclaim disk space, switch `port select` groups.
- **No password in the app** – mutating commands go through the native macOS admin prompt.
- **Built to stay small** – no Electron, no embedded browser, bounded logs and a fixed memory budget.

## Install

1. Download the latest DMG from the [releases page](https://github.com/drfits/ports-gui/releases/latest):
   `ports-gui-1-arm64.dmg` for Apple Silicon, `ports-gui-1-x86_64.dmg` for Intel.
2. Open the DMG and drag **Ports GUI** into `/Applications`.
3. Builds are not signed or notarized yet, so macOS quarantines them. Clear the
   flag once and launch:

```bash
xattr -dr com.apple.quarantine "/Applications/Ports GUI.app"
```

Every build is self-contained – no JDK, no Homebrew, no extra runtime.

## Everything at a glance

![Installed ports with numbered callouts for the Updates tab, version arrows, inspector and status bar](images/installed.png)

The list is the whole MacPorts state: active builds, inactive builds kept for
rollback, Homebrew duplicates and update markers. Select a row and the inspector
opens with installed versions, variants, dependencies and quick actions.

## Search, preview, install

![Search results for git with the install preview pane](images/search.png)

Search talks to `port search` but stays readable. Results are ranked and
categorised, installed ports carry a badge, library subports stay hidden unless
you ask for them, and the preview shows exactly what an install would do before
you commit.

## Updates and the operation console

The **Updates** tab narrows the list to ports with a newer version, and **Update
All** runs the upgrade chain in a bounded progress window. Output streams into a
console with a hard line cap, so a noisy build never grows the app's memory.

## Guard: the classic MacPorts traps

![Guard screen with environment, compatibility and Homebrew conflict checks](images/guard.png)

Ports GUI checks what usually breaks a MacPorts setup:

- macOS, MacPorts, Xcode command-line tools – what is installed and where.
- Host OS vs the SDK target and base prefix, before a migration or repair.
- Homebrew executables that shadow MacPorts in `PATH`.
- A live `port diagnose` run and a copyable report.

Guard only reports. Nothing is reinstalled or migrated behind your back.

## Make it yours

![Settings screen with menu bar, update channel and language options](images/settings.png)

- **Menu bar item** with live status and quick actions – optional, and never runs `sudo` without a click.
- **Update channel**: fast `port sync` or full `port selfupdate`.
- **Light, dark or system** appearance.
- **Eight languages**: English, German, Spanish, French, Portuguese (Brazil), Russian, Chinese, Japanese.
- Window geometry, filters and settings persist between launches.

### Dark mode

![Ports GUI in dark mode](images/dark.png)

## Requirements

- macOS 11 Big Sur or newer, Apple Silicon or Intel.
- [MacPorts](https://www.macports.org/install.php) installed. Without it, Ports GUI
  shows an honest "not found" state instead of pretending the database is empty.
- JDK 25 only if you build from source. The Maven wrapper downloads Maven itself.

## Build from source

```bash
./mvnw -q javafx:run                # run
./mvnw -q verify                    # tests, headless
./mvnw -q -DskipTests package       # jar
bash packaging/build-macos.sh       # .app + .dmg (needs a JDK 25)
```

The packaging script reuses a jlink runtime image, enforces its size budget and
can sign and notarize when `CODESIGN_IDENTITY` and `NOTARY_PROFILE` are set.

## Under the hood

| Layer | Choice |
| --- | --- |
| Language | Java 25 (Eclipse Temurin) |
| UI | JavaFX 25, FXML, plain CSS |
| Build | Maven wrapper |
| Tests | JUnit 5 + TestFX + Monocle (headless) |
| Storage | JSON settings, optional SQLite catalogue cache |

No Spring, Guice, Hibernate, `javafx-web` or embedded browser. Native access is
FFM-only and limited to the system SQLite guard.

Ports GUI runs locally. It has no telemetry and no cloud account; the only
network traffic is what MacPorts itself performs when you ask it to sync or install.

## Contributing

Read [CONTRIBUTING.md](CONTRIBUTING.md). This repository is a read-only mirror:
pull requests are disabled. Send a patch through an issue or link a branch in your
fork – accepted changes land upstream and appear in the next release.

Security reports: see [SECURITY.md](SECURITY.md). Accessibility commitments and
known limitations: see [ACCESSIBILITY.md](ACCESSIBILITY.md). This project follows
the [Code of Conduct](CODE_OF_CONDUCT.md).

## License

[Apache License 2.0](LICENSE). Third-party attributions are in [NOTICE](NOTICE).

Ports GUI is an independent project. It is not affiliated with the MacPorts
Project or Apple.
