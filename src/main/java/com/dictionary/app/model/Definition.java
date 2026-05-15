package com.dictionary.app.model;

/**
 * Represents a definition for a word.
 * Each word can have multiple definitions with different parts of speech.
 */
public class Definition {
    
    private Integer id;
    private Integer wordId;
    private String partOfSpeech;  // noun, verb, adjective, etc.
    private String definition;
    private String example;
    
    /**
     * Default constructor
     */
    public Definition() {
    }
    
    /**
     * Constructor with essential fields
     */
    public Definition(String partOfSpeech, String definition, String example) {
        this.partOfSpeech = partOfSpeech;
        this.definition = definition;
        this.example = example;
    }
    
    /**
     * Full constructor
     */
    public Definition(Integer id, Integer wordId, String partOfSpeech, String definition, String example) {
        this.id = id;
        this.wordId = wordId;
        this.partOfSpeech = partOfSpeech;
        this.definition = definition;
        this.example = example;
    }
    
    // Getters and Setters
    
    public Integer getId() {
        return id;
    }
    
    public void setId(Integer id) {
        this.id = id;
    }
    
    public Integer getWordId() {
        return wordId;
    }
    
    public void setWordId(Integer wordId) {
        this.wordId = wordId;
    }
    
    public String getPartOfSpeech() {
        return partOfSpeech;
    }
    
    public void setPartOfSpeech(String partOfSpeech) {
        this.partOfSpeech = partOfSpeech;
    }
    
    public String getDefinition() {
        return definition;
    }
    
    public void setDefinition(String definition) {
        this.definition = definition;
    }
    
    public String getExample() {
        return example;
    }
    
    public void setExample(String example) {
        this.example = example;
    }
    
    /**
     * Check if this definition has an example
     * @return true if example exists and is not empty
     */
    public boolean hasExample() {
        return example != null && !example.trim().isEmpty();
    }
    
    /**
     * Get color code for the part of speech (for UI styling)
     * @return hex color code
     */
    public String getPartOfSpeechColor() {
        switch (partOfSpeech.toLowerCase()) {
            case "noun":
                return "#3498db";  // Blue
            case "verb":
                return "#e74c3c";  // Red
            case "adjective":
                return "#f39c12";  // Orange
            case "adverb":
                return "#9b59b6";  // Purple
            case "pronoun":
                return "#1abc9c";  // Teal
            case "preposition":
                return "#34495e";  // Dark gray
            case "conjunction":
                return "#16a085";  // Green
            case "interjection":
                return "#e67e22";  // Dark orange
            default:
                return "#95a5a6";  // Gray
        }
    }
    
    @Override
    public String toString() {
        return "Definition{" +
                "id=" + id +
                ", partOfSpeech='" + partOfSpeech + '\'' +
                ", definition='" + definition + '\'' +
                ", hasExample=" + hasExample() +
                '}';
    }
}