import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/*
 * Scripted unit checks for CodeTask (Mesiah's component).
 * Run with:
 *   javac -encoding UTF-8 -d out src/*.java tests/CodeTaskTest.java
 *   java -ea -cp out CodeTaskTest
 */
public class CodeTaskTest {

    public static void main(String[] args) throws TaskBlockedException {
        testPoolHas50UniqueQuestions();
        testPracticalPoolHasAtLeast30UniqueTasksAndCoversSubjects();
        testVonFourArgConstructorAndGetter();
        testDefaultFourArgRuns3MultipleChoiceAnd2PracticalFallback();
        testHybridTypedAnswerAcceptsFlexibleSpacing();
        testTypedAnswerWrongRetryContinuesAndCancel();
        testCleanPassAwardsWorkAndBonus();
        testRetryWithinLimitSucceeds();
        testExhaustingRetriesContinuesAndCompilesStats();
        testAllItemsMissedGivesNoWorkCredit();
        testFiveItemFourRightOneWrongBalancedNetGain();
        testCancelGivesNoCreditOptionA();
        testDuplicateAssignmentGivesNoExtraCredit();
        testZeroEnergyBlocksBeforePuzzle();
        testNightWrongAnswerExtraPenalty();
        testBurnoutEndsGame();
        System.out.println("All CodeTaskTest checks passed!");
    }

    private static List<CodeTask.Puzzle> samplePuzzles() {
        return List.of(
                new CodeTask.Puzzle("Q1", new String[]{"Wrong", "Right"}, 1),
                new CodeTask.Puzzle("Q2", new String[]{"Right", "Wrong"}, 0)
        );
    }

    private static List<CodeTask.PracticalTask> samplePracticals() {
        return List.of(
                new CodeTask.PracticalTask(
                        "oop-lab-2",
                        "Call parent constructor with name, hours, and true.",
                        new String[]{"super(name, hours, true);"},
                        new String[]{"this(name, hours, true);", "super(name, hours, true);"},
                        1
                ),
                new CodeTask.PracticalTask(
                        "oop-lab-2",
                        "Write the override annotation.",
                        new String[]{"@Override"},
                        new String[]{"@Override", "@Overload"},
                        0
                )
        );
    }

    private static void testPoolHas50UniqueQuestions() {
        List<CodeTask.Puzzle> pool = CodeTask.getQuestionPool();
        assert pool.size() >= 50 : "Expected at least 50 questions, got " + pool.size();

        Set<String> seen = new HashSet<>();
        for (CodeTask.Puzzle puzzle : pool) {
            boolean unique = seen.add(puzzle.getQuestion());
            assert unique : "Duplicate question found: " + puzzle.getQuestion();
            int idx = puzzle.getCorrectIndex();
            assert idx >= 0 && idx < puzzle.getOptions().length : "Invalid correctIndex";
        }
    }

    private static void testPracticalPoolHasAtLeast30UniqueTasksAndCoversSubjects() {
        List<CodeTask.PracticalTask> pool = CodeTask.getPracticalPool();
        assert pool.size() >= 30 : "Expected at least 30 practical tasks, got " + pool.size();

        Set<String> seenPrompts = new HashSet<>();
        for (CodeTask.PracticalTask task : pool) {
            boolean unique = seenPrompts.add(task.getPrompt());
            assert unique : "Duplicate practical prompt: " + task.getPrompt();

            String workingChoice = task.getFallbackOptions()[task.getCorrectOptionIndex()];
            assert task.matchesTypedAnswer(workingChoice)
                    : "Fallback option must match typed answer for: " + task.getPrompt();
        }

        String[] subjects = {"oop-lab-1", "oop-lab-2", "oop-lab-3", "oop-lab-4"};
        for (String subject : subjects) {
            List<CodeTask.PracticalTask> subjectTasks = CodeTask.getPracticalTasksForSubject(subject);
            assert subjectTasks.size() == 8 : "Expected 8 tasks for " + subject + ", got " + subjectTasks.size();
            for (CodeTask.PracticalTask task : subjectTasks) {
                assert subject.equals(task.getSubjectId());
            }
        }

        // Unknown subject falls back to the full library.
        assert CodeTask.getPracticalTasksForSubject("custom-lab").size() == pool.size();
    }

    private static void testVonFourArgConstructorAndGetter() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        CodeTask.Asker cancelAsker = (q, opts) -> -1;
        CodeTask lab = new CodeTask("oop-lab-1", "CS-101: OOP Fundamentals (2h)", 2, cancelAsker);

