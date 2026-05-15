package com.dictionary.app.repository;

import com.dictionary.app.model.Definition;
import com.dictionary.app.model.Word;
import com.google.gson.*;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.logging.Logger;

/**
 * Client for the Free Dictionary API (https://api.dictionaryapi.dev)
 *
 * No API key required. Covers ~170,000 English words.
 * Endpoint: GET https://api.dictionaryapi.dev/api/v2/entries/en/{word}
 *
 * Sample response shape:
 * [
 *   {
 *     "word": "hello",
 *     "phonetic": "/həˈloʊ/",
 *     "meanings": [
 *       {
 *         "partOfSpeech": "noun",
 *         "definitions": [
 *           {
 *             "definition": "...",
 *             "example": "...",   // optional
 *             "synonyms": [...],
 *             "antonyms": [...]
 *           }
 *         ],
 *         "synonyms": [...],      // top-level synonyms for this POS
 *         "antonyms": [...]
 *       }
 *     ],
 *     "sourceUrls": [...]
 *   }
 * ]
 */
public class DictionaryAPI {

    private static final Logger LOGGER = Logger.getLogger(DictionaryAPI.class.getName());
    private static final String BASE_URL = "https://api.dictionaryapi.dev/api/v2/entries/en/";
    private static final int TIMEOUT_SECONDS = 10;

    private final HttpClient httpClient;
    private final Gson gson;

