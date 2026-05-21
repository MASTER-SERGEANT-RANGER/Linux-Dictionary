package com.dictionary.app.controller;

import com.dictionary.app.model.Word;
import com.dictionary.app.service.AudioService;
import com.dictionary.app.service.BulkImportService;
import com.dictionary.app.service.DictionaryService;
import com.dictionary.app.service.SearchService;
import com.dictionary.app.repository.SQLiteWordRepository;
import com.dictionary.app.util.ConfigManager;
import com.dictionary.app.view.components.WordListCell;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.net.URL;
import java.util.*;

/**
 * Main controller — clean version.
 *
 * Fixes vs previous:
 *   - sqliteRepo / bulkImportService instantiated once (not twice)
 *   - setOnKeyPressed registered once (not twice)
 *   - setOnWordRequested called once (not twice)
 *
 * New features:
 *   - Back / forward navigation  (Alt+Left / Alt+Right)
 *   - Reading mode toggle        (Ctrl+R  / View menu)
 *   - Ctrl+C copy definition
 *   - Ctrl+B toggle favourite
 *   - Word of the Day card       (injected programmatically)
 */
public class MainController implements Initializable {

    // ── Services ─────────────────────────────────────────────────
    private DictionaryService   dictionaryService;
    private SearchService       searchService;
    private SQLiteWordRepository sqliteRepo;
    private BulkImportService   bulkImportService;
    private com.dictionary.app.service.FuzzySearchService fuzzySearch;
    private DefinitionController definitionController;
    private SearchController    searchController;
    private ConfigManager       configManager;

    // ── State ─────────────────────────────────────────────────────
    private ObservableList<Word> wordList;
    private Word currentWord;

    // Back / forward navigation stacks
    private final Deque<Word> navBack    = new ArrayDeque<>();
    private final Deque<Word> navForward = new ArrayDeque<>();

    // Reading mode
    private boolean readingMode      = false;
    private double  savedDividerPos  = 0.35;

    // ── FXML — Menu ───────────────────────────────────────────────
    @FXML private MenuBar     menuBar;
    @FXML private MenuItem    menuNewWord;
    @FXML private MenuItem    menuImport;
    @FXML private MenuItem    menuExport;
    @FXML private MenuItem    menuPreferences;
    @FXML private CheckMenuItem menuDarkMode;
    @FXML private MenuItem    menuHelp;

    // ── FXML — Left panel ─────────────────────────────────────────
    @FXML private TextField  searchField;
    @FXML private Button     searchButton;
    @FXML private Label      wordCountLabel;
    @FXML private ToggleGroup filterToggleGroup;
    @FXML private ToggleButton tabAll;
    @FXML private ToggleButton tabFavorites;
    @FXML private ToggleButton tabRecent;
    @FXML private ListView<Word> wordListView;

    // ── FXML — Right panel ────────────────────────────────────────
    @FXML private ScrollPane definitionScrollPane;
    @FXML private VBox       definitionPane;
    @FXML private VBox       welcomePane;
    @FXML private VBox       definitionContent;
    @FXML private Label      wordLabel;
    @FXML private Label      pronunciationLabel;
    @FXML private Button     btnPlayAudio;
    @FXML private Button     btnFavorite;
    @FXML private Button     btnCopy;
    @FXML private VBox       definitionsContainer;
    @FXML private VBox       synonymsSection;
    @FXML private javafx.scene.layout.FlowPane synonymsPane;
    @FXML private VBox       etymologySection;
    @FXML private Label      etymologyLabel;

    // ── FXML — Status bar + layout ────────────────────────────────
    @FXML private Label     statusLabel;
    @FXML private Label     statsLabel;
    @FXML private SplitPane mainSplitPane;

