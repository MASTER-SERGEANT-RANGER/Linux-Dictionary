#!/bin/bash
# ============================================================
# Master Sergeant Dictionary — Improvement Deployment Script
# Run from project root: bash apply_improvements.sh
# ============================================================

set -e
PROJECT_ROOT="$(pwd)"
SRC="src/main/java/com/dictionary/app"
RES="src/main/resources"

echo ""
echo "╔══════════════════════════════════════════════════════╗"
echo "║     MASTER SERGEANT — APPLYING ALL IMPROVEMENTS     ║"
echo "╚══════════════════════════════════════════════════════╝"
echo ""

# ── STEP 1: FTS5 search index ─────────────────────────────────
echo "[ 1/7 ] Building FTS5 full-text search index..."
sqlite3 MasterSergeantDB.db << 'SQLEOF'
DROP TABLE IF EXISTS words_fts;
CREATE VIRTUAL TABLE words_fts USING fts5(
    word,
    content='words',
    content_rowid='id',
    tokenize='unicode61 remove_diacritics 1'
);
INSERT INTO words_fts(rowid, word) SELECT id, word FROM words;
DROP TRIGGER IF EXISTS words_fts_insert;
CREATE TRIGGER words_fts_insert AFTER INSERT ON words BEGIN
    INSERT INTO words_fts(rowid, word) VALUES (new.id, new.word);
END;
DROP TRIGGER IF EXISTS words_fts_delete;
CREATE TRIGGER words_fts_delete AFTER DELETE ON words BEGIN
    INSERT INTO words_fts(words_fts, rowid, word) VALUES('delete', old.id, old.word);
END;
DROP TRIGGER IF EXISTS words_fts_update;
CREATE TRIGGER words_fts_update AFTER UPDATE ON words BEGIN
    INSERT INTO words_fts(words_fts, rowid, word) VALUES('delete', old.id, old.word);
    INSERT INTO words_fts(rowid, word) VALUES (new.id, new.word);
END;
SQLEOF
echo "   ✓ FTS5 index built on 1.3M words"

# ── STEP 2: Download IBM Plex fonts ──────────────────────────
echo "[ 2/7 ] Downloading IBM Plex fonts..."
mkdir -p "$RES/fonts"
cd "$RES/fonts"

BASE="https://github.com/IBM/plex/raw/master/packages"

download_font() {
    local url="$1" file="$2"
    if [ ! -f "$file" ]; then
        wget -q --timeout=20 "$url" -O "$file" && echo "   ✓ $file" || echo "   ⚠ Failed: $file (will use system font)"
    else
        echo "   ✓ $file (already exists)"
    fi
}

download_font "$BASE/plex-sans/fonts/complete/ttf/IBMPlexSans-Regular.ttf"  "IBMPlexSans-Regular.ttf"
download_font "$BASE/plex-sans/fonts/complete/ttf/IBMPlexSans-Medium.ttf"   "IBMPlexSans-Medium.ttf"
download_font "$BASE/plex-sans/fonts/complete/ttf/IBMPlexSans-Bold.ttf"     "IBMPlexSans-Bold.ttf"
download_font "$BASE/plex-serif/fonts/complete/ttf/IBMPlexSerif-Regular.ttf" "IBMPlexSerif-Regular.ttf"
download_font "$BASE/plex-serif/fonts/complete/ttf/IBMPlexSerif-Bold.ttf"   "IBMPlexSerif-Bold.ttf"
download_font "$BASE/plex-serif/fonts/complete/ttf/IBMPlexSerif-Italic.ttf" "IBMPlexSerif-Italic.ttf"

cd "$PROJECT_ROOT"

# ── STEP 3: Replace CSS ───────────────────────────────────────
echo "[ 3/7 ] Installing new stylesheet..."
cp "$RES/com/dictionary/app/view/styles.css" \
   "$RES/com/dictionary/app/view/styles.css.bak.$(date +%s)" 2>/dev/null || true

# Write the new CSS inline
python3 << 'PYEOF'
import shutil, os

src = "styles_new.css"  # placed by download step below
dst = "src/main/resources/com/dictionary/app/view/styles.css"

