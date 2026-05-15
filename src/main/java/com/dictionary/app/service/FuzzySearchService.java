package com.dictionary.app.service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Fuzzy search — "Did you mean?" suggestions when exact search returns nothing.
 * Uses Levenshtein distance against candidates pulled cheaply from the DB.
 */
public class FuzzySearchService {

    private static final int    MAX_SUGGESTIONS = 5;
    private static final double MAX_DIST_RATIO  = 0.35;
    private static final int    MAX_DIST_ABS    = 4;

    public List<String> suggest(String query) {
        if (query == null || query.isBlank()) return List.of();
        String q = query.trim().toLowerCase();
        int maxDist = Math.min(MAX_DIST_ABS, (int) Math.ceil(q.length() * MAX_DIST_RATIO));

        List<String> candidates = fetchCandidates(q);

        record S(String word, int dist) {}
        return candidates.stream()
            .map(w -> new S(w, levenshtein(q, w.toLowerCase())))
            .filter(s -> s.dist() <= maxDist)
            .sorted(Comparator.comparingInt(S::dist))
            .limit(MAX_SUGGESTIONS)
            .map(S::word)
            .collect(Collectors.toList());
    }

    private List<String> fetchCandidates(String query) {
        List<String> out = new ArrayList<>();
        char first = query.charAt(0);
        int len = query.length();
        int lo = Math.max(1, len - MAX_DIST_ABS), hi = len + MAX_DIST_ABS;
        String sql = "SELECT word FROM words WHERE word LIKE ? COLLATE NOCASE " +
                     "AND LENGTH(word) BETWEEN ? AND ? LIMIT 2000";
        try {
            var conn = com.dictionary.app.util.DatabaseConnection.getInstance().getConnection();
            try (var p = conn.prepareStatement(sql)) {
                p.setString(1, first + "%"); p.setInt(2, lo); p.setInt(3, hi);
                var rs = p.executeQuery();
                while (rs.next()) out.add(rs.getString(1));
            }
            if (out.size() < 50 && query.length() >= 2) {
                try (var p = conn.prepareStatement(sql)) {
                    p.setString(1, query.substring(0, 2) + "%"); p.setInt(2, lo); p.setInt(3, hi);
                    var rs = p.executeQuery();
                    while (rs.next()) { String w = rs.getString(1); if (!out.contains(w)) out.add(w); }
                }
            }
        } catch (Exception e) { System.err.println("FuzzySearch: " + e.getMessage()); }
        return out;
    }

    public static int levenshtein(String a, String b) {
        int m = a.length(), n = b.length();
        int[][] dp = new int[m + 1][n + 1];
        for (int i = 0; i <= m; i++) dp[i][0] = i;
        for (int j = 0; j <= n; j++) dp[0][j] = j;
        for (int i = 1; i <= m; i++)
            for (int j = 1; j <= n; j++)
                dp[i][j] = a.charAt(i-1) == b.charAt(j-1) ? dp[i-1][j-1]
                          : 1 + Math.min(dp[i-1][j-1], Math.min(dp[i-1][j], dp[i][j-1]));
        return dp[m][n];
    }
}