    // ─────────────────────────────────────────────────────────────
    @Override
    public void initialize(URL location, ResourceBundle resources) {
        System.out.println("Initializing MainController...");

        // ── Services (each created exactly once) ──────────────────
        dictionaryService = new DictionaryService();
        searchService     = new SearchService();
        sqliteRepo        = SQLiteWordRepository.getInstance();
        bulkImportService = new BulkImportService();
        fuzzySearch = new com.dictionary.app.service.FuzzySearchService();
        configManager     = ConfigManager.getInstance();

        // ── Sub-controllers ───────────────────────────────────────
        definitionController = new DefinitionController(
            definitionContent, welcomePane, wordLabel, pronunciationLabel,
            definitionsContainer, synonymsSection, synonymsPane,
            etymologySection, etymologyLabel, btnFavorite
        );

        // Synonym links navigate to that word (set exactly once)
        definitionController.setOnWordRequested(syn -> {
            pushToHistory(currentWord);
            searchField.setText(syn);
            searchField.positionCaret(syn.length());
            filterWordList(syn);
        });

        searchController = new SearchController(searchField, wordListView, searchService);

        // ── Observable list ───────────────────────────────────────
        wordList = FXCollections.observableArrayList();

        // ── UI setup ──────────────────────────────────────────────
        setupWordList();
        setupSearchField();
        setupFilterTabs();
        setupSplitPane();
        setupDarkMode();
        injectWordOfTheDay();

        // ── Initial state ─────────────────────────────────────────
        loadAllWords();

        setStatus("Ready — 1,326,556 words available");

        // ── Global keyboard shortcuts (registered exactly once) ───
        Platform.runLater(() -> {
            if (menuBar.getScene() == null) return;
            menuBar.getScene().setOnKeyPressed(ev -> {
                boolean ctrl = ev.isControlDown();
                boolean alt  = ev.isAltDown();
                KeyCode k    = ev.getCode();

                // Font size
                if (ctrl && (k == KeyCode.EQUALS || k == KeyCode.PLUS))  { handleIncreaseFontSize(); return; }
                if (ctrl && k == KeyCode.MINUS)                           { handleDecreaseFontSize(); return; }
                if (ctrl && (k == KeyCode.DIGIT0 || k == KeyCode.NUMPAD0)){ handleResetFontSize();    return; }

                // Search focus / clear
                if (ctrl && k == KeyCode.F) { searchField.requestFocus(); searchField.selectAll(); return; }
                if (k == KeyCode.ESCAPE && searchField.isFocused()) { searchField.clear(); return; }

                // Enter from search → select first result
                if (k == KeyCode.ENTER && searchField.isFocused() && !wordList.isEmpty()) {
                    wordListView.requestFocus();
                    wordListView.getSelectionModel().selectFirst();
                    return;
                }

                // Ctrl+C — copy definition
                if (ctrl && k == KeyCode.C && currentWord != null
                        && !searchField.isFocused()) {
                    definitionController.copyToClipboard(currentWord);
                    setStatus("Definition copied");
                    return;
                }

                // Ctrl+B — toggle favourite
                if (ctrl && k == KeyCode.B && currentWord != null) {
                    handleToggleFavorite();
                    return;
                }

                // Ctrl+R — reading mode
                if (ctrl && k == KeyCode.R) { toggleReadingMode(); return; }

                // Alt+Left — navigate back
                if (alt && k == KeyCode.LEFT)  { navigateBack();    return; }
                // Alt+Right — navigate forward
                if (alt && k == KeyCode.RIGHT) { navigateForward(); return; }
            });
            searchField.requestFocus();
        });

        System.out.println("✓ MainController initialized successfully");
    }

    // ── Setup helpers ─────────────────────────────────────────────

    private void setupWordList() {
        wordListView.setItems(wordList);
        wordListView.setCellFactory(p -> new WordListCell());
        wordListView.getSelectionModel().selectedItemProperty().addListener(
            (obs, oldVal, newVal) -> { if (newVal != null) handleWordSelection(newVal); }
        );
    }

    private void setupSearchField() {
        searchController.setupRealTimeSearch(this::filterWordList);
        searchField.setOnAction(e -> handleSearch());
    }

    private void setupFilterTabs() {
        tabAll.setSelected(true);
    }

