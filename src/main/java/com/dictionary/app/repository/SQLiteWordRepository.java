package com.dictionary.app.repository;

import com.dictionary.app.model.Definition;
import com.dictionary.app.model.Word;
import com.dictionary.app.model.WordRepository;
import com.dictionary.app.util.DatabaseConnection;

import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * SQLite implementation of WordRepository.
 * Handles all database operations for words, definitions, synonyms, favorites, and search history.
 */
public class SQLiteWordRepository implements WordRepository {

    // ── Singleton ────────────────────────────────────────────────────────────
    private static SQLiteWordRepository INSTANCE;

    public static synchronized SQLiteWordRepository getInstance() {
        if (INSTANCE == null) INSTANCE = new SQLiteWordRepository();
        return INSTANCE;
    }

    // ── Constructor ──────────────────────────────────────────────────────────

    
    private final DatabaseConnection dbConnection;
    
    public SQLiteWordRepository() {
        this.dbConnection = DatabaseConnection.getInstance();
    }
    
    @Override
    public Optional<Word> findByWord(String word) {
        String sql = "SELECT * FROM words WHERE word = ? COLLATE NOCASE";
        
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setString(1, word);
            ResultSet rs = pstmt.executeQuery();
            
            if (rs.next()) {
                Word w = mapResultSetToWord(rs);
                loadWordDetails(w);
                return Optional.of(w);
            }
            
        } catch (SQLException e) {
            System.err.println("Error finding word: " + word);
            e.printStackTrace();
        }
        