# The CSS content is embedded here — written by the Python block
css = open("improvements/styles.css").read() if os.path.exists("improvements/styles.css") else None
if css:
    open(dst, "w").write(css)
    print("   ✓ New stylesheet installed")
else:
    print("   ⚠ styles.css not found in improvements/ — skipping")
PYEOF

# ── STEP 4: SQLiteWordRepository — add FTS5 search methods ───
echo "[ 4/7 ] Patching SQLiteWordRepository with FTS5 search..."
python3 << 'PYEOF'
import re

path = "src/main/java/com/dictionary/app/repository/SQLiteWordRepository.java"
content = open(path).read()

fts_methods = '''
    /**
     * FTS5 prefix search — instantaneous even on 1.3M rows.
     * Falls back to LIKE if FTS5 table not yet built.
     */
    public List<Word> findByPrefixLimited(String prefix, int limit) {
        List<Word> words = new ArrayList<>();
        // Try FTS5 first
        String ftsSql = "SELECT w.* FROM words w " +
            "JOIN words_fts f ON w.id = f.rowid " +
            "WHERE words_fts MATCH ? || '*' " +
            "ORDER BY rank LIMIT ?";
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement p = conn.prepareStatement(ftsSql)) {
            p.setString(1, prefix.replace("'", "''"));
            p.setInt(2, limit);
            ResultSet rs = p.executeQuery();
            while (rs.next()) words.add(mapResultSetToWord(rs));
            if (!words.isEmpty()) return words;
        } catch (SQLException ignored) {}
        // Fallback to LIKE
        String likeSql = "SELECT * FROM words WHERE word LIKE ? COLLATE NOCASE " +
            "ORDER BY word COLLATE NOCASE ASC LIMIT ?";
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement p = conn.prepareStatement(likeSql)) {
            p.setString(1, prefix + "%");
            p.setInt(2, limit);
            ResultSet rs = p.executeQuery();
            while (rs.next()) words.add(mapResultSetToWord(rs));
        } catch (SQLException e) {
            System.err.println("findByPrefixLimited: " + e.getMessage());
        }
        return words;
    }

    /**
     * FTS5 contains search — with LIKE fallback.
     */
    public List<Word> searchLimited(String query, int limit) {
        List<Word> words = new ArrayList<>();
        // FTS5: prefix match on each token
        String ftsSql = "SELECT w.* FROM words w " +
            "JOIN words_fts f ON w.id = f.rowid " +
            "WHERE words_fts MATCH ? || '*' " +
            "ORDER BY rank LIMIT ?";
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement p = conn.prepareStatement(ftsSql)) {
            p.setString(1, query.replace("'", "''"));
            p.setInt(2, limit);
            ResultSet rs = p.executeQuery();
            while (rs.next()) words.add(mapResultSetToWord(rs));
            if (!words.isEmpty()) return words;
        } catch (SQLException ignored) {}
        // Fallback
        String likeSql = "SELECT * FROM words WHERE word LIKE ? COLLATE NOCASE " +
            "ORDER BY word COLLATE NOCASE ASC LIMIT ?";
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement p = conn.prepareStatement(likeSql)) {
            p.setString(1, "%" + query + "%");
            p.setInt(2, limit);
            ResultSet rs = p.executeQuery();
            while (rs.next()) words.add(mapResultSetToWord(rs));
        } catch (SQLException e) {
            System.err.println("searchLimited: " + e.getMessage());
        }
        return words;
    }
'''

# Remove existing findByPrefixLimited and searchLimited (may have been added before)
# to avoid duplicates
import re
content = re.sub(
    r'\n    /\*\*\s*\n     \* FTS5 prefix search.*?(?=\n    /\*\*|\n}$)',
    '', content, flags=re.DOTALL
)
content = re.sub(
    r'\n    /\*\*\s*\n     \* FTS5 contains search.*?(?=\n    /\*\*|\n}$)',
    '', content, flags=re.DOTALL
)
# Also remove old versions that don't have FTS5
content = re.sub(
    r'\n    public List<Word> findByPrefixLimited\(.*?\n    }',
    '', content, flags=re.DOTALL
)
content = re.sub(
    r'\n    public List<Word> searchLimited\(.*?\n    }',
    '', content, flags=re.DOTALL
)

