package tj.umedjon.domino;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Игровой движок «Домино UMEDJON» v1.5.2 (28 костяшек, 0–6).
 * Поддерживает:
 * - Режим «Плюс от каждого дубля» (каждый незакрытый дубль открывает +2 новые ветки, итого 3 выхода от дубля);
 * - Режим «4 стороны (только от первого дубля)» и классический «2 стороны»;
 * - 2, 3 или 4 игрока («Вы», «Игрок 1–3») с выбыванием проигравших;
 * - Закрытие ветки дублем («Чапана»), двойной ход дублями, спецправила «Козла» (0–0 и 6–6).
 */
public class DominoEngine {
    public static final int PLAYER_HUMAN = 0;

    public static final int DIR_MODE_TWO = 0;
    public static final int DIR_MODE_FOUR_FIRST = 1;
    public static final int DIR_MODE_ALL_DOUBLES_PLUS = 2;

    public static final int DIFFICULTY_EASY = 0;
    public static final int DIFFICULTY_MEDIUM = 1;
    public static final int DIFFICULTY_HARD = 2;

    public static final int ROUND_PLAYING = 0;
    public static final int ROUND_DOMINO_WIN = 1;
    public static final int ROUND_FISH = 2;

    public static class Tile {
        public final int a;
        public final int b;

        public Tile(int a, int b) {
            this.a = a;
            this.b = b;
        }

        public boolean isDouble() {
            return a == b;
        }

        public boolean isDoubleZero() {
            return a == 0 && b == 0;
        }

        public boolean isDoubleSix() {
            return a == 6 && b == 6;
        }

        public boolean isSixZero() {
            return (a == 0 && b == 6) || (a == 6 && b == 0);
        }

        public int pipSum() {
            return a + b;
        }

        public boolean matches(int value) {
            return value >= 0 && (a == value || b == value);
        }

        public String toSpokenName() {
            if (isDouble()) {
                return a + " — " + b + " (дубль)";
            }
            return a + " — " + b;
        }
    }

    public static class PlacedTile {
        public final int innerVal;
        public final int outerVal;
        public final boolean isDouble;
        public final boolean closedDouble;

        public PlacedTile(int innerVal, int outerVal, boolean closedDouble) {
            this.innerVal = innerVal;
            this.outerVal = outerVal;
            this.isDouble = (innerVal == outerVal);
            this.closedDouble = closedDouble;
        }
    }

    public static class Branch {
        public final int index;
        public final String name;
        public final String title;
        public boolean closed;
        public int openValue;
        public final List<PlacedTile> tiles = new ArrayList<>();

        public Branch(int index, String name, String title, int openValue) {
            this.index = index;
            this.name = name;
            this.title = title;
            this.closed = false;
            this.openValue = openValue;
        }
    }

    public static class MoveChoice {
        public final Tile tile;
        public final int branchIndex;
        public final boolean closeBranch;

        public MoveChoice(Tile tile, int branchIndex, boolean closeBranch) {
            this.tile = tile;
            this.branchIndex = branchIndex;
            this.closeBranch = closeBranch;
        }
    }

    public static class DoubleCombo {
        public final Tile tile1;
        public final int branch1;
        public final Tile tile2;
        public final int branch2;

        public DoubleCombo(Tile tile1, int branch1, Tile tile2, int branch2) {
            this.tile1 = tile1;
            this.branch1 = branch1;
            this.tile2 = tile2;
            this.branch2 = branch2;
        }
    }

    private final Random random = new Random();
    @SuppressWarnings("unchecked")
    private final List<Tile>[] hands = new List[4];
    private final List<Tile> boneyard = new ArrayList<>();

    private int playerCount = 2;
    private int dirMode = DIR_MODE_ALL_DOUBLES_PLUS;
    private boolean allowDoubleClose = true;
    private boolean kozelSpecials = true;

    private PlacedTile centerTile = null;
    private boolean spinnerActivated = false;
    private final List<Branch> branches = new ArrayList<>();

