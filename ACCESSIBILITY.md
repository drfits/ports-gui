# Accessibility

Ports GUI is a macOS-only desktop app for MacPorts. Accessibility is part of the definition of
done for a screen, not a follow-up patch: every control is meant to be reachable from the keyboard
and to have a name that VoiceOver can read.

## Supported environment

- macOS 11 Big Sur or newer, Apple silicon and Intel.
- Appearance follows the system setting; there is no in-app theme toggle, so Increase Contrast and
  Reduce Transparency are honoured by the system palette.
- The app is a normal macOS application: Zoom, VoiceOver, Switch Control and the keyboard
  shortcuts listed in the menu bar work as they do in other apps.

## What is in place

- **Keyboard.** Every action is in the native menu bar with its shortcut; switching routes uses
  ⌘1, ⌘2 and ⌘3, and ⌘F focuses the active search field with its text selected.
- **Focus.** Controls share one focus ring (buttons, toggles, check boxes, radio buttons, the tray
  switch, icon buttons, menu buttons, combo boxes and text fields). Entering a screen puts focus on
  the control the user came to use – the ports table, the search field, or the first control in
  reading order – never on window chrome.
- **Modals.** Confirmation and form cards keep Tab and Shift-Tab inside the card, Escape dismisses,
  and focus returns to the control that opened the card.
- **Names.** Icon-only toolbar buttons, navigation rows, badges and search fields carry accessible
  names. Decorative glyphs are not text nodes, so VoiceOver does not read private-use characters.
- **Tables and lists.** An installed row is read as one sentence with its version and state
  (active, inactive build, update available); popular ports are read as name, summary and, when
  installed, that fact.
- **Output.** The MacPorts console used for diagnostics is a named, read-only region.

## Known limitations

- The VoiceOver support above is verified by a static audit of the shipped controls. A full manual
  VoiceOver session on a signed release build has not been completed yet, so some screens may
  still read in an unexpected order.
- The unavailable state (MacPorts not installed, a failed command, a timeout) always explains what
  happened, but does not always offer a focusable next action.
- Log output that arrives while a command is running is not announced automatically; it is read
  from the console region on demand.

## Reporting a barrier

Open an issue with the **Bug report** template and say that it is an accessibility problem. Useful
details:

- what you were trying to do,
- the macOS version and the assistive technology you used (VoiceOver, Zoom, Switch Control),
- the keystrokes or gestures that did not do what you expected.

If the barrier is a security issue, report it privately as described in [SECURITY.md](SECURITY.md)
instead.
