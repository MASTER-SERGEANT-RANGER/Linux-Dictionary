package com.dictionary.app.service;

import com.dictionary.app.model.Definition;
import com.dictionary.app.model.Word;
import com.dictionary.app.util.DatabaseConnection;
import com.google.gson.*;

import java.io.*;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.BiConsumer;
import java.util.logging.*;

/**
 * MAXIMUM-PERFORMANCE Wiktionary importer.
 *
 * Strategy:
 *   - Loads ALL existing words into a HashSet<String> at startup (O(1) dedup).
 *   - Reads EVERY line of the JSONL — no checkpoint skipping.
 *     Checkpoint/resume caused gaps when earlier batches failed.
 *   - Uses ALL available CPU cores for parsing.
 *   - Single writer thread with large batch transactions.
 *   - SQLite tuned to absolute maximum import speed.
 *   - Saves a progress file every batch for display only (not for skipping).
 *
 * Run:
 *   mvn exec:java -Dexec.mainClass="com.dictionary.app.service.WiktionaryImporter"
 *
 * Safe to re-run any number of times — HashSet dedup prevents duplicates.
 * If interrupted, re-run: it will only insert what is genuinely missing.
 */
public class WiktionaryImporter {

    private static final Logger LOG = Logger.getLogger(WiktionaryImporter.class.getName());

    // ── performance knobs ─────────────────────────────────────────────────────
    private static final int    CORES          = Runtime.getRuntime().availableProcessors();
    private static final int    PARSE_THREADS  = Math.max(CORES, 2);      // use every core
    private static final int    BATCH_SIZE     = 5_000;                    // rows per transaction
    private static final int    LINE_QUEUE_CAP = 200_000;                  // raw line buffer
    private static final int    WORD_QUEUE_CAP = 100_000;                  // parsed word buffer

    // ── file names ────────────────────────────────────────────────────────────
    private static final String JSONL_FILE = "wiktionary.jsonl";

    // ── shared state ──────────────────────────────────────────────────────────
    private final Set<String>           existingWords = ConcurrentHashMap.newKeySet(2_000_000);
    private final AtomicLong            linesRead     = new AtomicLong();
    private final AtomicLong            imported      = new AtomicLong();
    private final AtomicLong            skipped       = new AtomicLong();
    private final AtomicLong            failed        = new AtomicLong();
    private volatile boolean            cancelRequested = false;
    private BiConsumer<Integer,Integer> progressCallback;

    public void setProgressCallback(BiConsumer<Integer,Integer> cb) { this.progressCallback = cb; }
    public void cancel() { cancelRequested = true; }

    // ─────────────────────────────────────────────────────────────────────────
    // Entry point
    // ─────────────────────────────────────────────────────────────────────────

    public static void main(String[] args) throws Exception {
        int cores = Runtime.getRuntime().availableProcessors();
        long maxMem = Runtime.getRuntime().maxMemory() / (1024 * 1024);

        System.out.println("╔══════════════════════════════════════════════════════════╗");
        System.out.println("║     WIKTIONARY FULL IMPORT — Master Sergeant (MAX)      ║");
        System.out.println("╚══════════════════════════════════════════════════════════╝");
        System.out.printf ("   CPU cores     : %d  (all used for parsing)%n", cores);
        System.out.printf ("   Parse threads : %d%n", Math.max(cores, 2));
        System.out.printf ("   Batch size    : %,d rows per transaction%n", BATCH_SIZE);
        System.out.printf ("   JVM max heap  : %,d MB%n", maxMem);
        System.out.println("   Mode          : FULL SCAN — every JSONL line checked");
        System.out.println();

        if (maxMem < 512) {
            System.out.println("⚠  Low heap detected. Recommend re-running with:");
            System.out.println("   MAVEN_OPTS=\"-Xmx2g\" mvn exec:java ...");
            System.out.println();
        }

        new WiktionaryImporter().importAll();
    }

