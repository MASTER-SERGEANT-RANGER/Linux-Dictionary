# Master Sergeant Dictionary

A comprehensive offline English dictionary built with JavaFX and SQLite, containing over **1,326,556 words** sourced from Wiktionary.

![Java](https://img.shields.io/badge/Java-17-orange) ![JavaFX](https://img.shields.io/badge/JavaFX-19-blue) ![SQLite](https://img.shields.io/badge/SQLite-3.42-green) ![License](https://img.shields.io/badge/License-MIT-lightgrey)

---

## Features

- **Instant search** — FTS5 full-text index on 1.3M+ entries, debounced to prevent UI lag
- **Rich definitions** — part-of-speech badges, numbered definitions, example sentences
- **Pronunciation** — IPA notation + text-to-speech playback
- **Etymology** — word origin and history for thousands of entries
- **Synonyms** — clickable hyperlinks with 500ms hover tooltips showing definitions
- **Word of the Day** — random word shown on each launch
- **Navigation history** — Alt+← / Alt+→ to move through viewed words
- **Reading mode** — Ctrl+R hides the left panel for distraction-free reading
- **Favourites** — Ctrl+B to bookmark words
- **Export to PDF** — full definition exported as formatted PDF
- **Add new words** — File → New Word to manually add entries
- **Import word lists** — File → Import accepts .txt / .csv
- **Fuzzy search** — "Did you mean?" suggestions when nothing is found
- **Statistics** — View → Statistics for database insights
- **Themes** — Light, Dark, Sepia, High Contrast
- **Font scaling** — Ctrl+= / Ctrl+- / Ctrl+0

## Keyboard Shortcuts

| Shortcut | Action |
|---|---|
| `Ctrl+F` | Focus search |
| `Ctrl+B` | Toggle favourite |
| `Ctrl+C` | Copy definition |
| `Ctrl+R` | Toggle reading mode |
| `Ctrl+=` | Increase font size |
| `Ctrl+-` | Decrease font size |
| `Ctrl+0` | Reset font size |
| `Alt+←` | Navigate back |
| `Alt+→` | Navigate forward |
| `Escape` | Clear search |
| `Enter` | Select first result |

## Requirements

- Java 17 or later
- 500 MB disk space (database is ~120 MB)

## Running from Source

```bash
git clone https://github.com/PhillipWanjiru/master-sergeant-dictionary.git
cd master-sergeant-dictionary
mvn clean compile
mvn javafx:run
```

## Installation

Download the installer for your platform from the [Releases](../../releases) page:

| Platform | File |
|---|---|
| Linux (Debian/Ubuntu) | `master-sergeant-dictionary_1.0.0_amd64.deb` |
| Windows | `master-sergeant-dictionary-1.0.0.exe` |
| Windows (MSI) | `master-sergeant-dictionary-1.0.0.msi` |

## Building Installers

Requires JDK 17+ with `jpackage` included.

```bash
# Build fat JAR first
mvn package

# Linux .deb
jpackage --input target/ \
  --name "Master Sergeant Dictionary" \
  --main-jar dictionary-app-1.0.0.jar \
  --main-class com.dictionary.app.Main \
  --type deb \
  --app-version 1.0.0 \
  --vendor "Master Sergeant" \
  --description "Comprehensive offline English dictionary" \
  --linux-shortcut

# Windows (run on Windows or via GitHub Actions)
jpackage --input target/ \
  --name "Master Sergeant Dictionary" \
  --main-jar dictionary-app-1.0.0.jar \
  --main-class com.dictionary.app.Main \
  --type exe \
  --app-version 1.0.0 \
  --win-shortcut --win-menu
```

## Data Source

Word data sourced from [Wiktionary](https://en.wiktionary.org) via [kaikki.org](https://kaikki.org/dictionary/English/).

## License

MIT License — see [LICENSE](LICENSE) for details.
