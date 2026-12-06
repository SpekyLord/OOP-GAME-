import java.util.List;
import java.util.Random;

public class StudentProgramTest {
    public static void main(String[] args) throws TaskBlockedException {
        itReducesOnlyFinalMajorMistakes();
        csRewardsGradedItemsWithoutPreventingBurnout();
        isReducesPsychologicalLossesOnly();
        emcRewardsSuccessfulActionsBeforeDrain();
        blisSharesEachRollAndRoundsOddLossesUp();
        System.out.println("All StudentProgramTest checks passed!");
    }

    private static void itReducesOnlyFinalMajorMistakes() throws TaskBlockedException {
        Rolls rolls = new Rolls(49, 50);
        Game game = game(StudentProgram.BSIT, rolls);
        game.run(PhysiologicalTask.drinkCoffee());
        assert game.getPlayer().get(Stat.SANITY) == 67 && rolls.used == 0;
        game.run(quiz("first", 1));
        assert game.getPlayer().get(Stat.SANITY) == 62 && game.getPlayer().get(Stat.MOTIVATION) == 67;
        assert rolls.used == 1 : "Retries must not roll";
        game.run(quiz("second", 1));
        assert game.getPlayer().get(Stat.SANITY) == 56 && game.getPlayer().get(Stat.MOTIVATION) == 63;
        assert rolls.used == 2;
    }

    private static void csRewardsGradedItemsWithoutPreventingBurnout() throws TaskBlockedException {
        Rolls rolls = new Rolls(49, 50, 49);
        Game game = game(StudentProgram.BSCS, rolls);
        game.run(quiz("canceled", -1));
        assert rolls.used == 0 && game.getPlayer().getWorkDone() == 0;
        game.run(quiz("correct", 0));
        assert game.getPlayer().get(Stat.SANITY) == 73 && game.getPlayer().get(Stat.MOTIVATION) == 76;
        game.run(quiz("wrong-roll-miss", 1));
        assert game.getPlayer().get(Stat.SANITY) == 67;
        game.run(quiz("wrong-roll-hit", 1));
        assert game.getPlayer().get(Stat.SANITY) == 62 && game.getPlayer().get(Stat.MOTIVATION) == 69;
        game.getPlayer().change(Stat.SANITY, -60);
        game.run(quiz("burnout", 1));
        assert game.isOver() && game.ending() == Ending.BAD;
        assert rolls.used == 3 : "A bonus cannot revive the player after burnout";
    }

    private static void isReducesPsychologicalLossesOnly() throws TaskBlockedException {
        Game game = new Game(StudentProgram.BSIS, new Rolls(0), new Rolls());
        var preview = game.previewAction(PhysiologicalTask.drinkCoffee());
        assert preview.statChanges().get(Stat.SANITY) == -2;
        assert preview.statChanges().get(Stat.HUNGER) == -1;
        game.run(PhysiologicalTask.drinkCoffee());
        assert game.getPlayer().get(Stat.SANITY) == 68 && game.getPlayer().get(Stat.HUNGER) == 69;
        game.bathroom(false);
        assert game.getPlayer().get(Stat.SANITY) == 64 && game.getPlayer().get(Stat.MOTIVATION) == 68;
    }

    private static void emcRewardsSuccessfulActionsBeforeDrain() throws TaskBlockedException {
        Rolls rolls = new Rolls(24, 25, 0);
        Game game = game(StudentProgram.BSEMC, rolls);
        game.previewAction(PhysiologicalTask.drinkWater());
        game.run(quiz("canceled", -1));
        assert rolls.used == 0;
        int hydration = game.getPlayer().get(Stat.HYDRATION);
        game.run(PhysiologicalTask.drinkWater());
        assert game.getPlayer().get(Stat.HYDRATION) == hydration + 20 : "Water +20, program +2, time −2";
        game.getPlayer().change(Stat.HYDRATION, -15);
        hydration = game.getPlayer().get(Stat.HYDRATION);
        game.run(PhysiologicalTask.drinkWater());
        assert game.getPlayer().get(Stat.HYDRATION) == hydration + 18 : "No bonus at 25";
        game.run(new Task("Wait", 0, false) {
            @Override protected String apply(Player player, int hourNow) { return "Waited"; }
        });
        assert game.getPlayer().get(Stat.MOTIVATION) == 72 : "A turn with no gains uses Motivation";
        assert rolls.used == 3;
    }

    private static void blisSharesEachRollAndRoundsOddLossesUp() throws TaskBlockedException {
        Rolls rolls = new Rolls(74, 75, 74);
        Game game = new Game(StudentProgram.BLIS, new Rolls(0), rolls);
        game.previewAction(SocialTask.chatWithFriends());
        assert rolls.used == 0;
        game.run(SocialTask.chatWithFriends());
        assert game.getPlayer().get(Stat.ENERGY) == 65 : "Direct −5 becomes −3, then unprotected time −2";
        game.bathroom(false);
        assert game.getPlayer().get(Stat.MOTIVATION) == 83;
        assert game.getPlayer().get(Stat.SANITY) == 75 : "Bathroom's −5 becomes −3";
        assert rolls.used == 3 : "One roll each for direct loss, time drain and bathroom losses";
        assert game.getPlayer().takeProgramNotices().size() == 2;
    }

    private static Game game(StudentProgram program, Rolls programRolls) {
        return new Game(program, new Random() {
            @Override public int nextInt(int bound) { return bound - 1; }
        }, programRolls);
    }

    private static CodeTask quiz(String id, int choice) {
        return new CodeTask(id, id, 1, (prompt, options) -> choice,
                List.of(new CodeTask.Puzzle("Question", new String[]{"Right", "Wrong"}, 0)), 1, new Random(0));
    }

    private static final class Rolls extends Random {
        private final int[] values;
        private int used;

        private Rolls(int... values) {
            this.values = values;
        }

        @Override
        public int nextInt(int bound) {
            assert bound == 100;
            if (used >= values.length) throw new AssertionError("Unexpected additional random roll");
            return values[used++];
        }
    }
}