    public DictionaryAPI() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                .build();
        this.gson = new GsonBuilder().create();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Public API
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Fetch a single word from the Free Dictionary API.
     *
     * @param wordText the English word to look up
     * @return Optional<Word> populated with definitions, pronunciation, synonyms
     */
    public Optional<Word> fetchWord(String wordText) {
        if (wordText == null || wordText.isBlank()) {
            return Optional.empty();
        }

        String encoded = wordText.trim().toLowerCase().replace(" ", "%20");
        String url = BASE_URL + encoded;

        LOGGER.info("Fetching: " + url);

        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                    .header("Accept", "application/json")
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(
                    request, HttpResponse.BodyHandlers.ofString()
            );

            if (response.statusCode() == 200) {
                return parseWord(response.body(), wordText.trim());
            } else if (response.statusCode() == 404) {
                LOGGER.warning("Word not found in API: " + wordText);
                return Optional.empty();
            } else {
                LOGGER.warning("API returned status " + response.statusCode()
                        + " for word: " + wordText);
                return Optional.empty();
            }

        } catch (java.net.http.HttpTimeoutException e) {
            LOGGER.severe("Timeout fetching word: " + wordText);
            return Optional.empty();
        } catch (Exception e) {
            LOGGER.severe("Error fetching word '" + wordText + "': " + e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Check whether the API is reachable.
     *
     * @return true if a test word returns HTTP 200
     */
    public boolean isAPIAvailable() {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(BASE_URL + "hello"))
                    .timeout(Duration.ofSeconds(5))
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(
                    request, HttpResponse.BodyHandlers.ofString()
            );
            return response.statusCode() == 200;

        } catch (Exception e) {
            LOGGER.warning("API availability check failed: " + e.getMessage());
            return false;
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // JSON Parsing
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Parse the JSON array returned by the API into a Word object.
     *
     * The API returns an array; we use the first entry only.
     */
    private Optional<Word> parseWord(String json, String originalText) {
        try {
            JsonArray entries = JsonParser.parseString(json).getAsJsonArray();

            if (entries.isEmpty()) {
                return Optional.empty();
            }

            JsonObject entry = entries.get(0).getAsJsonObject();

            // ── Core fields ──────────────────────────────────────────────
            String wordText  = getStringOrDefault(entry, "word", originalText);
            String phonetic  = extractPhonetic(entry);
            String etymology = extractEtymology(entry);

            Word word = new Word(wordText, phonetic, etymology);

            // ── Meanings (definitions grouped by part of speech) ─────────
            if (entry.has("meanings") && entry.get("meanings").isJsonArray()) {
                JsonArray meanings = entry.getAsJsonArray("meanings");

                for (JsonElement meaningEl : meanings) {
                    JsonObject meaning = meaningEl.getAsJsonObject();
                    String partOfSpeech = getStringOrDefault(meaning, "partOfSpeech", "unknown");

                    // Top-level synonyms for this part of speech
                    List<String> posSynonyms = extractStringList(meaning, "synonyms");
                    posSynonyms.forEach(word::addSynonym);

                    // Individual definitions
                    if (meaning.has("definitions") && meaning.get("definitions").isJsonArray()) {
                        JsonArray defs = meaning.getAsJsonArray("definitions");

                        for (JsonElement defEl : defs) {
                            JsonObject defObj = defEl.getAsJsonObject();

                            String defText = getStringOrDefault(defObj, "definition", "");
                            String example = getStringOrDefault(defObj, "example", null);

                            if (!defText.isBlank()) {
                                Definition definition = new Definition(partOfSpeech, defText, example);
                                word.addDefinition(definition);
                            }

                            // Inline synonyms on the definition itself
                            extractStringList(defObj, "synonyms").forEach(word::addSynonym);
                        }
                    }
                }
            }

            // De-duplicate synonyms (the API sometimes repeats them)
            List<String> unique = word.getSynonyms().stream().distinct().toList();
            word.setSynonyms(new ArrayList<>(unique));

            LOGGER.info("✓ Parsed '" + wordText + "' — "
                    + word.getDefinitions().size() + " definitions, "
                    + word.getSynonyms().size() + " synonyms");

            return Optional.of(word);

        } catch (JsonParseException e) {
            LOGGER.severe("JSON parse error for '" + originalText + "': " + e.getMessage());
            return Optional.empty();
        } catch (Exception e) {
            LOGGER.severe("Unexpected parse error for '" + originalText + "': " + e.getMessage());
            return Optional.empty();
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Helpers
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Prefer the top-level "phonetic" string; fall back to the first
     * phonetics[].text that is non-empty.
     */
    private String extractPhonetic(JsonObject entry) {
        // Try top-level field first
        if (entry.has("phonetic") && !entry.get("phonetic").isJsonNull()) {
            String p = entry.get("phonetic").getAsString();
            if (!p.isBlank()) return p;
        }

        // Fall back to phonetics array
        if (entry.has("phonetics") && entry.get("phonetics").isJsonArray()) {
            for (JsonElement el : entry.getAsJsonArray("phonetics")) {
                if (el.isJsonObject()) {
                    JsonObject ph = el.getAsJsonObject();
                    if (ph.has("text") && !ph.get("text").isJsonNull()) {
                        String text = ph.get("text").getAsString();
                        if (!text.isBlank()) return text;
                    }
                }
            }
        }

        return "";
    }

    /**
     * Some API entries embed etymology inside meanings[].definitions[].
     * Others don't expose it at all. We make a best-effort extraction.
     */
    private String extractEtymology(JsonObject entry) {
        // The free API does not reliably return etymology.
        // Return empty string; WordNet / GCIDE enrichment handles this later.
        return "";
    }

    /** Safely read a String field, returning a default if missing/null. */
    private String getStringOrDefault(JsonObject obj, String key, String defaultValue) {
        if (obj.has(key) && !obj.get(key).isJsonNull()) {
            String val = obj.get(key).getAsString();
            return val.isBlank() ? defaultValue : val;
        }
        return defaultValue;
    }

    /** Extract a JSON array of strings from an object field. */
    private List<String> extractStringList(JsonObject obj, String key) {
        List<String> result = new ArrayList<>();
        if (obj.has(key) && obj.get(key).isJsonArray()) {
            for (JsonElement el : obj.getAsJsonArray(key)) {
                if (!el.isJsonNull()) {
                    String val = el.getAsString().trim();
                    if (!val.isEmpty()) result.add(val);
                }
            }
        }
        return result;
    }
}