package com.dictionary.app.repository;

import com.dictionary.app.model.Definition;
import com.dictionary.app.model.Word;
import com.dictionary.app.model.WordRepository;

import java.util.*;

/**
 * JSON-based implementation of WordRepository.
 * This is a simple in-memory implementation for testing or importing data.
 * Not recommended for production use.
 */
public class JSONWordRepository implements WordRepository {
    
    private Map<Integer, Word> wordDatabase;
    private int nextId;
    
    public JSONWordRepository() {
        this.wordDatabase = new HashMap<>();
        this.nextId = 1;
    }
    
    @Override
    public Optional<Word> findByWord(String word) {
        return wordDatabase.values().stream()
                .filter(w -> w.getWord().equalsIgnoreCase(word))
                .findFirst();
    }
    
    @Override
    public Optional<Word> findById(Integer id) {
        return Optional.ofNullable(wordDatabase.get(id));
    }
    
    @Override
    public List<Word> findAll() {
        List<Word> words = new ArrayList<>(wordDatabase.values());
        words.sort(Comparator.comparing(Word::getWord));
        return words;
    }
    
    @Override
    public List<Word> findByPrefix(String prefix) {
        return wordDatabase.values().stream()
                .filter(w -> w.getWord().toLowerCase().startsWith(prefix.toLowerCase()))
                .sorted(Comparator.comparing(Word::getWord))
                .toList();
    }
    
    @Override
    public List<Word> search(String substring) {
        return wordDatabase.values().stream()
                .filter(w -> w.getWord().toLowerCase().contains(substring.toLowerCase()))
                .sorted(Comparator.comparing(Word::getWord))
                .toList();
    }
    
    @Override
    public List<Word> findFavorites() {
        return wordDatabase.values().stream()
                .filter(Word::isFavorite)
                .sorted(Comparator.comparing(Word::getWord))
                .toList();
    }
    
    @Override
    public List<Word> findRecentSearches(int limit) {
        // Simple implementation - would need timestamp tracking for real usage
        return new ArrayList<>();
    }
    
    @Override
    public Word save(Word word) {
        if (word.getId() == null) {
            word.setId(nextId++);
        }
        wordDatabase.put(word.getId(), word);
        return word;
    }
    
    @Override
    public boolean delete(Integer id) {
        return wordDatabase.remove(id) != null;
    }
    
    @Override
    public boolean addToFavorites(Integer wordId) {
        Optional<Word> word = findById(wordId);
        if (word.isPresent()) {
            word.get().setFavorite(true);
            return true;
        }
        return false;
    }
    
    @Override
    public boolean removeFromFavorites(Integer wordId) {
        Optional<Word> word = findById(wordId);
        if (word.isPresent()) {
            word.get().setFavorite(false);
            return true;
        }
        return false;
    }
    
    @Override
    public boolean isFavorite(Integer wordId) {
        Optional<Word> word = findById(wordId);
        return word.map(Word::isFavorite).orElse(false);
    }
    
    @Override
    public void addToSearchHistory(Integer wordId) {
        // Simple implementation - could track in a separate list
    }
    
    @Override
    public int count() {
        return wordDatabase.size();
    }
    
    @Override
    public boolean exists(String word) {
        return findByWord(word).isPresent();
    }
}