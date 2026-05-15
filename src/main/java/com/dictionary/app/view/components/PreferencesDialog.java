package com.dictionary.app.view.components;

import com.dictionary.app.util.ConfigManager;
import javafx.geometry.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Window;

/**
 * Real preferences dialog — theme, font size, search debounce, splash toggle.
 */
public class PreferencesDialog extends Dialog<Void> {

    private final ConfigManager config = ConfigManager.getInstance();

    public PreferencesDialog(Window owner) {
        setTitle("Preferences");
        setHeaderText(null);
        initOwner(owner);
        getDialogPane().setPrefWidth(420);
        getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        VBox content = new VBox(20);
        content.setPadding(new Insets(24));

        // ── Theme ─────────────────────────────────────────────────────────────
        Label themeTitle = sectionLabel("APPEARANCE");
        ToggleGroup themeGroup = new ToggleGroup();
        RadioButton rLight  = radio("Light",          "light",  themeGroup);
        RadioButton rDark   = radio("Dark",           "dark",   themeGroup);
        RadioButton rSepia  = radio("Sepia",          "sepia",  themeGroup);
        RadioButton rHC     = radio("High Contrast",  "hc",     themeGroup);

        String current = config.getTheme();
        for (Toggle t : themeGroup.getToggles())
            if (t.getUserData().equals(current)) { t.setSelected(true); break; }
        if (themeGroup.getSelectedToggle() == null) rLight.setSelected(true);

        HBox themeRow = new HBox(16, rLight, rDark, rSepia, rHC);
        themeRow.setAlignment(Pos.CENTER_LEFT);

        // ── Font size ─────────────────────────────────────────────────────────
        Label fontTitle = sectionLabel("FONT SIZE");
        ToggleGroup fontGroup = new ToggleGroup();
        RadioButton fSm = radio("Small",    "font-sm", fontGroup);
        RadioButton fMd = radio("Medium",   "font-md", fontGroup);
        RadioButton fLg = radio("Large",    "font-lg", fontGroup);
        RadioButton fXl = radio("X-Large",  "font-xl", fontGroup);

        String curFont = config.getProperty("app.fontSizeClass", "font-md");
        for (Toggle t : fontGroup.getToggles())
            if (t.getUserData().equals(curFont)) { t.setSelected(true); break; }
        if (fontGroup.getSelectedToggle() == null) fMd.setSelected(true);

        HBox fontRow = new HBox(16, fSm, fMd, fLg, fXl);
        fontRow.setAlignment(Pos.CENTER_LEFT);

        // ── Search debounce ───────────────────────────────────────────────────
        Label searchTitle = sectionLabel("SEARCH");
        Slider debounce = new Slider(100, 600, Double.parseDouble(
            config.getProperty("app.debounceMs", "280")));
        debounce.setMajorTickUnit(100);
        debounce.setMinorTickCount(0);
        debounce.setSnapToTicks(true);
        debounce.setShowTickMarks(true);
        debounce.setShowTickLabels(true);
        debounce.setPrefWidth(340);
        Label debounceLabel = new Label("Search delay: " + (int)debounce.getValue() + "ms");
        debounceLabel.setStyle("-fx-font-size:12px; -fx-text-fill:#8a847c;");
        debounce.valueProperty().addListener((o,ov,nv) ->
            debounceLabel.setText("Search delay: " + nv.intValue() + "ms"));

        // ── Splash screen ─────────────────────────────────────────────────────
        Label startupTitle = sectionLabel("STARTUP");
        CheckBox showSplash = new CheckBox("Show splash screen on launch");
        showSplash.setSelected(Boolean.parseBoolean(
            config.getProperty("app.showSplash", "true")));

        CheckBox showWotd = new CheckBox("Show Word of the Day");
        showWotd.setSelected(Boolean.parseBoolean(
            config.getProperty("app.showWotd", "true")));

        content.getChildren().addAll(
            themeTitle, themeRow,
            new Separator(),
            fontTitle, fontRow,
            new Separator(),
            searchTitle, debounce, debounceLabel,
            new Separator(),
            startupTitle, showSplash, showWotd
        );

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color:white; -fx-border-width:0;");
        getDialogPane().setContent(scroll);

        // Style OK button
        Button ok = (Button) getDialogPane().lookupButton(ButtonType.OK);
        ok.setStyle("-fx-background-color:#0d7377; -fx-text-fill:white;" +
                    "-fx-font-weight:bold; -fx-background-radius:6px; -fx-padding:8 20;");

        setResultConverter(btn -> {
            if (btn == ButtonType.OK) {
                // Save theme
                String theme = themeGroup.getSelectedToggle().getUserData().toString();
                config.setTheme(theme);

                // Save font
                String font = fontGroup.getSelectedToggle().getUserData().toString();
                config.setProperty("app.fontSizeClass", font);

                // Save debounce
                config.setProperty("app.debounceMs", String.valueOf((int)debounce.getValue()));

                // Save startup prefs
                config.setProperty("app.showSplash", String.valueOf(showSplash.isSelected()));
                config.setProperty("app.showWotd",   String.valueOf(showWotd.isSelected()));

                config.saveConfiguration();

                // Apply theme + font immediately
                applyToScene(theme, font);
            }
            return null;
        });
    }

    private void applyToScene(String theme, String font) {
        javafx.application.Platform.runLater(() -> {
            var windows = javafx.stage.Window.getWindows();
            for (var w : windows) {
                if (w instanceof javafx.stage.Stage st && st.getScene() != null) {
                    var root = st.getScene().getRoot();
                    root.getStyleClass().removeAll(
                        "dark-theme","sepia-theme","hc-theme",
                        "font-sm","font-md","font-lg","font-xl");
                    if (theme.equals("dark"))  root.getStyleClass().add("dark-theme");
                    if (theme.equals("sepia")) root.getStyleClass().add("sepia-theme");
                    if (theme.equals("hc"))    root.getStyleClass().add("hc-theme");
                    root.getStyleClass().add(font);
                }
            }
        });
    }

    private Label sectionLabel(String text) {
        Label l = new Label(text);
        l.setStyle("-fx-font-size:10px; -fx-font-weight:bold; -fx-text-fill:#8a847c;" +
                   "-fx-letter-spacing:1px;");
        return l;
    }

    private RadioButton radio(String label, String userData, ToggleGroup group) {
        RadioButton rb = new RadioButton(label);
        rb.setToggleGroup(group);
        rb.setUserData(userData);
        rb.setStyle("-fx-font-size:13px;");
        return rb;
    }

    public static void show(Window owner) {
        new PreferencesDialog(owner).showAndWait();
    }
}
