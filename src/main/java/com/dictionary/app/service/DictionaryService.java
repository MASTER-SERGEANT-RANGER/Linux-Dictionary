package com.dictionary.app.service;

import com.dictionary.app.model.Definition;
import com.dictionary.app.model.Word;
import com.dictionary.app.model.WordRepository;
import com.dictionary.app.repository.SQLiteWordRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Core dictionary service handling word operations.
 * This is the main business logic layer for the application.
 */
public class DictionaryService {
    
    private final WordRepository wordRepository;
    
    public DictionaryService() {
        this.wordRepository = SQLiteWordRepository.getInstance();
    }

    
    
    private WordNetService wordNet;
    
    /**
     * Constructor with custom repository (for testing)
     */
    public DictionaryService(WordRepository wordRepository) {
        this.wordRepository = wordRepository;
         try {
        wordNet = new WordNetService("/opt/wordnet/3.0/dict");
        if (!wordNet.isAvailable()) {
            System.err.println("WordNet not available, using SQLite only");
        }
    } catch (Exception e) {
        System.err.println("WordNet init failed: " + e.getMessage());
    }
    }

    public List<String> getDefinitionsFromWordNet(String word) {
    if (wordNet != null && wordNet.isAvailable()) {
        return wordNet.getDefinitions(word);
    }
    return new ArrayList<>();
}
    
    /**
     * Look up a word in the dictionary
     * Automatically adds to search history
     * @param word the word to look up
     * @return Optional containing the Word if found
     */
    public Optional<Word> lookupWord(String word) {
        if (word == null || word.trim().isEmpty()) {
            return Optional.empty();
        }
        
        Optional<Word> result = wordRepository.findByWord(word.trim());
        
        // Add to search history if found
        result.ifPresent(w -> wordRepository.addToSearchHistory(w.getId()));
        
        return result;
    }
    
    /**
     * Get a word by its ID
     * @param id the word ID
     * @return Optional containing the Word if found
     */
    public Optional<Word> getWordById(Integer id) {
        return wordRepository.findById(id);
    }
    
    /**
     * Get all words in the dictionary
     * @return List of all words (sorted alphabetically)
     */
    public List<Word> getAllWords() {
        return wordRepository.findAll();
    }
    
    /**
     * Add a new word to the dictionary
     * @param word the word to add
     * @return the saved word with generated ID
     */
    public Word addWord(Word word) {
        if (word == null) {
            throw new IllegalArgumentException("Word cannot be null");
        }
        
        if (word.getWord() == null || word.getWord().trim().isEmpty()) {
            throw new IllegalArgumentException("Word text cannot be empty");
        }
        
        // Check if word already exists
        if (wordRepository.exists(word.getWord())) {
            throw new IllegalArgumentException("Word already exists: " + word.getWord());
        }
        
        return wordRepository.save(word);
    }
    
    /**
     * Update an existing word
     * @param word the word to update
     * @return the updated word
     */
    public Word updateWord(Word word) {
        if (word == null || word.getId() == null) {
            throw new IllegalArgumentException("Word and ID cannot be null");
        }
        
        // Verify word exists
        if (!wordRepository.findById(word.getId()).isPresent()) {
            throw new IllegalArgumentException("Word not found with ID: " + word.getId());
        }
        
        return wordRepository.save(word);
    }
    
    /**
     * Delete a word from the dictionary
     * @param wordId the word ID
     * @return true if deletion was successful
     */
    public boolean deleteWord(Integer wordId) {
        if (wordId == null) {
            return false;
        }
        
        return wordRepository.delete(wordId);
    }
    
    /**
     * Add a word to favorites
     * @param wordId the word ID
     * @return true if successful
     */
    public boolean addToFavorites(Integer wordId) {
        if (wordId == null) {
            return false;
        }
        
        return wordRepository.addToFavorites(wordId);
    }
    
    /**
     * Remove a word from favorites
     * @param wordId the word ID
     * @return true if successful
     */
    public boolean removeFromFavorites(Integer wordId) {
        if (wordId == null) {
            return false;
        }
        
        return wordRepository.removeFromFavorites(wordId);
    }
    
    /**
     * Toggle favorite status of a word
     * @param wordId the word ID
     * @return new favorite status
     */
    public boolean toggleFavorite(Integer wordId) {
        if (wordId == null) {
            return false;
        }
        
        if (wordRepository.isFavorite(wordId)) {
            wordRepository.removeFromFavorites(wordId);
            return false;
        } else {
            wordRepository.addToFavorites(wordId);
            return true;
        }
    }
    
    /**
     * Check if a word is favorited
     * @param wordId the word ID
     * @return true if word is in favorites
     */
    public boolean isFavorite(Integer wordId) {
        if (wordId == null) {
            return false;
        }
        
        return wordRepository.isFavorite(wordId);
    }
    
    /**
     * Get all favorite words
     * @return List of favorite words
     */
    public List<Word> getFavorites() {
        return wordRepository.findFavorites();
    }
    
    /**
     * Get recent search history
     * @param limit maximum number of results
     * @return List of recently searched words
     */
    public List<Word> getRecentSearches(int limit) {
        if (limit <= 0) {
            limit = 10;
        }
        
        return wordRepository.findRecentSearches(limit);
    }
    
    /**
     * Get total number of words in dictionary
     * @return word count
     */
    public int getWordCount() {
        return wordRepository.count();
    }
    
    /**
     * Check if a word exists in the dictionary
     * @param word the word to check
     * @return true if word exists
     */
    public boolean wordExists(String word) {
        if (word == null || word.trim().isEmpty()) {
            return false;
        }
        
        return wordRepository.exists(word.trim());
    }
    
    /**
     * Get statistics about the dictionary
     * @return DictionaryStats object
     */
    public DictionaryStats getStatistics() {
        int totalWords = wordRepository.count();
        int totalFavorites = wordRepository.findFavorites().size();
        
        return new DictionaryStats(totalWords, totalFavorites);
    }
    
    /**
     * Helper class for dictionary statistics
     */
    public static class DictionaryStats {
        private final int totalWords;
        private final int totalFavorites;
        
        public DictionaryStats(int totalWords, int totalFavorites) {
            this.totalWords = totalWords;
            this.totalFavorites = totalFavorites;
        }
        
        public int getTotalWords() {
            return totalWords;
        }
        
        public int getTotalFavorites() {
            return totalFavorites;
        }
        
        @Override
        public String toString() {
            return "DictionaryStats{" +
                    "totalWords=" + totalWords +
                    ", totalFavorites=" + totalFavorites +
                    '}';
        }
    }
}