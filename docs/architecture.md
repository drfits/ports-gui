# Architecture

Ports GUI is a JavaFX desktop front end for the MacPorts `port` command on macOS. It never
shells out to a compiler, never bundles a browser, and keeps every MacPorts call behind a small
port so the UI stays testable without a real installation.

## Product boundary

- Reads: executable detection, `port version`, `port installed`, `search`, `info`, `outdated`,
  `deps`, `variants`, `contents`.
- Writes (install, uninstall, upgrade, activate, clean, `port select`) run through macOS privilege
  escalation. The password never enters this process and `sudo` is never spawned from a
  background thread.
- `port sync` and `port selfupdate` run only after an explicit user action.
- A missing or broken MacPorts is a first-class state: the UI shows what is wrong and what to do,
  never a fabricated empty list.

## Layout

```
src/main/java/com/drfits/ports/portsgui/
├── AppContext.java           # composition root: paths, settings, gateway, state, controllers
├── PortsGuiApplication.java  # JavaFX lifecycle, theme, shell
├── Launcher.java             # plain main() for the packaged image
├── backend/                  # process runner, locator, MacPorts service, gateway implementations
├── config/                   # OS paths, JSON settings store, logging
├── core/                     # pure logic: models, argv, parsers, SQLite port cache
└── ui/                       # shell, theme, icons, components
    ├── ports/                # installed view and inspector
    ├── search/               # search view and preview
    ├── guard/                # environment and Homebrew PATH diagnostics
    ├── operation/            # command console and progress
    ├── components/           # modal shell, shared controls
    ├── tray/                 # menu-bar extra
    └── toast/, nav/, badges/, shortcuts/, dock/
```

Resources follow the same package tree: FXML files under `ui/`, styles in `styles/app.css`,
bundled fonts (Inter, JetBrains Mono) under `fonts/`.

## Dependency direction

```
ui → core
ui → backend → core
backend → core
config → core
core → JDK only
```

`core` never imports JavaFX or `backend`; `backend` never imports `ui`. Controllers talk to
`PortsGateway`; services know nothing about stages or scenes.

## Threading

- The JavaFX application thread owns every control and model mutation the UI observes.
- `ProcessBuilder` runs, file scans and cache work happen on a virtual-thread executor.
- Results return through `Platform.runLater`, one coalesced batch per operation.
- Process output is captured into a bounded ring buffer and streamed to the console view; nothing
  grows without a limit.
- The executor is shut down in `Application.stop()`.

## State and persistence

- `AppState` holds theme, MacPorts status, installed entries (capped), filter, loading flag and the
  last status message.
- Controllers receive dependencies through a constructor and the `AppContext` controller factory.
  No service locator, no dependency-injection framework.
- Settings are one app-owned JSON file under
  `~/Library/Application Support/Ports GUI`, written atomically. Window state, theme, language and
  MacPorts prefix live there. Command output and credentials are never persisted.
- The port cache is SQLite, optional, bounded and removable; disabling it deletes its files.

## Backend

- `MacPortsLocator` resolves `port`: fixed prefixes (`/opt/local/bin`, `/usr/local/bin`,
  `/opt/homebrew/bin`), then every `PATH` directory. First executable file wins.
- `PortsGateway` is the UI-facing port. `MacPortsService` runs the CLI through `ProcessRunner`
  with a timeout and capture limits, and maps text output into `core` records.
- `UnavailablePortsGateway` answers without spawning anything, so the "not found" state is cheap
  and honest.
- Every command lives in `MacPortsCommands`; tests assert the exact argv. Child processes get
  `LC_ALL=C` so parsing does not depend on the user's locale.
- Parsing lives in `core` and tolerates warnings and unknown lines; one bad row never fails a
  whole list.

## Privileged actions

Mutating commands go through a privilege port implemented with `osascript`'s administrator prompt.
The dialog belongs to macOS, not to the app; output streams back over a pipe and is mapped to an
exit code. Cancellation is a first-class result and is reported as such, not as a failure.

## Memory

The macOS footprint and jlink image budgets are part of the build contract. The structural rules
behind them: lazy view construction, virtualized tables, bounded collections, streamed process
output, no static caches, no `javafx-web`. A runtime dependency needs a stated purpose and a size
check.

## Modules

- Main dependencies are declared in `module-info.java`.
- FXML controllers are exported to `javafx.fxml` with `opens`.
- Tests run on the classpath (`useModulePath=false`) so TestFX and Monocle work headless.
- A new module must also be added to the jlink module list.

## Build and test

```bash
./mvnw -q -DskipTests compile
./mvnw -q test
./mvnw -q verify
bash packaging/build-macos.sh
```

UI tests use TestFX with Monocle in headless mode, so they pass on CI without a display. Logic
tests carry most of the volume; UI tests stay few and assert behaviour, not pixels.

## Decisions

- **Java 25 and JavaFX 25.** Current LTS toolchain, virtual threads, small jlink image.
- **FXML and plain CSS.** No SCSS step, no second stylesheet language.
- **Maven wrapper.** First-class JavaFX plugin and a reproducible build without a local Maven.
- **No DI, ORM or logging framework.** Each one costs startup memory and reflection; JDK APIs
  suffice.
- **Hexagonal shape.** The MacPorts CLI sits behind a port, so controllers stay free of process
  handling and tests stay free of a real installation.
- **Apache-2.0.** Source is public; development happens in a private repository and releases are
  mirrored here.