    private void setupSplitPane() {
        savedDividerPos = configManager.getDividerPosition();
        mainSplitPane.setDividerPositions(savedDividerPos);
        mainSplitPane.getDividers().get(0).positionProperty().addListener(
            (obs, ov, nv) -> {
                if (!readingMode)
                    configManager.setProperty("app.dividerPosition", String.valueOf(nv.doubleValue()));
            }
        );
    }

    private void setupDarkMode() {
        boolean dark = "dark".equals(configManager.getTheme());
        menuDarkMode.setSelected(dark);
        if (dark) {
            menuBar.sceneProperty().addListener((obs, oldScene, newScene) -> {
                if (newScene != null) applyDarkMode(true);
            });
        }
    }

    /**
     * Inject a "Word of the Day" card into the bottom of the panel-header.
     * Picks a random word from the DB; runs on a background thread so startup
     * is not blocked.
     */
    private void injectWordOfTheDay() {
        new Thread(() -> {
            List<Word> randoms = searchService.getRandomWords(1);
            if (randoms.isEmpty()) return;
            Word wotd = randoms.get(0);
            // Load full details
            Optional<Word> full = dictionaryService.lookupWord(wotd.getWord());
            Word display = full.orElse(wotd);

            Platform.runLater(() -> {
                // panel-header is the parent of wordCountLabel
                if (!(wordCountLabel.getParent() instanceof VBox header)) return;

                Label badge = new Label("WORD OF THE DAY");
                badge.setStyle(
                    "-fx-font-size: 9px; -fx-font-weight: bold; -fx-text-fill: -app-accent;" +
                    "-fx-letter-spacing: 1.2px; -fx-padding: 14 0 4 0;");

                Label wotdWord = new Label(display.getWord());
                wotdWord.setStyle(
                    "-fx-font-family: 'IBM Plex Serif', Georgia, serif;" +
                    "-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: -app-ink;" +
                    "-fx-cursor: hand;");

                String defText = display.getDefinitions().isEmpty()
                    ? "" : display.getDefinitions().get(0).getDefinition();
                if (defText.length() > 80) defText = defText.substring(0, 77) + "…";

                Label wotdDef = new Label(defText);
                wotdDef.setStyle(
                    "-fx-font-size: 12px; -fx-text-fill: -app-ink-3;" +
                    "-fx-wrap-text: true; -fx-padding: 2 0 0 0;");
                wotdDef.setMaxWidth(Double.MAX_VALUE);
                wotdDef.setWrapText(true);

                VBox card = new VBox(2, badge, wotdWord, wotdDef);
                card.setStyle(
                    "-fx-padding: 0 0 12 0;" +
                    "-fx-border-color: transparent transparent -app-border-subtle transparent;" +
                    "-fx-border-width: 0 0 1 0;");

                // Navigate to word when clicked
                final Word target = display;
                wotdWord.setOnMouseClicked(e -> {
                    pushToHistory(currentWord);
                    searchField.setText(target.getWord());
                    filterWordList(target.getWord());
                });

                header.getChildren().add(card);
            });
        }, "wotd-loader").start();
    }

    // ── Data loading ──────────────────────────────────────────────

    private void loadAllWords() {
        wordList.clear();
        wordCountLabel.setText("Type to search");
    }

    private static final int MAX_RESULTS = 200;