    private int lastPlayedBranchIndex = -1;
    private int lastSpawnedCount = 0;
    private int currentTurn = PLAYER_HUMAN;
    private int roundState = ROUND_PLAYING;
    private int roundWinnerIndex = -1;
    private int consecutivePasses = 0;
    private boolean finishedByAllClosed = false;
    private String roundSpecialNote = "";

    private final int[] penaltyScores = new int[4];
    private final int[] lastPenaltyAdded = new int[4];
    private final boolean[] eliminated = new boolean[4];
    private final boolean[] roundInstantKozel = new boolean[4];
    private int roundNumber = 1;

    private final boolean[] humanMissingSuits = new boolean[7];

    public DominoEngine() {
        for (int i = 0; i < 4; i++) {
            hands[i] = new ArrayList<>();
        }
    }

    public void setRules(int playerCount, int dirMode, boolean allowDoubleClose, boolean kozelSpecials) {
        this.playerCount = Math.max(2, Math.min(4, playerCount));
        this.dirMode = dirMode;
        this.allowDoubleClose = allowDoubleClose;
        this.kozelSpecials = kozelSpecials;
    }

    public int getPlayerCount() {
        return playerCount;
    }

    public int getDirMode() {
        return dirMode;
    }

    public boolean isEliminated(int idx) {
        return idx < 0 || idx >= playerCount || eliminated[idx];
    }

    public void setEliminated(int idx, boolean value) {
        if (idx >= 0 && idx < 4) {
            eliminated[idx] = value;
        }
    }

    public int getActivePlayerCount() {
        int c = 0;
        for (int p = 0; p < playerCount; p++) {
            if (!eliminated[p]) c++;
        }
        return c;
    }

    public String getPlayerName(int idx) {
        if (idx == PLAYER_HUMAN) return "Вы";
        return "Игрок " + idx;
    }

    public String getPlayerShortName(int idx) {
        if (idx == PLAYER_HUMAN) return "Вы";
        return "И" + idx;
    }

    public void startNewMatch() {
        for (int i = 0; i < 4; i++) {
            penaltyScores[i] = 0;
            lastPenaltyAdded[i] = 0;
            eliminated[i] = false;
            roundInstantKozel[i] = false;
        }
        roundNumber = 1;
        startNewRound(-1);
    }

    public void startNewRound(int preferredStarter) {
        for (int i = 0; i < 4; i++) {
            hands[i].clear();
            lastPenaltyAdded[i] = 0;
            roundInstantKozel[i] = false;
        }
        boneyard.clear();
        centerTile = null;
        spinnerActivated = false;
        branches.clear();
        lastPlayedBranchIndex = -1;
        lastSpawnedCount = 0;
        consecutivePasses = 0;
        roundState = ROUND_PLAYING;
        roundWinnerIndex = -1;
        finishedByAllClosed = false;
        roundSpecialNote = "";
        for (int i = 0; i < 7; i++) humanMissingSuits[i] = false;

        List<Tile> deck = new ArrayList<>(28);
        for (int i = 0; i <= 6; i++) {
            for (int j = i; j <= 6; j++) {
                deck.add(new Tile(i, j));
            }
        }
        Collections.shuffle(deck, random);

        int idx = 0;
        for (int p = 0; p < playerCount; p++) {
            if (eliminated[p]) continue;
            for (int k = 0; k < 7 && idx < 28; k++) {
                hands[p].add(deck.get(idx++));
            }
            sortHand(hands[p]);
        }
        while (idx < 28) {
            boneyard.add(deck.get(idx++));
        }

        if (preferredStarter >= 0 && preferredStarter < playerCount && !eliminated[preferredStarter]) {
            currentTurn = preferredStarter;
        } else {
            currentTurn = determineFirstPlayer();
        }
    }

