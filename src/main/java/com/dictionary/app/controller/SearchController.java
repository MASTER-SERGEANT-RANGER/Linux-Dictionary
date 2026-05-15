package com.dictionary.app.controller;

import com.dictionary.app.model.Word;
import com.dictionary.app.repository.SQLiteWordRepository;

import javafx.animation.PauseTransition;
import javafx.geometry.Point2D;
import javafx.util.Duration;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.stage.Popup;

import java.util.List;
import java.util.function.Consumer;

public class SearchController {

    private final TextField searchField;
    private final ListView<Word> wordListView;
    private final SQLiteWordRepository repository;
    private Popup autocompletePopup;
    private ListView<String> suggestionList;

    public SearchController(TextField searchField, ListView<Word> wordListView,
                            com.dictionary.app.service.SearchService searchService) {
        this.searchField  = searchField;
        this.wordListView = wordListView;
        this.repository   = SQLiteWordRepository.getInstance();
        buildPopup();
    }

    private void buildPopup() {
        suggestionList = new ListView<>();
        suggestionList.setPrefWidth(300);
        suggestionList.setStyle(
            "-fx-background-color: white; -fx-border-color: #3498db;" +
            "-fx-border-width: 1.5; -fx-font-size: 13px;");

        autocompletePopup = new Popup();
        autocompletePopup.setAutoHide(true);
        autocompletePopup.getContent().add(suggestionList);

        suggestionList.setOnMouseClicked(e -> selectSuggestion());
        suggestionList.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER)  selectSuggestion();
            if (e.getCode() == KeyCode.ESCAPE) { autocompletePopup.hide(); searchField.requestFocus(); }
        });
    }

    private void selectSuggestion() {
        String s = suggestionList.getSelectionModel().getSelectedItem();
        if (s != null) {
            searchField.setText(s);
            autocompletePopup.hide();
            searchField.positionCaret(s.length());
            searchField.requestFocus();
        }
    }

    public void setupRealTimeSearch(Consumer<String> searchCallback) {
        PauseTransition debounce = new PauseTransition(Duration.millis(280));
        searchField.textProperty().addListener((obs, oldVal, val) -> {
            debounce.stop();
            debounce.setOnFinished(e -> {
                searchCallback.accept(val);
                if (val != null && val.trim().length() >= 2) showSuggestions(val.trim());
                else autocompletePopup.hide();
            });
            debounce.play();
        });

        searchField.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DOWN && autocompletePopup.isShowing()) {
                suggestionList.requestFocus();
                suggestionList.getSelectionModel().selectFirst();
            }
            if (e.getCode() == KeyCode.ESCAPE) autocompletePopup.hide();
        });
    }

    private void showSuggestions(String prefix) {
        new Thread(() -> {
            List<String> s = repository.findByPrefixLimited(prefix, 10)
                .stream().map(Word::getWord).toList();
            javafx.application.Platform.runLater(() -> {
                if (s.isEmpty()) { autocompletePopup.hide(); return; }
                suggestionList.getItems().setAll(s);
                suggestionList.setPrefHeight(Math.min(s.size() * 30 + 4, 210));
                if (!autocompletePopup.isShowing() && searchField.getScene() != null) {
                    Point2D pos = searchField.localToScreen(0, searchField.getHeight());
                    if (pos != null)
                        autocompletePopup.show(searchField.getScene().getWindow(), pos.getX(), pos.getY());
                }
            });
        }, "autocomplete").start();
    }

    public void clearSearch()  { searchField.clear(); }
    public void focusSearch()  { searchField.requestFocus(); }
    public List<String> getAutocompleteSuggestions(String q) {
        return repository.findByPrefixLimited(q, 10).stream().map(Word::getWord).toList();
    }
}
