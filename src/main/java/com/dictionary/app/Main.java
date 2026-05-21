package com.dictionary.app;

import com.dictionary.app.util.ConfigManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.text.Font;
import javafx.stage.Stage;

import java.net.URL;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class Main extends Application {

    @Override
    public void start(Stage primaryStage) {
        SplashScreen splash = new SplashScreen();
        splash.show();
        final long splashStart = System.currentTimeMillis();

        new Thread(() -> {
            try {
                splash.setProgress(0.10, "Loading fonts...");
                loadFonts();

                splash.setProgress(0.25, "Loading configuration...");
                ConfigManager config = ConfigManager.getInstance();

                splash.setProgress(0.45, "Connecting to database...");
                try {
                    com.dictionary.app.util.DatabaseConnection
                        .getInstance().getConnection();
                } catch (Exception ignored) {}

                splash.setProgress(0.65, "Building interface...");
                URL fxmlUrl = resolveFxml();
                if (fxmlUrl == null) {
                    throw new Exception("Cannot locate MainView.fxml in classpath.");
                }

                CountDownLatch latch = new CountDownLatch(1);
                Parent[] root = {null};
                Throwable[] err = {null};

                final URL finalUrl = fxmlUrl;
                Platform.runLater(() -> {
                    try {
                        FXMLLoader loader = new FXMLLoader(finalUrl);
                        root[0] = loader.load();
                    } catch (Throwable t) {
                        err[0] = t;
                    } finally {
                        latch.countDown();
                    }
                });

                if (!latch.await(30, TimeUnit.SECONDS))
                    throw new Exception("UI load timed out after 30 seconds.");
                if (err[0] != null)
                    throw new Exception("UI load failed: " + err[0].getMessage(), err[0]);
                if (root[0] == null)
                    throw new Exception("FXMLLoader returned null root.");

                splash.setProgress(1.0, "Ready");
                long remaining = 5000 - (System.currentTimeMillis() - splashStart);
                if (remaining > 0) Thread.sleep(remaining);

                Parent finalRoot = root[0];
                Platform.runLater(() -> {
                    try {
                        Scene scene = new Scene(
                            finalRoot,
                            config.getWindowWidth(),
                            config.getWindowHeight());

                        applyTheme(scene, config);

                        primaryStage.setTitle("Maverick Dictionary");
                        primaryStage.setScene(scene);
                        primaryStage.setMinWidth(820);
                        primaryStage.setMinHeight(580);
                        primaryStage.widthProperty().addListener((o, ov, nv) ->
                            config.setProperty("app.windowWidth", String.valueOf(nv.intValue())));
                        primaryStage.heightProperty().addListener((o, ov, nv) ->
                            config.setProperty("app.windowHeight", String.valueOf(nv.intValue())));
                        primaryStage.setOnCloseRequest(e -> config.saveConfiguration());

                        splash.dismiss(() -> {
                            primaryStage.show();
                            primaryStage.toFront();
                        });

                    } catch (Throwable t) {
                        splash.close();
                        showError("Startup Error", t.getClass().getSimpleName()
                            + ": " + t.getMessage());
                    }
                });

            } catch (Exception e) {
                System.err.println("Startup failed: " + e.getMessage());
                e.printStackTrace();
                Platform.runLater(() -> {
                    splash.close();
                    showError("Startup Error", e.getMessage());
                });
            }
        }, "startup-loader").start();
    }

    private URL resolveFxml() {
        String path    = "com/dictionary/app/view/MainView.fxml";
        String absPath = "/" + path;
        URL url;

        url = Main.class.getResource(absPath);
        if (url != null) return url;

        url = Thread.currentThread().getContextClassLoader().getResource(path);
        if (url != null) return url;

        url = ClassLoader.getSystemResource(path);
        if (url != null) return url;

        try {
            java.io.File jarDir = new java.io.File(
                Main.class.getProtectionDomain()
                    .getCodeSource().getLocation().toURI()).getParentFile();
            for (java.io.File jar : jarDir.listFiles(
                    f -> f.getName().endsWith(".jar"))) {
                try (var zf = new java.util.zip.ZipFile(jar)) {
                    if (zf.getEntry(path) != null) {
                        return new java.net.URL("jar:" + jar.toURI() + "!/" + path);
                    }
                } catch (Exception ignored) {}
            }
        } catch (Exception e) {
            System.err.println("JAR scan: " + e.getMessage());
        }

        System.err.println("FXML not found: " + absPath);
        return null;
    }

    private void applyTheme(Scene scene, ConfigManager config) {
        String theme = config.getTheme();
        if ("dark".equals(theme))  scene.getRoot().getStyleClass().add("dark-theme");
        if ("sepia".equals(theme)) scene.getRoot().getStyleClass().add("sepia-theme");
        if ("hc".equals(theme))    scene.getRoot().getStyleClass().add("hc-theme");
        scene.getRoot().getStyleClass().add(
            config.getProperty("app.fontSizeClass", "font-md"));
    }

    private void showError(String title, String msg) {
        javafx.scene.control.Alert a =
            new javafx.scene.control.Alert(
                javafx.scene.control.Alert.AlertType.ERROR);
        a.setTitle("Maverick Dictionary — " + title);
        a.setHeaderText("The application failed to start.");
        a.setContentText(msg != null ? msg : "Unknown error");
        a.showAndWait();
        Platform.exit();
    }

    private void loadFonts() {
        String[] fonts = {
            "/fonts/IBMPlexSans-Regular.ttf", "/fonts/IBMPlexSans-Bold.ttf",
            "/fonts/IBMPlexSerif-Regular.ttf", "/fonts/IBMPlexSerif-Bold.ttf",
            "/fonts/IBMPlexSerif-Italic.ttf"
        };
        int n = 0;
        for (String f : fonts) {
            try {
                var s = getClass().getResourceAsStream(f);
                if (s != null) { Font.loadFont(s, 14); n++; }
            } catch (Exception ignored) {}
        }
        System.out.println(n > 0 ? "Loaded " + n + " fonts" : "Using system fonts");
    }

    @Override
    public void stop() { ConfigManager.getInstance().saveConfiguration(); }

    public static void main(String[] args) {
        System.setProperty("glass.gtk.appName", "maverick-dictionary");
        launch(args);
    }
}