    public ImportStats importAll() throws Exception {
        Path jsonl = Paths.get(JSONL_FILE);
        if (!jsonl.toFile().exists()) {
            System.err.println("✗ wiktionary.jsonl not found in project root.");
            System.err.println("  Download: wget -c https://kaikki.org/dictionary/English/kaikki.org-dictionary-English.jsonl -O wiktionary.jsonl");
            return ImportStats.failure("File not found");
        }

        // ── 1. Aggressive SQLite settings ─────────────────────────────────────
        applyFastPragmas();

        // ── 2. Load ALL existing words into memory ─────────────────────────────
        System.out.print("Loading existing DB words into memory...");
        long t0 = System.currentTimeMillis();
        loadExistingWords();
        System.out.printf(" %,d words in %.1fs%n%n",
            existingWords.size(), (System.currentTimeMillis() - t0) / 1000.0);

        // ── 3. Count JSONL lines ───────────────────────────────────────────────
        System.out.print("Counting JSONL entries...");
        long totalLines = countLines(jsonl);
        System.out.printf(" %,d%n%n", totalLines);

        // ── 4. Run full pipeline — NO checkpoint skipping ─────────────────────
        long start = System.currentTimeMillis();
        runPipeline(jsonl, totalLines);

        // ── 5. Restore safe SQLite settings ───────────────────────────────────
        restoreSafePragmas();

        double elapsed = (System.currentTimeMillis() - start) / 1000.0;
        long   totalDB = countWordsInDB();

        System.out.println("\n╔══════════════════════════════════════════════════════════╗");
        System.out.println("║                    IMPORT COMPLETE                      ║");
        System.out.printf ("║  Imported : %,12d  (new entries added)            ║%n", imported.get());
        System.out.printf ("║  Skipped  : %,12d  (already in DB)                ║%n", skipped.get());
        System.out.printf ("║  Failed   : %,12d  (no gloss / bad JSON)          ║%n", failed.get());
        System.out.printf ("║  Total DB : %,12d  entries                        ║%n", totalDB);
        System.out.printf ("║  Time     : %12.1fs                               ║%n", elapsed);
        System.out.printf ("║  Speed    : %,10.0f  entries/sec                  ║%n",
                           totalLines / Math.max(elapsed, 1));
        System.out.println("╚══════════════════════════════════════════════════════════╝");

        return new ImportStats((int)imported.get(),(int)skipped.get(),(int)failed.get(),(int)totalDB);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Pipeline: reader → N parsers → writer
    // ─────────────────────────────────────────────────────────────────────────

    private void runPipeline(Path jsonl, long totalLines) throws Exception {

        BlockingQueue<String> lineQueue = new ArrayBlockingQueue<>(LINE_QUEUE_CAP);
        BlockingQueue<Word>   wordQueue = new ArrayBlockingQueue<>(WORD_QUEUE_CAP);

        final String POISON_LINE = "__DONE__";
        final Word   POISON_WORD = new Word("__DONE__","","");

        // ── reader thread ─────────────────────────────────────────────────────
        Thread reader = new Thread(() -> {
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(
                        new BufferedInputStream(Files.newInputStream(jsonl), 1 << 20)))) {
                String line;
                while ((line = br.readLine()) != null && !cancelRequested) {
                    linesRead.incrementAndGet();
                    lineQueue.put(line);           // blocks if queue full — applies backpressure
                }
            } catch (Exception e) {
                LOG.warning("Reader error: " + e.getMessage());
            } finally {
                for (int i = 0; i < PARSE_THREADS; i++)
                    try { lineQueue.put(POISON_LINE); } catch (InterruptedException ignored) {}
            }
        }, "wikt-reader");

        // ── parser threads (one per CPU core) ────────────────────────────────
        AtomicInteger activeParsers = new AtomicInteger(PARSE_THREADS);
        ExecutorService parsers = Executors.newFixedThreadPool(PARSE_THREADS,
            r -> { Thread t = new Thread(r); t.setName("wikt-parse"); t.setDaemon(true); return t; });
        Gson gson = new Gson();

