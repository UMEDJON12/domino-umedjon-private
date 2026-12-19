package tj.umedjon.domino;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Главный экран игры «Домино UMEDJON» v1.5.2.
 * Новое в v1.5.2:
 * - Режим «Плюс от каждого дубля»: каждый незакрытый дубль (3–3, 5–5 и т. д.)
 *   открывает ещё 2 новые ветки (всего 3 открытых выхода от дубля);
 * - Умная компактная озвучка открытых концов для TalkBack / Jieshuo+ (с группировкой
 *   повторяющихся концов и без дублирования вариантов в меню выбора хода).
 */
public class MainActivity extends Activity {
    private static final String PREFS_NAME = "domino_umedjon_prefs";
    private static final String KEY_PLAYER_COUNT = "player_count";
    private static final String KEY_TILE_STYLE = "tile_style_v14";
    private static final String KEY_BOT_SPEED = "bot_speed_v151";
    private static final String KEY_KOZEL_SPECIALS = "kozel_specials";
    private static final String KEY_DIFFICULTY = "difficulty";
    private static final String KEY_SCORE_LIMIT = "score_limit";
    private static final String KEY_DIR_MODE = "dir_mode_v15";
    private static final String KEY_DOUBLE_CLOSE = "allow_double_close";
    private static final String KEY_SOUND = "sound_enabled";
    private static final String KEY_THEME = "table_theme";
    private static final String KEY_AUTO_SPEAK = "auto_speak_turn";
    private static final String KEY_MATCH_WINS = "match_wins";
    private static final String KEY_MATCH_LOSSES = "match_losses";

    private static final int[] SCORE_LIMIT_VALUES = {20, 50, 70, 100, 0};
    private static final String[] SCORE_LIMIT_LABELS = {
            "До 20 очков (кто набрал — выбывает)",
            "До 50 очков (кто набрал — выбывает)",
            "До 70 очков (кто набрал — выбывает)",
            "До 100 очков (кто набрал — выбывает)",
            "Одиночный раунд (без лимита)"
    };

    private static final int[] BOT_DELAY_MS = {5000, 3500, 2200, 1400, 800};
    private static final String[] BOT_SPEED_LABELS = {
            "Максимально медленно (5.0 сек)",
            "Очень медленно (3.5 сек — для TalkBack)",
            "Медленно (2.2 сек)",
            "Средне (1.4 сек)",
            "Быстро (0.8 сек)"
    };

    private static final String[] DIR_MODE_LABELS = {
            "2 стороны (Классика)",
            "4 стороны (крест от первого дубля)",
            "Плюс от каждого дубля (все дубли — крест)"
    };

    private static final int THEME_FELT = 0;
    private static final int THEME_WOOD = 1;
    private static final int THEME_SLATE = 2;

    private final DominoEngine engine = new DominoEngine();
    private final SoundManager sound = new SoundManager();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private TextView tvSubtitle;
    private TextView tvTurnStatus;
    private TextView tvScoreSummary;
    private TextView tvEndsBanner;
    private TextView tvHandHeader;
    private LinearLayout tableContainer;
    private HorizontalScrollView chainScrollView;
    private LinearLayout chainLayout;
    private LinearLayout verticalBranchesLayout;
    private GridLayout handGrid;

    private Button btnDoubleCombo;
    private Button btnBoneyardOrPass;
    private Button btnSpeakTable;
    private Button btnNewGame;
    private Button btnSettings;
    private Button btnSoundToggle;
    private Button btnRules;

    // Настройки
    private int playerCount = 2;
    private int tileStyle = DominoTileView.STYLE_DARK_YELLOW;
    private int botSpeedIdx = 1;
    private boolean kozelSpecials = true;
    private int difficulty = DominoEngine.DIFFICULTY_MEDIUM;
    private int scoreLimit = 50;
    private int dirMode = DominoEngine.DIR_MODE_ALL_DOUBLES_PLUS; // Плюс от каждого дубля по умолчанию
    private boolean allowDoubleClose = true;
    private int tableTheme = THEME_FELT;
    private boolean autoSpeakOnTurn = true;

    // Статистика
    private int matchWins = 0;
    private int matchLosses = 0;

    private boolean aiBusy = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        bindViews();
        loadPreferences();
        setupListeners();

        engine.setRules(playerCount, dirMode, allowDoubleClose, kozelSpecials);
        engine.startNewMatch();
        applyTableTheme();
        refreshAllUI();

        announceRoundStart();
        if (engine.getCurrentTurn() != DominoEngine.PLAYER_HUMAN) {
            scheduleAiStep();
        } else {
            focusEndsBannerForTalkBack();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        savePreferences();
    }

    private void bindViews() {
        tvSubtitle = findViewById(R.id.tvSubtitle);
        tvTurnStatus = findViewById(R.id.tvTurnStatus);
        tvScoreSummary = findViewById(R.id.tvScoreSummary);
        tvEndsBanner = findViewById(R.id.tvEndsBanner);
        tvHandHeader = findViewById(R.id.tvHandHeader);
        tableContainer = findViewById(R.id.tableContainer);
        chainScrollView = findViewById(R.id.chainScrollView);
        chainLayout = findViewById(R.id.chainLayout);
        verticalBranchesLayout = findViewById(R.id.verticalBranchesLayout);
        handGrid = findViewById(R.id.handGrid);

        tableContainer.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);