    private void sortHand(List<Tile> hand) {
        Collections.sort(hand, (t1, t2) -> {
            if (t1.a != t2.a) return Integer.compare(t1.a, t2.a);
            return Integer.compare(t1.b, t2.b);
        });
    }

    private int determineFirstPlayer() {
        int[] doubleOrder = (dirMode == DIR_MODE_TWO)
                ? new int[]{1, 2, 3, 4, 5, 6, 0}
                : new int[]{6, 5, 4, 3, 2, 1, 0};
        for (int d : doubleOrder) {
            for (int p = 0; p < playerCount; p++) {
                if (!eliminated[p] && hasDouble(hands[p], d)) return p;
            }
        }
        int bestP = PLAYER_HUMAN;
        int bestSum = -1;
        for (int p = 0; p < playerCount; p++) {
            if (eliminated[p]) continue;
            int s = maxPipSum(hands[p]);
            if (s > bestSum) {
                bestSum = s;
                bestP = p;
            }
        }
        return bestP;
    }

    private int nextActivePlayer(int from) {
        for (int step = 1; step <= playerCount; step++) {
            int cand = (from + step) % playerCount;
            if (!eliminated[cand]) return cand;
        }
        return from;
    }

    private boolean hasDouble(List<Tile> hand, int val) {
        for (Tile t : hand) {
            if (t.a == val && t.b == val) return true;
        }
        return false;
    }

    private int maxPipSum(List<Tile> hand) {
        int m = -1;
        for (Tile t : hand) {
            if (t.pipSum() > m) m = t.pipSum();
        }
        return m;
    }

    public boolean isTableEmpty() {
        return centerTile == null;
    }

    public PlacedTile getCenterTile() {
        return centerTile;
    }

    public List<Branch> getBranches() {
        return branches;
    }

    public Branch getBranch(int index) {
        if (index < 0 || index >= branches.size()) return null;
        return branches.get(index);
    }

    public int getOpenBranchCount() {
        int cnt = 0;
        for (Branch b : branches) {
            if (!b.closed) cnt++;
        }
        return cnt;
    }

    public int getLastPlayedBranchIndex() {
        return lastPlayedBranchIndex;
    }

    public int getLastSpawnedCount() {
        return lastSpawnedCount;
    }

    public boolean wasFinishedByAllClosed() {
        return finishedByAllClosed;
    }

    public String getRoundSpecialNote() {
        return roundSpecialNote;
    }

    public boolean isRoundInstantKozel(int playerIdx) {
        return playerIdx >= 0 && playerIdx < 4 && roundInstantKozel[playerIdx];
    }

    public List<Tile> getHumanHand() {
        return new ArrayList<>(hands[PLAYER_HUMAN]);
    }

    public int getHandCount(int playerIdx) {
        return hands[playerIdx].size();
    }

    public int getBoneyardCount() {
        return boneyard.size();
    }

    public int getCurrentTurn() {
        return currentTurn;
    }

    public int getRoundState() {
        return roundState;
    }

    public int getRoundWinnerIndex() {
        return roundWinnerIndex;
    }

    public int getPenaltyScore(int playerIdx) {
        return penaltyScores[playerIdx];
    }

    public int getLastPenaltyAdded(int playerIdx) {
        return lastPenaltyAdded[playerIdx];
    }

    public int getRoundNumber() {
        return roundNumber;
    }

    public void incrementRoundNumber() {
        roundNumber++;
    }

    public boolean canPlayOnBranch(Tile tile, int branchIndex) {
        if (centerTile == null) return branchIndex == 0;
        if (branchIndex < 0 || branchIndex >= branches.size()) return false;
        Branch b = branches.get(branchIndex);
        if (b.closed) return false;
        return tile.matches(b.openValue);
    }

    public List<Integer> getValidBranchesForTile(Tile tile) {
        List<Integer> list = new ArrayList<>();
        if (centerTile == null) {
            list.add(0);
            return list;
        }
        for (int i = 0; i < branches.size(); i++) {
            if (canPlayOnBranch(tile, i)) {
                list.add(i);
            }
        }
        return list;
    }

