package com.dictionary.app.service;

import com.dictionary.app.model.Word;
import com.dictionary.app.model.WordRepository;
import com.dictionary.app.repository.SQLiteWordRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Service for advanced search and filtering operations.
 * Provides real-time search, autocomplete, and filtering capabilities.
 */
public class SearchService {
    
    private final WordRepository wordRepository;
    
    public SearchService() {
        this.wordRepository = SQLiteWordRepository.getInstance();
    }
    
    /**
     * Constructor with custom repository (for testing)
     */
    public SearchService(WordRepository wordRepository) {
        this.wordRepository = wordRepository;
    }
    
    /**
     * Search for words starting with a prefix (autocomplete)
     * @param prefix the prefix to search for
     * @return List of matching words
     */
    public List<Word> searchByPrefix(String prefix) {
        if (prefix == null || prefix.trim().isEmpty()) {
            return new ArrayList<>();
        }
        
        return wordRepository.findByPrefix(prefix.trim());
    }
    
    /**
     * Search for words containing a substring
     * @param query the search query
     * @return List of matching words
     */
    public List<Word> search(String query) {
        if (query == null || query.trim().isEmpty()) {
            return wordRepository.findAll();
        }
        
        return wordRepository.search(query.trim());
    }
    
    /**
     * Get autocomplete suggestions for a query
     * Limits results for performance
     * @param query the search query
     * @param maxResults maximum number of results
     * @return List of word suggestions
     */
    public List<String> getAutocompleteSuggestions(String query, int maxResults) {
        if (query == null || query.trim().isEmpty()) {
            return new ArrayList<>();
        }
        
        if (maxResults <= 0) {
            maxResults = 10;
        }
        
        List<Word> words = wordRepository.findByPrefix(query.trim());
        
        return words.stream()
                .limit(maxResults)
                .map(Word::getWord)
                .collect(Collectors.toList());
    }
    
    /**
     * Filter words by part of speech
     * @param partOfSpeech the part of speech to filter by (noun, verb, etc.)
     * @return List of words with that part of speech
     */
    public List<Word> filterByPartOfSpeech(String partOfSpeech) {
        if (partOfSpeech == null || partOfSpeech.trim().isEmpty()) {
            return new ArrayList<>();
        }
        
        List<Word> allWords = wordRepository.findAll();
        
        return allWords.stream()
                .filter(word -> word.getPartsOfSpeech().stream()
                        .anyMatch(pos -> pos.equalsIgnoreCase(partOfSpeech.trim())))
                .collect(Collectors.toList());
    }
    
    /**
     * Filter words by length
     * @param minLength minimum word length
     * @param maxLength maximum word length
     * @return List of words within length range
     */
    public List<Word> filterByLength(int minLength, int maxLength) {
        if (minLength < 0) minLength = 0;
        if (maxLength < minLength) maxLength = minLength;
        
        List<Word> allWords = wordRepository.findAll();
        
        final int min = minLength;
        final int max = maxLength;
        
        return allWords.stream()
                .filter(word -> {
                    int length = word.getWord().length();
                    return length >= min && length <= max;
                })
                .collect(Collectors.toList());
    }
    
    /**
     * Search words that have etymology information
     * @return List of words with etymology
     */
    public List<Word> findWordsWithEtymology() {
        List<Word> allWords = wordRepository.findAll();
        
        return allWords.stream()
                .filter(word -> word.getEtymology() != null && !word.getEtymology().trim().isEmpty())
                .collect(Collectors.toList());
    }
    
    /**
     * Get random words from the dictionary
     * Useful for "Word of the Day" or learning features
     * @param count number of random words to get
     * @return List of random words
     */
        public List<Word> getRandomWords(int count) {
        try {
            java.sql.Connection conn =
                com.dictionary.app.util.DatabaseConnection.getInstance().getConnection();
            try (java.sql.PreparedStatement p = conn.prepareStatement(
                    "SELECT * FROM words ORDER BY RANDOM() LIMIT ?")) {
                p.setInt(1, count * 3);
                java.sql.ResultSet rs = p.executeQuery();
                List<Word> words = new java.util.ArrayList<>();
                while (rs.next() && words.size() < count) {
                    words.add(new Word(
                        rs.getString("word"),
                        rs.getString("pronunciation"),
                        rs.getString("etymology")));
                }
                if (!words.isEmpty()) return words;
            }
        } catch (Exception e) {
            System.err.println("getRandomWords SQL error: " + e.getMessage());
        }
        return new java.util.ArrayList<>();
    }
    