    private void filterWordList(String query) {
        if (query == null || query.trim().isEmpty()) { loadAllWords(); return; }
        final String q = query.trim();
        new Thread(() -> {
            // Ensure connection is valid before searching
            try {
                com.dictionary.app.util.DatabaseConnection.getInstance().getConnection();
            } catch (Exception e) {
                javafx.application.Platform.runLater(() ->
                    setStatus("Database error: " + e.getMessage()));
                return;
            }
            List<Word> r = sqliteRepo.findByPrefixLimited(q, MAX_RESULTS);
            if (r.size() < 5) r = sqliteRepo.searchLimited(q, MAX_RESULTS);
            final List<Word> results = r;
            Platform.runLater(() -> {
                wordList.setAll(results);
                wordCountLabel.setText(results.size() == MAX_RESULTS
                    ? "200+ words" : results.size() + " words");
                if (!results.isEmpty()) wordListView.getSelectionModel().selectFirst();
                if (results.isEmpty()) {
                    // Try fuzzy suggestions first
                    java.util.List<String> suggestions = fuzzySearch.suggest(q);
                    if (!suggestions.isEmpty()) {
                        String best = suggestions.get(0);
                        setStatus("Not found. Did you mean: " + String.join(", ", suggestions) + "?");
                        // Show suggestions as clickable items in the list
                        javafx.application.Platform.runLater(() -> {
                            // Load first suggestion automatically
                            filterWordList(best);
                        });
                        return;
                    }
                    setStatus("Not found locally — fetching online…");
                    new Thread(() -> {
                        Optional<Word> f = bulkImportService.importSingleWord(q);
                        Platform.runLater(() -> {
                            if (f.isPresent()) {
                                wordList.setAll(List.of(f.get()));
                                wordCountLabel.setText("1 word");
                                wordListView.getSelectionModel().selectFirst();
                                setStatus("Fetched: " + q);
                            } else setStatus("Not found: " + q);
                        });
                    }, "api-fetch").start();
                }
            });
        }, "search-thread").start();
    }

    private void handleWordSelection(Word word) {
        currentWord = word;
        Optional<Word> full = dictionaryService.lookupWord(word.getWord());
        if (full.isPresent()) {
            definitionController.displayWord(full.get());
            setStatus("Viewing: " + word.getWord());
        } else {
            showError("Error", "Could not load word details");
        }

    }

    // ── Navigation history ────────────────────────────────────────

    private void pushToHistory(Word word) {
        if (word == null) return;
        navBack.push(word);
        navForward.clear();          // new navigation clears forward stack
        if (navBack.size() > 50) {
            // Trim to prevent unbounded growth
            List<Word> trimmed = new ArrayList<>(navBack);
            navBack.clear();
            trimmed.subList(0, 50).forEach(navBack::addLast);
        }
    }

    private void navigateBack() {
        if (navBack.isEmpty()) { setStatus("Nothing to go back to"); return; }
        if (currentWord != null) navForward.push(currentWord);
        Word prev = navBack.pop();
        loadWordDirect(prev);
    }

    private void navigateForward() {
        if (navForward.isEmpty()) { setStatus("Nothing to go forward to"); return; }
        if (currentWord != null) navBack.push(currentWord);
        Word next = navForward.pop();
        loadWordDirect(next);
    }

    private void loadWordDirect(Word word) {
        currentWord = word;
        searchField.setText(word.getWord());
        Optional<Word> full = dictionaryService.lookupWord(word.getWord());
        full.ifPresent(definitionController::displayWord);
        setStatus("Viewing: " + word.getWord());
    }

    // ── Reading mode (collapse left panel) ───────────────────────

    private void toggleReadingMode() {
        readingMode = !readingMode;
        if (readingMode) {
            savedDividerPos = mainSplitPane.getDividerPositions()[0];
            mainSplitPane.setDividerPositions(0.0);
            mainSplitPane.getItems().get(0).setVisible(false);
            mainSplitPane.getItems().get(0).setManaged(false);
            setStatus("Reading mode — Ctrl+R to exit");
        } else {
            mainSplitPane.getItems().get(0).setVisible(true);
            mainSplitPane.getItems().get(0).setManaged(true);
            mainSplitPane.setDividerPositions(savedDividerPos);
            setStatus("Ready");
        }
    }

    // ── Statistics ────────────────────────────────────────────────

    private void updateStatistics() { /* removed */ }

    private void setStatus(String msg) { statusLabel.setText(msg); }

    private void showError(String title, String msg) {
        Alert a = new Alert(Alert.AlertType.ERROR);
        a.setTitle(title); a.setHeaderText(null); a.setContentText(msg); a.showAndWait();
    }
    private void showInfo(String title, String msg) {
        Alert a = new Alert(Alert.AlertType.INFORMATION);
        a.setTitle(title); a.setHeaderText(null); a.setContentText(msg); a.showAndWait();
    }