    public boolean canPlayTile(Tile tile) {
        return !getValidBranchesForTile(tile).isEmpty();
    }

    public boolean hasPlayableTile(int playerIdx) {
        for (Tile t : hands[playerIdx]) {
            if (canPlayTile(t)) return true;
        }
        return false;
    }

    public List<Tile> getPlayableHumanTiles() {
        List<Tile> res = new ArrayList<>();
        for (Tile t : hands[PLAYER_HUMAN]) {
            if (canPlayTile(t)) res.add(t);
        }
        return res;
    }

    public List<DoubleCombo> getAllDoubleCombos(int playerIdx) {
        List<DoubleCombo> result = new ArrayList<>();
        if (centerTile == null) return result;
        List<Tile> doubles = new ArrayList<>();
        for (Tile t : hands[playerIdx]) {
            if (t.isDouble()) doubles.add(t);
        }
        for (int i = 0; i < doubles.size(); i++) {
            Tile d1 = doubles.get(i);
            List<Integer> b1List = getValidBranchesForTile(d1);
            if (b1List.isEmpty()) continue;
            for (int j = i + 1; j < doubles.size(); j++) {
                Tile d2 = doubles.get(j);
                List<Integer> b2List = getValidBranchesForTile(d2);
                boolean added = false;
                for (int b1 : b1List) {
                    for (int b2 : b2List) {
                        if (b1 != b2) {
                            result.add(new DoubleCombo(d1, b1, d2, b2));
                            added = true;
                            break;
                        }
                    }
                    if (added) break;
                }
            }
        }
        return result;
    }

    public List<DoubleCombo> getDoubleCombosWith(int playerIdx, Tile firstDouble) {
        List<DoubleCombo> combos = new ArrayList<>();
        if (centerTile == null || !firstDouble.isDouble()) return combos;

        List<Integer> b1List = getValidBranchesForTile(firstDouble);
        if (b1List.isEmpty()) return combos;

        for (Tile other : hands[playerIdx]) {
            if (other == firstDouble || !other.isDouble()) continue;
            List<Integer> b2List = getValidBranchesForTile(other);
            boolean added = false;
            for (int b1 : b1List) {
                for (int b2 : b2List) {
                    if (b1 != b2) {
                        combos.add(new DoubleCombo(firstDouble, b1, other, b2));
                        added = true;
                        break;
                    }
                }
                if (added) break;
            }
        }
        return combos;
    }

    private void spawnTwoBranchesForDouble(int val) {
        spinnerActivated = true;
        if (branches.size() == 2) {
            branches.add(new Branch(2, "сверху", "Сверху", val));
            branches.add(new Branch(3, "снизу", "Снизу", val));
        } else {
            int n1 = branches.size() + 1;
            branches.add(new Branch(branches.size(), "ветка " + n1, "Ветка " + n1 + " (" + val + "–" + val + ")", val));
            int n2 = branches.size() + 1;
            branches.add(new Branch(branches.size(), "ветка " + n2, "Ветка " + n2 + " (" + val + "–" + val + ")", val));
        }
        lastSpawnedCount += 2;
    }

    public boolean playTwoDoubles(int playerIdx, DoubleCombo combo) {
        return playTwoDoubles(playerIdx, combo, false, false);
    }

