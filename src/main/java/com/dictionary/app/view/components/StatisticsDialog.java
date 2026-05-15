package com.dictionary.app.view.components;

import com.dictionary.app.util.DatabaseConnection;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.shape.Rectangle;
import javafx.stage.Window;

import java.sql.*;
import java.util.*;

/**
 * Statistics dialog showing database and usage insights.
 */
public class StatisticsDialog extends Dialog<Void> {

    public StatisticsDialog(Window owner) {
        setTitle("Dictionary Statistics");
        setHeaderText(null);
        initOwner(owner);
        getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        getDialogPane().setPrefWidth(520);

        VBox content = new VBox(20);
        content.setPadding(new Insets(24));
        content.setStyle("-fx-background-color: white;");

        // Title
        Label title = new Label("Dictionary Statistics");
        title.setStyle("-fx-font-family: 'IBM Plex Serif', Georgia, serif;" +
                       "-fx-font-size: 22px; -fx-font-weight: bold; -fx-text-fill: #1a1814;");
        content.getChildren().add(title);

        // Load stats in background
        content.getChildren().add(new Label("Loading…"));

        getDialogPane().setContent(content);

        // Load on background thread
        new Thread(() -> {
            Stats stats = loadStats();
            javafx.application.Platform.runLater(() -> {
                content.getChildren().clear();
                content.getChildren().add(title);
                buildContent(content, stats);
            });
        }, "stats-loader").start();
    }

    private void buildContent(VBox content, Stats s) {
        // ── Summary cards ─────────────────────────────────────────
        HBox cards = new HBox(12);
        cards.setAlignment(Pos.CENTER_LEFT);
        cards.getChildren().addAll(
            statCard("Words",       format(s.totalWords),    "#0d7377"),
            statCard("Definitions", format(s.totalDefs),     "#1d6fa4"),
            statCard("Synonyms",    format(s.totalSynonyms), "#7d3c98"),
            statCard("Favourites",  format(s.totalFavs),     "#e67e22")
        );
        content.getChildren().add(cards);

        // ── Averages ──────────────────────────────────────────────
        content.getChildren().add(sectionTitle("Averages"));
        GridPane grid = new GridPane();
        grid.setHgap(40);
        grid.setVgap(8);
        addRow(grid, 0, "Definitions per word",    String.format("%.1f", s.avgDefs));
        addRow(grid, 1, "Synonyms per word",       String.format("%.1f", s.avgSynonyms));
        addRow(grid, 2, "Words with etymology",    format(s.withEtymology) + " (" +
               pct(s.withEtymology, s.totalWords) + "%)");
        addRow(grid, 3, "Words with pronunciation", format(s.withPron) + " (" +
               pct(s.withPron, s.totalWords) + "%)");
        content.getChildren().add(grid);

        // ── Part of speech breakdown ──────────────────────────────
        if (!s.posCounts.isEmpty()) {
            content.getChildren().add(sectionTitle("Part of Speech Breakdown"));
            VBox bars = new VBox(6);
            long maxCount = s.posCounts.values().stream().mapToLong(v -> v).max().orElse(1);
            s.posCounts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(8)
                .forEach(e -> bars.getChildren().add(posBar(e.getKey(), e.getValue(), maxCount)));
            content.getChildren().add(bars);
        }

        // ── Recent searches ───────────────────────────────────────
        if (!s.recentSearches.isEmpty()) {
            content.getChildren().add(sectionTitle("Recent Searches"));
            FlowPane flow = new FlowPane(8, 6);
            s.recentSearches.forEach(w -> {
                Label tag = new Label(w);
                tag.setStyle("-fx-background-color: #e0f4f4; -fx-text-fill: #0d7377;" +
                             "-fx-padding: 4 10; -fx-background-radius: 999;" +
                             "-fx-font-size: 12px;");
                flow.getChildren().add(tag);
            });
            content.getChildren().add(flow);
        }
    }

    // ── Helpers ───────────────────────────────────────────────────

    private VBox statCard(String label, String value, String color) {
        Label valLabel = new Label(value);
        valLabel.setStyle("-fx-font-size: 22px; -fx-font-weight: bold; -fx-text-fill: " + color + ";");
        Label nameLabel = new Label(label);
        nameLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #8a847c;");

        VBox card = new VBox(4, valLabel, nameLabel);
        card.setAlignment(Pos.CENTER_LEFT);
        card.setPadding(new Insets(14));
        card.setStyle("-fx-background-color: #f7f5f0; -fx-background-radius: 8;" +
                      "-fx-border-color: #e8e4dc; -fx-border-radius: 8;");
        card.setPrefWidth(110);
        return card;
    }