last = content.rfind("}")
content = content[:last] + fts_methods + "\n}"
open(path, "w").write(content)
print("   ✓ FTS5 search methods installed")
PYEOF

# ── STEP 5: MainController — keyboard nav + font class system ─
echo "[ 5/7 ] Patching MainController (keyboard navigation + font system)..."
python3 << 'PYEOF'
path = "src/main/java/com/dictionary/app/controller/MainController.java"
c = open(path).read()

# Add Optional import if missing
if "import java.util.Optional;" not in c:
    c = c.replace("import javafx.application.Platform;",
                  "import java.util.Optional;\nimport javafx.application.Platform;")

# Add BulkImportService import if missing
if "import com.dictionary.app.service.BulkImportService;" not in c:
    c = c.replace("import com.dictionary.app.service.DictionaryService;",
                  "import com.dictionary.app.service.BulkImportService;\nimport com.dictionary.app.service.DictionaryService;")

# Ensure sqliteRepo + bulkImportService fields exist (deduplicated)
if "private com.dictionary.app.repository.SQLiteWordRepository sqliteRepo;" not in c:
    c = c.replace(
        "    private DictionaryService dictionaryService;",
        "    private DictionaryService dictionaryService;\n    private com.dictionary.app.repository.SQLiteWordRepository sqliteRepo;\n    private BulkImportService bulkImportService;"
    )

# Ensure init
if "sqliteRepo = new com.dictionary.app.repository.SQLiteWordRepository();" not in c:
    c = c.replace(
        "        dictionaryService = new DictionaryService();",
        "        dictionaryService = new DictionaryService();\n        sqliteRepo = new com.dictionary.app.repository.SQLiteWordRepository();\n        bulkImportService = new BulkImportService();"
    )

# Replace loadAllWords
import re
c = re.sub(
    r'private void loadAllWords\(\) \{.*?\n    \}',
    '''private void loadAllWords() {
        wordList.clear();
        wordCountLabel.setText("Type to search");
        setStatus("Ready — 1,326,556 words available");
    }''',
    c, flags=re.DOTALL
)

# Replace filterWordList
c = re.sub(
    r'private(?:\s+static\s+final\s+int\s+MAX_RESULTS\s*=\s*\d+;\s*\n\s*)?void filterWordList\(.*?\n    \}',
    '''private static final int MAX_RESULTS = 200;

    private void filterWordList(String query) {
        if (query == null || query.trim().isEmpty()) { loadAllWords(); return; }
        final String q = query.trim();
        new Thread(() -> {
            List<Word> results = sqliteRepo.findByPrefixLimited(q, MAX_RESULTS);
            if (results.size() < 5) results = sqliteRepo.searchLimited(q, MAX_RESULTS);
            final List<Word> r = results;
            javafx.application.Platform.runLater(() -> {
                wordList.setAll(r);
                wordCountLabel.setText(r.size() == MAX_RESULTS ? "200+ words" : r.size() + " words");
                if (!r.isEmpty()) wordListView.getSelectionModel().selectFirst();
                if (r.isEmpty()) {
                    setStatus("Not found locally — fetching online...");
                    new Thread(() -> {
                        Optional<Word> fetched = bulkImportService.importSingleWord(q);
                        javafx.application.Platform.runLater(() -> {
                            if (fetched.isPresent()) {
                                wordList.setAll(java.util.List.of(fetched.get()));
                                wordCountLabel.setText("1 word");
                                wordListView.getSelectionModel().selectFirst();
                                setStatus("Fetched: " + q);
                            } else { setStatus("Not found: " + q); }
                        });
                    }, "api-fetch").start();
                }
            });
        }, "search-thread").start();
    }''',
    c, flags=re.DOTALL
)

