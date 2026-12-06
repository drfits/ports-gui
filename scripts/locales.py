#!/usr/bin/env python3
"""Single source of truth for UI strings.

`locales/messages.tsv` and `locales/variant-hints.tsv` hold one row per key with all eight
locales side by side. Java resource bundles are generated from them; never hand-edit
`src/main/resources/messages*.properties` or `variant-hints*.properties`.

Usage:
    python3 scripts/locales.py extract     # bundles -> TSV (migration / recovery)
    python3 scripts/locales.py generate    # TSV -> bundles
    python3 scripts/locales.py check       # fail if a bundle drifted from the TSV

A TSV line containing only `#` marks a blank separator line in the generated bundle.
Values are raw properties text: `\\n`, `{0}` and friends are copied verbatim.
"""

from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SOURCE_DIR = ROOT / "locales"
RESOURCE_DIR = ROOT / "src" / "main" / "resources"

# (properties suffix, TSV column, native name used in the header comment)
LOCALES = (
    ("", "en", "English base"),
    ("_de", "de", "Deutsch"),
    ("_es", "es", "Español"),
    ("_fr", "fr", "Français"),
    ("_pt_BR", "pt_BR", "Português (Brasil)"),
    ("_ru", "ru", "Русский"),
    ("_zh_CN", "zh_CN", "中文（中国）"),
    ("_ja", "ja", "日本語"),
)

BUNDLES = ("messages", "variant-hints")
SEPARATOR = "#"


class LocaleError(SystemExit):
    pass


def fail(message: str) -> None:
    print(f"[locales] {message}", file=sys.stderr)
    raise SystemExit(1)


def header(name: str, native: str) -> str:
    if name == "messages":
        return (f"# Ports GUI messages – {native}. UTF-8, no BOM. "
                "Generated from locales/messages.tsv; do not edit by hand.")
    if native == "English base":
        return ("# Friendly explanations for common MacPorts variants.\n"
                "# Keys are <port>.<variant>, with *.<variant> as the shared fallback.")
    return f"# Friendly explanations for common MacPorts variants – {native}."


def read_bundle(path: Path) -> tuple[list[tuple[str, str]], dict[str, str]]:
    """Return (ordered rows with blank-line markers, key -> value)."""
    rows: list[tuple[str, str]] = []
    values: dict[str, str] = {}
    text = path.read_text(encoding="utf-8")
    if text.startswith("\ufeff"):
        fail(f"{path.name}: starts with a BOM")
    for number, line in enumerate(text.splitlines(), start=1):
        stripped = line.strip()
        if not stripped:
            rows.append(("", ""))
            continue
        if stripped.startswith("#") or stripped.startswith("!"):
            continue
        if "=" not in line:
            fail(f"{path.name}:{number}: not a key=value line")
        key, value = line.split("=", 1)
        key = key.strip()
        if key in values:
            fail(f"{path.name}:{number}: duplicate key {key}")
        values[key] = value
        rows.append((key, value))
    while rows and rows[-1] == ("", ""):
        rows.pop()
    return rows, values


def extract() -> None:
    SOURCE_DIR.mkdir(parents=True, exist_ok=True)
    for name in BUNDLES:
        per_locale = {}
        order: list[str | None] = []
        for suffix, column, _ in LOCALES:
            path = RESOURCE_DIR / f"{name}{suffix}.properties"
            if not path.exists():
                fail(f"missing {path.relative_to(ROOT)}")
            rows, values = read_bundle(path)
            per_locale[column] = values
            if not order:
                order = [key if key else None for key, _ in rows]
        for key in order:
            if key is None:
                continue
            for _, column, _ in LOCALES:
                if key not in per_locale[column]:
                    fail(f"{name}: locale {column} is missing key {key}")

        lines = ["\t".join(["key"] + [column for _, column, _ in LOCALES])]
        for key in order:
            if key is None:
                lines.append(SEPARATOR)
                continue
            cells = [per_locale[column][key] for _, column, _ in LOCALES]
            for cell in cells:
                if "\t" in cell or "\n" in cell:
                    fail(f"{name}: key {key} contains a tab or newline")
            lines.append("\t".join([key] + cells))
        target = SOURCE_DIR / f"{name}.tsv"
        target.write_text("\n".join(lines) + "\n", encoding="utf-8")
        print(f"[locales] wrote {target.relative_to(ROOT)} ({len(order)} rows)")


def read_source(name: str) -> tuple[list[tuple[str, list[str], str]], list[str]]:
    path = SOURCE_DIR / f"{name}.tsv"
    if not path.exists():
        fail(f"missing {path.relative_to(ROOT)}; run 'python3 scripts/locales.py extract'")
    lines = path.read_text(encoding="utf-8").splitlines()
    if not lines:
        fail(f"{path.name}: empty")
    columns = lines[0].split("\t")
    expected = ["key"] + [column for _, column, _ in LOCALES]
    if columns != expected:
        fail(f"{path.name}: header {columns} != {expected}")
    rows: list[tuple[str, list[str], str]] = []
    for number, line in enumerate(lines[1:], start=2):
        if line == SEPARATOR:
            rows.append((SEPARATOR, [], ""))
            continue
        if not line:
            rows.append(("", [], ""))
            continue
        cells = line.split("\t")
        if len(cells) != len(expected):
            fail(f"{path.name}:{number}: {len(cells)} cells, expected {len(expected)}")
        key, values = cells[0], cells[1:]
        if not key:
            fail(f"{path.name}:{number}: empty key")
        for value in values:
            if not value.strip():
                fail(f"{path.name}:{number}: blank translation for {key}")
        rows.append((key, values, ""))
    return rows, columns


def render(name: str, rows: list[tuple[str, list[str], str]], index: int) -> str:
    _, _, native = LOCALES[index]
    out = [header(name, native), ""]
    for key, values, _ in rows:
        if key == SEPARATOR or key == "":
            if out and out[-1] != "":
                out.append("")
            continue
        out.append(f"{key}={values[index]}")
    while out and out[-1] == "":
        out.pop()
    return "\n".join(out) + "\n"


def generate(check: bool = False) -> None:
    drift = False
    for name in BUNDLES:
        rows, _ = read_source(name)
        for index, (suffix, column, _) in enumerate(LOCALES):
            target = RESOURCE_DIR / f"{name}{suffix}.properties"
            content = render(name, rows, index)
            if check:
                current = target.read_text(encoding="utf-8") if target.exists() else ""
                if current != content:
                    drift = True
                    print(f"[locales] drift: {target.relative_to(ROOT)} "
                          f"(edit locales/{name}.tsv then run generate)", file=sys.stderr)
                continue
            target.write_text(content, encoding="utf-8")
            print(f"[locales] wrote {target.relative_to(ROOT)}")
    if drift:
        raise SystemExit(1)
    if check:
        print(f"[locales] ok: {len(BUNDLES)} source file(s) in sync")


def main(argv: list[str]) -> None:
    if len(argv) != 2 or argv[1] not in ("extract", "generate", "check"):
        fail("usage: python3 scripts/locales.py extract|generate|check")
    command = argv[1]
    if command == "extract":
        extract()
    elif command == "generate":
        generate()
    else:
        generate(check=True)


if __name__ == "__main__":
    main(sys.argv)