    private Label sectionTitle(String text) {
        Label l = new Label(text.toUpperCase());
        l.setStyle("-fx-font-size: 10px; -fx-font-weight: bold; -fx-text-fill: #8a847c;" +
                   "-fx-letter-spacing: 1px; -fx-padding: 8 0 0 0;");
        return l;
    }

    private void addRow(GridPane grid, int row, String label, String value) {
        Label l = new Label(label);
        l.setStyle("-fx-font-size: 13px; -fx-text-fill: #4a4540;");
        Label v = new Label(value);
        v.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #1a1814;");
        grid.add(l, 0, row);
        grid.add(v, 1, row);
    }

    private HBox posBar(String pos, long count, long max) {
        Label posLabel = new Label(pos);
        posLabel.setMinWidth(90);
        posLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #4a4540;");

        double pct = (double) count / max;
        StackPane bar = new StackPane();
        bar.setAlignment(Pos.CENTER_LEFT);
        Rectangle bg  = new Rectangle(200, 14);
        bg.setFill(javafx.scene.paint.Color.web("#f2efea"));
        bg.setArcWidth(7); bg.setArcHeight(7);
        Rectangle fg  = new Rectangle(Math.max(4, 200 * pct), 14);
        fg.setFill(javafx.scene.paint.Color.web(posColor(pos)));
        fg.setArcWidth(7); fg.setArcHeight(7);
        bar.getChildren().addAll(bg, fg);

        Label countLabel = new Label(format(count));
        countLabel.setMinWidth(70);
        countLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #8a847c; -fx-padding: 0 0 0 8;");

        HBox row = new HBox(10, posLabel, bar, countLabel);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private String posColor(String pos) {
        return switch (pos.toLowerCase()) {
            case "noun"      -> "#1d6fa4";
            case "verb"      -> "#c0392b";
            case "adjective" -> "#d68910";
            case "adverb"    -> "#7d3c98";
            default          -> "#8a847c";
        };
    }

    private String format(long n) {
        return String.format("%,d", n);
    }

    private long pct(long part, long total) {
        return total == 0 ? 0 : Math.round(part * 100.0 / total);
    }

    // ── DB queries ────────────────────────────────────────────────

    private Stats loadStats() {
        Stats s = new Stats();
        try {
            Connection conn = DatabaseConnection.getInstance().getConnection();

            s.totalWords    = queryLong(conn, "SELECT COUNT(*) FROM words");
            s.totalDefs     = queryLong(conn, "SELECT COUNT(*) FROM definitions");
            s.totalSynonyms = queryLong(conn, "SELECT COUNT(*) FROM synonyms");
            s.totalFavs     = queryLong(conn, "SELECT COUNT(*) FROM favorites");
            s.withEtymology = queryLong(conn, "SELECT COUNT(*) FROM words WHERE etymology IS NOT NULL AND etymology != ''");
            s.withPron      = queryLong(conn, "SELECT COUNT(*) FROM words WHERE pronunciation IS NOT NULL AND pronunciation != ''");
            s.avgDefs       = s.totalWords > 0 ? (double) s.totalDefs / s.totalWords : 0;
            s.avgSynonyms   = s.totalWords > 0 ? (double) s.totalSynonyms / s.totalWords : 0;

            // POS breakdown
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery(
                     "SELECT part_of_speech, COUNT(*) as cnt FROM definitions " +
                     "GROUP BY part_of_speech ORDER BY cnt DESC LIMIT 10")) {
                while (rs.next())
                    s.posCounts.put(rs.getString(1), rs.getLong(2));
            }

            // Recent searches
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery(
                     "SELECT DISTINCT w.word FROM words w " +
                     "JOIN search_history sh ON w.id = sh.word_id " +
                     "ORDER BY sh.searched_at DESC LIMIT 20")) {
                while (rs.next()) s.recentSearches.add(rs.getString(1));
            }

        } catch (SQLException e) {
            System.err.println("Stats error: " + e.getMessage());
        }
        return s;
    }

    private long queryLong(Connection conn, String sql) throws SQLException {
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getLong(1) : 0;
        }
    }

    private static class Stats {
        long totalWords, totalDefs, totalSynonyms, totalFavs, withEtymology, withPron;
        double avgDefs, avgSynonyms;
        Map<String, Long>  posCounts     = new LinkedHashMap<>();
        List<String>       recentSearches = new ArrayList<>();
    }

    public static void show(Window owner) {
        new StatisticsDialog(owner).showAndWait();
    }
}