    // ── FXML handlers ─────────────────────────────────────────────

    @FXML private void handleSearch() {
        String q = searchField.getText();
        if (q != null && !q.trim().isEmpty()) { filterWordList(q); setStatus("Search: " + q); }
    }

    @FXML private void handleFilterAll()      { loadAllWords(); setStatus("All words"); }
    @FXML private void handleFilterFavorites() {
        List<Word> favs = dictionaryService.getFavorites();
        wordList.setAll(favs); wordCountLabel.setText(favs.size() + " favorites");
        setStatus("Favorites");
    }
    @FXML private void handleFilterRecent() {
        List<Word> recent = dictionaryService.getRecentSearches(20);
        wordList.setAll(recent); wordCountLabel.setText(recent.size() + " recent");
        setStatus("Recent searches");
    }

    @FXML private void handlePlayAudio() {
        if (currentWord == null) { setStatus("No word selected"); return; }
        setStatus("Speaking: " + currentWord.getWord() + "…");
        btnPlayAudio.setDisable(true);
        btnPlayAudio.setText("🔊 Speaking…");
        Thread t = new Thread(() -> {
            AudioService audio = new AudioService();
            if (!audio.isAudioEnabled()) {
                Platform.runLater(() -> {
                    setStatus("No TTS engine. " + audio.getInstallInstructions());
                    btnPlayAudio.setDisable(false);
                    btnPlayAudio.setText("🔊 Play");
                    Alert a = new Alert(Alert.AlertType.WARNING);
                    a.setTitle("Audio Unavailable");
                    a.setHeaderText(null);
                    a.setContentText(audio.getInstallInstructions());
                    a.showAndWait();
                });
                return;
            }
            boolean ok = audio.playPronunciation(currentWord.getWord(), currentWord.getPronunciation());
            Platform.runLater(() -> {
                btnPlayAudio.setDisable(false);
                btnPlayAudio.setText("🔊 Play");
                setStatus(ok ? "✓ Done: " + currentWord.getWord() : "✗ Audio failed");
            });
        }, "audio-thread");
        t.setDaemon(true);
        t.start();
    }

    @FXML private void handleToggleFavorite() {
        if (currentWord == null) return;
        boolean fav = dictionaryService.toggleFavorite(currentWord.getId());
        currentWord.setFavorite(fav);
        btnFavorite.setText(fav ? "★ Unfavorite" : "⭐ Favorite");
        wordListView.refresh();

        setStatus(fav ? "Added to favorites" : "Removed from favorites");
    }

    @FXML private void handleCopyDefinition() {
        if (currentWord == null) return;
        definitionController.copyToClipboard(currentWord);
        setStatus("Definition copied to clipboard");
    }

    @FXML private void handlePreferences() {
        com.dictionary.app.view.components.PreferencesDialog.show(
            menuBar.getScene().getWindow());
    }

    @FXML private void handleNewWord() {
        java.util.Optional<com.dictionary.app.model.Word> result =
            com.dictionary.app.view.components.AddWordDialog.show(
                menuBar.getScene().getWindow());
        result.ifPresent(word -> {
            try {
                com.dictionary.app.model.Word saved = dictionaryService.addWord(word);
                setStatus("✓ Added: " + saved.getWord());
                searchField.setText(saved.getWord());
                filterWordList(saved.getWord());
            } catch (Exception e) {
                showError("Could not save word", e.getMessage());
            }
        });
    }

