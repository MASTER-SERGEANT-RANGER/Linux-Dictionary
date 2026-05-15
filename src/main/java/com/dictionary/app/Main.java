package com.dictionary.app;

import com.dictionary.app.util.ConfigManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.text.Font;
import javafx.stage.Stage;

public class Main extends Application {

    @Override
    public void start(Stage primaryStage) {
        SplashScreen splash = new SplashScreen();
        splash.show();

        Thread loader = new Thread(() -> {
            final long splashStart = System.currentTimeMillis();
            try {
                splash.setProgress(0.1, "Loading fonts…");
                loadFonts();

                splash.setProgress(0.3, "Loading configuration…");
                ConfigManager config = ConfigManager.getInstance();

                splash.setProgress(0.6, "Building interface…");
                final Parent[] rootHolder = new Parent[1];
                final Exception[] errHolder = new Exception[1];

                Platform.runLater(() -> {
                    synchronized (rootHolder) {
                        try {
                            rootHolder[0] = new FXMLLoader(
                                getClass().getResource("/com/dictionary/app/view/MainView.fxml")
                            ).load();
                        } catch (Exception e) { errHolder[0] = e; }
                        rootHolder.notifyAll();
                    }
                });

                synchronized (rootHolder) {
                    while (rootHolder[0] == null && errHolder[0] == null)
                        rootHolder.wait();
                }
                if (errHolder[0] != null) throw errHolder[0];
                Parent root = rootHolder[0];

                splash.setProgress(0.9, "Connecting database…");
                Thread.sleep(100);
                splash.setProgress(1.0, "Ready");
                // Ensure splash shows for at least 5 seconds
                long elapsed = System.currentTimeMillis() - splashStart;
                long remaining = 5000 - elapsed;
                if (remaining > 0) Thread.sleep(remaining);

                Platform.runLater(() -> {
                    Scene scene = new Scene(root, config.getWindowWidth(), config.getWindowHeight());
                    boolean dark = "dark".equals(config.getTheme());
                    if (dark) scene.getRoot().getStyleClass().add("dark-theme");
                    String fontCls = config.getProperty("app.fontSizeClass", "font-md");
                    scene.getRoot().getStyleClass().add(fontCls);

                    primaryStage.setTitle("Dictionary");
                    primaryStage.setScene(scene);
                    primaryStage.setMinWidth(800);
                    primaryStage.setMinHeight(560);
                    primaryStage.widthProperty().addListener((o,ov,nv) ->
                        config.setProperty("app.windowWidth", String.valueOf(nv.intValue())));
                    primaryStage.heightProperty().addListener((o,ov,nv) ->
                        config.setProperty("app.windowHeight", String.valueOf(nv.intValue())));
                    primaryStage.setOnCloseRequest(e -> config.saveConfiguration());

                    splash.dismiss(() -> { primaryStage.show(); primaryStage.toFront(); });
                });

            } catch (Exception e) {
                System.err.println("Startup failed: " + e.getMessage());
                e.printStackTrace();
                Platform.runLater(() -> { splash.close(); primaryStage.show(); });
            }
        }, "startup-loader");
        loader.setDaemon(true);
        loader.start();
    }

    private void loadFonts() {
        String[] fonts = {
            "/fonts/IBMPlexSans-Regular.ttf", "/fonts/IBMPlexSans-Medium.ttf",
            "/fonts/IBMPlexSans-Bold.ttf",    "/fonts/IBMPlexSerif-Regular.ttf",
            "/fonts/IBMPlexSerif-Bold.ttf",   "/fonts/IBMPlexSerif-Italic.ttf"
        };
        int n = 0;
        for (String f : fonts) {
            final long splashStart = System.currentTimeMillis();
            try { var s = getClass().getResourceAsStream(f); if (s != null) { Font.loadFont(s,14); n++; } }
            catch (Exception ignored) {}
        }
        System.out.println(n > 0 ? "✓ Loaded " + n + " fonts" : "ℹ Using system fonts");
    }

    @Override public void stop() { ConfigManager.getInstance().saveConfiguration(); }
    public static void main(String[] args) { launch(args); }
}