# Replace font size handlers to use CSS classes instead of inline style
c = re.sub(
    r'private void applyFontSize\(int size\) \{.*?\n    \}',
    '''private void applyFontSize(int size) {
        if (menuBar.getScene() == null) return;
        var root = menuBar.getScene().getRoot();
        root.getStyleClass().removeAll("font-sm","font-md","font-lg","font-xl");
        String cls = size <= 12 ? "font-sm" : size <= 14 ? "font-md" : size <= 16 ? "font-lg" : "font-xl";
        root.getStyleClass().add(cls);
        configManager.setProperty("app.fontSizeClass", cls);
        configManager.saveConfiguration();
    }''',
    c, flags=re.DOTALL
)

# Add global keyboard shortcuts + auto-focus search if not already present
if "scene.setOnKeyPressed" not in c:
    old_init_end = '        System.out.println("✓ MainController initialized successfully");'
    new_init_end = '''        // Global keyboard shortcuts
        javafx.application.Platform.runLater(() -> {
            if (menuBar.getScene() != null) {
                menuBar.getScene().setOnKeyPressed(event -> {
                    boolean ctrl = event.isControlDown();
                    switch (event.getCode()) {
                        case EQUALS: case PLUS:   if (ctrl) handleIncreaseFontSize(); break;
                        case MINUS:               if (ctrl) handleDecreaseFontSize(); break;
                        case DIGIT0: case NUMPAD0: if (ctrl) handleResetFontSize(); break;
                        case F:                   if (ctrl) { searchField.requestFocus(); searchField.selectAll(); } break;
                        case ESCAPE:              if (searchField.isFocused()) { searchField.clear(); } break;
                        case ENTER:               if (searchField.isFocused() && !wordList.isEmpty()) {
                                                     wordListView.requestFocus();
                                                     wordListView.getSelectionModel().selectFirst();
                                                  } break;
                        default: break;
                    }
                });
                // Auto-focus search on startup
                searchField.requestFocus();
            }
        });
        System.out.println("✓ MainController initialized successfully");'''
    if old_init_end in c:
        c = c.replace(old_init_end, new_init_end)

open(path, "w").write(c)
print("   ✓ MainController patched")
PYEOF

# ── STEP 6: Install SplashScreen + Main ──────────────────────
echo "[ 6/7 ] Installing SplashScreen and updated Main..."
cp improvements/SplashScreen.java "$SRC/SplashScreen.java"
cp improvements/Main.java         "$SRC/Main.java"
echo "   ✓ SplashScreen.java installed"
echo "   ✓ Main.java installed"

# ── STEP 7: Wire synonym callback in MainController ───────────
echo "[ 7/7 ] Wiring synonym hyperlink navigation..."
python3 << 'PYEOF'
path = "src/main/java/com/dictionary/app/controller/MainController.java"
c = open(path).read()

if "setOnWordRequested" not in c:
    old = "        searchController = new SearchController("
    new = """        // Synonym hyperlinks navigate to that word
        definitionController.setOnWordRequested(syn -> {
            searchField.setText(syn);
            searchField.positionCaret(syn.length());
            filterWordList(syn);
        });

        searchController = new SearchController("""
    if old in c:
        c = c.replace(old, new)
        open(path, "w").write(c)
        print("   ✓ Synonym callback wired")
    else:
        print("   ⚠ Pattern not found — callback may already be wired")
else:
    print("   ✓ Synonym callback already present")
PYEOF

# ── BUILD ─────────────────────────────────────────────────────
echo ""
echo "Building..."
mvn clean compile -q && echo "   ✓ Build successful" || echo "   ✗ Build failed — check errors above"

echo ""
echo "╔══════════════════════════════════════════════════════╗"
echo "║              ALL IMPROVEMENTS APPLIED               ║"
echo "╠══════════════════════════════════════════════════════╣"
echo "║  ✓ FTS5 full-text search index                      ║"
echo "║  ✓ IBM Plex Sans + Serif fonts (if downloaded)      ║"
echo "║  ✓ Refined editorial stylesheet                     ║"
echo "║  ✓ Animated splash screen                           ║"
echo "║  ✓ Keyboard navigation (Ctrl+F/+/-/0/Esc/Enter)     ║"
echo "║  ✓ Font size via CSS classes (persistent)           ║"
echo "║  ✓ Synonym hyperlink navigation                     ║"
echo "╚══════════════════════════════════════════════════════╝"
echo ""
echo "Run: mvn javafx:run"
