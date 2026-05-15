package com.dictionary.app.service;

import com.dictionary.app.model.Word;
import com.dictionary.app.repository.DictionaryAPI;
import com.dictionary.app.repository.SQLiteWordRepository;
import com.dictionary.app.util.WordListProvider;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.logging.Logger;

/**
 * Orchestrates bulk import of words from the Free Dictionary API into SQLite.
 *
 * Design decisions:
 *   - Runs on the calling thread; wrap in a JavaFX Task for background use.
 *   - Respects a configurable delay between API calls to be a polite client.
 *   - Skips words already present in the database (idempotent).
 *   - Reports progress via an optional callback so the UI can update.
 *   - Returns an ImportResult summarising what happened.
 *
 * Typical use (background thread):
 *
 *   BulkImportService importer = new BulkImportService();
 *   importer.setProgressCallback((done, total) ->
 *       Platform.runLater(() -> progressBar.setProgress((double) done / total)));
 *   ImportResult result = importer.importAll();
 */
public class BulkImportService {

    private static final Logger LOGGER = Logger.getLogger(BulkImportService.class.getName());

    /** Milliseconds to wait between consecutive API requests. */
    private static final int API_DELAY_MS = 150;

    private final DictionaryAPI            api;
    private final SQLiteWordRepository     repository;
    private       BiConsumer<Integer, Integer> progressCallback;
    private volatile boolean               cancelRequested = false;