    public boolean playTwoDoubles(int playerIdx, DoubleCombo combo, boolean closeFirst, boolean closeSecond) {
        if (roundState != ROUND_PLAYING || currentTurn != playerIdx || centerTile == null) return false;
        List<Tile> hand = hands[playerIdx];
        if (!hand.contains(combo.tile1) || !hand.contains(combo.tile2)) return false;
        if (combo.branch1 == combo.branch2) return false;
        if (!canPlayOnBranch(combo.tile1, combo.branch1) || !canPlayOnBranch(combo.tile2, combo.branch2)) return false;

        lastSpawnedCount = 0;
        boolean doClose1 = closeFirst && allowDoubleClose && combo.tile1.isDouble();
        boolean doClose2 = closeSecond && allowDoubleClose && combo.tile2.isDouble();

        Branch b1 = branches.get(combo.branch1);
        b1.tiles.add(new PlacedTile(combo.tile1.a, combo.tile1.b, doClose1));
        if (doClose1) {
            b1.closed = true;
            b1.openValue = -1;
        } else {
            b1.openValue = combo.tile1.b;
            if (dirMode == DIR_MODE_ALL_DOUBLES_PLUS || (dirMode == DIR_MODE_FOUR_FIRST && !spinnerActivated)) {
                spawnTwoBranchesForDouble(combo.tile1.a);
            }
        }

        Branch b2 = branches.get(combo.branch2);
        b2.tiles.add(new PlacedTile(combo.tile2.a, combo.tile2.b, doClose2));
        if (doClose2) {
            b2.closed = true;
            b2.openValue = -1;
        } else {
            b2.openValue = combo.tile2.b;
            if (dirMode == DIR_MODE_ALL_DOUBLES_PLUS || (dirMode == DIR_MODE_FOUR_FIRST && !spinnerActivated)) {
                spawnTwoBranchesForDouble(combo.tile2.a);
            }
        }

        hand.remove(combo.tile1);
        hand.remove(combo.tile2);
        lastPlayedBranchIndex = combo.branch2;
        consecutivePasses = 0;

        if (hand.isEmpty()) {
            Tile winningTile = (combo.tile1.isDoubleZero() || combo.tile2.isDoubleZero())
                    ? new Tile(0, 0)
                    : ((combo.tile1.isDoubleSix() || combo.tile2.isDoubleSix()) ? new Tile(6, 6) : combo.tile2);
            finishRoundByDomino(playerIdx, winningTile);
        } else if (getOpenBranchCount() == 0) {
            finishedByAllClosed = true;
            finishRoundByFish();
        } else {
            currentTurn = nextActivePlayer(playerIdx);
        }
        return true;
    }

    public boolean playTile(int playerIdx, Tile tile, int branchIndex, boolean closeBranch) {
        if (roundState != ROUND_PLAYING || currentTurn != playerIdx) return false;
        List<Tile> hand = hands[playerIdx];
        if (!hand.contains(tile)) return false;

        lastSpawnedCount = 0;

        if (centerTile == null) {
            centerTile = new PlacedTile(tile.a, tile.b, false);
            branches.add(new Branch(0, "слева", "Слева", tile.a));
            branches.add(new Branch(1, "справа", "Справа", tile.b));

            if (dirMode != DIR_MODE_TWO && tile.isDouble()) {
                spawnTwoBranchesForDouble(tile.a);
            }
            lastPlayedBranchIndex = -1;
        } else {
            if (!canPlayOnBranch(tile, branchIndex)) return false;

            Branch b = branches.get(branchIndex);
            int need = b.openValue;
            int other = (tile.a == need) ? tile.b : tile.a;
            boolean doClose = closeBranch && allowDoubleClose && tile.isDouble();

            b.tiles.add(new PlacedTile(need, other, doClose));
            if (doClose) {
                b.closed = true;
                b.openValue = -1;
            } else {
                b.openValue = other;
                if (tile.isDouble()) {
                    if (dirMode == DIR_MODE_ALL_DOUBLES_PLUS) {
                        // Каждый незакрытый дубль работает как «плюс» (+2 новые ветки)
                        spawnTwoBranchesForDouble(tile.a);
                    } else if (dirMode == DIR_MODE_FOUR_FIRST && !spinnerActivated) {
                        spawnTwoBranchesForDouble(tile.a);
                    }
                }
            }
            lastPlayedBranchIndex = branchIndex;
        }

        hand.remove(tile);
        consecutivePasses = 0;

        if (hand.isEmpty()) {
            finishRoundByDomino(playerIdx, tile);
        } else if (getOpenBranchCount() == 0) {
            finishedByAllClosed = true;
            finishRoundByFish();
        } else {
            currentTurn = nextActivePlayer(playerIdx);
        }
        return true;
    }

