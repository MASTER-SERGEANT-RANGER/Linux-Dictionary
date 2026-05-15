package com.dictionary.app.controller;

import com.dictionary.app.model.Definition;
import com.dictionary.app.model.Word;
import com.dictionary.app.repository.SQLiteWordRepository;
import com.dictionary.app.service.BulkImportService;
import com.dictionary.app.view.components.DefinitionCard;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Point2D;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;
import javafx.stage.Popup;
import javafx.util.Duration;

import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Controls the definition display panel.
 *
 * New vs previous version:
 *   - Synonym tags are Hyperlinks that navigate to the clicked word.
 *   - Hovering a synonym for 500 ms shows a small definition-preview popup.
 *   - Moving the mouse away cancels the timer and hides the popup.
 */
public class DefinitionController {

    private final VBox     definitionContent;
    private final VBox     welcomePane;
    private final Label    wordLabel;
    private final Label    pronunciationLabel;
    private final VBox     definitionsContainer;
    private final VBox     synonymsSection;
    private final FlowPane synonymsPane;
    private final VBox     etymologySection;
    private final Label    etymologyLabel;
    private final Button   btnFavorite;

    private final SQLiteWordRepository repository;
    private final BulkImportService    bulkImporter;

    /** Called when user clicks a synonym link. */
    private Consumer<String> onWordRequested;

    // ── Synonym hover tooltip state ───────────────────────────────
    private final Popup           tooltipPopup  = new Popup();
    private final Label           ttWord        = new Label();
    private final Label           ttPos         = new Label();
    private final Label           ttDef         = new Label();
    private       PauseTransition hoverTimer;

    public DefinitionController(
            VBox definitionContent, VBox welcomePane,
            Label wordLabel, Label pronunciationLabel,
            VBox definitionsContainer,
            VBox synonymsSection, FlowPane synonymsPane,
            VBox etymologySection, Label etymologyLabel,
            Button btnFavorite) {

        this.definitionContent   = definitionContent;
        this.welcomePane         = welcomePane;
        this.wordLabel           = wordLabel;
        this.pronunciationLabel  = pronunciationLabel;
        this.definitionsContainer = definitionsContainer;
        this.synonymsSection     = synonymsSection;
        this.synonymsPane        = synonymsPane;
        this.etymologySection    = etymologySection;
        this.etymologyLabel      = etymologyLabel;
        this.btnFavorite         = btnFavorite;
        this.repository          = SQLiteWordRepository.getInstance();
        this.bulkImporter        = new BulkImportService();

        buildTooltipPopup();
    }

    public void setOnWordRequested(Consumer<String> callback) {
        this.onWordRequested = callback;
    }

    // ── Tooltip popup construction ────────────────────────────────

    private void buildTooltipPopup() {
        tooltipPopup.setAutoHide(true);
        tooltipPopup.setAutoFix(true);

        ttWord.setStyle(
            "-fx-font-family: 'IBM Plex Serif', Georgia, serif;" +
            "-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #1a1814;");

        ttPos.setStyle(
            "-fx-font-size: 10px; -fx-font-weight: bold; -fx-text-fill: white;" +
            "-fx-padding: 2 7; -fx-background-radius: 999; -fx-background-color: #0d7377;");

        ttDef.setStyle(
            "-fx-font-size: 12px; -fx-text-fill: #4a4540;" +
            "-fx-wrap-text: true; -fx-max-width: 260px;");
        ttDef.setMaxWidth(260);
        ttDef.setWrapText(true);

        HBox header = new HBox(8, ttWord, ttPos);
        header.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        VBox box = new VBox(6, header, ttDef);
        box.setStyle(
            "-fx-background-color: white;" +
            "-fx-border-color: #ddd8ce; -fx-border-width: 1;" +
            "-fx-background-radius: 8; -fx-border-radius: 8;" +
            "-fx-padding: 12 14;" +
            "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.14), 12, 0, 0, 4);");
        box.setMaxWidth(280);

        tooltipPopup.getContent().add(box);
    }

    // ── Main display ──────────────────────────────────────────────

    public void displayWord(Word word) {
        if (word == null) { showWelcome(); return; }

        welcomePane.setVisible(false);
        welcomePane.setManaged(false);
        definitionContent.setVisible(true);
        definitionContent.setManaged(true);

        wordLabel.setText(word.getWord());

        if (word.getPronunciation() != null && !word.getPronunciation().isBlank()) {
            pronunciationLabel.setText(word.getPronunciation());
            pronunciationLabel.setVisible(true);
            pronunciationLabel.setManaged(true);
        } else {
            pronunciationLabel.setVisible(false);
            pronunciationLabel.setManaged(false);
        }

        btnFavorite.setText(word.isFavorite() ? "★ Unfavorite" : "⭐ Favorite");

        // Definitions grouped by part of speech, preserving insertion order
        definitionsContainer.getChildren().clear();
        Map<String, List<Definition>> grouped = word.getDefinitions().stream()
            .collect(Collectors.groupingBy(Definition::getPartOfSpeech,
                     LinkedHashMap::new, Collectors.toList()));

        grouped.forEach((pos, defs) -> {
            Label badge = new Label(pos.toUpperCase());
            badge.getStyleClass().addAll("pos-badge", "pos-" + pos.toLowerCase());

            VBox list = new VBox(8);
            list.getStyleClass().add("definition-list");
            for (int i = 0; i < defs.size(); i++)
                list.getChildren().add(new DefinitionCard(defs.get(i), i + 1));

            definitionsContainer.getChildren().addAll(badge, list);
        });

        displaySynonyms(word.getSynonyms());
        displayEtymology(word.getEtymology());
    }

