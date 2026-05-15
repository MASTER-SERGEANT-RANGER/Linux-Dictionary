package com.dictionary.app;

import javafx.animation.*;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

public class SplashScreen extends Stage {

    private final ProgressBar progressBar;
    private final Label statusLabel;

    public SplashScreen() {
        initStyle(StageStyle.TRANSPARENT);
        setAlwaysOnTop(true);

        Label icon = new Label("📖");
        icon.setStyle("-fx-font-size: 44px;");

        Label title = new Label("Dictionary");
        title.setStyle(
            "-fx-font-family: 'IBM Plex Serif', Georgia, serif;" +
            "-fx-font-size: 28px; -fx-font-weight: bold; -fx-text-fill: #1a1814;");

        Label subtitle = new Label("MASTER SERGEANT EDITION");
        subtitle.setStyle("-fx-font-size: 11px; -fx-text-fill: #b0aa9f; -fx-letter-spacing: 2px;");

        progressBar = new ProgressBar(0);
        progressBar.setPrefWidth(200);
        progressBar.setPrefHeight(3);
        progressBar.setStyle("-fx-accent: #0d7377; -fx-background-color: #e8e4dc;" +
            "-fx-background-radius: 3; -fx-pref-height: 3;");

        statusLabel = new Label("Starting…");
        statusLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #b0aa9f;");

        VBox root = new VBox(12, icon, title, subtitle, progressBar, statusLabel);
        root.setAlignment(Pos.CENTER);
        root.setPadding(new Insets(38, 48, 38, 48));
        root.setStyle(
            "-fx-background-color: #faf8f5;" +
            "-fx-background-radius: 16;" +
            "-fx-border-color: #ddd8ce; -fx-border-width: 1; -fx-border-radius: 16;" +
            "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.18), 28, 0, 0, 8);");

        Scene scene = new Scene(root, 300, 260);
        scene.setFill(Color.TRANSPARENT);
        setScene(scene);
        setWidth(300); setHeight(260);
        centerOnScreen();

        root.setOpacity(0);
        FadeTransition fi = new FadeTransition(Duration.millis(220), root);
        fi.setToValue(1);
        setOnShown(e -> fi.play());
    }

    public void setProgress(double progress, String status) {
        Platform.runLater(() -> {
            progressBar.setProgress(progress);
            statusLabel.setText(status);
        });
    }

    public void dismiss(Runnable onDone) {
        Platform.runLater(() -> {
            FadeTransition fade = new FadeTransition(Duration.millis(280), getScene().getRoot());
            fade.setToValue(0);
            fade.setOnFinished(e -> { close(); if (onDone != null) onDone.run(); });
            fade.play();
        });
    }
}