    public BulkImportService() {
        this.api        = new DictionaryAPI();
        this.repository = SQLiteWordRepository.getInstance();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Configuration
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Optional progress callback: (wordsProcessed, totalWords) → void.
     * Called after every word (success or skip), on the import thread.
     * Use Platform.runLater() inside the callback to update JavaFX UI.
     */
    public void setProgressCallback(BiConsumer<Integer, Integer> callback) {
        this.progressCallback = callback;
    }

    /** Request a graceful stop after the current word finishes. */
    public void cancel() {
        cancelRequested = true;
        LOGGER.info("Cancel requested — import will stop after current word.");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Import methods
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Import the full built-in / external word list.
     *
     * @return ImportResult with counts and any words that failed
     */
    public ImportResult importAll() {
        List<String> words = WordListProvider.getWordList();
        return importWords(words);
    }

    /**
     * Import a paged slice of the word list (useful for resuming interrupted
     * imports or for progressive loading).
     *
     * @param offset zero-based start index into the word list
     * @param limit  maximum number of words to attempt
     * @return ImportResult
     */
    public ImportResult importPage(int offset, int limit) {
        List<String> words = WordListProvider.getWordList(offset, limit);
        return importWords(words);
    }

    /**
     * Import a specific set of words (e.g., user-supplied list or search hits
     * that were not in the local DB).
     *
     * @param wordTexts words to import
     * @return ImportResult
     */
    public ImportResult importWords(List<String> wordTexts) {
        cancelRequested = false;

        // ── Pre-flight API check ────────────────────────────────────────────
        if (!api.isAPIAvailable()) {
            LOGGER.severe("Free Dictionary API is unreachable. Aborting import.");
            return ImportResult.failure("API unreachable — check your internet connection.");
        }

        int total    = wordTexts.size();
        int imported = 0;
        int skipped  = 0;
        int failed   = 0;
        List<String> failedWords = new ArrayList<>();

        LOGGER.info("Starting bulk import: " + total + " words");
        System.out.println("\n╔══════════════════════════════════════════╗");
        System.out.println("║       BULK IMPORT — STAGE 6              ║");
        System.out.printf ("║  Total words to process: %-6d           ║%n", total);
        System.out.println("╚══════════════════════════════════════════╝\n");

        for (int i = 0; i < wordTexts.size(); i++) {

            if (cancelRequested) {
                LOGGER.info("Import cancelled by user at word " + i);
                break;
            }

            String wordText = wordTexts.get(i).trim().toLowerCase();
            if (wordText.isEmpty()) { skipped++; continue; }

            // Skip if already in local DB
            if (repository.exists(wordText)) {
                LOGGER.fine("Skipping (exists): " + wordText);
                skipped++;
                reportProgress(i + 1, total);
                continue;
            }

            // Fetch from API
            Optional<Word> result = api.fetchWord(wordText);

            if (result.isPresent()) {
                try {
                    repository.save(result.get());
                    imported++;
                    System.out.printf("  [%4d/%4d] ✓ Imported: %s%n", i + 1, total, wordText);
                } catch (Exception e) {
                    failed++;
                    failedWords.add(wordText);
                    LOGGER.warning("DB save failed for '" + wordText + "': " + e.getMessage());
                    System.out.printf("  [%4d/%4d] ✗ DB error: %s%n", i + 1, total, wordText);
                }
            } else {
                failed++;
                failedWords.add(wordText);
                System.out.printf("  [%4d/%4d] ✗ Not found: %s%n", i + 1, total, wordText);
            }

            reportProgress(i + 1, total);

            // Polite delay between requests
            if (i < wordTexts.size() - 1) {
                sleep(API_DELAY_MS);
            }
        }

        ImportResult importResult = new ImportResult(imported, skipped, failed, failedWords);

        System.out.println("\n╔══════════════════════════════════════════╗");
        System.out.println("║           IMPORT COMPLETE                ║");
        System.out.printf ("║  Imported : %-5d                         ║%n", imported);
        System.out.printf ("║  Skipped  : %-5d (already in DB)         ║%n", skipped);
        System.out.printf ("║  Failed   : %-5d                         ║%n", failed);
        System.out.println("╚══════════════════════════════════════════╝\n");

        return importResult;
    }

    /**
     * Attempt to import a single word on-demand (e.g., when a user searches
     * for a word not in the local DB).
     *
     * @param wordText the word to look up and persist
     * @return the saved Word, or empty if not found / already exists
     */
    public Optional<Word> importSingleWord(String wordText) {
        if (wordText == null || wordText.isBlank()) return Optional.empty();

        String normalised = wordText.trim().toLowerCase();

        if (repository.exists(normalised)) {
            LOGGER.info("Word already in DB: " + normalised);
            return repository.findByWord(normalised);
        }

        Optional<Word> fetched = api.fetchWord(normalised);
        fetched.ifPresent(word -> {
            repository.save(word);
            LOGGER.info("On-demand import complete: " + normalised);
        });

        return fetched;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Helpers
    // ─────────────────────────────────────────────────────────────────────────

    private void reportProgress(int done, int total) {
        if (progressCallback != null) {
            try {
                progressCallback.accept(done, total);
            } catch (Exception e) {
                LOGGER.warning("Progress callback threw: " + e.getMessage());
            }
        }
    }

    private void sleep(int ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Result record
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Summary of a bulk import run.
     */
    public static class ImportResult {

        private final int          imported;
        private final int          skipped;
        private final int          failed;
        private final List<String> failedWords;
        private final String       errorMessage;   // non-null only for pre-flight failures

        /** Constructor for a normal completed run. */
        public ImportResult(int imported, int skipped, int failed, List<String> failedWords) {
            this.imported     = imported;
            this.skipped      = skipped;
            this.failed       = failed;
            this.failedWords  = failedWords;
            this.errorMessage = null;
        }

        /** Factory for pre-flight failures (e.g. no network). */
        public static ImportResult failure(String message) {
            ImportResult r = new ImportResult(0, 0, 0, new ArrayList<>());
            return new ImportResult(0, 0, 0, new ArrayList<>()) {
                @Override public String getErrorMessage() { return message; }
                @Override public boolean isSuccess()      { return false;   }
            };
        }

        public int          getImported()     { return imported;     }
        public int          getSkipped()      { return skipped;      }
        public int          getFailed()       { return failed;       }
        public List<String> getFailedWords()  { return failedWords;  }
        public String       getErrorMessage() { return errorMessage; }
        public boolean      isSuccess()       { return errorMessage == null; }
        public int          getTotal()        { return imported + skipped + failed; }

        @Override
        public String toString() {
            return String.format(
                "ImportResult{imported=%d, skipped=%d, failed=%d, total=%d}",
                imported, skipped, failed, getTotal()
            );
        }
    }
}