        assert "oop-lab-1".equals(lab.getAssignmentId());
        String msg = game.run(lab);
        assert game.getPlayer().getWorkDone() == 0;
        assert game.getHour() == 10;
        assert msg.contains("canceled");
    }

    private static void testDefaultFourArgRuns3MultipleChoiceAnd2PracticalFallback() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        List<String> prompts = new ArrayList<>();

        CodeTask.Asker smartAsker = (prompt, opts) -> {
            prompts.add(prompt);
            for (CodeTask.Puzzle puzzle : CodeTask.getQuestionPool()) {
                if (prompt.contains(puzzle.getQuestion())) {
                    return puzzle.getCorrectIndex();
                }
            }
            for (CodeTask.PracticalTask practical : CodeTask.getPracticalTasksForSubject("oop-lab-2")) {
                if (prompt.contains(practical.getPrompt())) {
                    return practical.getCorrectOptionIndex();
                }
            }
            return -1;
        };

        CodeTask lab = new CodeTask("oop-lab-2", "CS-102: Inheritance & Polymorphism (2h)", 2, smartAsker);
        String msg = game.run(lab);

        assert prompts.size() == 5 : "Expected 3 MC + 2 practical = 5 prompts, got " + prompts.size();
        assert prompts.get(0).contains("Multiple Choice (1 of 5)");
        assert prompts.get(1).contains("Multiple Choice (2 of 5)");
        assert prompts.get(2).contains("Multiple Choice (3 of 5)");
        assert prompts.get(3).contains("Practical Coding (4 of 5)");
        assert prompts.get(4).contains("Practical Coding (5 of 5)");
        assert game.getPlayer().getWorkDone() == 1;
        assert msg.contains("Completed CS-102");
    }

    private static void testHybridTypedAnswerAcceptsFlexibleSpacing() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        int[] mcAnswers = {1, 0};
        int[] mcIdx = {0};
        String[] typedAnswers = {"  super( name , hours , true ) ;  ", "  @Override  "};
        int[] typedIdx = {0};

        CodeTask task = new CodeTask(
                "oop-lab-2",
                "Hybrid Lab",
                2,
                (q, opts) -> mcAnswers[mcIdx[0]++],
                prompt -> typedAnswers[typedIdx[0]++],
                samplePuzzles(),
                2,
                samplePracticals(),
                2,
                new Random(1)
        );

        String msg = game.run(task);
        Player player = game.getPlayer();

        assert player.getWorkDone() == 1;
        // 4/4 right: 70 + 4*2 = 78 sanity; 70 + 4*2 + 3 clean pass = 81 motivation
        assert player.get(Stat.SANITY) == 78;
        assert player.get(Stat.MOTIVATION) == 81;
        assert msg.contains("Clean pass bonus!");
    }

    private static void testTypedAnswerWrongRetryContinuesAndCancel() throws TaskBlockedException {
        // Case 1: Practical item 1 fails all 3 tries (1 wrong counted: -6/-4), item 2 typed right (+2/+2).
        Game continueGame = new Game(new Random(1));
        List<String> typedPrompts = new ArrayList<>();
        String[] typedInputs = {"wrong1;", "wrong2;", "wrong3;", "@Override"};
        int[] idx = {0};
        CodeTask continueTask = new CodeTask(
                "oop-lab-2",
                "Typed Continue Lab",
                2,
                (q, opts) -> -1,
                prompt -> {
                    typedPrompts.add(prompt);
                    return typedInputs[idx[0]++];
                },
                List.of(),
                0,
                samplePracticals(),
                2,
                new Random(1)
        );

        String msg = continueGame.run(continueTask);
        Player player = continueGame.getPlayer();

        assert typedPrompts.size() == 4;
        assert typedPrompts.get(1).contains("Retry 1 of 2");
        assert typedPrompts.get(2).contains("Retry 2 of 2");
        assert typedPrompts.get(3).contains("out of retries");
        assert player.getWorkDone() == 1;
        // 70 - 6 (1 wrong item) + 2 (1 right item) = 66 sanity; 70 - 4 + 2 = 68 motivation
        assert player.get(Stat.SANITY) == 66;
        assert player.get(Stat.MOTIVATION) == 68;
        assert continueGame.getHour() == 10;
        assert msg.contains("Completed Typed Continue Lab");

        // Case 2: Returning null from TextAsker cancels with no credit under Option A.
        Game cancelGame = new Game(new Random(1));
        CodeTask cancelTask = new CodeTask(
                "oop-lab-2",
                "Typed Cancel Lab",
                2,
                (q, opts) -> -1,
                prompt -> null,
                List.of(),
                0,
                samplePracticals(),
                1,
                new Random(1)
        );

        String cancelMsg = cancelGame.run(cancelTask);
        assert cancelGame.getPlayer().getWorkDone() == 0;
        assert cancelGame.getHour() == 10;
        assert cancelMsg.contains("canceled");
    }

    private static void testCleanPassAwardsWorkAndBonus() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        int[] answers = {1, 0};
        int[] idx = {0};
        CodeTask task = new CodeTask(
                "lab-1", "Lab 1", 2, (q, opts) -> answers[idx[0]++], samplePuzzles(), 2, new Random(1));

        String msg = game.run(task);
        Player player = game.getPlayer();

        assert player.getWorkDone() == 1;
        // 70 + 2*2 = 74 sanity; 70 + 2*2 + 3 clean-pass bonus = 77 motivation
        assert player.get(Stat.SANITY) == 74;
        assert player.get(Stat.MOTIVATION) == 77;
        assert game.getHour() == 10;
        assert player.get(Stat.ENERGY) == 66;
        assert msg.contains("Completed Lab 1");
    }

    private static void testRetryWithinLimitSucceeds() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        List<String> prompts = new ArrayList<>();
        // Q1 wrong once then right on Retry 1; Q2 right -> 0 counted wrong!
        int[] answers = {0, 1, 0};
        int[] idx = {0};
        CodeTask.Asker asker = (q, opts) -> {
            prompts.add(q);
            return answers[idx[0]++];
        };
        CodeTask task = new CodeTask(
                "lab-1", "Lab 1", 2, asker, samplePuzzles(), 2, new Random(1));

        String msg = game.run(task);
        Player player = game.getPlayer();

        assert prompts.size() == 3;
        assert prompts.get(1).contains("Retry 1 of 2");
        assert player.getWorkDone() == 1;
        // Solved within retries: no penalty deducted -> 70 + 4 = 74 sanity, 70 + 4 + 3 = 77 motivation
        assert player.get(Stat.SANITY) == 74;
        assert player.get(Stat.MOTIVATION) == 77;
        assert msg.contains("2/2 right, 0 wrong");
    }

    private static void testExhaustingRetriesContinuesAndCompilesStats() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        List<String> prompts = new ArrayList<>();
        // Q1 fails all 3 tries (1 counted wrong), then continues to Q2 and answers Q2 right (index 0)
        int[] answers = {0, 0, 0, 0};
        int[] idx = {0};
        CodeTask.Asker asker = (q, opts) -> {
            prompts.add(q);
            return answers[idx[0]++];
        };
        CodeTask task = new CodeTask(
                "lab-1", "Lab 1", 2, asker, samplePuzzles(), 2, new Random(1));

        String msg = game.run(task);
        Player player = game.getPlayer();

        assert prompts.size() == 4;
        assert prompts.get(2).contains("Retry 2 of 2");
        assert prompts.get(3).contains("out of retries");
        assert player.getWorkDone() == 1;
        // 70 - 6 (1 wrong item) + 2 (1 right item) = 66 sanity; 70 - 4 + 2 = 68 motivation
        assert player.get(Stat.SANITY) == 66;
        assert player.get(Stat.MOTIVATION) == 68;
        assert game.getHour() == 10;
        assert msg.contains("1/2 right, 1 wrong");
    }

    private static void testAllItemsMissedGivesNoWorkCredit() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        List<String> prompts = new ArrayList<>();
        // Q1 fails all 3 tries (0, 0, 0), Q2 fails all 3 tries (1, 1, 1) -> 0/2 right, 2 wrong
        int[] answers = {0, 0, 0, 1, 1, 1};
        int[] idx = {0};
        CodeTask.Asker alwaysWrong = (q, opts) -> {
            prompts.add(q);
            return answers[idx[0]++];
        };
        CodeTask task = new CodeTask(
                "lab-1", "Lab 1", 2, alwaysWrong, samplePuzzles(), 2, new Random(1));

        String msg = game.run(task);
        Player player = game.getPlayer();

        assert prompts.size() == 6;
        assert player.getWorkDone() == 0;
        // 70 - 2*6 = 58 sanity; 70 - 2*4 = 62 motivation
        assert player.get(Stat.SANITY) == 58;
        assert player.get(Stat.MOTIVATION) == 62;
        assert game.getHour() == 10;
        assert msg.contains("0/2 right (2 wrong");
        assert msg.contains("No work credit");
    }

    private static void testFiveItemFourRightOneWrongBalancedNetGain() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        List<CodeTask.Puzzle> threeMc = List.of(
                new CodeTask.Puzzle("Q1", new String[]{"Wrong", "Right"}, 1),
                new CodeTask.Puzzle("Q2", new String[]{"Right", "Wrong"}, 0),
                new CodeTask.Puzzle("Q3", new String[]{"Wrong", "Right"}, 1)
        );
        // Item 1 (MC): 1 wrong retry then right (0 counted wrong)
        // Item 2 (MC): fails all 3 tries (1 counted wrong: -6 Sanity, -4 Motivation)
        // Item 3 (MC): right
        int[] mcAnswers = {0, 1, 1, 1, 1, 1};
        int[] mcIdx = {0};
        // Item 4 & 5 (Practical): both right
        String[] typedAnswers = {"super(name, hours, true);", "@Override"};
        int[] typedIdx = {0};

        CodeTask task = new CodeTask(
                "oop-lab-2",
                "Balanced 5-Item Lab",
                2,
                (q, opts) -> mcAnswers[mcIdx[0]++],
                prompt -> typedAnswers[typedIdx[0]++],
                threeMc,
                3,
                samplePracticals(),
                2,
                new Random(1)
        );

        String msg = game.run(task);
        Player player = game.getPlayer();

        assert player.getWorkDone() == 1;
        // 4/5 right (+8 Sanity, +8 Motivation) and 1 wrong (-6 Sanity, -4 Motivation) -> net +2 Sanity, +4 Motivation
        assert player.get(Stat.SANITY) == 72;
        assert player.get(Stat.MOTIVATION) == 74;
        assert msg.contains("4/5 right, 1 wrong");
    }

    private static void testCancelGivesNoCreditOptionA() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        // Answer Q1 right, then cancel (-1) on Q2
        int[] answers = {1, -1};
        int[] idx = {0};
        CodeTask task = new CodeTask(
                "lab-1", "Lab 1", 2, (q, opts) -> answers[idx[0]++], samplePuzzles(), 2, new Random(1));

        String msg = game.run(task);
        Player player = game.getPlayer();

        assert player.getWorkDone() == 0;
        assert player.get(Stat.SANITY) == 70;
        assert game.getHour() == 10;
        assert msg.contains("canceled");
    }

    private static void testDuplicateAssignmentGivesNoExtraCredit() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        CodeTask.Asker rightAnswers = (q, opts) -> q.contains("Q1") ? 1 : 0;
        CodeTask first = new CodeTask(
                "lab-1", "Lab 1", 2, rightAnswers, samplePuzzles(), 2, new Random(1));
        CodeTask duplicate = new CodeTask(
                "lab-1", "Lab 1 Retry", 2, rightAnswers, samplePuzzles(), 2, new Random(1));

        game.run(first);
        if (game.bathroomUrge()) {
            game.bathroom(true);
        }
        String msg = game.run(duplicate);
        Player player = game.getPlayer();

        assert player.getWorkDone() == 1;
        // First run gave +4 sanity (74) and +7 motivation (77); second run adds nothing
        assert player.get(Stat.SANITY) == 74;
        assert player.get(Stat.MOTIVATION) == 77;
        assert msg.contains("already completed");
    }

    private static void testZeroEnergyBlocksBeforePuzzle() {
        Game game = new Game(new Random(1));
        Player player = game.getPlayer();
        player.change(Stat.ENERGY, -100);
        assert player.get(Stat.ENERGY) == 0;

        int[] askCount = {0};
        CodeTask task = new CodeTask("lab-1", "Lab 1", 2, (q, opts) -> {
            askCount[0]++;
            return 1;
        }, samplePuzzles(), 2, new Random(1));

        boolean blocked = false;
        try {
            game.run(task);
        } catch (TaskBlockedException e) {
            blocked = true;
        }

        assert blocked;
        assert askCount[0] == 0;
        assert game.getHour() == 8;
        assert player.getWorkDone() == 0;
    }

    private static void testNightWrongAnswerExtraPenalty() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        Task waitUntilEvening = new Task("Wait", 10, false) {
            @Override
            protected String apply(Player player, int hourNow) {
                return "Waited";
            }
        };
        game.run(waitUntilEvening);
        if (game.bathroomUrge()) {
            game.bathroom(true);
        }
        assert game.getHour() == 18;

        List<String> prompts = new ArrayList<>();
        // Q1 fails all 3 tries (-8 night Sanity), Q2 right (+2 Sanity)
        int[] answers = {0, 0, 0, 0};
        int[] idx = {0};
        CodeTask nightTask = new CodeTask("night-lab", "Night Lab", 2, (q, opts) -> {
            prompts.add(q);
            return answers[idx[0]++];
        }, samplePuzzles(), 2, new Random(1));

        game.run(nightTask);
        // 70 - 8 (night wrong) + 2 (1 right) = 64 sanity
        assert game.getPlayer().get(Stat.SANITY) == 64;
        assert prompts.get(3).contains("Night fatigue");
    }

    private static void testBurnoutEndsGame() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        game.getPlayer().change(Stat.SANITY, -65); // Sanity = 5
        assert game.getPlayer().get(Stat.SANITY) == 5;

        // Fail Q1 on all 3 tries -> -6 Sanity drops Sanity to 0 and triggers burnout
        CodeTask task = new CodeTask(
                "lab-1", "Lab 1", 2, (q, opts) -> 0, samplePuzzles(), 2, new Random(1));
        String msg = game.run(task);

        assert game.getPlayer().isBurnedOut();
        assert game.isOver();
        assert game.ending() == Ending.BAD;
        assert msg.contains("sanity hit 0");
    }
}
