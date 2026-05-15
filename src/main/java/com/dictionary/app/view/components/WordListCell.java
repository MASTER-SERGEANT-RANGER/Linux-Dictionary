package com.dictionary.app.view.components;

import com.dictionary.app.model.Word;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/**
 * Custom ListCell for displaying words with favorite indicator
 */
public class WordListCell extends ListCell<Word> {
    
    private final HBox container;
    private final Label wordLabel;
    private final Label starLabel;
    
    public WordListCell() {
        container = new HBox(10);
        container.setAlignment(Pos.CENTER_LEFT);
        
        wordLabel = new Label();
        wordLabel.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(wordLabel, Priority.ALWAYS);
        
        // Spacer
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        
        starLabel = new Label();
        starLabel.getStyleClass().add("star-icon");
        
        container.getChildren().addAll(wordLabel, spacer, starLabel);
        container.getStyleClass().add("word-list-cell");
    }
    
    @Override
    protected void updateItem(Word word, boolean empty) {
        super.updateItem(word, empty);
        
        if (empty || word == null) {
            setText(null);
            setGraphic(null);
        } else {
            wordLabel.setText(word.getWord());
            
            // Show star if favorited
            if (word.isFavorite()) {
                starLabel.setText("★");
                starLabel.setVisible(true);
            } else {
                starLabel.setText("");
                starLabel.setVisible(false);
            }
            
            setGraphic(container);
        }
    }
}