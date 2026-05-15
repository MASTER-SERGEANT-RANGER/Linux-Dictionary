package com.dictionary.app.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Represents a word entity in the dictionary.
 * Contains the word, pronunciation, etymology, and related definitions.
 */
public class Word {
    
    private Integer id;
    private String word;
    private String pronunciation;
    private String etymology;
    private LocalDateTime createdAt;
    
    // Related data (loaded separately)
    private List<Definition> definitions;
    private List<String> synonyms;
    private boolean isFavorite;
    
    /**
     * Default constructor
     */
    public Word() {
        this.definitions = new ArrayList<>();
        this.synonyms = new ArrayList<>();
        this.isFavorite = false;
    }
    
    /**
     * Constructor with essential fields
     */
    public Word(String word, String pronunciation, String etymology) {
        this();
        this.word = word;
        this.pronunciation = pronunciation;
        this.etymology = etymology;
    }
    
    /**
     * Full constructor
     */
    public Word(Integer id, String word, String pronunciation, String etymology, LocalDateTime createdAt) {
        this(word, pronunciation, etymology);
        this.id = id;
        this.createdAt = createdAt;
    }
    
    // Getters and Setters
    
    public Integer getId() {
        return id;
    }
    
    public void setId(Integer id) {
        this.id = id;
    }
    
    public String getWord() {
        return word;
    }
    
    public void setWord(String word) {
        this.word = word;
    }
    
    public String getPronunciation() {
        return pronunciation;
    }
    
    public void setPronunciation(String pronunciation) {
        this.pronunciation = pronunciation;
    }
    
    public String getEtymology() {
        return etymology;
    }
    
    public void setEtymology(String etymology) {
        this.etymology = etymology;
    }
    
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
    
    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
    
    public List<Definition> getDefinitions() {
        return definitions;
    }
    
    public void setDefinitions(List<Definition> definitions) {
        this.definitions = definitions;
    }
    
    public void addDefinition(Definition definition) {
        this.definitions.add(definition);
    }
    
    public List<String> getSynonyms() {
        return synonyms;
    }
    
    public void setSynonyms(List<String> synonyms) {
        this.synonyms = synonyms;
    }
    
    public void addSynonym(String synonym) {
        this.synonyms.add(synonym);
    }
    
    public boolean isFavorite() {
        return isFavorite;
    }
    
    public void setFavorite(boolean favorite) {
        isFavorite = favorite;
    }
    
    /**
     * Get definitions grouped by part of speech
     * @return List of definitions for a specific part of speech
     */
    public List<Definition> getDefinitionsByPartOfSpeech(String partOfSpeech) {
        List<Definition> filtered = new ArrayList<>();
        for (Definition def : definitions) {
            if (def.getPartOfSpeech().equalsIgnoreCase(partOfSpeech)) {
                filtered.add(def);
            }
        }
        return filtered;
    }
    
    /**
     * Get all unique parts of speech for this word
     * @return List of parts of speech
     */
    public List<String> getPartsOfSpeech() {
        List<String> pos = new ArrayList<>();
        for (Definition def : definitions) {
            if (!pos.contains(def.getPartOfSpeech())) {
                pos.add(def.getPartOfSpeech());
            }
        }
        return pos;
    }
    
    @Override
    public String toString() {
        return "Word{" +
                "id=" + id +
                ", word='" + word + '\'' +
                ", pronunciation='" + pronunciation + '\'' +
                ", definitions=" + definitions.size() +
                ", synonyms=" + synonyms.size() +
                ", isFavorite=" + isFavorite +
                '}';
    }
    
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Word word1 = (Word) o;
        return word.equalsIgnoreCase(word1.word);
    }
    
    @Override
    public int hashCode() {
        return word.toLowerCase().hashCode();
    }
}