    /**
     * Find similar words based on edit distance (fuzzy search)
     * Simple implementation using Levenshtein distance
     * @param query the search query
     * @param maxDistance maximum edit distance
     * @return List of similar words
     */
    public List<Word> findSimilarWords(String query, int maxDistance) {
        if (query == null || query.trim().isEmpty()) {
            return new ArrayList<>();
        }
        
        if (maxDistance <= 0) {
            maxDistance = 2;
        }
        
        List<Word> allWords = wordRepository.findAll();
        final String searchQuery = query.trim().toLowerCase();
        final int maxDist = maxDistance;
        
        return allWords.stream()
                .filter(word -> {
                    int distance = levenshteinDistance(
                            searchQuery, 
                            word.getWord().toLowerCase()
                    );
                    return distance <= maxDist;
                })
                .collect(Collectors.toList());
    }
    
    /**
     * Calculate Levenshtein distance between two strings
     * (Edit distance algorithm for fuzzy matching)
     */
    private int levenshteinDistance(String s1, String s2) {
        int[][] dp = new int[s1.length() + 1][s2.length() + 1];
        
        for (int i = 0; i <= s1.length(); i++) {
            dp[i][0] = i;
        }
        
        for (int j = 0; j <= s2.length(); j++) {
            dp[0][j] = j;
        }
        
        for (int i = 1; i <= s1.length(); i++) {
            for (int j = 1; j <= s2.length(); j++) {
                if (s1.charAt(i - 1) == s2.charAt(j - 1)) {
                    dp[i][j] = dp[i - 1][j - 1];
                } else {
                    dp[i][j] = 1 + Math.min(
                            dp[i - 1][j - 1],  // replace
                            Math.min(
                                    dp[i - 1][j],    // delete
                                    dp[i][j - 1]     // insert
                            )
                    );
                }
            }
        }
        
        return dp[s1.length()][s2.length()];
    }
    
    /**
     * Advanced search with multiple criteria
     */
    public List<Word> advancedSearch(SearchCriteria criteria) {
        List<Word> results = wordRepository.findAll();
        
        // Filter by query
        if (criteria.getQuery() != null && !criteria.getQuery().trim().isEmpty()) {
            String query = criteria.getQuery().trim().toLowerCase();
            results = results.stream()
                    .filter(word -> word.getWord().toLowerCase().contains(query))
                    .collect(Collectors.toList());
        }
        
        // Filter by part of speech
        if (criteria.getPartOfSpeech() != null && !criteria.getPartOfSpeech().trim().isEmpty()) {
            String pos = criteria.getPartOfSpeech().trim();
            results = results.stream()
                    .filter(word -> word.getPartsOfSpeech().stream()
                            .anyMatch(p -> p.equalsIgnoreCase(pos)))
                    .collect(Collectors.toList());
        }
        
        // Filter by length
        if (criteria.getMinLength() > 0 || criteria.getMaxLength() > 0) {
            int minLen = criteria.getMinLength();
            int maxLen = criteria.getMaxLength() > 0 ? criteria.getMaxLength() : Integer.MAX_VALUE;
            
            results = results.stream()
                    .filter(word -> {
                        int len = word.getWord().length();
                        return len >= minLen && len <= maxLen;
                    })
                    .collect(Collectors.toList());
        }
        
        // Filter favorites only
        if (criteria.isFavoritesOnly()) {
            results = results.stream()
                    .filter(Word::isFavorite)
                    .collect(Collectors.toList());
        }
        
        return results;
    }
    
    /**
     * Search criteria class for advanced search
     */
    public static class SearchCriteria {
        private String query;
        private String partOfSpeech;
        private int minLength;
        private int maxLength;
        private boolean favoritesOnly;
        
        public SearchCriteria() {
        }
        
        public String getQuery() {
            return query;
        }
        
        public void setQuery(String query) {
            this.query = query;
        }
        
        public String getPartOfSpeech() {
            return partOfSpeech;
        }
        
        public void setPartOfSpeech(String partOfSpeech) {
            this.partOfSpeech = partOfSpeech;
        }
        
        public int getMinLength() {
            return minLength;
        }
        
        public void setMinLength(int minLength) {
            this.minLength = minLength;
        }
        
        public int getMaxLength() {
            return maxLength;
        }
        
        public void setMaxLength(int maxLength) {
            this.maxLength = maxLength;
        }
        
        public boolean isFavoritesOnly() {
            return favoritesOnly;
        }
        
        public void setFavoritesOnly(boolean favoritesOnly) {
            this.favoritesOnly = favoritesOnly;
        }
    }
}