    public Tile drawFromBoneyard(int playerIdx) {
        if (roundState != ROUND_PLAYING || currentTurn != playerIdx) return null;
        if (boneyard.isEmpty()) return null;

        if (playerIdx == PLAYER_HUMAN && centerTile != null) {
            recordHumanMissingOpenSuits();
        }

        Tile drawn = boneyard.remove(boneyard.size() - 1);
        hands[playerIdx].add(drawn);
        sortHand(hands[playerIdx]);
        return drawn;
    }

    public boolean passTurn(int playerIdx) {
        if (roundState != ROUND_PLAYING || currentTurn != playerIdx) return false;
        if (!boneyard.isEmpty() || hasPlayableTile(playerIdx)) return false;

        if (playerIdx == PLAYER_HUMAN && centerTile != null) {
            recordHumanMissingOpenSuits();
        }

        consecutivePasses++;
        if (consecutivePasses >= getActivePlayerCount()) {
            finishRoundByFish();
        } else {
            currentTurn = nextActivePlayer(playerIdx);
        }
        return true;
    }

    private void recordHumanMissingOpenSuits() {
        for (Branch b : branches) {
            if (!b.closed && b.openValue >= 0 && b.openValue <= 6) {
                humanMissingSuits[b.openValue] = true;
            }
        }
    }

    private void finishRoundByDomino(int winner, Tile winningTile) {
        roundState = ROUND_DOMINO_WIN;
        roundWinnerIndex = winner;
        StringBuilder note = new StringBuilder();

        boolean winByZero = kozelSpecials && winningTile != null && winningTile.isDoubleZero();
        boolean winBySix = kozelSpecials && winningTile != null && winningTile.isDoubleSix();

        if (winByZero) {
            note.append("Финиш дублем 0–0! Все остальные стали «козлами»!\n");
        } else if (winBySix) {
            note.append("Финиш дублем 6–6! Всем остальным +50 штрафных очков!\n");
        }

        for (int p = 0; p < playerCount; p++) {
            if (eliminated[p] || p == winner) {
                lastPenaltyAdded[p] = 0;
                continue;
            }
            int add = evaluateRemainingHandPenalty(p, note);
            if (winByZero) {
                roundInstantKozel[p] = true;
                add = Math.max(add, 100);
            } else if (winBySix) {
                add += 50;
            }
            lastPenaltyAdded[p] = add;
            penaltyScores[p] += add;
        }
        roundSpecialNote = note.toString().trim();
    }

    private void finishRoundByFish() {
        roundState = ROUND_FISH;
        StringBuilder note = new StringBuilder();
        int minPips = Integer.MAX_VALUE;
        int minPlayer = -1;
        boolean tie = false;

        for (int p = 0; p < playerCount; p++) {
            if (eliminated[p]) {
                lastPenaltyAdded[p] = 0;
                continue;
            }
            int pips = evaluateRemainingHandPenalty(p, note);
            lastPenaltyAdded[p] = pips;
            penaltyScores[p] += pips;
            if (pips < minPips) {
                minPips = pips;
                minPlayer = p;
                tie = false;
            } else if (pips == minPips) {
                tie = true;
            }
        }
        roundWinnerIndex = tie ? -1 : minPlayer;
        roundSpecialNote = note.toString().trim();
    }