        return Optional.empty();
    }
    
    @Override
    public Optional<Word> findById(Integer id) {
        String sql = "SELECT * FROM words WHERE id = ?";
        
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setInt(1, id);
            ResultSet rs = pstmt.executeQuery();
            
            if (rs.next()) {
                Word w = mapResultSetToWord(rs);
                loadWordDetails(w);
                return Optional.of(w);
            }
            
        } catch (SQLException e) {
            System.err.println("Error finding word by ID: " + id);
            e.printStackTrace();
        }
        
        return Optional.empty();
    }
    
    @Override
    public List<Word> findAll() {
        List<Word> words = new ArrayList<>();
        String sql = "SELECT * FROM words ORDER BY word COLLATE NOCASE ASC";
        
        try (Connection conn = dbConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            
            while (rs.next()) {
                Word word = mapResultSetToWord(rs);
                // Don't load full details for all words (performance optimization)
                words.add(word);
            }
            
        } catch (SQLException e) {
            System.err.println("Error fetching all words");
            e.printStackTrace();
        }
        
        return words;
    }
    
    @Override
    public List<Word> findByPrefix(String prefix) {
        List<Word> words = new ArrayList<>();
        String sql = "SELECT * FROM words WHERE word LIKE ? COLLATE NOCASE ORDER BY word COLLATE NOCASE ASC";
        
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setString(1, prefix + "%");
            ResultSet rs = pstmt.executeQuery();
            
            while (rs.next()) {
                Word word = mapResultSetToWord(rs);
                words.add(word);
            }
            
        } catch (SQLException e) {
            System.err.println("Error searching by prefix: " + prefix);
            e.printStackTrace();
        }
        
        return words;
    }
    
    @Override
    public List<Word> search(String substring) {
        List<Word> words = new ArrayList<>();
        String sql = "SELECT * FROM words WHERE word LIKE ? COLLATE NOCASE ORDER BY word COLLATE NOCASE ASC";
        
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setString(1, "%" + substring + "%");
            ResultSet rs = pstmt.executeQuery();
            
            while (rs.next()) {
                Word word = mapResultSetToWord(rs);
                words.add(word);
            }
            
        } catch (SQLException e) {
            System.err.println("Error searching: " + substring);
            e.printStackTrace();
        }
        
        return words;
    }
    
    @Override
    public List<Word> findFavorites() {
        List<Word> favorites = new ArrayList<>();
        String sql = "SELECT w.* FROM words w " +
                    "INNER JOIN favorites f ON w.id = f.word_id " +
                    "ORDER BY f.favorited_at DESC";
        
        try (Connection conn = dbConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            
            while (rs.next()) {
                Word word = mapResultSetToWord(rs);
                word.setFavorite(true);
                favorites.add(word);
            }
            
        } catch (SQLException e) {
            System.err.println("Error fetching favorites");
            e.printStackTrace();
        }
        
        return favorites;
    }
    
    @Override
    public List<Word> findRecentSearches(int limit) {
        List<Word> recentSearches = new ArrayList<>();
        String sql = "SELECT DISTINCT w.* FROM words w " +
                    "INNER JOIN search_history sh ON w.id = sh.word_id " +
                    "ORDER BY sh.searched_at DESC LIMIT ?";
        
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setInt(1, limit);
            ResultSet rs = pstmt.executeQuery();
            
            while (rs.next()) {
                Word word = mapResultSetToWord(rs);
                recentSearches.add(word);
            }
            
        } catch (SQLException e) {
            System.err.println("Error fetching recent searches");
            e.printStackTrace();
        }
        
        return recentSearches;
    }
    
    @Override
    public Word save(Word word) {
        if (word.getId() == null) {
            return insertWord(word);
        } else {
            return updateWord(word);
        }
    }
    
    private Word insertWord(Word word) {
        String sql = "INSERT INTO words (word, pronunciation, etymology, created_at) VALUES (?, ?, ?, ?)";
        
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            
            pstmt.setString(1, word.getWord());
            pstmt.setString(2, word.getPronunciation());
            pstmt.setString(3, word.getEtymology());
            pstmt.setString(4, LocalDateTime.now().toString());
            
            int affectedRows = pstmt.executeUpdate();
            
            if (affectedRows > 0) {
                ResultSet generatedKeys = pstmt.getGeneratedKeys();
                if (generatedKeys.next()) {
                    word.setId(generatedKeys.getInt(1));
                    
                    // Save definitions
                    saveDefinitions(word);
                    
                    // Save synonyms
                    saveSynonyms(word);
                    
                    System.out.println("✓ Word inserted: " + word.getWord());
                }
            }
            
        } catch (SQLException e) {
            System.err.println("Error inserting word: " + word.getWord());
            e.printStackTrace();
        }
        
        return word;
    }
    
    private Word updateWord(Word word) {
        String sql = "UPDATE words SET word = ?, pronunciation = ?, etymology = ? WHERE id = ?";
        
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setString(1, word.getWord());
            pstmt.setString(2, word.getPronunciation());
            pstmt.setString(3, word.getEtymology());
            pstmt.setInt(4, word.getId());
            
            pstmt.executeUpdate();
            
            // Update definitions (delete old, insert new)
            deleteDefinitions(word.getId());
            saveDefinitions(word);
            
            // Update synonyms (delete old, insert new)
            deleteSynonyms(word.getId());
            saveSynonyms(word);
            
            System.out.println("✓ Word updated: " + word.getWord());
            
        } catch (SQLException e) {
            System.err.println("Error updating word: " + word.getWord());
            e.printStackTrace();
        }
        
        return word;
    }
    
    @Override
    public boolean delete(Integer id) {
        String sql = "DELETE FROM words WHERE id = ?";
        
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setInt(1, id);
            int affectedRows = pstmt.executeUpdate();
            
            if (affectedRows > 0) {
                System.out.println("✓ Word deleted (ID: " + id + ")");
                return true;
            }
            
        } catch (SQLException e) {
            System.err.println("Error deleting word (ID: " + id + ")");
            e.printStackTrace();
        }
        
        return false;
    }
    
    @Override
    public boolean addToFavorites(Integer wordId) {
        String sql = "INSERT OR IGNORE INTO favorites (word_id, favorited_at) VALUES (?, ?)";
        
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setInt(1, wordId);
            pstmt.setString(2, LocalDateTime.now().toString());
            
            int affectedRows = pstmt.executeUpdate();
            return affectedRows > 0;
            
        } catch (SQLException e) {
            System.err.println("Error adding to favorites (ID: " + wordId + ")");
            e.printStackTrace();
        }
        
        return false;
    }
    
    @Override
    public boolean removeFromFavorites(Integer wordId) {
        String sql = "DELETE FROM favorites WHERE word_id = ?";
        
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setInt(1, wordId);
            int affectedRows = pstmt.executeUpdate();
            return affectedRows > 0;
            
        } catch (SQLException e) {
            System.err.println("Error removing from favorites (ID: " + wordId + ")");
            e.printStackTrace();
        }
        
        return false;
    }
    
    @Override
    public boolean isFavorite(Integer wordId) {
        String sql = "SELECT COUNT(*) FROM favorites WHERE word_id = ?";
        
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setInt(1, wordId);
            ResultSet rs = pstmt.executeQuery();
            
            if (rs.next()) {
                return rs.getInt(1) > 0;
            }
            
        } catch (SQLException e) {
            System.err.println("Error checking favorite status (ID: " + wordId + ")");
            e.printStackTrace();
        }
        
        return false;
    }
    
    @Override
    public void addToSearchHistory(Integer wordId) {
        String sql = "INSERT INTO search_history (word_id, searched_at) VALUES (?, ?)";
        
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setInt(1, wordId);
            pstmt.setString(2, LocalDateTime.now().toString());
            
            pstmt.executeUpdate();
            
        } catch (SQLException e) {
            System.err.println("Error adding to search history (ID: " + wordId + ")");
            e.printStackTrace();
        }
    }
    
    @Override
    public int count() {
        String sql = "SELECT COUNT(*) FROM words";
        
        try (Connection conn = dbConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            
            if (rs.next()) {
                return rs.getInt(1);
            }
            
        } catch (SQLException e) {
            System.err.println("Error counting words");
            e.printStackTrace();
        }
        
        return 0;
    }
    
    @Override
    public boolean exists(String word) {
        return findByWord(word).isPresent();
    }
    
    // ========== HELPER METHODS ==========
    
    /**
     * Map a ResultSet row to a Word object
     */
    private Word mapResultSetToWord(ResultSet rs) throws SQLException {
        Word word = new Word();
        word.setId(rs.getInt("id"));
        word.setWord(rs.getString("word"));
        word.setPronunciation(rs.getString("pronunciation"));
        word.setEtymology(rs.getString("etymology"));
        
        String createdAtStr = rs.getString("created_at");
        if (createdAtStr != null) {
            word.setCreatedAt(LocalDateTime.parse(createdAtStr));
        }
        
        return word;
    }
    
    /**
     * Load all details for a word (definitions, synonyms, favorite status)
     */
    private void loadWordDetails(Word word) {
        loadDefinitions(word);
        loadSynonyms(word);
        word.setFavorite(isFavorite(word.getId()));
    }
    
    /**
     * Load definitions for a word
     */
    private void loadDefinitions(Word word) {
        String sql = "SELECT * FROM definitions WHERE word_id = ? ORDER BY id ASC";
        
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setInt(1, word.getId());
            ResultSet rs = pstmt.executeQuery();
            
            while (rs.next()) {
                Definition def = new Definition();
                def.setId(rs.getInt("id"));
                def.setWordId(rs.getInt("word_id"));
                def.setPartOfSpeech(rs.getString("part_of_speech"));
                def.setDefinition(rs.getString("definition"));
                def.setExample(rs.getString("example"));
                
                word.addDefinition(def);
            }
            
        } catch (SQLException e) {
            System.err.println("Error loading definitions for word: " + word.getWord());
            e.printStackTrace();
        }
    }
    
    /**
     * Load synonyms for a word
     */
    private void loadSynonyms(Word word) {
        String sql = "SELECT synonym FROM synonyms WHERE word_id = ?";
        
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setInt(1, word.getId());
            ResultSet rs = pstmt.executeQuery();
            
            while (rs.next()) {
                word.addSynonym(rs.getString("synonym"));
            }
            
        } catch (SQLException e) {
            System.err.println("Error loading synonyms for word: " + word.getWord());
            e.printStackTrace();
        }
    }
    
    /**
     * Save definitions for a word
     */
    private void saveDefinitions(Word word) {
        String sql = "INSERT INTO definitions (word_id, part_of_speech, definition, example) VALUES (?, ?, ?, ?)";
        
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            for (Definition def : word.getDefinitions()) {
                pstmt.setInt(1, word.getId());
                pstmt.setString(2, def.getPartOfSpeech());
                pstmt.setString(3, def.getDefinition());
                pstmt.setString(4, def.getExample());
                pstmt.addBatch();
            }
            
            pstmt.executeBatch();
            
        } catch (SQLException e) {
            System.err.println("Error saving definitions for word: " + word.getWord());
            e.printStackTrace();
        }
    }
    
    /**
     * Save synonyms for a word
     */
    private void saveSynonyms(Word word) {
        String sql = "INSERT INTO synonyms (word_id, synonym) VALUES (?, ?)";
        
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            for (String synonym : word.getSynonyms()) {
                pstmt.setInt(1, word.getId());
                pstmt.setString(2, synonym);
                pstmt.addBatch();
            }
            
            pstmt.executeBatch();
            
        } catch (SQLException e) {
            System.err.println("Error saving synonyms for word: " + word.getWord());
            e.printStackTrace();
        }
    }
    
    /**
     * Delete definitions for a word
     */
    private void deleteDefinitions(Integer wordId) {
        String sql = "DELETE FROM definitions WHERE word_id = ?";
        
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setInt(1, wordId);
            pstmt.executeUpdate();
            
        } catch (SQLException e) {
            System.err.println("Error deleting definitions (word ID: " + wordId + ")");
            e.printStackTrace();
        }
    }
    
    /**
     * Delete synonyms for a word
     */
    private void deleteSynonyms(Integer wordId) {
        String sql = "DELETE FROM synonyms WHERE word_id = ?";
        
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setInt(1, wordId);
            pstmt.executeUpdate();
            
        } catch (SQLException e) {
            System.err.println("Error deleting synonyms (word ID: " + wordId + ")");
            e.printStackTrace();
        }
    }





    public List<Word> findByPrefixLimited(String prefix, int limit) {
        List<Word> words = new ArrayList<>();
        // FTS5 path
        String fts = "SELECT w.* FROM words w JOIN words_fts f ON w.id = f.rowid " +
                     "WHERE words_fts MATCH ? || '*' ORDER BY rank LIMIT ?";
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement p = conn.prepareStatement(fts)) {
            p.setString(1, prefix.replace("'","''")); p.setInt(2, limit);
            ResultSet rs = p.executeQuery();
            while (rs.next()) words.add(mapResultSetToWord(rs));
            if (!words.isEmpty()) return words;
        } catch (SQLException ignored) {}
        // LIKE fallback
        String like = "SELECT * FROM words WHERE word LIKE ? COLLATE NOCASE " +
                      "ORDER BY word COLLATE NOCASE ASC LIMIT ?";
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement p = conn.prepareStatement(like)) {
            p.setString(1, prefix + "%"); p.setInt(2, limit);
            ResultSet rs = p.executeQuery();
            while (rs.next()) words.add(mapResultSetToWord(rs));
        } catch (SQLException e) { System.err.println("prefix: "+e.getMessage()); }
        return words;
    }

    public List<Word> searchLimited(String query, int limit) {
        List<Word> words = new ArrayList<>();
        String fts = "SELECT w.* FROM words w JOIN words_fts f ON w.id = f.rowid " +
                     "WHERE words_fts MATCH ? || '*' ORDER BY rank LIMIT ?";
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement p = conn.prepareStatement(fts)) {
            p.setString(1, query.replace("'","''")); p.setInt(2, limit);
            ResultSet rs = p.executeQuery();
            while (rs.next()) words.add(mapResultSetToWord(rs));
            if (!words.isEmpty()) return words;
        } catch (SQLException ignored) {}
        String like = "SELECT * FROM words WHERE word LIKE ? COLLATE NOCASE " +
                      "ORDER BY word COLLATE NOCASE ASC LIMIT ?";
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement p = conn.prepareStatement(like)) {
            p.setString(1, "%"+query+"%"); p.setInt(2, limit);
            ResultSet rs = p.executeQuery();
            while (rs.next()) words.add(mapResultSetToWord(rs));
        } catch (SQLException e) { System.err.println("search: "+e.getMessage()); }
        return words;
    }

}