        btnDoubleCombo = findViewById(R.id.btnDoubleCombo);
        btnBoneyardOrPass = findViewById(R.id.btnBoneyardOrPass);
        btnSpeakTable = findViewById(R.id.btnSpeakTable);
        btnNewGame = findViewById(R.id.btnNewGame);
        btnSettings = findViewById(R.id.btnSettings);
        btnSoundToggle = findViewById(R.id.btnSoundToggle);
        btnRules = findViewById(R.id.btnRules);
    }

    private void loadPreferences() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        playerCount = prefs.getInt(KEY_PLAYER_COUNT, 2);
        if (playerCount < 2 || playerCount > 4) playerCount = 2;
        tileStyle = prefs.getInt(KEY_TILE_STYLE, DominoTileView.STYLE_DARK_YELLOW);
        if (tileStyle < 0 || tileStyle > 2) tileStyle = DominoTileView.STYLE_DARK_YELLOW;
        botSpeedIdx = prefs.getInt(KEY_BOT_SPEED, 1);
        if (botSpeedIdx < 0 || botSpeedIdx >= BOT_DELAY_MS.length) botSpeedIdx = 1;
        kozelSpecials = prefs.getBoolean(KEY_KOZEL_SPECIALS, true);
        difficulty = prefs.getInt(KEY_DIFFICULTY, DominoEngine.DIFFICULTY_MEDIUM);
        scoreLimit = prefs.getInt(KEY_SCORE_LIMIT, 50);
        dirMode = prefs.getInt(KEY_DIR_MODE, DominoEngine.DIR_MODE_ALL_DOUBLES_PLUS);
        if (dirMode < 0 || dirMode > 2) dirMode = DominoEngine.DIR_MODE_ALL_DOUBLES_PLUS;
        allowDoubleClose = prefs.getBoolean(KEY_DOUBLE_CLOSE, true);
        sound.setEnabled(prefs.getBoolean(KEY_SOUND, true));
        tableTheme = prefs.getInt(KEY_THEME, THEME_FELT);
        autoSpeakOnTurn = prefs.getBoolean(KEY_AUTO_SPEAK, true);
        matchWins = prefs.getInt(KEY_MATCH_WINS, 0);
        matchLosses = prefs.getInt(KEY_MATCH_LOSSES, 0);
    }

    private void savePreferences() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        prefs.edit()
                .putInt(KEY_PLAYER_COUNT, playerCount)
                .putInt(KEY_TILE_STYLE, tileStyle)
                .putInt(KEY_BOT_SPEED, botSpeedIdx)
                .putBoolean(KEY_KOZEL_SPECIALS, kozelSpecials)
                .putInt(KEY_DIFFICULTY, difficulty)
                .putInt(KEY_SCORE_LIMIT, scoreLimit)
                .putInt(KEY_DIR_MODE, dirMode)
                .putBoolean(KEY_DOUBLE_CLOSE, allowDoubleClose)
                .putBoolean(KEY_SOUND, sound.isEnabled())
                .putInt(KEY_THEME, tableTheme)
                .putBoolean(KEY_AUTO_SPEAK, autoSpeakOnTurn)
                .putInt(KEY_MATCH_WINS, matchWins)
                .putInt(KEY_MATCH_LOSSES, matchLosses)
                .apply();
    }

    private int indexForScoreLimit(int val) {
        for (int i = 0; i < SCORE_LIMIT_VALUES.length; i++) {
            if (SCORE_LIMIT_VALUES[i] == val) return i;
        }
        return 1;
    }

    private void setupListeners() {
        tvSubtitle.setOnClickListener(v -> showSettingsDialog());
        tvEndsBanner.setOnClickListener(v -> speakFullTableSummary());

        btnSpeakTable.setOnClickListener(v -> {
            sound.playTap();
            speakFullTableSummary();
        });

        btnDoubleCombo.setOnClickListener(v -> onDoubleComboButtonClicked());
        btnBoneyardOrPass.setOnClickListener(v -> onBoneyardOrPassClicked());

        btnNewGame.setOnClickListener(v -> confirmNewMatch());

        btnSettings.setOnClickListener(v -> showSettingsDialog());

        btnSoundToggle.setOnClickListener(v -> {
            boolean next = !sound.isEnabled();
            sound.setEnabled(next);
            updateSoundButton();
            if (next) sound.playTap();
            announce(next ? "Звук включён" : "Звук выключен");
            savePreferences();
        });

        btnRules.setOnClickListener(v -> showRulesDialog());
    }

    private void focusEndsBannerForTalkBack() {
        if (tvEndsBanner == null) return;
        mainHandler.postDelayed(() -> {
            if (isFinishing()) return;
            tvEndsBanner.requestFocus();
            tvEndsBanner.sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_FOCUSED);
        }, 350);
    }

    private void announceRoundStart() {
        int starter = engine.getCurrentTurn();
        String who = (starter == DominoEngine.PLAYER_HUMAN)
                ? "Ваш первый ход."
                : ("Первым ходит " + engine.getPlayerName(starter) + ".");
        announce("Раунд " + engine.getRoundNumber() + ". " + who);
    }

    /**
     * Краткая озвучка ТОЛЬКО открытых концов стола (закрытые не проговариваются).
     * Если открытых веток > 4 (в режиме «Плюс от каждого дубля»), группирует одинаковые концы.
     */
    private String spokenPipName(int v) {
        return (v == 0) ? "пусто" : String.valueOf(v);
    }

    private String spokenMovesCount(int count) {
        if (count == 2) return "два хода";
        if (count == 3) return "три хода";
        if (count == 4) return "четыре хода";
        return count + " ходов";
    }

    private String describeOpenEndsSpoken() {
        if (engine.isTableEmpty()) {
            return "Стол пуст.";
        }
        List<DominoEngine.Branch> branches = engine.getBranches();
        int openCount = engine.getOpenBranchCount();
        if (openCount == 0) {
            return "Все ветки закрыты.";
        }

        int[] counts = new int[7];
        List<Integer> order = new ArrayList<>();
        for (DominoEngine.Branch b : branches) {
            if (!b.closed && b.openValue >= 0 && b.openValue <= 6) {
                if (counts[b.openValue] == 0) {
                    order.add(b.openValue);
                }
                counts[b.openValue]++;
            }
        }
        StringBuilder sb = new StringBuilder("Концы: ");
        int sz = order.size();
        for (int i = 0; i < sz; i++) {
            int v = order.get(i);
            if (i > 0) {
                if (i == sz - 1) {
                    sb.append(" и ");
                } else {
                    sb.append(", ");
                }
            }
            sb.append(spokenPipName(v));
            if (counts[v] > 1) {
                sb.append(" — ").append(spokenMovesCount(counts[v]));
            }
        }
        sb.append(".");
        return sb.toString();
    }

    private void speakFullTableSummary() {
        StringBuilder sb = new StringBuilder();
        sb.append(describeOpenEndsSpoken()).append(" ");
        if (engine.getBoneyardCount() > 0) {
            sb.append("Базар: ").append(engine.getBoneyardCount()).append(". ");
        }

        if (engine.getRoundState() == DominoEngine.ROUND_PLAYING) {
            if (engine.getCurrentTurn() == DominoEngine.PLAYER_HUMAN) {
                List<DominoEngine.Tile> playable = engine.getPlayableHumanTiles();
                if (playable.isEmpty()) {
                    sb.append(engine.getBoneyardCount() > 0
                            ? "Подходящих нет, берите базар."
                            : "Подходящих нет, нажмите Пас.");
                } else {
                    sb.append("Подходят: ");
                    for (int i = 0; i < playable.size(); i++) {
                        if (i > 0) sb.append(", ");
                        sb.append(playable.get(i).toSpokenName());
                    }
                    sb.append(".");
                }
            } else {
                sb.append("Ходит ").append(engine.getPlayerName(engine.getCurrentTurn())).append(".");
            }
        }
        announce(sb.toString());
    }

    private void onHumanTileClicked(final DominoEngine.Tile tile) {
        if (aiBusy || engine.getRoundState() != DominoEngine.ROUND_PLAYING) return;
        if (engine.getCurrentTurn() != DominoEngine.PLAYER_HUMAN) {
            announce("Сейчас ходит " + engine.getPlayerName(engine.getCurrentTurn()) + ".");
            return;
        }

        if (engine.isTableEmpty()) {
            performHumanPlay(tile, 0, false);
            return;
        }

        List<Integer> validBranches = engine.getValidBranchesForTile(tile);
        if (validBranches.isEmpty()) {
            announce(tile.toSpokenName() + " не подходит. " + describeOpenEndsSpoken());
            return;
        }

        // Убираем дубликаты по цифре конца (чтобы при 3 одинаковых концах «3» не показывать 3 одинаковых пункта)
        List<Integer> uniqueValBranches = new ArrayList<>();
        Set<Integer> seenOpenValues = new HashSet<>();
        for (int bIdx : validBranches) {
            int val = engine.getBranch(bIdx).openValue;
            if (!seenOpenValues.contains(val)) {
                seenOpenValues.add(val);
                uniqueValBranches.add(bIdx);
            }
        }

        boolean canCloseOption = allowDoubleClose && tile.isDouble();
        List<DominoEngine.DoubleCombo> doubleCombos = tile.isDouble()
                ? engine.getDoubleCombosWith(DominoEngine.PLAYER_HUMAN, tile)
                : new ArrayList<>();

        if (uniqueValBranches.size() == 1 && !canCloseOption && doubleCombos.isEmpty()) {
            performHumanPlay(tile, uniqueValBranches.get(0), false);
            return;
        }

        final List<String> labels = new ArrayList<>();
        final List<Integer> optionBranches = new ArrayList<>();
        final List<Boolean> optionClose = new ArrayList<>();
        final List<DominoEngine.DoubleCombo> optionCombo = new ArrayList<>();

        for (DominoEngine.DoubleCombo combo : doubleCombos) {
            DominoEngine.Branch b1 = engine.getBranch(combo.branch1);
            DominoEngine.Branch b2 = engine.getBranch(combo.branch2);
            labels.add("Двойной ход сразу: " + combo.tile1.a + "–" + combo.tile1.b
                    + " (на " + b1.openValue + ") + "
                    + combo.tile2.a + "–" + combo.tile2.b
                    + " (на " + b2.openValue + ")");
            optionBranches.add(-1);
            optionClose.add(false);
            optionCombo.add(combo);
        }

        for (int bIdx : uniqueValBranches) {
            DominoEngine.Branch b = engine.getBranch(bIdx);
            int need = b.openValue;
            int newVal = (tile.a == need) ? tile.b : tile.a;

            if (tile.isDouble()) {
                String plusHint = (dirMode == DominoEngine.DIR_MODE_ALL_DOUBLES_PLUS)
                        ? " — плюс (+2 ветки)" : " (обычно)";
                labels.add("На " + need + " (" + b.name + ")" + plusHint);
            } else {
                labels.add("На " + need + " (" + b.name + ") → станет " + newVal);
            }
            optionBranches.add(bIdx);
            optionClose.add(false);
            optionCombo.add(null);

            if (canCloseOption) {
                labels.add("Закрыть ветку на " + need + " (" + b.name + ") — перевёрнутым");
                optionBranches.add(bIdx);
                optionClose.add(true);
                optionCombo.add(null);
            }
        }

        new AlertDialog.Builder(this)
                .setTitle("Куда положить " + tile.toSpokenName() + "?")
                .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                    DominoEngine.DoubleCombo combo = optionCombo.get(which);
                    if (combo != null) {
                        promptDoubleComboOptions(combo);
                    } else {
                        performHumanPlay(tile, optionBranches.get(which), optionClose.get(which));
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void onDoubleComboButtonClicked() {
        if (aiBusy || engine.getRoundState() != DominoEngine.ROUND_PLAYING) return;
        if (engine.getCurrentTurn() != DominoEngine.PLAYER_HUMAN) return;

        List<DominoEngine.DoubleCombo> combos = engine.getAllDoubleCombos(DominoEngine.PLAYER_HUMAN);
        if (combos.isEmpty()) {
            btnDoubleCombo.setVisibility(View.GONE);
            return;
        }
        if (combos.size() == 1) {
            promptDoubleComboOptions(combos.get(0));
            return;
        }
        String[] labels = new String[combos.size()];
        for (int i = 0; i < combos.size(); i++) {
            DominoEngine.DoubleCombo c = combos.get(i);
            labels[i] = c.tile1.a + "–" + c.tile1.b + " + " + c.tile2.a + "–" + c.tile2.b;
        }
        new AlertDialog.Builder(this)
                .setTitle("Выберите двойной ход")
                .setItems(labels, (d, which) -> promptDoubleComboOptions(combos.get(which)))
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void promptDoubleComboOptions(final DominoEngine.DoubleCombo combo) {
        if (!allowDoubleClose) {
            performHumanDoubleCombo(combo, false, false);
            return;
        }
        String t1 = combo.tile1.a + "–" + combo.tile1.b;
        String t2 = combo.tile2.a + "–" + combo.tile2.b;
        String[] options = {
                "Оба открыто: " + t1 + " и " + t2,
                t1 + " закрыть + " + t2 + " открыто",
                t1 + " открыто + " + t2 + " закрыть",
                "Оба закрыть: " + t1 + " и " + t2
        };
        new AlertDialog.Builder(this)
                .setTitle("Двойной ход: " + t1 + " и " + t2)
                .setItems(options, (d, which) -> {
                    boolean c1 = (which == 1 || which == 3);
                    boolean c2 = (which == 2 || which == 3);
                    performHumanDoubleCombo(combo, c1, c2);
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void performHumanDoubleCombo(DominoEngine.DoubleCombo combo, boolean close1, boolean close2) {
        if (!engine.playTwoDoubles(DominoEngine.PLAYER_HUMAN, combo, close1, close2)) return;
        sound.playDoubleCombo();
        refreshAllUI();

        String s1 = combo.tile1.toSpokenName() + (close1 ? " (закрыто)" : "");
        String s2 = combo.tile2.toSpokenName() + (close2 ? " (закрыто)" : "");
        String plusMsg = (engine.getLastSpawnedCount() > 0)
                ? (" Открыто новых веток: " + engine.getLastSpawnedCount() + ".") : "";
        String spoken = "Двойной ход! Вы поставили " + s1 + " и " + s2 + "."
                + plusMsg + " " + describeOpenEndsSpoken();

        if (engine.getRoundState() != DominoEngine.ROUND_PLAYING) {
            handleRoundOver(spoken);
        } else {
            announce(spoken);
            scheduleAiStep();
        }
    }

    private void performHumanPlay(DominoEngine.Tile tile, int branchIndex, boolean closeBranch) {
        boolean wasEmpty = engine.isTableEmpty();
        DominoEngine.Branch targetBranch = engine.getBranch(branchIndex);
        String branchLabel = (targetBranch != null) ? targetBranch.name : "";

        if (!engine.playTile(DominoEngine.PLAYER_HUMAN, tile, branchIndex, closeBranch)) return;

        sound.playTilePlace();
        refreshAllUI();
        if (!wasEmpty && (branchIndex == 0 || branchIndex == 1)) {
            scrollChainToSide(branchIndex);
        }

        String plusMsg = (engine.getLastSpawnedCount() > 0) ? " Плюс — открыты новые ветки!" : "";
        String spoken;
        if (wasEmpty) {
            spoken = "Вы поставили " + tile.toSpokenName() + "." + plusMsg + " " + describeOpenEndsSpoken();
        } else if (closeBranch) {
            spoken = "Вы закрыли " + branchLabel + " дублем " + tile.toSpokenName()
                    + ". " + describeOpenEndsSpoken();
        } else {
            spoken = "Вы поставили " + tile.toSpokenName() + " " + branchLabel
                    + "." + plusMsg + " " + describeOpenEndsSpoken();
        }

        if (engine.getRoundState() != DominoEngine.ROUND_PLAYING) {
            handleRoundOver(spoken);
        } else {
            announce(spoken);
            scheduleAiStep();
        }
    }

    private void onBoneyardOrPassClicked() {
        if (aiBusy || engine.getRoundState() != DominoEngine.ROUND_PLAYING) return;
        if (engine.getCurrentTurn() != DominoEngine.PLAYER_HUMAN) {
            announce("Сейчас ходит " + engine.getPlayerName(engine.getCurrentTurn()) + ".");
            return;
        }

        if (engine.hasPlayableTile(DominoEngine.PLAYER_HUMAN)) {
            List<DominoEngine.Tile> playable = engine.getPlayableHumanTiles();
            announce("Есть ход: " + playable.get(0).toSpokenName() + ".");
            return;
        }

        if (engine.getBoneyardCount() > 0) {
            DominoEngine.Tile drawn = engine.drawFromBoneyard(DominoEngine.PLAYER_HUMAN);
            sound.playDraw();
            refreshAllUI();
            if (drawn != null) {
                boolean fits = engine.canPlayTile(drawn);
                String msg = "Взяли из базара " + drawn.toSpokenName() + ". "
                        + (fits ? "Подходит!" : "Не подходит. Базар: " + engine.getBoneyardCount() + ".");
                announce(msg);
            }
        } else {
            if (engine.passTurn(DominoEngine.PLAYER_HUMAN)) {
                sound.playPass();
                refreshAllUI();
                if (engine.getRoundState() != DominoEngine.ROUND_PLAYING) {
                    handleRoundOver("Пас.");
                } else {
                    announce("Пас. Ходит " + engine.getPlayerName(engine.getCurrentTurn()) + ".");
                    scheduleAiStep();
                }
            }
        }
    }

    private void scheduleAiStep() {
        aiBusy = true;
        refreshStatusBanner();

        int delay = BOT_DELAY_MS[botSpeedIdx];

        mainHandler.postDelayed(() -> {
            if (isFinishing() || engine.getRoundState() != DominoEngine.ROUND_PLAYING) {
                aiBusy = false;
                return;
            }
            int botIdx = engine.getCurrentTurn();
            if (botIdx == DominoEngine.PLAYER_HUMAN) {
                aiBusy = false;
                refreshAllUI();
                focusEndsBannerForTalkBack();
                return;
            }

            String botName = engine.getPlayerName(botIdx);

            DominoEngine.DoubleCombo combo = engine.chooseAiDoubleCombo(botIdx);
            if (combo != null && engine.playTwoDoubles(botIdx, combo)) {
                sound.playDoubleCombo();
                refreshAllUI();
                String msg = botName + " сделал двойной ход: " + combo.tile1.toSpokenName()
                        + " и " + combo.tile2.toSpokenName() + ". " + describeOpenEndsSpoken();
                finishBotAction(msg);
                return;
            }

            if (engine.hasPlayableTile(botIdx)) {
                DominoEngine.MoveChoice choice = engine.chooseAiMove(botIdx, difficulty);
                boolean wasEmpty = engine.isTableEmpty();
                DominoEngine.Branch targetB = (choice != null) ? engine.getBranch(choice.branchIndex) : null;
                String bLabel = (targetB != null) ? targetB.name : "";

                if (choice != null && engine.playTile(botIdx, choice.tile, choice.branchIndex, choice.closeBranch)) {
                    sound.playTilePlace();
                    refreshAllUI();
                    if (!wasEmpty && (choice.branchIndex == 0 || choice.branchIndex == 1)) {
                        scrollChainToSide(choice.branchIndex);
                    }

                    String plusMsg = (engine.getLastSpawnedCount() > 0) ? " Плюс!" : "";
                    String msg;
                    if (wasEmpty) {
                        msg = botName + " поставил " + choice.tile.toSpokenName() + "." + plusMsg + " " + describeOpenEndsSpoken();
                    } else if (choice.closeBranch) {
                        msg = botName + " закрыл " + bLabel + " дублем " + choice.tile.toSpokenName()
                                + ". " + describeOpenEndsSpoken();
                    } else {
                        msg = botName + " поставил " + choice.tile.toSpokenName() + " " + bLabel
                                + "." + plusMsg + " " + describeOpenEndsSpoken();
                    }
                    finishBotAction(msg);
                    return;
                }
            }

            if (engine.getBoneyardCount() > 0) {
                engine.drawFromBoneyard(botIdx);
                sound.playDraw();
                refreshAllUI();
                announce(botName + " взял из базара.");
                scheduleAiStep();
            } else {
                engine.passTurn(botIdx);
                sound.playPass();
                refreshAllUI();
                finishBotAction(botName + " сказал пас.");
            }
        }, delay);
    }

    private void finishBotAction(String msg) {
        if (engine.getRoundState() != DominoEngine.ROUND_PLAYING) {
            aiBusy = false;
            handleRoundOver(msg);
        } else if (engine.getCurrentTurn() == DominoEngine.PLAYER_HUMAN) {
            aiBusy = false;
            refreshAllUI();
            if (autoSpeakOnTurn) {
                List<DominoEngine.Tile> myPlayable = engine.getPlayableHumanTiles();
                if (myPlayable.isEmpty()) {
                    msg += (engine.getBoneyardCount() > 0)
                            ? " Ваш ход, берите базар."
                            : " Ваш ход, нажмите Пас.";
                } else {
                    msg += " Ваш ход.";
                    if (!engine.getAllDoubleCombos(DominoEngine.PLAYER_HUMAN).isEmpty()) {
                        msg += " Доступен двойной ход дублями!";
                    }
                }
            }
            announce(msg);
            focusEndsBannerForTalkBack();
        } else {
            announce(msg);
            scheduleAiStep();
        }
    }

    private void handleRoundOver(String prefixSpoken) {
        int state = engine.getRoundState();
        int winner = engine.getRoundWinnerIndex();
        int nextStarter = (winner >= 0) ? winner : DominoEngine.PLAYER_HUMAN;

        String title;
        StringBuilder detail = new StringBuilder();
        if (state == DominoEngine.ROUND_DOMINO_WIN) {
            if (winner == DominoEngine.PLAYER_HUMAN) {
                title = "Вы выиграли раунд!";
                detail.append("Вы выложили все костяшки (+0 вам).\n");
                sound.playWin();
            } else {
                title = engine.getPlayerName(winner) + " выиграл раунд";
                detail.append(engine.getPlayerName(winner)).append(" выложил все костяшки (+0 ему).\n");
                sound.playLose();
            }
        } else {
            title = engine.wasFinishedByAllClosed() ? "Все ветки закрыты — Рыба!" : "Рыба!";
            detail.append("Подсчёт оставшихся очков на руках:\n");
            if (winner == DominoEngine.PLAYER_HUMAN) sound.playWin();
            else if (winner > 0) sound.playLose();
            else sound.playPass();
        }

        String specialNote = engine.getRoundSpecialNote();
        if (!specialNote.isEmpty()) {
            detail.append("\n").append(specialNote).append("\n\n");
        }

        boolean singleRound = (scoreLimit <= 0);
        List<String> newlyEliminatedNames = new ArrayList<>();

        for (int p = 0; p < engine.getPlayerCount(); p++) {
            if (engine.isEliminated(p)) {
                detail.append("• ").append(engine.getPlayerName(p)).append(": выбыл ранее\n");
                continue;
            }
            int total = engine.getPenaltyScore(p);
            boolean outNow = (!singleRound && total >= scoreLimit) || engine.isRoundInstantKozel(p);
            if (outNow) {
                engine.setEliminated(p, true);
                newlyEliminatedNames.add(engine.getPlayerName(p));
            }
            detail.append("• ").append(engine.getPlayerName(p))
                    .append(": +").append(engine.getLastPenaltyAdded(p))
                    .append(" очк. (всего ").append(total).append(")")
                    .append(outNow ? " — ВЫБЫЛ!" : "")
                    .append("\n");
        }

        int activeLeft = engine.getActivePlayerCount();
        boolean humanOut = engine.isEliminated(DominoEngine.PLAYER_HUMAN);
        boolean matchFinished = singleRound || humanOut || (activeLeft <= 1);

        if (!newlyEliminatedNames.isEmpty() && !matchFinished) {
            detail.append("\nВыбыл: ").append(String.join(", ", newlyEliminatedNames))
                    .append(". Оставшиеся игроки продолжают матч!\n");
        }

        if (matchFinished) {
            if (!singleRound) {
                if (humanOut) {
                    title = "Вы выбыли из матча!";
                    matchLosses++;
                    sound.playLose();
                } else {
                    title = "Поздравляем! Вы победили в матче!";
                    matchWins++;
                    sound.playWin();
                }
            } else {
                if (winner == DominoEngine.PLAYER_HUMAN) matchWins++;
                else if (winner > 0) matchLosses++;
            }
            savePreferences();
        }

        detail.append("\nСтатистика матчей: Победы ").append(matchWins)
                .append(" • Поражения ").append(matchLosses);

        announce(prefixSpoken + " " + title);

        final int starterForNext = engine.isEliminated(nextStarter) ? -1 : nextStarter;
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(detail.toString())
                .setCancelable(false);

        if (matchFinished) {
            builder.setPositiveButton("Новый матч", (d, w) -> startNewMatch());
        } else {
            builder.setPositiveButton("Следующий раунд", (d, w) -> {
                engine.incrementRoundNumber();
                engine.startNewRound(starterForNext);
                refreshAllUI();
                announceRoundStart();
                if (engine.getCurrentTurn() != DominoEngine.PLAYER_HUMAN) {
                    scheduleAiStep();
                } else {
                    focusEndsBannerForTalkBack();
                }
            });
        }
        builder.setNegativeButton("Посмотреть стол", null);
        builder.show();
    }

    private void confirmNewMatch() {
        new AlertDialog.Builder(this)
                .setTitle("Новая игра")
                .setMessage("Начать новый матч с обнулением счёта?")
                .setPositiveButton("Начать", (d, w) -> startNewMatch())
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void startNewMatch() {
        aiBusy = false;
        engine.setRules(playerCount, dirMode, allowDoubleClose, kozelSpecials);
        engine.startNewMatch();
        refreshAllUI();
        sound.playTap();
        announceRoundStart();
        if (engine.getCurrentTurn() != DominoEngine.PLAYER_HUMAN) {
            scheduleAiStep();
        } else {
            focusEndsBannerForTalkBack();
        }
    }

    private void showSettingsDialog() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, pad / 2);

        final String[] playerOptions = {"2 игрока (Вы + Игрок 1)", "3 игрока (Вы + Игрок 1–2)", "4 игрока (Вы + Игрок 1–3)"};
        final String[] tileStyles = {
                "Тёмные с жёлтыми точками (макс. контраст)",
                "Белые с жёлтыми точками (для слабовидящих)",
                "Классические светлые (цветные точки)"
        };
        final String[] diffs = {"Лёгкий (Новичок)", "Средний (Любитель)", "Сложный (Мастер)"};
        final String[] themes = {"Зелёное сукно", "Тёплое дерево", "Тёмный графит"};

        final int[] tempPlayers = {playerCount};
        final int[] tempDirMode = {dirMode};
        final int[] tempStyle = {tileStyle};
        final int[] tempSpeed = {botSpeedIdx};
        final boolean[] tempKozel = {kozelSpecials};
        final int[] tempDiff = {difficulty};
        final int[] tempLimitIdx = {indexForScoreLimit(scoreLimit)};
        final boolean[] tempDoubleClose = {allowDoubleClose};
        final int[] tempTheme = {tableTheme};
        final boolean[] tempAutoSpeak = {autoSpeakOnTurn};

        addSettingButton(container, "Направления: " + DIR_MODE_LABELS[tempDirMode[0]], v ->
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Режим направлений стола")
                        .setSingleChoiceItems(DIR_MODE_LABELS, tempDirMode[0], (d, which) -> {
                            tempDirMode[0] = which;
                            ((Button) v).setText("Направления: " + DIR_MODE_LABELS[which]);
                            d.dismiss();
                        }).show());

        addSettingButton(container, "Игроков: " + tempPlayers[0], v ->
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Количество игроков за столом")
                        .setSingleChoiceItems(playerOptions, tempPlayers[0] - 2, (d, which) -> {
                            tempPlayers[0] = which + 2;
                            ((Button) v).setText("Игроков: " + tempPlayers[0]);
                            d.dismiss();
                        }).show());

        addSettingButton(container, "Скорость соперников: " + BOT_SPEED_LABELS[tempSpeed[0]], v ->
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Скорость ходов соперников")
                        .setSingleChoiceItems(BOT_SPEED_LABELS, tempSpeed[0], (d, which) -> {
                            tempSpeed[0] = which;
                            ((Button) v).setText("Скорость соперников: " + BOT_SPEED_LABELS[which]);
                            d.dismiss();
                        }).show());

        addSettingButton(container, "Стиль костяшек: " + tileStyles[tempStyle[0]], v ->
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Стиль и контрастность костяшек")
                        .setSingleChoiceItems(tileStyles, tempStyle[0], (d, which) -> {
                            tempStyle[0] = which;
                            ((Button) v).setText("Стиль костяшек: " + tileStyles[which]);
                            d.dismiss();
                        }).show());

        addSettingButton(container, "Лимит счёта: " + SCORE_LIMIT_LABELS[tempLimitIdx[0]], v ->
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Выберите счёт выбывания")
                        .setSingleChoiceItems(SCORE_LIMIT_LABELS, tempLimitIdx[0], (d, which) -> {
                            tempLimitIdx[0] = which;
                            ((Button) v).setText("Лимит счёта: " + SCORE_LIMIT_LABELS[which]);
                            d.dismiss();
                        }).show());

        addSettingButton(container, "Штрафы «Козла» (0–0 и 6–6): " + (tempKozel[0] ? "Вкл" : "Выкл"), v -> {
            tempKozel[0] = !tempKozel[0];
            ((Button) v).setText("Штрафы «Козла» (0–0 и 6–6): " + (tempKozel[0] ? "Вкл" : "Выкл"));
        });

        addSettingButton(container, "Закрывать ветку дублем (Чапана): " + (tempDoubleClose[0] ? "Вкл" : "Выкл"), v -> {
            tempDoubleClose[0] = !tempDoubleClose[0];
            ((Button) v).setText("Закрывать ветку дублем (Чапана): " + (tempDoubleClose[0] ? "Вкл" : "Выкл"));
        });

        addSettingButton(container, "Сложность соперников: " + diffs[tempDiff[0]], v ->
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Сложность соперников")
                        .setSingleChoiceItems(diffs, tempDiff[0], (d, which) -> {
                            tempDiff[0] = which;
                            ((Button) v).setText("Сложность соперников: " + diffs[which]);
                            d.dismiss();
                        }).show());

        addSettingButton(container, "Тема стола: " + themes[tempTheme[0]], v ->
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Оформление стола")
                        .setSingleChoiceItems(themes, tempTheme[0], (d, which) -> {
                            tempTheme[0] = which;
                            ((Button) v).setText("Тема стола: " + themes[which]);
                            d.dismiss();
                        }).show());

        addSettingButton(container, "Автоподсказка при ходе (TalkBack): " + (tempAutoSpeak[0] ? "Вкл" : "Выкл"), v -> {
            tempAutoSpeak[0] = !tempAutoSpeak[0];
            ((Button) v).setText("Автоподсказка при ходе (TalkBack): " + (tempAutoSpeak[0] ? "Вкл" : "Выкл"));
        });

        ScrollView scroll = new ScrollView(this);
        scroll.addView(container);

        new AlertDialog.Builder(this)
                .setTitle("Настройки домино")
                .setView(scroll)
                .setPositiveButton("Применить", (dialog, which) -> {
                    int newLimit = SCORE_LIMIT_VALUES[tempLimitIdx[0]];
                    boolean rulesChanged = (playerCount != tempPlayers[0])
                            || (dirMode != tempDirMode[0])
                            || (allowDoubleClose != tempDoubleClose[0])
                            || (kozelSpecials != tempKozel[0])
                            || (scoreLimit != newLimit);
                    playerCount = tempPlayers[0];
                    dirMode = tempDirMode[0];
                    tileStyle = tempStyle[0];
                    botSpeedIdx = tempSpeed[0];
                    kozelSpecials = tempKozel[0];
                    difficulty = tempDiff[0];
                    scoreLimit = newLimit;
                    allowDoubleClose = tempDoubleClose[0];
                    tableTheme = tempTheme[0];
                    autoSpeakOnTurn = tempAutoSpeak[0];
                    savePreferences();
                    applyTableTheme();
                    if (rulesChanged) {
                        startNewMatch();
                    } else {
                        refreshAllUI();
                        announce("Настройки сохранены");
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void addSettingButton(LinearLayout parent, String text, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = (int) (8 * getResources().getDisplayMetrics().density);
        b.setLayoutParams(lp);
        b.setOnClickListener(listener);
        parent.addView(b);
    }

    private void showRulesDialog() {
        String text = "Правила «Домино UMEDJON» v1.5.2:\n\n"
                + "• Режим «Плюс от каждого дубля»: каждый незакрытый дубль (6–6, 5–5, 3–3 и т. д.) открывает +2 новые боковые ветки (всего 3 выхода от дубля). Также в Настройках доступны 4 стороны и классические 2 стороны.\n"
                + "• Когда на руках есть 2 подходящих дубля, над костяшками появляется жёлтая кнопка «Двойной ход» для постановки обоих дублей в одно нажатие.\n"
                + "• Игра на выбывание (2, 3 или 4 игрока), спецправила «Козла» (0–0 и 6–6), закрытие ветки дублем (Чапана), скорость соперников до 5 сек и 3 стиля костяшек.\n\n"
                + "Статистика матчей: Победы " + matchWins + " • Поражения " + matchLosses + "\n"
                + "Разработчик: UMEDJON • Версия 1.5.2";

        new AlertDialog.Builder(this)
                .setTitle("Правила и о приложении")
                .setMessage(text)
                .setPositiveButton("Понятно", null)
                .show();
    }

    private void applyTableTheme() {
        if (tableTheme == THEME_WOOD) {
            tableContainer.setBackgroundColor(Color.parseColor("#4E342E"));
        } else if (tableTheme == THEME_SLATE) {
            tableContainer.setBackgroundColor(Color.parseColor("#263238"));
        } else {
            tableContainer.setBackgroundColor(Color.parseColor("#1B5E3A"));
        }
    }

    private void refreshAllUI() {
        updateSubtitle();
        updateSoundButton();
        refreshStatusBanner();
        refreshScoreAndEnds();
        refreshTableVisuals();
        refreshHandGrid();
        refreshActionButton();
    }

    private void updateSubtitle() {
        String dirName = (dirMode == DominoEngine.DIR_MODE_ALL_DOUBLES_PLUS) ? "Плюс+"
                : (dirMode == DominoEngine.DIR_MODE_FOUR_FIRST ? "4 стор." : "2 стор.");
        String limitText = (scoreLimit > 0) ? ("До " + scoreLimit) : "1 раунд";
        tvSubtitle.setText(engine.getActivePlayerCount() + "/" + playerCount + " игр. • " + dirName + " • " + limitText);
        tvSubtitle.setContentDescription("Режим: " + playerCount + " игрока, " + DIR_MODE_LABELS[dirMode] + ", " + limitText + ". Настройки.");
    }

    private void updateSoundButton() {
        btnSoundToggle.setText(sound.isEnabled() ? "Звук: Вкл" : "Звук: Выкл");
    }

    private void refreshStatusBanner() {
        if (engine.getRoundState() != DominoEngine.ROUND_PLAYING) {
            tvTurnStatus.setText("Раунд " + engine.getRoundNumber() + " завершён");
            tvTurnStatus.setTextColor(Color.parseColor("#FFE082"));
            return;
        }
        int turn = engine.getCurrentTurn();
        if (aiBusy || turn != DominoEngine.PLAYER_HUMAN) {
            tvTurnStatus.setText("Ходит " + engine.getPlayerName(turn) + "...");
            tvTurnStatus.setTextColor(Color.parseColor("#80DEEA"));
            return;
        }
        if (engine.hasPlayableTile(DominoEngine.PLAYER_HUMAN)) {
            tvTurnStatus.setText("Ваш ход");
            tvTurnStatus.setTextColor(Color.parseColor("#A5D6A7"));
        } else if (engine.getBoneyardCount() > 0) {
            tvTurnStatus.setText("Нет хода — возьмите из базара");
            tvTurnStatus.setTextColor(Color.parseColor("#FFCC80"));
        } else {
            tvTurnStatus.setText("Нет хода — нажмите Пас");
            tvTurnStatus.setTextColor(Color.parseColor("#FFAB91"));
        }
    }

    private void refreshScoreAndEnds() {
        StringBuilder sc = new StringBuilder();
        for (int p = 0; p < engine.getPlayerCount(); p++) {
            if (p > 0) sc.append(" • ");
            if (engine.isEliminated(p)) {
                sc.append(engine.getPlayerShortName(p)).append(" ✕");
            } else {
                sc.append(engine.getPlayerShortName(p)).append(" ")
                        .append(engine.getPenaltyScore(p))
                        .append("(").append(engine.getHandCount(p)).append(")");
            }
        }
        if (engine.getBoneyardCount() > 0 || engine.getActivePlayerCount() < 4) {
            sc.append(" • Базар: ").append(engine.getBoneyardCount());
        }
        tvScoreSummary.setText(sc.toString());

        if (engine.isTableEmpty()) {
            tvEndsBanner.setText("Стол пуст — положите первую костяшку");
            tvEndsBanner.setContentDescription("Стол пуст.");
        } else {
            List<DominoEngine.Branch> branches = engine.getBranches();
            if (branches.size() <= 4) {
                StringBuilder sb = new StringBuilder();
                DominoEngine.Branch b0 = branches.get(0);
                DominoEngine.Branch b1 = branches.get(1);
                sb.append("Слева: [").append(b0.closed ? "✕" : b0.openValue).append("]  •  ")
                        .append("Справа: [").append(b1.closed ? "✕" : b1.openValue).append("]");
                if (branches.size() >= 4) {
                    DominoEngine.Branch b2 = branches.get(2);
                    DominoEngine.Branch b3 = branches.get(3);
                    sb.append("\nСверху: [").append(b2.closed ? "✕" : b2.openValue).append("]  •  ")
                            .append("Снизу: [").append(b3.closed ? "✕" : b3.openValue).append("]");
                }
                tvEndsBanner.setText(sb.toString());
            } else {
                int[] counts = new int[7];
                for (DominoEngine.Branch b : branches) {
                    if (!b.closed && b.openValue >= 0 && b.openValue <= 6) {
                        counts[b.openValue]++;
                    }
                }
                StringBuilder sb = new StringBuilder("Открыто (").append(engine.getOpenBranchCount()).append("): ");
                boolean first = true;
                for (int v = 0; v <= 6; v++) {
                    if (counts[v] == 0) continue;
                    if (!first) sb.append("  ");
                    first = false;
                    sb.append("[").append(v).append(counts[v] > 1 ? ("×" + counts[v]) : "").append("]");
                }
                tvEndsBanner.setText(sb.toString());
            }
            tvEndsBanner.setContentDescription(describeOpenEndsSpoken());
        }
    }

    private void refreshTableVisuals() {
        chainLayout.removeAllViews();
        verticalBranchesLayout.removeAllViews();
        float d = getResources().getDisplayMetrics().density;

        if (engine.isTableEmpty()) {
            verticalBranchesLayout.setVisibility(View.GONE);
            TextView empty = new TextView(this);
            empty.setText("Костяшки на столе появятся здесь");
            empty.setTextColor(Color.parseColor("#CCFFFFFF"));
            empty.setTextSize(14f);
            empty.setPadding((int) (16 * d), (int) (20 * d), (int) (16 * d), (int) (20 * d));
            chainLayout.addView(empty);
            return;
        }

        List<DominoEngine.Branch> branches = engine.getBranches();

        // Основная горизонтальная ось: Ветка 0 (Слева) <- Центр -> Ветка 1 (Справа)
        List<DominoEngine.PlacedTile> leftTiles = branches.get(0).tiles;
        for (int i = leftTiles.size() - 1; i >= 0; i--) {
            DominoEngine.PlacedTile pt = leftTiles.get(i);
            boolean isTip = (i == leftTiles.size() - 1);
            boolean highlight = isTip && engine.getLastPlayedBranchIndex() == 0;
            addTableTile(chainLayout, pt.outerVal, pt.innerVal, pt.isDouble, highlight, pt.closedDouble, d);
        }

        DominoEngine.PlacedTile center = engine.getCenterTile();
        addTableTile(chainLayout, center.innerVal, center.outerVal, center.isDouble,
                engine.getLastPlayedBranchIndex() == -1, false, d);

        List<DominoEngine.PlacedTile> rightTiles = branches.get(1).tiles;
        for (int i = 0; i < rightTiles.size(); i++) {
            DominoEngine.PlacedTile pt = rightTiles.get(i);
            boolean isTip = (i == rightTiles.size() - 1);
            boolean highlight = isTip && engine.getLastPlayedBranchIndex() == 1;
            addTableTile(chainLayout, pt.innerVal, pt.outerVal, pt.isDouble, highlight, pt.closedDouble, d);
        }

        // Дополнительные ветки (Сверху, Снизу, и все новые «+» ветки от дублей)
        boolean anyExtra = false;
        for (int bIdx = 2; bIdx < branches.size(); bIdx++) {
            DominoEngine.Branch b = branches.get(bIdx);
            if (!b.tiles.isEmpty()) {
                anyExtra = true;
                addExtraBranchRow(b.title + ":", bIdx, b.tiles, d);
            }
        }
        verticalBranchesLayout.setVisibility(anyExtra ? View.VISIBLE : View.GONE);
    }

    private void addExtraBranchRow(String label, int branchIdx, List<DominoEngine.PlacedTile> tiles, float d) {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding((int) (4 * d), (int) (2 * d), (int) (4 * d), (int) (2 * d));

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(Color.parseColor("#FFE082"));
        tv.setTextSize(11f);
        tv.setPadding(0, 0, (int) (6 * d), 0);
        row.addView(tv);

        for (int i = 0; i < tiles.size(); i++) {
            DominoEngine.PlacedTile pt = tiles.get(i);
            boolean isTip = (i == tiles.size() - 1);
            boolean highlight = isTip && engine.getLastPlayedBranchIndex() == branchIdx;
            addTableTile(row, pt.innerVal, pt.outerVal, pt.isDouble, highlight, pt.closedDouble, d * 0.78f);
        }

        hsv.addView(row);
        verticalBranchesLayout.addView(hsv);
    }

    private void addTableTile(
            LinearLayout parent,
            int valA, int valB,
            boolean isDouble,
            boolean highlight,
            boolean closedBack,
            float scale) {
        int tileW = (int) ((isDouble ? 38 : 66) * scale);
        int tileH = (int) ((isDouble ? 66 : 38) * scale);
        DominoTileView view = new DominoTileView(
                this, valA, valB, !isDouble, false, highlight, false, closedBack, tileStyle, "");
        view.setFocusable(false);
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(tileW, tileH);
        lp.gravity = Gravity.CENTER_VERTICAL;
        lp.setMargins((int) (2 * scale), (int) (3 * scale), (int) (2 * scale), (int) (3 * scale));
        view.setLayoutParams(lp);
        parent.addView(view);
    }

    private void scrollChainToSide(final int branchIdx) {
        chainScrollView.post(() -> {
            if (branchIdx == 0) {
                chainScrollView.fullScroll(View.FOCUS_LEFT);
            } else {
                chainScrollView.fullScroll(View.FOCUS_RIGHT);
            }
        });
    }

    private void refreshHandGrid() {
        handGrid.removeAllViews();
        List<DominoEngine.Tile> hand = engine.getHumanHand();
        boolean myTurn = (engine.getRoundState() == DominoEngine.ROUND_PLAYING
                && engine.getCurrentTurn() == DominoEngine.PLAYER_HUMAN
                && !aiBusy);

        int playableCount = 0;
        for (DominoEngine.Tile t : hand) {
            if (engine.canPlayTile(t)) playableCount++;
        }

        int handPips = DominoEngine.handPipTotal(hand);
        tvHandHeader.setText("Ваши костяшки (" + hand.size() + " шт. • " + handPips + " очк. • подходят: " + playableCount + ")");

        float d = getResources().getDisplayMetrics().density;
        int cols = 4;
        handGrid.setColumnCount(cols);

        for (int i = 0; i < hand.size(); i++) {
            final DominoEngine.Tile tile = hand.get(i);
            List<Integer> sides = engine.getValidBranchesForTile(tile);
            boolean playable = myTurn && !sides.isEmpty();
            boolean dimmed = myTurn && !playable;

            StringBuilder desc = new StringBuilder();
            desc.append(tile.toSpokenName());
            if (myTurn) {
                if (engine.isTableEmpty()) {
                    desc.append(", можно положить");
                } else if (!sides.isEmpty()) {
                    desc.append(", подходит");
                } else {
                    desc.append(", не подходит");
                }
            }

            DominoTileView view = new DominoTileView(
                    this, tile.a, tile.b, false, playable, false, dimmed, false, tileStyle, desc.toString());

            view.setClickable(true);
            view.setOnClickListener(v -> onHumanTileClicked(tile));

            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                    GridLayout.spec(i / cols),
                    GridLayout.spec(i % cols, 1f));
            lp.width = 0;
            lp.height = (int) (84 * d);
            int m = (int) (4 * d);
            lp.setMargins(m, m, m, m);
            view.setLayoutParams(lp);
            handGrid.addView(view);
        }
    }

    private void refreshActionButton() {
        boolean myTurn = (engine.getRoundState() == DominoEngine.ROUND_PLAYING
                && engine.getCurrentTurn() == DominoEngine.PLAYER_HUMAN
                && !aiBusy);
        boolean hasMove = engine.hasPlayableTile(DominoEngine.PLAYER_HUMAN);
        int boneyardCount = engine.getBoneyardCount();

        if (myTurn) {
            List<DominoEngine.DoubleCombo> combos = engine.getAllDoubleCombos(DominoEngine.PLAYER_HUMAN);
            if (!combos.isEmpty()) {
                btnDoubleCombo.setVisibility(View.VISIBLE);
                if (combos.size() == 1) {
                    DominoEngine.DoubleCombo c = combos.get(0);
                    String txt = "Двойной ход: " + c.tile1.a + "–" + c.tile1.b
                            + " + " + c.tile2.a + "–" + c.tile2.b;
                    btnDoubleCombo.setText(txt);
                    btnDoubleCombo.setContentDescription("Двойной ход двумя дублями сразу: "
                            + c.tile1.toSpokenName() + " и " + c.tile2.toSpokenName() + ".");
                } else {
                    btnDoubleCombo.setText("Двойной ход дублями (" + combos.size() + " вар.)");
                    btnDoubleCombo.setContentDescription("Доступен двойной ход дублями, вариантов: " + combos.size() + ".");
                }
            } else {
                btnDoubleCombo.setVisibility(View.GONE);
            }
        } else {
            btnDoubleCombo.setVisibility(View.GONE);
        }

        if (!myTurn) {
            btnBoneyardOrPass.setText("Базар (" + boneyardCount + ")");
            btnBoneyardOrPass.setContentDescription("Базар, " + boneyardCount);
            btnBoneyardOrPass.setEnabled(false);
            btnBoneyardOrPass.setAlpha(0.50f);
            btnBoneyardOrPass.setTextColor(Color.parseColor("#BBBBBB"));
        } else if (hasMove) {
            btnBoneyardOrPass.setText("Базар (" + boneyardCount + ")");
            btnBoneyardOrPass.setContentDescription("Базар, " + boneyardCount);
            btnBoneyardOrPass.setEnabled(false);
            btnBoneyardOrPass.setAlpha(0.50f);
            btnBoneyardOrPass.setTextColor(Color.parseColor("#BBBBBB"));
        } else if (boneyardCount == 0) {
            btnBoneyardOrPass.setText("Пас");
            btnBoneyardOrPass.setContentDescription("Пас");
            btnBoneyardOrPass.setEnabled(true);
            btnBoneyardOrPass.setAlpha(1.0f);
            btnBoneyardOrPass.setTextColor(Color.parseColor("#FFAB91"));
        } else {
            btnBoneyardOrPass.setText("Базар (" + boneyardCount + ")");
            btnBoneyardOrPass.setContentDescription("Взять из базара, осталось " + boneyardCount);
            btnBoneyardOrPass.setEnabled(true);
            btnBoneyardOrPass.setAlpha(1.0f);
            btnBoneyardOrPass.setTextColor(Color.parseColor("#FFCA28"));
        }
    }

    private void announce(String message) {
        if (tvTurnStatus != null) {
            tvTurnStatus.announceForAccessibility(message);
        }
    }
}