    private int evaluateRemainingHandPenalty(int playerIdx, StringBuilder note) {
        List<Tile> hand = hands[playerIdx];
        if (!kozelSpecials) {
            return handPipTotal(hand);
        }

        boolean has00 = false;
        boolean has66 = false;
        boolean has60 = false;
        for (Tile t : hand) {
            if (t.isDoubleZero()) has00 = true;
            if (t.isDoubleSix()) has66 = true;
            if (t.isSixZero()) has60 = true;
        }

        if (has00 && hand.size() == 1) {
            roundInstantKozel[playerIdx] = true;
            note.append(getPlayerName(playerIdx)).append(": остался единственный дубль 0–0 — мгновенный «козёл»!\n");
            return 100;
        }
        if (has60 && hand.size() == 1) {
            roundInstantKozel[playerIdx] = true;
            note.append(getPlayerName(playerIdx)).append(": осталась 6–0 — мгновенный «козёл» (150 очк.)!\n");
            return 150;
        }
        if (has66 && hand.size() == 1) {
            note.append(getPlayerName(playerIdx)).append(": остался дубль 6–6 — 50 штрафных очков!\n");
            return 50;
        }
        return handPipTotal(hand);
    }

    public static int handPipTotal(List<Tile> hand) {
        if (hand.size() == 1 && hand.get(0).isDoubleZero()) {
            return 10;
        }
        int sum = 0;
        for (Tile t : hand) {
            sum += t.pipSum();
        }
        return sum;
    }

    public DoubleCombo chooseAiDoubleCombo(int playerIdx) {
        if (centerTile == null) return null;
        for (Tile t : hands[playerIdx]) {
            if (t.isDouble()) {
                List<DoubleCombo> combos = getDoubleCombosWith(playerIdx, t);
                if (!combos.isEmpty()) return combos.get(0);
            }
        }
        return null;
    }

    public MoveChoice chooseAiMove(int playerIdx, int difficulty) {
        List<Tile> aiHand = hands[playerIdx];
        List<MoveChoice> choices = new ArrayList<>();
        for (Tile t : aiHand) {
            if (centerTile == null) {
                choices.add(new MoveChoice(t, 0, false));
            } else {
                for (int i = 0; i < branches.size(); i++) {
                    if (canPlayOnBranch(t, i)) {
                        choices.add(new MoveChoice(t, i, false));
                        if (allowDoubleClose && t.isDouble()) {
                            choices.add(new MoveChoice(t, i, true));
                        }
                    }
                }
            }
        }
        if (choices.isEmpty()) return null;

        if (difficulty == DIFFICULTY_EASY) {
            return choices.get(random.nextInt(choices.size()));
        }

        int[] suitCount = new int[7];
        for (Tile t : aiHand) {
            suitCount[t.a]++;
            if (t.b != t.a) suitCount[t.b]++;
        }

        MoveChoice best = choices.get(0);
        int bestScore = Integer.MIN_VALUE;

        for (MoveChoice ch : choices) {
            int score = ch.tile.pipSum() * 4;
            if (ch.tile.isDouble()) {
                score += 16;
            }
            if (kozelSpecials && ch.tile.isDoubleZero() && aiHand.size() > 1) {
                score += 22;
            }

            if (centerTile != null) {
                Branch b = branches.get(ch.branchIndex);
                int need = b.openValue;
                int newEnd = (ch.tile.a == need) ? ch.tile.b : ch.tile.a;

                if (ch.closeBranch) {
                    int remainingOpen = getOpenBranchCount() - 1;
                    if (remainingOpen == 0) {
                        int aiRemainingPips = handPipTotal(aiHand) - ch.tile.pipSum();
                        score += (aiRemainingPips <= 12) ? 25 : -40;
                    } else if (suitCount[need] <= 1) {
                        score += (difficulty == DIFFICULTY_HARD) ? 18 : 6;
                    } else {
                        score -= 10;
                    }
                } else if (difficulty == DIFFICULTY_HARD) {
                    score += suitCount[newEnd] * 7;
                    if (humanMissingSuits[newEnd]) {
                        score += 20;
                    }
                }
            } else if (dirMode != DIR_MODE_TWO && ch.tile.isDouble()) {
                score += 20;
            }

            if (score > bestScore) {
                bestScore = score;
                best = ch;
            }
        }
        return best;
    }
}
