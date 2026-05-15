package com.dictionary.app.model;

import java.util.List;
import java.util.Optional;

/**
 * Repository interface defining data access operations for words.
 * This interface allows for multiple implementations (SQLite, JSON, API, etc.)
 */
public interface WordRepository {
    
    /**
     * Find a word by its exact name
     * @param word the word to search for
     * @return Optional containing the Word if found
     */
    Optional<Word> findByWord(String word);
    
    /**
     * Find a word by its ID
     * @param id the word ID
     * @return Optional containing the Word if found
     */
    Optional<Word> findById(Integer id);
    
    /**
     * Get all words in the dictionary
     * @return List of all words
     */
    List<Word> findAll();
    
    /**
     * Search for words starting with a given prefix
     * @param prefix the prefix to search for
     * @return List of matching words
     */
    List<Word> findByPrefix(String prefix);
    
    /**
     * Search for words containing a substring (case-insensitive)
     * @param substring the substring to search for
     * @return List of matching words
     */
    List<Word> search(String substring);
    
    /**
     * Get all favorite words
     * @return List of favorite words
     */
    List<Word> findFavorites();
    
    /**
     * Get recent search history
     * @param limit maximum number of results
     * @return List of recently searched words
     */
    List<Word> findRecentSearches(int limit);
    
    /**
     * Save a new word or update existing one
     * @param word the word to save
     * @return the saved word with generated ID
     */
    Word save(Word word);
    
    /**
     * Delete a word by ID
     * @param id the word ID
     * @return true if deletion was successful
     */
    boolean delete(Integer id);
    
    /**
     * Add a word to favorites
     * @param wordId the word ID
     * @return true if successful
     */
    boolean addToFavorites(Integer wordId);
    
    /**
     * Remove a word from favorites
     * @param wordId the word ID
     * @return true if successful
     */
    boolean removeFromFavorites(Integer wordId);
    
    /**
     * Check if a word is favorited
     * @param wordId the word ID
     * @return true if word is in favorites
     */
    boolean isFavorite(Integer wordId);
    
    /**
     * Add a word to search history
     * @param wordId the word ID
     */
    void addToSearchHistory(Integer wordId);
    
    /**
     * Get total count of words in dictionary
     * @return total number of words
     */
    int count();
    
    /**
     * Check if a word exists
     * @param word the word to check
     * @return true if word exists
     */
    boolean exists(String word);
}