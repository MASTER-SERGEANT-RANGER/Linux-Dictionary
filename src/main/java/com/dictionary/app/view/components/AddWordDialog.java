package com.dictionary.app.view.components;

import com.dictionary.app.model.Definition;
import com.dictionary.app.model.Word;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Modal dialog for adding a new word to the dictionary.
 *
 * Supports:
 *   - Word text + IPA pronunciation + etymology
 *   - Multiple definition entries (each with its own POS + text + example)
 *   - Add / remove definition rows dynamically
 *   - Synonyms (comma-separated)
 *   - Full validation before accepting
 */
public class AddWordDialog extends Dialog<Word> {

    private final TextField wordField;
    private final TextField ipaField;
    private final TextArea  etymologyField;
    private final TextField synonymsField;
    private final VBox      defsContainer;
    private final List<DefinitionRow> defRows = new ArrayList<>();

    private static final String[] POS_OPTIONS = {
        "noun", "verb", "adjective", "adverb", "pronoun",
        "preposition", "conjunction", "interjection", "abbreviation", "phrase"
    };

    public AddWordDialog() {
        setTitle("Add New Word");
        setHeaderText(null);
        getDialogPane().getStyleClass().add("add-word-dialog");
        getDialogPane().setPrefWidth(560);

        // ── Fields ──────────────────────────────────────────────
        wordField = styledField("e.g. ephemeral");
        ipaField  = styledField("e.g. /ɪˈfem(ə)r(ə)l/");
        etymologyField = new TextArea();
        etymologyField.setPromptText("e.g. From Greek ephēmeros 'lasting only a day'");
        etymologyField.setPrefRowCount(2);
        etymologyField.setWrapText(true);
        etymologyField.setStyle(fieldStyle());

        synonymsField = styledField("e.g. transient, fleeting, temporary  (comma-separated)");

        // ── Definition rows ──────────────────────────────────────
        defsContainer = new VBox(10);
        addDefinitionRow();   // start with one row

        Button addDefBtn = new Button("＋ Add another definition");
        addDefBtn.setStyle(
            "-fx-background-color: transparent; -fx-text-fill: #0d7377;" +
            "-fx-border-color: #0d7377; -fx-border-radius: 4px;" +
            "-fx-background-radius: 4px; -fx-padding: 5 12; -fx-cursor: hand;");
        addDefBtn.setOnAction(e -> addDefinitionRow());

        // ── Layout ───────────────────────────────────────────────
        VBox content = new VBox(16);
        content.setPadding(new Insets(24, 24, 8, 24));

        content.getChildren().addAll(
            section("Word *",         wordField),
            section("Pronunciation",  ipaField),
            section("Etymology",      etymologyField),
            section("Synonyms",       synonymsField),
            sectionLabel("Definitions *"),
            defsContainer,
            addDefBtn
        );

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: white; -fx-border-width: 0;");
        scroll.setPrefHeight(520);

        getDialogPane().setContent(scroll);

        // ── Buttons ──────────────────────────────────────────────
        ButtonType saveBtn   = new ButtonType("Save Word", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelBtn = ButtonType.CANCEL;
        getDialogPane().getButtonTypes().addAll(saveBtn, cancelBtn);

        // Style save button
        Button saveButton = (Button) getDialogPane().lookupButton(saveBtn);
        saveButton.setStyle(
            "-fx-background-color: #0d7377; -fx-text-fill: white;" +
            "-fx-font-weight: bold; -fx-background-radius: 6px; -fx-padding: 8 20;");

        // ── Result converter ─────────────────────────────────────
        setResultConverter(btn -> {
            if (btn != saveBtn) return null;
            return buildWord();
        });

        // ── Validation on save click ──────────────────────────────
        saveButton.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            String error = validate();
            if (error != null) {
                event.consume();
                wordField.setStyle(fieldStyle() +
                    "-fx-border-color: #c0392b;");
                showValidationError(error);
            }
        });
    }

    // ── Definition row ────────────────────────────────────────────

    private void addDefinitionRow() {
        DefinitionRow row = new DefinitionRow(defRows.size() + 1);
        defRows.add(row);
        defsContainer.getChildren().add(row);

        row.removeBtn.setOnAction(e -> {
            if (defRows.size() > 1) {
                defRows.remove(row);
                defsContainer.getChildren().remove(row);
                renumberRows();
            }
        });
    }

    private void renumberRows() {
        for (int i = 0; i < defRows.size(); i++)
            defRows.get(i).setNumber(i + 1);
    }

    // ── Build & validate ──────────────────────────────────────────

    private String validate() {
        if (wordField.getText().trim().isEmpty())
            return "Word cannot be empty.";
        if (defRows.stream().allMatch(r -> r.defText.getText().trim().isEmpty()))
            return "At least one definition is required.";
        return null;
    }

    private Word buildWord() {
        Word word = new Word(
            wordField.getText().trim(),
            ipaField.getText().trim(),
            etymologyField.getText().trim()
        );

        for (DefinitionRow row : defRows) {
            String pos  = row.posBox.getValue();
            String text = row.defText.getText().trim();
            String ex   = row.exampleField.getText().trim();
            if (!text.isEmpty())
                word.addDefinition(new Definition(pos, text, ex.isEmpty() ? null : ex));
        }

        String synsRaw = synonymsField.getText().trim();
        if (!synsRaw.isEmpty()) {
            Arrays.stream(synsRaw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .forEach(word::addSynonym);
        }

        return word;
    }

    // ── Helpers ───────────────────────────────────────────────────

    private VBox section(String label, javafx.scene.Node field) {
        VBox box = new VBox(5);
        box.getChildren().addAll(sectionLabel(label), field);
        return box;
    }

    private Label sectionLabel(String text) {
        Label l = new Label(text);
        l.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #8a847c;");
        return l;
    }

    private TextField styledField(String prompt) {
        TextField tf = new TextField();
        tf.setPromptText(prompt);
        tf.setStyle(fieldStyle());
        return tf;
    }

    private String fieldStyle() {
        return "-fx-background-color: #f7f5f0; -fx-border-color: #ddd8ce;" +
               "-fx-border-radius: 6px; -fx-background-radius: 6px;" +
               "-fx-padding: 8 12; -fx-font-size: 13px;";
    }

    private void showValidationError(String msg) {
        Alert a = new Alert(Alert.AlertType.WARNING);
        a.setTitle("Validation");
        a.setHeaderText(null);
        a.setContentText(msg);
        a.initOwner(getOwner());
        a.showAndWait();
    }

    // ── Inner class: one definition row ──────────────────────────

    private class DefinitionRow extends VBox {
        final ComboBox<String> posBox;
        final TextArea defText;
        final TextField exampleField;
        final Button removeBtn;
        final Label numLabel;

        DefinitionRow(int number) {
            setStyle("-fx-background-color: #f7f5f0; -fx-padding: 12;" +
                     "-fx-background-radius: 8; -fx-border-color: #e8e4dc;" +
                     "-fx-border-radius: 8; -fx-spacing: 8;");

            numLabel = new Label("Definition " + number);
            numLabel.setStyle("-fx-font-weight: bold; -fx-font-size: 12px; -fx-text-fill: #4a4540;");

            removeBtn = new Button("✕");
            removeBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: #b0aa9f;" +
                               "-fx-cursor: hand; -fx-padding: 0 4;");

            HBox header = new HBox();
            header.getChildren().addAll(numLabel);
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            header.getChildren().addAll(spacer, removeBtn);
            header.setAlignment(Pos.CENTER_LEFT);

            posBox = new ComboBox<>();
            posBox.getItems().addAll(POS_OPTIONS);
            posBox.setValue("noun");
            posBox.setStyle("-fx-background-color: white; -fx-border-color: #ddd8ce;" +
                            "-fx-border-radius: 4px; -fx-pref-width: 150px;");

            defText = new TextArea();
            defText.setPromptText("Definition text *");
            defText.setPrefRowCount(2);
            defText.setWrapText(true);
            defText.setStyle("-fx-background-color: white; -fx-border-color: #ddd8ce;" +
                             "-fx-border-radius: 4px; -fx-padding: 6 8; -fx-font-size: 13px;");

            exampleField = new TextField();
            exampleField.setPromptText("Example sentence (optional)");
            exampleField.setStyle("-fx-background-color: white; -fx-border-color: #ddd8ce;" +
                                  "-fx-border-radius: 4px; -fx-padding: 6 8; -fx-font-size: 13px;");

            Label posLabel = new Label("Part of speech");
            posLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #8a847c;");
            Label defLabel = new Label("Definition *");
            defLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #8a847c;");
            Label exLabel  = new Label("Example");
            exLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #8a847c;");

            getChildren().addAll(header, posLabel, posBox, defLabel, defText, exLabel, exampleField);
        }

        void setNumber(int n) { numLabel.setText("Definition " + n); }
    }

    // ── Static factory ────────────────────────────────────────────

    /**
     * Show the dialog and return the entered word, or empty if cancelled.
     */
    public static Optional<Word> show(javafx.stage.Window owner) {
        AddWordDialog dlg = new AddWordDialog();
        dlg.initOwner(owner);
        return dlg.showAndWait();
    }
}
