package com.dictionary.app.util;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Provides lists of English words for bulk importing.
 *
 * Three sources, tried in order:
 *   1. External file  → words.txt in the project root (one word per line)
 *   2. Internal list  → ~500 curated common / interesting English words
 *   3. Empty list     → returned if both sources fail
 *
 * Usage:
 *   List<String> words = WordListProvider.getWordList();
 *   List<String> batch = WordListProvider.getWordList(0, 100); // paged
 */
public class WordListProvider {

    private static final Logger LOGGER = Logger.getLogger(WordListProvider.class.getName());

    /** Drop a file called words.txt in the project root to override the built-in list. */
    private static final String EXTERNAL_FILE = "words.txt";

    // ─────────────────────────────────────────────────────────────────────────
    // Public API
    // ─────────────────────────────────────────────────────────────────────────

    /** Return the full word list (external file if present, otherwise built-in). */
    public static List<String> getWordList() {
        List<String> fromFile = loadFromFile();
        if (!fromFile.isEmpty()) {
            LOGGER.info("Using external word list: " + fromFile.size() + " words");
            return fromFile;
        }
        LOGGER.info("Using built-in word list: " + BUILT_IN_WORDS.size() + " words");
        return new ArrayList<>(BUILT_IN_WORDS);
    }

    /**
     * Return a paged slice of the word list.
     *
     * @param offset zero-based start index
     * @param limit  maximum number of words to return
     */
    public static List<String> getWordList(int offset, int limit) {
        List<String> all = getWordList();
        int start = Math.min(offset, all.size());
        int end   = Math.min(start + limit, all.size());
        return all.subList(start, end);
    }

    /** Total number of available words. */
    public static int totalWords() {
        return getWordList().size();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // File loader
    // ─────────────────────────────────────────────────────────────────────────

    private static List<String> loadFromFile() {
        Path path = Paths.get(EXTERNAL_FILE);
        if (!Files.exists(path)) return Collections.emptyList();

        try {
            return Files.lines(path)
                    .map(String::trim)
                    .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                    .map(String::toLowerCase)
                    .distinct()
                    .sorted()
                    .collect(Collectors.toList());
        } catch (IOException e) {
            LOGGER.warning("Could not read " + EXTERNAL_FILE + ": " + e.getMessage());
            return Collections.emptyList();
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Built-in word list  (~500 words across vocabulary difficulty levels)
    // ─────────────────────────────────────────────────────────────────────────

    private static final List<String> BUILT_IN_WORDS = List.of(
        // ── A ──
        "abandon","aberration","abhor","abide","abolish","abrupt","abstract",
        "absurd","abundance","acclaim","accommodate","accomplish","accumulate",
        "accurate","achieve","acknowledge","acquire","adamant","adequate",
        "adhere","adjacent","adversity","affable","affinity","aggravate",
        "agile","alacrity","alienate","alleviate","altruism","ambiguous",
        "ameliorate","amicable","amplify","analogous","anarchy","annotate",
        "antagonize","antipathy","apathy","appease","appreciate","arbitrary",
        "ardent","arduous","arrogant","articulate","aspire","astute","atone",
        "audacious","augment","austere","autonomous","avarice","aversion",

        // ── B ──
        "banal","belligerent","benevolent","benign","bestow","bewildering",
        "blatant","bliss","blithe","brevity","buoyant",

        // ── C ──
        "callous","candid","capricious","capitulate","catalyst","caustic",
        "circumspect","clamor","clarity","clemency","coerce","cogent",
        "coherent","complacent","concede","condone","convoluted","copious",
        "cordial","covert","credible","cultivate","cunning","cynical",

        // ── D ──
        "dauntless","decipher","decisive","defiant","deliberate","delicate",
        "deride","despondent","diligent","discern","discord","disdain",
        "disparate","dissent","diverse","dogmatic","dynamic",

        // ── E ──
        "eccentric","elaborate","eloquent","empower","emulate","endure",
        "enigmatic","ephemeral","equivocal","esteem","euphoria","exacerbate",
        "exemplary","exhaustive","explicit","exuberant",

        // ── F ──
        "fabricate","facile","fallacy","fervent","fickle","flourish",
        "formidable","fortitude","frugal","fundamental",

        // ── G ──
        "gallant","grandiose","gratify","gratitude","gregarious","gullible",

        // ── H ──
        "harmony","haughty","hegemony","hesitant","holistic","humility",
        "hypocrite",

        // ── I ──
        "idealize","illuminate","imminent","impartial","impede","impulsive",
        "incite","indifferent","indignant","inevitable","infallible",
        "ingenious","insolent","integrity","intricate","intuitive","invincible",
        "irate","ironic","irrevocable",

        // ── J ──
        "judicious","justify",

        // ── K ──
        "keen","knowledgeable",

        // ── L ──
        "lament","languid","legitimate","lethargic","lucid","luminous",

        // ── M ──
        "magnanimous","malevolent","meticulous","methodical","mitigate",
        "modest","mundane",

        // ── N ──
        "naive","nonchalant","nurture",

        // ── O ──
        "oblivious","obstinate","ominous","optimistic","orthodox","ostracize",
        "overt",

        // ── P ──
        "pacify","paradigm","paramount","passion","peculiar","perceive",
        "persevere","persuasive","placate","plausible","pragmatic","presumptuous",
        "profound","proliferate","prudent",

        // ── Q ──
        "querulous","quest","quixotic",

        // ── R ──
        "rational","reconcile","reticent","resilient","revere","rigorous",

        // ── S ──
        "sagacious","sanction","scrutinize","serene","serendipity","skeptical",
        "solitary","sophisticated","stoic","sublime","subtle","superficial",
        "surpass","sustain","sympathetic",

        // ── T ──
        "tactful","tenacious","tentative","thorough","tolerate","tranquil",
        "transparent","turbulent",

        // ── U ──
        "ubiquitous","unanimous","undermine","unique","unravel","unwavering",
        "uphold","urgent",

        // ── V ──
        "validate","valiant","venerate","versatile","vigilant","vindicate",
        "virtue","vivid","volatile","vulnerable",

        // ── W ──
        "wary","wisdom","witty","worldly",

        // ── Z ──
        "zealous","zeal"
    );
}