    // ── Synonyms ──────────────────────────────────────────────────

    private void displaySynonyms(List<String> synonyms) {
        if (synonyms == null || synonyms.isEmpty()) {
            synonymsSection.setVisible(false);
            synonymsSection.setManaged(false);
            return;
        }

        synonymsPane.getChildren().clear();

        for (String syn : synonyms) {
            Hyperlink link = new Hyperlink(syn);
            link.getStyleClass().add("synonym-link");

            // Click → navigate
            link.setOnAction(e -> handleSynonymClick(syn));

            // Hover → show definition tooltip after 500 ms
            link.setOnMouseEntered(e -> {
                cancelHoverTimer();
                hoverTimer = new PauseTransition(Duration.millis(500));
                hoverTimer.setOnFinished(ev -> showSynonymTooltip(syn, link));
                hoverTimer.play();
            });
            link.setOnMouseExited(e -> {
                cancelHoverTimer();
                tooltipPopup.hide();
            });

            synonymsPane.getChildren().add(link);
        }

        synonymsSection.setVisible(true);
        synonymsSection.setManaged(true);
    }

    private void cancelHoverTimer() {
        if (hoverTimer != null) {
            hoverTimer.stop();
            hoverTimer = null;
        }
    }

    /**
     * Fetch the synonym's definition on a background thread then
     * display the tooltip popup near the hovered link.
     */
    private void showSynonymTooltip(String syn, Hyperlink link) {
        new Thread(() -> {
            Optional<Word> found = repository.findByWord(syn);
            Platform.runLater(() -> {
                if (!found.isPresent()) return;
                Word w = found.get();
                if (w.getDefinitions().isEmpty()) return;

                Definition first = w.getDefinitions().get(0);
                String pos  = first.getPartOfSpeech();
                String def  = first.getDefinition();
                if (def.length() > 120) def = def.substring(0, 117) + "…";

                ttWord.setText(w.getWord());
                ttPos.setText(pos.toUpperCase());
                ttDef.setText(def);

                // Position below the hovered link
                Point2D screen = link.localToScreen(0, link.getHeight() + 4);
                if (screen != null) {
                    tooltipPopup.show(link, screen.getX(), screen.getY());
                }
            });
        }, "synonym-tooltip").start();
    }

    private void handleSynonymClick(String syn) {
        tooltipPopup.hide();
        cancelHoverTimer();
        if (onWordRequested != null) {
            onWordRequested.accept(syn);
            return;
        }
        // Fallback: display directly
        new Thread(() -> {
            Optional<Word> found = repository.findByWord(syn);
            if (found.isEmpty()) found = bulkImporter.importSingleWord(syn);
            final Optional<Word> result = found;
            Platform.runLater(() -> result.ifPresent(this::displayWord));
        }, "synonym-lookup").start();
    }

    // ── Etymology ─────────────────────────────────────────────────

    private void displayEtymology(String etymology) {
        if (etymology != null && !etymology.isBlank()) {
            etymologyLabel.setText(etymology);
            etymologySection.setVisible(true);
            etymologySection.setManaged(true);
        } else {
            etymologySection.setVisible(false);
            etymologySection.setManaged(false);
        }
    }

    public void showWelcome() {
        welcomePane.setVisible(true);
        welcomePane.setManaged(true);
        definitionContent.setVisible(false);
        definitionContent.setManaged(false);
    }

    // ── Clipboard ─────────────────────────────────────────────────

    public void copyToClipboard(Word word) {
        if (word == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append(word.getWord());
        if (word.getPronunciation() != null && !word.getPronunciation().isBlank())
            sb.append("  ").append(word.getPronunciation());
        sb.append("\n\n");

        Map<String, List<Definition>> grouped = word.getDefinitions().stream()
            .collect(Collectors.groupingBy(Definition::getPartOfSpeech,
                     LinkedHashMap::new, Collectors.toList()));
        grouped.forEach((pos, defs) -> {
            sb.append(pos.toUpperCase()).append("\n");
            for (int i = 0; i < defs.size(); i++) {
                Definition d = defs.get(i);
                sb.append(i + 1).append(". ").append(d.getDefinition());
                if (d.hasExample()) sb.append("\n   → ").append(d.getExample());
                sb.append("\n");
            }
            sb.append("\n");
        });
        if (!word.getSynonyms().isEmpty())
            sb.append("Synonyms: ").append(String.join(", ", word.getSynonyms())).append("\n");
        if (word.getEtymology() != null && !word.getEtymology().isBlank())
            sb.append("\nEtymology: ").append(word.getEtymology());

        ClipboardContent cc = new ClipboardContent();
        cc.putString(sb.toString());
        Clipboard.getSystemClipboard().setContent(cc);
    }
}