    @FXML private void handleImport() {
        javafx.stage.FileChooser fc = new javafx.stage.FileChooser();
        fc.setTitle("Import Word List");
        fc.getExtensionFilters().addAll(
            new javafx.stage.FileChooser.ExtensionFilter("Text Files (*.txt)", "*.txt"),
            new javafx.stage.FileChooser.ExtensionFilter("CSV Files (*.csv)", "*.csv"),
            new javafx.stage.FileChooser.ExtensionFilter("All Files", "*.*")
        );
        java.io.File file = fc.showOpenDialog(menuBar.getScene().getWindow());
        if (file == null) return;
        setStatus("Importing from " + file.getName() + "...");
        new Thread(() -> {
            int count = 0;
            try (java.util.Scanner sc = new java.util.Scanner(file)) {
                while (sc.hasNextLine()) {
                    String line = sc.nextLine().trim();
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    // Each line: just a word, OR word,definition
                    String[] parts = line.split(",", 2);
                    String word = parts[0].trim();
                    if (word.isEmpty()) continue;
                    Optional<Word> existing = sqliteRepo.findByWord(word);
                    if (existing.isEmpty()) {
                        Optional<Word> fetched = bulkImportService.importSingleWord(word);
                        if (fetched.isPresent()) count++;
                    }
                }
            } catch (Exception e) {
                final String msg = e.getMessage();
                javafx.application.Platform.runLater(() -> showError("Import error", msg));
                return;
            }
            final int total = count;
            javafx.application.Platform.runLater(() -> {
                setStatus("✓ Imported " + total + " new words from " + file.getName());
                loadAllWords();
            });
        }, "import-thread").start();
    }

    @FXML private void handleExit() { configManager.saveConfiguration(); Platform.exit(); }

    @FXML private void handleToggleDarkMode() {
        boolean dark = menuDarkMode.isSelected();
        applyDarkMode(dark);
        configManager.setTheme(dark ? "dark" : "light");
        configManager.saveConfiguration();
    }

    private void applyDarkMode(boolean enable) {
        javafx.scene.Scene scene = menuBar.getScene() != null
            ? menuBar.getScene()
            : (wordListView.getScene() != null ? wordListView.getScene() : null);
        if (scene == null) { System.err.println("✗ Scene not available for dark mode"); return; }
        if (enable) {
            if (!scene.getRoot().getStyleClass().contains("dark-theme"))
                scene.getRoot().getStyleClass().add("dark-theme");
        } else {
            scene.getRoot().getStyleClass().remove("dark-theme");
        }
    }

    @FXML private void handleIncreaseFontSize() {
        int s = configManager.getFontSize(); configManager.setFontSize(s + 2); applyFontSize(s + 2);
        setStatus("Font size increased");
    }
    @FXML private void handleDecreaseFontSize() {
        int s = configManager.getFontSize();
        if (s > 10) { configManager.setFontSize(s - 2); applyFontSize(s - 2); setStatus("Font size decreased"); }
    }
    @FXML private void handleResetFontSize() {
        configManager.setFontSize(14); applyFontSize(14); setStatus("Font size reset");
    }

    private void applyFontSize(int size) {
        if (menuBar.getScene() == null) return;
        var root = menuBar.getScene().getRoot();
        root.getStyleClass().removeAll("font-sm", "font-md", "font-lg", "font-xl");
        String cls = size <= 12 ? "font-sm" : size <= 14 ? "font-md" : size <= 16 ? "font-lg" : "font-xl";
        root.getStyleClass().add(cls);
        configManager.setProperty("app.fontSizeClass", cls);
        configManager.saveConfiguration();
    }

    @FXML private void handleToggleReadingMode() { toggleReadingMode(); }

    @FXML private void handleExportPDF() {
        if (currentWord == null) { setStatus("Select a word to export"); return; }
        javafx.stage.FileChooser fc = new javafx.stage.FileChooser();
        fc.setTitle("Export Definition as PDF");
        fc.setInitialFileName(currentWord.getWord().replaceAll("[^a-zA-Z0-9_-]","_") + ".pdf");
        fc.getExtensionFilters().add(
            new javafx.stage.FileChooser.ExtensionFilter("PDF Files (*.pdf)", "*.pdf"));
        java.io.File file = fc.showSaveDialog(menuBar.getScene().getWindow());
        if (file == null) return;
        setStatus("Exporting PDF…");
        final java.io.File dest = file;
        new Thread(() -> {
            try {
                com.dictionary.app.service.WordExportService exporter =
                    new com.dictionary.app.service.WordExportService();
                exporter.export(currentWord, dest);
                javafx.application.Platform.runLater(() -> {
                    setStatus("✓ PDF saved: " + dest.getName());
                    try { java.awt.Desktop.getDesktop().open(dest); }
                    catch (Exception ignored) {}
                });
            } catch (Exception e) {
                javafx.application.Platform.runLater(() ->
                    showError("PDF Export Failed", e.getMessage()));
            }
        }, "pdf-export").start();
    }

