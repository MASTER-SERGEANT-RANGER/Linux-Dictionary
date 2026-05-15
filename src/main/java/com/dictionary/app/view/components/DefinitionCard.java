package com.dictionary.app.view.components;

import com.dictionary.app.model.Definition;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

/**
 * Custom component for displaying a single definition
 */
public class DefinitionCard extends VBox {
    
    public DefinitionCard(Definition definition, int number) {
        this.getStyleClass().add("definition-item");
        this.setSpacing(5);
        
        // Definition number and text
        HBox defBox = new HBox(8);
        
        Label numberLabel = new Label(number + ".");
        numberLabel.getStyleClass().add("definition-number");
        
        Label defText = new Label(definition.getDefinition());
        defText.getStyleClass().add("definition-text");
        defText.setWrapText(true);
        
        defBox.getChildren().addAll(numberLabel, defText);
        this.getChildren().add(defBox);
        
        // Example sentence (if available)
        if (definition.hasExample()) {
            Label exampleLabel = new Label("→ " + definition.getExample());
            exampleLabel.getStyleClass().add("example-sentence");
            exampleLabel.setWrapText(true);
            this.getChildren().add(exampleLabel);
        }
    }
}