        for (int i = 0; i < PARSE_THREADS; i++) {
            parsers.submit(() -> {
                try {
                    while (!cancelRequested) {
                        String line = lineQueue.take();
                        if (line == POISON_LINE) break;
                        try {
                            JsonObject obj = gson.fromJson(line, JsonObject.class);
                            Word word = parseEntry(obj);
                            if (word == null || word.getWord() == null
                                    || word.getWord().isBlank()
                                    || word.getDefinitions().isEmpty()) {
                                skipped.incrementAndGet();
                                continue;
                            }
                            // O(1) dedup — no DB query
                            if (existingWords.contains(word.getWord().toLowerCase())) {
                                skipped.incrementAndGet();
                                continue;
                            }
                            wordQueue.put(word);
                        } catch (Exception e) {
                            failed.incrementAndGet();
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    if (activeParsers.decrementAndGet() == 0)
                        try { wordQueue.put(POISON_WORD); } catch (InterruptedException ignored) {}
                }
            });
        }

        // ── writer thread (batch commits) ────────────────────────────────────
        Thread writer = new Thread(() -> {
            List<Word> batch = new ArrayList<>(BATCH_SIZE);
            long lastReport = System.currentTimeMillis();
            try {
                while (!cancelRequested) {
                    Word w = wordQueue.poll(1, TimeUnit.SECONDS);
                    if (w == null) {
                        // Print heartbeat if stalled
                        if (System.currentTimeMillis() - lastReport > 5000) {
                            printProgress(linesRead.get(), totalLines);
                            lastReport = System.currentTimeMillis();
                        }
                        continue;
                    }
                    if (w == POISON_WORD) {
                        if (!batch.isEmpty()) commitBatch(batch);
                        break;
                    }
                    batch.add(w);
                    // Register in HashSet immediately — prevents other parsers re-queuing same word
                    existingWords.add(w.getWord().toLowerCase());

                    if (batch.size() >= BATCH_SIZE) {
                        commitBatch(batch);
                        batch.clear();
                        printProgress(linesRead.get(), totalLines);
                        lastReport = System.currentTimeMillis();
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "wikt-writer");

        reader.start();
        writer.start();
        parsers.shutdown();

        reader.join();
        parsers.awaitTermination(Long.MAX_VALUE, TimeUnit.SECONDS);
        writer.join();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Batch DB insert — word + definitions + synonyms in one transaction
    // ─────────────────────────────────────────────────────────────────────────

    private void commitBatch(List<Word> batch) {
        if (batch.isEmpty()) return;

        String wSql = "INSERT OR IGNORE INTO words (word,pronunciation,etymology,created_at) VALUES(?,?,?,?)";
        String lSql = "SELECT id FROM words WHERE word = ? COLLATE NOCASE LIMIT 1";
        String dSql = "INSERT OR IGNORE INTO definitions (word_id,part_of_speech,definition,example) VALUES(?,?,?,?)";
        String sSql = "INSERT OR IGNORE INTO synonyms (word_id,synonym) VALUES(?,?)";

        try {
            Connection conn = DatabaseConnection.getInstance().getConnection();
            conn.setAutoCommit(false);

            try (PreparedStatement wStmt = conn.prepareStatement(wSql, Statement.RETURN_GENERATED_KEYS);
                 PreparedStatement lStmt = conn.prepareStatement(lSql);
                 PreparedStatement dStmt = conn.prepareStatement(dSql);
                 PreparedStatement sStmt = conn.prepareStatement(sSql)) {

                for (Word word : batch) {
                    // Insert word row
                    wStmt.setString(1, word.getWord());
                    wStmt.setString(2, word.getPronunciation());
                    wStmt.setString(3, word.getEtymology());
                    wStmt.setString(4, java.time.LocalDateTime.now().toString());
                    int affected = wStmt.executeUpdate();

                    int wordId = 0;
                    if (affected > 0) {
                        ResultSet k = wStmt.getGeneratedKeys();
                        if (k.next()) wordId = k.getInt(1);
                    } else {
                        // Word existed — look up its real id to append new definitions
                        lStmt.setString(1, word.getWord());
                        ResultSet rs = lStmt.executeQuery();
                        if (rs.next()) wordId = rs.getInt(1);
                    }

                    if (wordId <= 0) { failed.incrementAndGet(); continue; }

                    // Definitions
                    for (Definition def : word.getDefinitions()) {
                        dStmt.setInt(1, wordId);
                        dStmt.setString(2, def.getPartOfSpeech());
                        dStmt.setString(3, def.getDefinition());
                        dStmt.setString(4, def.getExample());
                        dStmt.addBatch();
                    }
                    if (!word.getDefinitions().isEmpty()) dStmt.executeBatch();

                    // Synonyms (cap at 20)
                    List<String> syns = word.getSynonyms();
                    int lim = Math.min(syns.size(), 20);
                    for (int i = 0; i < lim; i++) {
                        sStmt.setInt(1, wordId);
                        sStmt.setString(2, syns.get(i));
                        sStmt.addBatch();
                    }
                    if (lim > 0) sStmt.executeBatch();

                    imported.incrementAndGet();
                }

                conn.commit();

            } catch (SQLException e) {
                try { conn.rollback(); } catch (SQLException ignored) {}
                LOG.warning("Batch error (rolling back " + batch.size() + " rows): " + e.getMessage());
                failed.addAndGet(batch.size());
            } finally {
                try { conn.setAutoCommit(true); } catch (SQLException ignored) {}
            }

        } catch (SQLException e) {
            LOG.severe("DB connection error: " + e.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // JSONL parser
    // ─────────────────────────────────────────────────────────────────────────

    private Word parseEntry(JsonObject obj) {
        if (!obj.has("word")) return null;
        String wt = obj.get("word").getAsString().trim();
        if (wt.isEmpty()) return null;

        String pos  = obj.has("pos") ? obj.get("pos").getAsString().toLowerCase() : "unknown";
        Word word   = new Word(wt, extractPhonetic(obj), extractEtymology(obj));

        if (obj.has("senses") && obj.get("senses").isJsonArray()) {
            for (JsonElement se : obj.getAsJsonArray("senses")) {
                if (!se.isJsonObject()) continue;
                JsonObject s = se.getAsJsonObject();
                String gloss = extractGloss(s);
                if (gloss.isEmpty()) continue;
                word.addDefinition(new Definition(pos, gloss, extractExample(s)));
                extractSynonyms(s).forEach(word::addSynonym);
                if (word.getDefinitions().size() >= 5) break;
            }
        }

        if (obj.has("synonyms") && obj.get("synonyms").isJsonArray())
            for (JsonElement el : obj.getAsJsonArray("synonyms"))
                if (el.isJsonObject() && el.getAsJsonObject().has("word"))
                    word.addSynonym(el.getAsJsonObject().get("word").getAsString().trim());

        return word;
    }

    private String extractPhonetic(JsonObject obj) {
        if (!obj.has("sounds") || !obj.get("sounds").isJsonArray()) return "";
        for (JsonElement el : obj.getAsJsonArray("sounds")) {
            if (!el.isJsonObject()) continue;
            JsonObject s = el.getAsJsonObject();
            if (s.has("ipa") && !s.get("ipa").isJsonNull()) {
                String ipa = s.get("ipa").getAsString().trim();
                if (!ipa.isEmpty()) return ipa;
            }
        }
        return "";
    }

    private String extractEtymology(JsonObject obj) {
        if (!obj.has("etymology_text") || obj.get("etymology_text").isJsonNull()) return "";
        String e = obj.get("etymology_text").getAsString();
        return e.length() > 500 ? e.substring(0, 497) + "..." : e;
    }

    private String extractGloss(JsonObject sense) {
        if (!sense.has("glosses") || !sense.get("glosses").isJsonArray()) return "";
        JsonArray g = sense.getAsJsonArray("glosses");
        return g.isEmpty() ? "" : g.get(0).getAsString().trim();
    }

    private String extractExample(JsonObject sense) {
        if (!sense.has("examples") || !sense.get("examples").isJsonArray()) return null;
        for (JsonElement el : sense.getAsJsonArray("examples")) {
            if (!el.isJsonObject()) continue;
            JsonObject ex = el.getAsJsonObject();
            if (ex.has("text") && !ex.get("text").isJsonNull()) {
                String t = ex.get("text").getAsString().trim();
                if (!t.isEmpty() && t.length() < 300) return t;
            }
        }
        return null;
    }

    private List<String> extractSynonyms(JsonObject sense) {
        List<String> s = new ArrayList<>();
        if (!sense.has("synonyms") || !sense.get("synonyms").isJsonArray()) return s;
        for (JsonElement el : sense.getAsJsonArray("synonyms"))
            if (el.isJsonObject() && el.getAsJsonObject().has("word"))
                s.add(el.getAsJsonObject().get("word").getAsString().trim());
        return s;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Helpers
    // ─────────────────────────────────────────────────────────────────────────

    private void loadExistingWords() {
        try {
            Connection conn = DatabaseConnection.getInstance().getConnection();
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT word FROM words")) {
                while (rs.next()) existingWords.add(rs.getString(1).toLowerCase());
            }
        } catch (SQLException e) {
            LOG.warning("loadExistingWords: " + e.getMessage());
        }
    }

    private void applyFastPragmas() {
        run("PRAGMA journal_mode = WAL;");
        run("PRAGMA synchronous = OFF;");           // max speed — safe for import (we can re-run)
        run("PRAGMA cache_size = -131072;");        // 128 MB page cache
        run("PRAGMA temp_store = MEMORY;");
        run("PRAGMA mmap_size = 536870912;");       // 512 MB memory-mapped I/O
        run("PRAGMA locking_mode = EXCLUSIVE;");    // no contention during import
        run("PRAGMA page_size = 4096;");
        System.out.println("✓ SQLite maximum-speed pragmas applied");
    }

    private void restoreSafePragmas() {
        run("PRAGMA synchronous = FULL;");
        run("PRAGMA locking_mode = NORMAL;");
        run("PRAGMA cache_size = -2000;");
        run("PRAGMA mmap_size = 0;");
        System.out.println("✓ SQLite pragmas restored to safe values");
    }

    private void run(String pragma) {
        try {
            Connection c = DatabaseConnection.getInstance().getConnection();
            try (Statement s = c.createStatement()) { s.execute(pragma); }
        } catch (SQLException e) { LOG.fine("Pragma: " + pragma + " — " + e.getMessage()); }
    }

    private long countLines(Path f) throws IOException {
        long n = 0;
        try (InputStream is = new BufferedInputStream(Files.newInputStream(f), 1 << 20)) {
            byte[] buf = new byte[1 << 20]; int r;
            while ((r = is.read(buf)) != -1)
                for (int i = 0; i < r; i++) if (buf[i] == '\n') n++;
        }
        return n;
    }

    private long countWordsInDB() {
        try {
            Connection c = DatabaseConnection.getInstance().getConnection();
            try (Statement s = c.createStatement();
                 ResultSet r = s.executeQuery("SELECT COUNT(*) FROM words"))
            { return r.next() ? r.getLong(1) : 0; }
        } catch (SQLException e) { return 0; }
    }

    private void printProgress(long done, long total) {
        double pct = total > 0 ? done * 100.0 / total : 0;
        long   imp = imported.get(), skip = skipped.get(), fail = failed.get();
        System.out.printf("  [%6.2f%%]  %,d / %,d lines  |  +imported: %,d  skipped: %,d  failed: %,d%n",
            pct, done, total, imp, skip, fail);
        if (progressCallback != null)
            try { progressCallback.accept((int) done, (int) total); } catch (Exception ignored) {}
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Result
    // ─────────────────────────────────────────────────────────────────────────

    public static class ImportStats {
        public final int imported, skipped, failed, totalInDB;
        public final String errorMessage;
        public ImportStats(int i, int s, int f, int t) {
            imported=i; skipped=s; failed=f; totalInDB=t; errorMessage=null;
        }
        public static ImportStats failure(String m) {
            return new ImportStats(0,0,0,0) {
                @Override public String toString() { return "FAILED: "+m; }
            };
        }
        public boolean isSuccess() { return errorMessage==null; }
        @Override public String toString() {
            return String.format("ImportStats{imported=%,d, skipped=%,d, failed=%,d, totalInDB=%,d}",
                imported,skipped,failed,totalInDB);
        }
    }
}