    @FXML private void handleShowStatistics() {
        com.dictionary.app.view.components.StatisticsDialog.show(
            menuBar.getScene().getWindow());
    }

    @FXML private void handleSetTheme(String theme) {
        var root = menuBar.getScene().getRoot();
        root.getStyleClass().removeAll("dark-theme","sepia-theme","hc-theme");
        menuDarkMode.setSelected(false);
        if (!theme.isEmpty()) root.getStyleClass().add(theme);
        String config = switch (theme) {
            case "dark-theme"  -> "dark";
            case "sepia-theme" -> "sepia";
            case "hc-theme"    -> "hc";
            default            -> "light";
        };
        configManager.setTheme(config);
        configManager.saveConfiguration();
        setStatus("Theme: " + (config.equals("light") ? "Light" :
                  config.equals("dark") ? "Dark" :
                  config.equals("sepia") ? "Sepia" : "High Contrast"));
    }

    @FXML private void handleThemeLight()   { handleSetTheme(""); }
    @FXML private void handleThemeDark()    { menuDarkMode.setSelected(true); handleToggleDarkMode(); }
    @FXML private void handleThemeSepia()   { handleSetTheme("sepia-theme"); }
    @FXML private void handleThemeHC()      { handleSetTheme("hc-theme"); }

    @FXML private void handleUserGuide() {
        showInfo("User Guide",
            "SEARCHING\n" +
            "  Type in the search box to find words instantly.\n" +
            "  Results appear as you type (280ms debounce).\n" +
            "  The app searches your local 1.3M-word database\n" +
            "  and fetches from the internet if not found.\n\n" +
            "NAVIGATION\n" +
            "  Click a word in the list to view its definition.\n" +
            "  Click synonym tags to navigate to that word.\n" +
            "  Hover a synonym tag for a definition preview.\n" +
            "  Alt+← / Alt+→  to go back and forward.\n\n" +
            "FEATURES\n" +
            "  File → New Word       Add a word manually\n" +
            "  File → Export as PDF  Save definition as PDF\n" +
            "  File → Import         Import a word list\n" +
            "  View → Statistics     Database insights\n" +
            "  View → Theme          Light/Dark/Sepia/High Contrast\n" +
            "  Edit → Preferences    Settings"
        );
    }

    @FXML private void handleKeyboardShortcuts() {
        showInfo("Keyboard Shortcuts",
            "Ctrl+F          Focus search\n" +
            "Ctrl+B          Toggle favourite\n" +
            "Ctrl+C          Copy definition\n" +
            "Ctrl+R          Reading mode (hide left panel)\n" +
            "Ctrl+=          Increase font size\n" +
            "Ctrl+-          Decrease font size\n" +
            "Ctrl+0          Reset font size\n" +
            "Alt+←           Navigate back\n" +
            "Alt+→           Navigate forward\n" +
            "Escape          Clear search\n" +
            "Enter           Select first result"
        );
    }

    @FXML private void handleAbout() {
        showInfo("About Dictionary",
            "Master Sergeant Dictionary\nBuilt with JavaFX + SQLite\n1,326,556 words\n\n" +
            "Keyboard shortcuts:\n" +
            "  Ctrl+F       Focus search\n" +
            "  Ctrl+B       Toggle favourite\n" +
            "  Ctrl+C       Copy definition\n" +
            "  Ctrl+R       Reading mode\n" +
            "  Alt+←/→      Navigate back/forward\n" +
            "  Ctrl+=/−/0   Font size\n" +
            "  Esc          Clear search");
    }
}
