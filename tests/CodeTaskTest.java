import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/*
 * Scripted unit checks for CodeTask and JavaCodeRunner (Mesiah's component).
 * Run with:
 *   javac -encoding UTF-8 -d out src/*.java tests/CodeTaskTest.java
 *   java -ea -cp out CodeTaskTest
 */
public class CodeTaskTest {

    public static void main(String[] args) throws TaskBlockedException {
        testPoolHas50UniqueBeginnerQuestions();
        testPracticalPoolHas32TasksAcross4Subjects();
        testJavaCodeRunnerCompileRunAndError();
        testSubjectFourArgRuns3MultipleChoiceAnd2PracticalFallback();
        testMiniIdeRunsRealJavaCodeAndKeepsEditorCodeOnRetry();
        testTypedRetryExhaustedContinuesAndCancel();
        testCleanPassAwardsWorkAndBonus();
        testRetryWithinLimitSucceeds();
        testExhaustingRetriesContinuesAndCompilesStats();
        testAllItemsMissedGivesNoWorkCredit();
        testFiveItemFourRightOneWrongBalancedNetGain();
        testCancelGivesNoCreditOptionA();
        testCompletedAssignmentCannotBeChosenAgain();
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
                        "cs-102",
                        "Write a simple for loop printing 1 to 3 (one per line).",
                        "public class Solution {\n    public static void main(String[] args) {\n        // TODO\n    }\n}",
                        "1\n2\n3",
                        "for",
                        new String[]{
                                "for (int i = 1; i <= 3; i++) { System.out.println(i); }",
                                "System.out.println(1);"
                        },
                        0
                ),
                new CodeTask.PracticalTask(
                        "cs-102",
                        "Print Pass if score >= 60.",
                        "public class Solution {\n    public static void main(String[] args) {\n        int score = 75;\n    }\n}",
                        "Pass",
                        "if",
                        new String[]{
                                "if (score >= 60) System.out.println(\"Pass\");",
                                "System.out.println(\"Fail\");"
                        },
                        0
                )
        );
    }

    private static void testPoolHas50UniqueBeginnerQuestions() {
        List<CodeTask.Puzzle> pool = CodeTask.getQuestionPool();
        assert pool.size() >= 50 : "Expected at least 50 questions, got " + pool.size();

        Set<String> seen = new HashSet<>();
        for (CodeTask.Puzzle puzzle : pool) {
            boolean unique = seen.add(puzzle.getQuestion());
            assert unique : "Duplicate question found: " + puzzle.getQuestion();
            int idx = puzzle.getCorrectIndex();
            assert idx >= 0 && idx < puzzle.getOptions().length : "Invalid correctIndex";
        }

        assert CodeTask.getQuestionsForSubject("cs101-a1").size() == 15;
        assert CodeTask.getQuestionsForSubject("cs102-a2").size() == 15;
        assert CodeTask.getQuestionsForSubject("cs103-a1").size() == 10;
        assert CodeTask.getQuestionsForSubject("cs104-a2").size() == 10;
        assert CodeTask.getQuestionsForSubject("unknown").size() == pool.size();
    }

    private static void testPracticalPoolHas32TasksAcross4Subjects() {
        List<CodeTask.PracticalTask> pool = CodeTask.getPracticalPool();
        assert pool.size() >= 30 : "Expected at least 30 practical tasks, got " + pool.size();

        Set<String> seenPrompts = new HashSet<>();
        for (CodeTask.PracticalTask task : pool) {
            boolean unique = seenPrompts.add(task.getPrompt());
            assert unique : "Duplicate practical prompt: " + task.getPrompt();
            assert !task.getStarterCode().isBlank() : "Starter code missing";
            assert !task.getExpectedOutput().isBlank() : "Expected output missing";
        }

        String[] subjects = {"cs-101", "cs-102", "cs-103", "cs-104"};
        for (String subject : subjects) {
            List<CodeTask.PracticalTask> subjectTasks = CodeTask.getPracticalTasksForSubject(subject);
            assert subjectTasks.size() == 8 : "Expected 8 tasks for " + subject + ", got " + subjectTasks.size();
            for (CodeTask.PracticalTask task : subjectTasks) {
                assert subject.equals(task.getSubjectId());
            }
        }
        assert CodeTask.getPracticalTasksForSubject("cs101-a1").size() == 8;
        assert CodeTask.getPracticalTasksForSubject("custom-lab").size() == pool.size();
    }

    private static void testJavaCodeRunnerCompileRunAndError() {
        // 1. Valid beginner loop
        String validCode = "public class Solution {\n"
                + "    public static void main(String[] args) {\n"
                + "        for (int i = 1; i <= 3; i++) {\n"
                + "            System.out.println(i);\n"
                + "        }\n"
                + "    }\n"
                + "}";
        JavaCodeRunner.RunResult ok = JavaCodeRunner.run(validCode);
        assert ok.isCompiled() : "Expected compile success: " + ok.getErrorOutput();
        assert ok.isSuccess() : "Expected run success: " + ok.getErrorOutput();
        assert "1\n2\n3".equals(JavaCodeRunner.normalizeOutput(ok.getStdout()));

        // 2. Auto-wrap raw beginner statement
        JavaCodeRunner.RunResult wrapped = JavaCodeRunner.run("System.out.println(2 + 3);");
        assert wrapped.isSuccess() : "Expected wrapped snippet to run: " + wrapped.getErrorOutput();
        assert "5".equals(JavaCodeRunner.normalizeOutput(wrapped.getStdout()));

        // 3. Syntax error (missing semicolon)
        JavaCodeRunner.RunResult broken = JavaCodeRunner.run("System.out.println(\"oops\")");
        assert !broken.isCompiled() : "Expected compile error on missing semicolon";
        assert !broken.getErrorOutput().isBlank();
    }

    private static void testSubjectFourArgRuns3MultipleChoiceAnd2PracticalFallback() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        List<String> prompts = new ArrayList<>();

        CodeTask.Asker smartAsker = (prompt, opts) -> {
            prompts.add(prompt);
            for (CodeTask.Puzzle puzzle : CodeTask.getQuestionsForSubject("cs102-a1")) {
                if (prompt.contains(puzzle.getQuestion())) {
                    return puzzle.getCorrectIndex();
                }
            }
            for (CodeTask.PracticalTask practical : CodeTask.getPracticalTasksForSubject("cs102-a1")) {
                if (prompt.contains(practical.getPrompt())) {
                    return practical.getCorrectOptionIndex();
                }
            }
            return -1;
        };

        CodeTask lab = new CodeTask("cs102-a1", "Assignment 1: If / Else Decisions (2h)", 2, smartAsker);
        String msg = game.run(lab);

        assert prompts.size() == 5 : "Expected 3 MC + 2 practical = 5 prompts, got " + prompts.size();
        assert prompts.get(0).contains("Multiple Choice (1 of 5)");
        assert prompts.get(1).contains("Multiple Choice (2 of 5)");
        assert prompts.get(2).contains("Multiple Choice (3 of 5)");
        assert prompts.get(3).contains("Practical Coding (4 of 5)");
        assert prompts.get(4).contains("Practical Coding (5 of 5)");
        assert game.getPlayer().getWorkDone() == 1;
        assert msg.contains("Completed Assignment 1");
    }

    private static void testMiniIdeRunsRealJavaCodeAndKeepsEditorCodeOnRetry() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        int[] mcAnswers = {1, 0};
        int[] mcIdx = {0};

        List<String> seenPrompts = new ArrayList<>();
        List<String> seenStarterCodes = new ArrayList<>();
        int[] ideCall = {0};

        CodeTask.TextAsker ideAsker = (prompt, starterCode) -> {
            seenPrompts.add(prompt);
            seenStarterCodes.add(starterCode);
            int call = ideCall[0]++;
            if (call == 0) {
                // First attempt on task 1: prints 1..2 instead of 1..3 -> triggers retry
                return "public class Solution {\n    public static void main(String[] args) {\n"
                        + "        for (int i = 1; i <= 2; i++) System.out.println(i);\n    }\n}";
            }
            if (call == 1) {
                // Retry on task 1: fixed loop 1..3 (verify previous code stayed in starterCode!)
                return "public class Solution {\n    public static void main(String[] args) {\n"
                        + "        for (int i = 1; i <= 3; i++) System.out.println(i);\n    }\n}";
            }
            // Task 2: valid if statement printing Pass
            return "public class Solution {\n    public static void main(String[] args) {\n"
                    + "        int score = 75;\n        if (score >= 60) System.out.println(\"Pass\");\n    }\n}";
        };

        CodeTask task = new CodeTask(
                "cs102-a1",
                "Mini IDE Lab",
                2,
                (q, opts) -> mcAnswers[mcIdx[0]++],
                ideAsker,
                samplePuzzles(),
                2,
                samplePracticals(),
                2,
                new Random(1)
        );

        String msg = game.run(task);
        Player player = game.getPlayer();

        assert seenPrompts.size() == 3;
        assert seenPrompts.get(1).contains("Retry 1 of 2");
        assert seenPrompts.get(1).contains("Output did not match");
        // Verify the IDE preserved the student's previous attempt on retry
        assert seenStarterCodes.get(1).contains("i <= 2");
        assert player.getWorkDone() == 1;
        // Solved within retries: 4/4 right, 0 counted wrong -> 70 + 8 = 78 Sanity, 70 + 8 + 3 = 81 Motivation
        assert player.get(Stat.SANITY) == 78;
        assert player.get(Stat.MOTIVATION) == 81;
        assert msg.contains("Clean pass bonus!");
    }

    private static void testTypedRetryExhaustedContinuesAndCancel() throws TaskBlockedException {
        // Case 1: Practical item 1 fails all 3 tries (missing 'for' keyword), continues to item 2, item 2 passes.
        Game continueGame = new Game(new Random(1));
        List<String> typedPrompts = new ArrayList<>();
        int[] idx = {0};
        String[] typedInputs = {
                "System.out.println(\"no loop\");",
                "System.out.println(\"still no loop\");",
                "System.out.println(\"final fail\");",
                "int score = 75; if (score >= 60) System.out.println(\"Pass\");"
        };
        CodeTask continueTask = new CodeTask(
                "cs102-a2",
                "Typed Continue Lab",
                2,
                (q, opts) -> -1,
                (prompt, starter) -> {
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
        assert typedPrompts.get(1).contains("for");
        assert typedPrompts.get(2).contains("Retry 2 of 2");
        assert typedPrompts.get(3).contains("out of retries");
        assert player.getWorkDone() == 1;
        assert player.get(Stat.SANITY) == 66;
        assert player.get(Stat.MOTIVATION) == 68;
        assert continueGame.getHour() == 10;
        assert msg.contains("Completed Typed Continue Lab");

        // Case 2: Returning null from TextAsker cancels with no credit under Option A.
        Game cancelGame = new Game(new Random(1));
        CodeTask cancelTask = new CodeTask(
                "cs102-a3",
                "Typed Cancel Lab",
                2,
                (q, opts) -> -1,
                (prompt, starter) -> null,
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
                "cs101-a1", "Lab 1", 2, (q, opts) -> answers[idx[0]++], samplePuzzles(), 2, new Random(1));

        String msg = game.run(task);
        Player player = game.getPlayer();

        assert player.getWorkDone() == 1;
        assert player.get(Stat.SANITY) == 74;
        assert player.get(Stat.MOTIVATION) == 77;
        assert game.getHour() == 10;
        assert player.get(Stat.ENERGY) == 66;
        assert msg.contains("Completed Lab 1");
    }

    private static void testRetryWithinLimitSucceeds() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        List<String> prompts = new ArrayList<>();
        int[] answers = {0, 1, 0};
        int[] idx = {0};
        CodeTask.Asker asker = (q, opts) -> {
            prompts.add(q);
            return answers[idx[0]++];
        };
        CodeTask task = new CodeTask(
                "cs101-a1", "Lab 1", 2, asker, samplePuzzles(), 2, new Random(1));

        String msg = game.run(task);
        Player player = game.getPlayer();

        assert prompts.size() == 3;
        assert prompts.get(1).contains("Retry 1 of 2");
        assert player.getWorkDone() == 1;
        assert player.get(Stat.SANITY) == 74;
        assert player.get(Stat.MOTIVATION) == 77;
        assert msg.contains("2/2 right, 0 wrong");
    }

    private static void testExhaustingRetriesContinuesAndCompilesStats() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        List<String> prompts = new ArrayList<>();
        int[] answers = {0, 0, 0, 0};
        int[] idx = {0};
        CodeTask.Asker asker = (q, opts) -> {
            prompts.add(q);
            return answers[idx[0]++];
        };
        CodeTask task = new CodeTask(
                "cs101-a1", "Lab 1", 2, asker, samplePuzzles(), 2, new Random(1));

        String msg = game.run(task);
        Player player = game.getPlayer();

        assert prompts.size() == 4;
        assert prompts.get(2).contains("Retry 2 of 2");
        assert prompts.get(3).contains("out of retries");
        assert player.getWorkDone() == 1;
        assert player.get(Stat.SANITY) == 66;
        assert player.get(Stat.MOTIVATION) == 68;
        assert game.getHour() == 10;
        assert msg.contains("1/2 right, 1 wrong");
    }

    private static void testAllItemsMissedGivesNoWorkCredit() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        List<String> prompts = new ArrayList<>();
        int[] answers = {0, 0, 0, 1, 1, 1};
        int[] idx = {0};
        CodeTask.Asker alwaysWrong = (q, opts) -> {
            prompts.add(q);
            return answers[idx[0]++];
        };
        CodeTask task = new CodeTask(
                "cs101-a1", "Lab 1", 2, alwaysWrong, samplePuzzles(), 2, new Random(1));

        String msg = game.run(task);
        Player player = game.getPlayer();

        assert prompts.size() == 6;
        assert player.getWorkDone() == 0;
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
        int[] mcAnswers = {0, 1, 1, 1, 1, 1};
        int[] mcIdx = {0};
        String[] typedAnswers = {
                "for (int i = 1; i <= 3; i++) System.out.println(i);",
                "int score = 75; if (score >= 60) System.out.println(\"Pass\");"
        };
        int[] typedIdx = {0};

        CodeTask task = new CodeTask(
                "cs102-a1",
                "Balanced 5-Item Lab",
                2,
                (q, opts) -> mcAnswers[mcIdx[0]++],
                (prompt, starter) -> typedAnswers[typedIdx[0]++],
                threeMc,
                3,
                samplePracticals(),
                2,
                new Random(1)
        );

        String msg = game.run(task);
        Player player = game.getPlayer();

        assert player.getWorkDone() == 1;
        assert player.get(Stat.SANITY) == 72;
        assert player.get(Stat.MOTIVATION) == 74;
        assert msg.contains("4/5 right, 1 wrong");
    }

    private static void testCancelGivesNoCreditOptionA() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        int[] answers = {1, -1};
        int[] idx = {0};
        CodeTask task = new CodeTask(
                "cs101-a1", "Lab 1", 2, (q, opts) -> answers[idx[0]++], samplePuzzles(), 2, new Random(1));

        String msg = game.run(task);
        Player player = game.getPlayer();

        assert player.getWorkDone() == 0;
        assert player.get(Stat.SANITY) == 70;
        assert game.getHour() == 10;
        assert msg.contains("canceled");
    }

    private static void testCompletedAssignmentCannotBeChosenAgain() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        CodeTask.Asker rightAnswers = (q, opts) -> q.contains("Q1") ? 1 : 0;
        CodeTask first = new CodeTask(
                "cs101-a1", "Assignment 1", 2, rightAnswers, samplePuzzles(), 2, new Random(1));
        CodeTask sameId = new CodeTask(
                "cs101-a1", "Assignment 1", 2, rightAnswers, samplePuzzles(), 2, new Random(1));

        game.run(first);
        if (game.bathroomUrge()) {
            game.bathroom(true);
        }
        int hourAfterFirst = game.getHour();
        int apAfterFirst = game.getActionPoints();

        boolean blocked = false;
        try {
            game.run(sameId);
        } catch (TaskBlockedException e) {
            blocked = true;
            assert e.getMessage().contains("already completed");
        }

        assert blocked : "Completed assignment must be blocked from running again";
        assert game.getPlayer().getWorkDone() == 1;
        assert game.getHour() == hourAfterFirst;
        assert game.getActionPoints() == apAfterFirst;
    }

    private static void testZeroEnergyBlocksBeforePuzzle() {
        Game game = new Game(new Random(1));
        Player player = game.getPlayer();
        player.change(Stat.ENERGY, -100);
        assert player.get(Stat.ENERGY) == 0;

        int[] askCount = {0};
        CodeTask task = new CodeTask("cs101-a1", "Lab 1", 2, (q, opts) -> {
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
        int[] answers = {0, 0, 0, 0};
        int[] idx = {0};
        CodeTask nightTask = new CodeTask("cs101-a2", "Night Lab", 2, (q, opts) -> {
            prompts.add(q);
            return answers[idx[0]++];
        }, samplePuzzles(), 2, new Random(1));

        game.run(nightTask);
        assert game.getPlayer().get(Stat.SANITY) == 64;
        assert prompts.get(3).contains("Night fatigue");
    }

    private static void testBurnoutEndsGame() throws TaskBlockedException {
        Game game = new Game(new Random(1));
        game.getPlayer().change(Stat.SANITY, -65);
        assert game.getPlayer().get(Stat.SANITY) == 5;

        CodeTask task = new CodeTask(
                "cs101-a1", "Lab 1", 2, (q, opts) -> 0, samplePuzzles(), 2, new Random(1));
        String msg = game.run(task);

        assert game.getPlayer().isBurnedOut();
        assert game.isOver();
        assert game.ending() == Ending.BAD;
        assert msg.contains("sanity hit 0");
    }
}
