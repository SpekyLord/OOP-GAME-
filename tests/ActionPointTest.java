import java.util.List;
import java.util.Random;

/*
 * Scripted unit checks for the daily Action Point (AP) system.
 * Run with:
 *   javac -encoding UTF-8 -d out src/*.java tests/ActionPointTest.java
 *   java -ea -cp out ActionPointTest
 */
public class ActionPointTest {

    public static void main(String[] args) throws TaskBlockedException {
        testStartsWith8ActionPoints();
        testNormalTasksDeduct1ActionPoint();
        testZeroActionPointsBlocksTaskBeforeRunning();
        testMorningNapRestores2ActionPointsAndCapsAt8();
        testOvernightSleepAtZeroActionPointsRefillsNextDay();
        testReachingMidnightRefillsActionPoints();
        System.out.println("All ActionPointTest checks passed!");
    }

    private static Task zeroHourCost1ApTask() {
        return new Task("Quick Check", 0, false) {
            @Override
            protected String apply(Player player, int hourNow) {
                return "Checked";
            }
        };
    }

    private static void clearBathroom(Game game) {
        if (game.bathroomUrge()) {
            game.bathroom(true);
        }
    }

    private static void testStartsWith8ActionPoints() {
        Game game = new Game(new Random(1));
        assert game.getMaxActionPoints() == 8;
        assert game.getActionPoints() == 8;
    }

    private static void testNormalTasksDeduct1ActionPoint() throws TaskBlockedException {
        Game game = new Game(new Random(1));

        game.run(PhysiologicalTask.drinkWater());
        clearBathroom(game);
        assert game.getActionPoints() == 7;

        game.run(SocialTask.chatWithFriends());
        clearBathroom(game);
        assert game.getActionPoints() == 6;

        CodeTask quiz = new CodeTask(
                "ap-lab",
                "AP Lab",
                1,
                (q, opts) -> 0,
                List.of(new CodeTask.Puzzle("Q1", new String[]{"Right", "Wrong"}, 0)),
                1,
                new Random(1)
        );
        game.run(quiz);
        clearBathroom(game);
        assert game.getActionPoints() == 5;
    }

    private static void testZeroActionPointsBlocksTaskBeforeRunning() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        for (int i = 0; i < 8; i++) {
            game.run(PhysiologicalTask.drinkWater());
            clearBathroom(game);
        }
        assert game.getActionPoints() == 0;
        assert game.getHour() == 16;

        int[] askCalls = {0};
        CodeTask blockedQuiz = new CodeTask(
                "blocked-lab",
                "Blocked Lab",
                2,
                (q, opts) -> {
                    askCalls[0]++;
                    return 0;
                },
                List.of(new CodeTask.Puzzle("Q1", new String[]{"Right", "Wrong"}, 0)),
                1,
                new Random(1)
        );

        boolean threwForCode = false;
        try {
            game.run(blockedQuiz);
        } catch (TaskBlockedException e) {
            threwForCode = true;
        }
        assert threwForCode : "Expected TaskBlockedException at 0 AP for CodeTask";
        assert askCalls[0] == 0 : "Asker must not run when blocked by 0 AP";
        assert game.getActionPoints() == 0;
        assert game.getHour() == 16;

        boolean threwForWater = false;
        try {
            game.run(PhysiologicalTask.drinkWater());
        } catch (TaskBlockedException e) {
            threwForWater = true;
        }
        assert threwForWater : "Expected TaskBlockedException at 0 AP for PhysiologicalTask";
        assert game.getActionPoints() == 0;
        assert game.getHour() == 16;
    }

    private static void testMorningNapRestores2ActionPointsAndCapsAt8() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        // Drain all 8 AP while keeping hour at 08:00 (before noon).
        for (int i = 0; i < 8; i++) {
            game.run(zeroHourCost1ApTask());
            clearBathroom(game);
        }
        assert game.getActionPoints() == 0;
        assert game.getHour() == 8;

        // Morning nap costs 0 AP and restores +2 AP.
        game.run(new SleepTask());
        clearBathroom(game);
        assert game.getDay() == 1;
        assert game.getHour() == 10;
        assert game.getActionPoints() == 2;

        // Test cap at 8 AP when napping from 7 AP.
        Game capGame = new Game(new Random(1));
        capGame.run(PhysiologicalTask.drinkWater());
        clearBathroom(capGame);
        assert capGame.getActionPoints() == 7;
        assert capGame.getHour() == 9;

        capGame.run(new SleepTask());
        clearBathroom(capGame);
        assert capGame.getActionPoints() == 8;
    }

    private static void testOvernightSleepAtZeroActionPointsRefillsNextDay() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        for (int i = 0; i < 8; i++) {
            game.run(PhysiologicalTask.drinkWater());
            clearBathroom(game);
        }
        assert game.getActionPoints() == 0;
        assert game.getHour() == 16; // Afternoon (>= 12:00)

        game.run(new SleepTask());
        clearBathroom(game);
        assert game.getDay() == 2;
        assert game.getHour() == 8;
        assert game.getActionPoints() == 8;
    }

    private static void testReachingMidnightRefillsActionPoints() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        // Wait 12 hours (08:00 -> 20:00) spending 1 AP (7 AP left), then run 4 x 1h actions (3 AP left -> 24:00).
        Task longWait = new Task("Long Study", 12, false) {
            @Override
            protected String apply(Player player, int hourNow) {
                return "Studied";
            }
        };
        game.run(longWait);
        clearBathroom(game);
        assert game.getActionPoints() == 7;
        assert game.getHour() == 20;

        for (int i = 0; i < 4; i++) {
            game.run(PhysiologicalTask.drinkWater());
            clearBathroom(game);
        }
        assert game.getDay() == 2;
        assert game.getHour() == 8;
        assert game.getActionPoints() == 8;
    }
}
