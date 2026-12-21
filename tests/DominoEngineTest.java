package tj.umedjon.domino;

import java.util.Arrays;
import java.util.List;
import static tj.umedjon.domino.DominoEngine.*;

public class DominoEngineTest {
    @SuppressWarnings("unchecked")
    private static DominoEngine board(int n, int mode) throws Exception {
        return board(n, mode, true);
    }

    @SuppressWarnings("unchecked")
    private static DominoEngine board(int n, int mode, boolean extraTile) throws Exception {
        DominoEngine e = new DominoEngine();
        e.setRules(2, mode, true, true);
        e.startNewRound(1);
        Tile start = new Tile(2, 5);
        java.lang.reflect.Field field = DominoEngine.class.getDeclaredField("hands");
        field.setAccessible(true);
        List<Tile>[] hands = (List<Tile>[]) field.get(e);
        hands[1].add(start);
        assert e.playTile(1, start, 0, false);
        hands[0].clear();
        e.getBranches().clear();
        for (int i = 0; i < n; i++) {
            hands[0].add(new Tile(i, i));
            e.getBranches().add(new Branch(i, "", "", i));
        }
        if (extraTile) hands[0].add(new Tile(2, 4));
        return e;
    }

    public static void main(String[] args) throws Exception {
        for (int n = 2; n <= 6; n++) {
            DominoEngine e = board(n, DIR_MODE_ALL_DOUBLES_PLUS);
            List<MoveChoice> moves = e.playableDoubles(0);
            assert moves.size() == n;
            assert !e.playDoubles(0, Arrays.asList(moves.get(0), moves.get(0)));
            assert !e.playDoubles(0, Arrays.asList(moves.get(0), new MoveChoice(moves.get(1).tile, 0, false)));
            assert e.getHandCount(0) == n + 1 && e.getBranches().size() == n;
            moves.set(0, new MoveChoice(moves.get(0).tile, 0, true));
            assert e.playDoubles(0, moves);
            assert e.getBranch(0).closed && e.getLastSpawnedCount() == 2 * (n - 1);
            assert e.getCurrentTurn() == 1 && e.getHandCount(0) == 1;
        }
        DominoEngine e = board(7, DIR_MODE_FOUR_FIRST);
        assert !e.playDoubles(0, e.playableDoubles(0));
        assert e.playDoubles(0, e.playableDoubles(0).subList(1, 4));
        assert e.getLastSpawnedCount() == 2 && e.getHandCount(0) == 5;
        e = board(2, DIR_MODE_TWO);
        List<MoveChoice> pair = e.playableDoubles(0);
        assert e.playDoubles(0, Arrays.asList(new MoveChoice(pair.get(0).tile, 0, true),
                new MoveChoice(pair.get(1).tile, 1, true)));
        assert e.getRoundState() == ROUND_FISH;
        e = board(3, DIR_MODE_ALL_DOUBLES_PLUS, false);
        assert e.playDoubles(0, e.playableDoubles(0));
        assert e.getRoundState() == ROUND_DOMINO_WIN && e.getRoundSpecialNote().contains("0–0");
        e = board(3, DIR_MODE_ALL_DOUBLES_PLUS);
        assert e.describeScores().contains("Вы — 4 костяшки.");
        assert e.describeScores().contains("Игрок 1 — 7 костяшек.");
        assert tileCount(1).equals("1 костяшка") && tileCount(11).equals("11 костяшек");
        assert tileCount(14).equals("14 костяшек") && tileCount(22).equals("22 костяшки");
        assert tileCount(0).equals("0 костяшек");
        System.out.println("OK");
    }
}
