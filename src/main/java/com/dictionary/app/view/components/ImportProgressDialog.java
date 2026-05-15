package com.dictionary.app.view.components;

import com.dictionary.app.service.BulkImportService;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

/**
 * Modal progress dialog shown during bulk import.
 *
 * How to open it from MainController:
 *
 *   ImportProgressDialog dialog = new ImportProgressDialog(primaryStage);
 *   dialog.startImport();
 */
public class ImportProgressDialog extends Stage {

    private final ProgressBar  progressBar;
    private final Label        statusLabel;
    private final Label        countLabel;
    private final Button       cancelButton;
    private       BulkImportService importer;

    public ImportProgressDialog(Stage owner) {
        initOwner(owner);
        initModality(Modality.APPLICATION_MODAL);
        initStyle(StageStyle.DECORATED);
        setTitle("Importing Dictionary...");
        setResizable(false);

        // ── Layout ──────────────────────────────────────────────────────────
        Label title = new Label("📥 Bulk Import in Progress");
        title.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");

        statusLabel = new Label("Connecting to Free Dictionary API...");
        statusLabel.setStyle("-fx-text-fill: #555;");

        progressBar = new ProgressBar(0);
        progressBar.setPrefWidth(400);
        progressBar.setPrefHeight(20);

        countLabel = new Label("0 / 0 words processed");
        countLabel.setStyle("-fx-text-fill: #777; -fx-font-size: 12px;");

        cancelButton = new Button("Cancel");
        cancelButton.setStyle(
            "-fx-background-color: #e74c3c; -fx-text-fill: white;" +
            "-fx-border-radius: 4px; -fx-background-radius: 4px;" +
            "-fx-padding: 8 20;"
        );

        VBox root = new VBox(14, title, statusLabel, progressBar, countLabel, cancelButton);
        root.setAlignment(Pos.CENTER);
        root.setPadding(new Insets(30));
        root.setStyle("-fx-background-color: white;");

        setScene(new Scene(root, 480, 220));
    }

    /**
     * Launch the import on a background thread and wire up progress updates.
     */
    public void startImport() {
        importer = new BulkImportService();

        int total = com.dictionary.app.util.WordListProvider.totalWords();

        // Background task
        Task<BulkImportService.ImportResult> task = new Task<>() {
            @Override
            protected BulkImportService.ImportResult call() {
                importer.setProgressCallback((done, t) ->
                    Platform.runLater(() -> {
                        double progress = (double) done / t;
                        progressBar.setProgress(progress);
                        countLabel.setText(done + " / " + t + " words processed");
                        statusLabel.setText(progress < 1.0
                            ? "Importing..."
                            : "✓ Import complete!");
                    })
                );
                return importer.importAll();
            }
        };

        task.setOnSucceeded(e -> {
            BulkImportService.ImportResult result = task.getValue();
            statusLabel.setText("✓ Done — imported: " + result.getImported()
                    + ", skipped: " + result.getSkipped()
                    + ", failed: " + result.getFailed());
            cancelButton.setText("Close");
            cancelButton.setStyle(
                "-fx-background-color: #27ae60; -fx-text-fill: white;" +
                "-fx-border-radius: 4px; -fx-background-radius: 4px;" +
                "-fx-padding: 8 20;"
            );
            cancelButton.setOnAction(ev -> close());
        });

        task.setOnFailed(e -> {
            statusLabel.setText("✗ Import failed: " + task.getException().getMessage());
            cancelButton.setText("Close");
            cancelButton.setOnAction(ev -> close());
        });

        cancelButton.setOnAction(e -> {
            importer.cancel();
            statusLabel.setText("Cancelling...");
            cancelButton.setDisable(true);
        });

        Thread thread = new Thread(task);
        thread.setDaemon(true);
        thread.setName("BulkImport-Thread");
        thread.start();

        show();
    }
}