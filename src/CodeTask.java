/*
 * CodeTask — beginner-friendly coding assignments, multiple-choice quizzes, and live Java coding tasks.
 *
 * Purpose:  Lets the player work on 10 assignments across 4 subjects (3, 3, 2, 2).
 *           Each assignment gives 3 multiple-choice questions and 2 practical coding tasks.
 *           Blocked when energy is 0, AP is 0, or the assignment is already completed.
 * Rules:    Up to 2 wrong retries are allowed per item (3 attempts total).
 *           Failed retries do not count as a wrong answer or subtract stats until the
 *           final retry fails, so each item ends as either 1 right or 1 wrong.
 *           Practical tasks compile and run the player's Java code via JavaCodeRunner,
 *           keeping their editor code across retries.
 *           Canceling ends the attempt with no work credit (Option A: clock still advances).
 * Design:   Uses Asker for multiple-choice dialogs (and fallback options) and TextAsker
 *           for the Mini Java IDE dialog in GameWindow.
 */

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.regex.Pattern;

public class CodeTask extends Task {

    /**
     * Bridge between CodeTask and the UI for multiple-choice prompts.
     * GameWindow passes this::askCodeQuestion so CodeTask stays free of Swing code.
     */
    public interface Asker {
        int ask(String question, String[] options);
    }

    /**
     * Optional bridge for the Mini Java IDE dialog (returns null if canceled).
     * Receives the prompt and starter/previous code so edits persist across retries.
     */
    public interface TextAsker {
        String askCode(String prompt, String starterCode);
    }

    /**
     * Stores one multiple-choice Java question tagged with a subject ID.
     */
    public static class Puzzle {
        private final String subjectId;
        private final String question;
        private final String[] options;
        private final int correctIndex;

        public Puzzle(String question, String[] options, int correctIndex) {
            this("general", question, options, correctIndex);
        }

        public Puzzle(String subjectId, String question, String[] options, int correctIndex) {
            this.subjectId = Objects.requireNonNull(subjectId, "subjectId");
            if (this.subjectId.isBlank()) {
                throw new IllegalArgumentException("subjectId must not be blank.");
            }
            this.question = Objects.requireNonNull(question, "question");
            if (this.question.isBlank()) {
                throw new IllegalArgumentException("question must not be blank.");
            }
            Objects.requireNonNull(options, "options");
            if (options.length < 2) {
                throw new IllegalArgumentException("At least two options are required.");
            }
            if (correctIndex < 0 || correctIndex >= options.length) {
                throw new IllegalArgumentException("correctIndex out of bounds: " + correctIndex);
            }
            this.options = options.clone();
            for (String option : this.options) {
                if (option == null || option.isBlank()) {
                    throw new IllegalArgumentException("Puzzle options must not be blank.");
                }
            }
            this.correctIndex = correctIndex;
        }

        public String getSubjectId() {
            return subjectId;
        }

        public String getQuestion() {
            return question;
        }

        public String[] getOptions() {
            return options.clone();
        }

        public int getCorrectIndex() {
            return correctIndex;
        }
    }

    /**
     * Stores one beginner practical coding task that can be compiled and executed
     * in the Mini Java IDE (or answered via fallback options when TextAsker is absent).
     */
    public static class PracticalTask {
        private final String subjectId;
        private final String prompt;
        private final String starterCode;
        private final String expectedOutput;
        private final String requiredKeyword;
        private final String[] fallbackOptions;
        private final int correctOptionIndex;

        public static class CheckResult {
            private final boolean passed;
            private final String feedback;

            public CheckResult(boolean passed, String feedback) {
                this.passed = passed;
                this.feedback = feedback == null ? "" : feedback;
            }

            public boolean isPassed() {
                return passed;
            }

            public String getFeedback() {
                return feedback;
            }
        }

        public PracticalTask(
                String subjectId,
                String prompt,
                String starterCode,
                String expectedOutput,
                String requiredKeyword,
                String[] fallbackOptions,
                int correctOptionIndex) {
            this.subjectId = Objects.requireNonNull(subjectId, "subjectId");
            if (this.subjectId.isBlank()) {
                throw new IllegalArgumentException("subjectId must not be blank.");
            }
            this.prompt = Objects.requireNonNull(prompt, "prompt");
            if (this.prompt.isBlank()) {
                throw new IllegalArgumentException("prompt must not be blank.");
            }
            this.starterCode = Objects.requireNonNull(starterCode, "starterCode");
            this.expectedOutput = Objects.requireNonNull(expectedOutput, "expectedOutput");
            this.requiredKeyword = requiredKeyword == null ? "" : requiredKeyword.trim();
            Objects.requireNonNull(fallbackOptions, "fallbackOptions");
            if (fallbackOptions.length < 2) {
                throw new IllegalArgumentException("At least two fallback options are required.");
            }
            if (correctOptionIndex < 0 || correctOptionIndex >= fallbackOptions.length) {
                throw new IllegalArgumentException("correctOptionIndex out of bounds: " + correctOptionIndex);
            }
            this.fallbackOptions = fallbackOptions.clone();
            for (String option : this.fallbackOptions) {
                if (option == null || option.isBlank()) {
                    throw new IllegalArgumentException("Fallback options must not be blank.");
                }
            }
            this.correctOptionIndex = correctOptionIndex;
        }

        public String getSubjectId() {
            return subjectId;
        }

        public String getPrompt() {
            return prompt;
        }

        public String getStarterCode() {
            return starterCode;
        }

        public String getExpectedOutput() {
            return expectedOutput;
        }

        public String getRequiredKeyword() {
            return requiredKeyword;
        }

        public String[] getFallbackOptions() {
            return fallbackOptions.clone();
        }

        public int getCorrectOptionIndex() {
            return correctOptionIndex;
        }

        /**
         * Compiles and runs userCode, checking required keyword usage and exact program output.
         */
        public CheckResult checkCode(String userCode) {
            if (userCode == null || userCode.isBlank()) {
                return new CheckResult(false, "Your code editor is empty. Write some Java code first.");
            }
            if (!requiredKeyword.isEmpty() && !containsKeyword(userCode, requiredKeyword)) {
                return new CheckResult(false, "Hint: your solution must use '" + requiredKeyword + "'.");
            }

            JavaCodeRunner.RunResult result = JavaCodeRunner.run(userCode);
            if (!result.isCompiled()) {
                return new CheckResult(false, "Compile error:\n" + result.getErrorOutput());
            }
            if (result.isTimedOut()) {
                return new CheckResult(false, result.getErrorOutput());
            }
            if (!result.isSuccess()) {
                return new CheckResult(false, "Runtime error:\n" + result.getErrorOutput());
            }

            String actual = JavaCodeRunner.normalizeOutput(result.getStdout());
            String expected = JavaCodeRunner.normalizeOutput(expectedOutput);
            if (actual.equals(expected)) {
                return new CheckResult(true, "Output matched!");
            }
            return new CheckResult(
                    false,
                    "Output did not match.\nExpected:\n" + expected
                            + "\nGot:\n" + (actual.isEmpty() ? "(no output)" : actual)
            );
        }

        private static boolean containsKeyword(String code, String keyword) {
            Pattern pattern = Pattern.compile("\\b" + Pattern.quote(keyword) + "\\b");
            return pattern.matcher(code).find();
        }
    }

    public static final int MAX_RETRIES = 2;

    private static final int MULTIPLE_CHOICE_COUNT = 3;
    private static final int PRACTICAL_COUNT = 2;
    private static final int NIGHT_HOUR = 18;
    private static final int WRONG_SANITY_DAY = -6;
    private static final int WRONG_SANITY_NIGHT = -8;
    private static final int WRONG_MOTIVATION = -4;
    private static final int RIGHT_SANITY_GAIN = 2;
    private static final int RIGHT_MOTIVATION_GAIN = 2;
    private static final int CLEAN_PASS_BONUS = 3;

    private static final List<Puzzle> DEFAULT_QUESTIONS = createQuestionPool();
    private static final List<PracticalTask> DEFAULT_PRACTICALS = createPracticalPool();

    private final String assignmentId;
    private final Asker asker;
    private final TextAsker textAsker;
    private final List<Puzzle> questionPool;
    private final int questionCount;
    private final List<PracticalTask> practicalPool;
    private final int practicalCount;
    private final Random random;

    /**
     * Primary constructor used by GameWindow when TextAsker is not supplied.
     */
    public CodeTask(String assignmentId, String name, int hours, Asker asker) {
        this(
                assignmentId,
                name,
                hours,
                asker,
                null,
                getQuestionsForSubject(assignmentId),
                MULTIPLE_CHOICE_COUNT,
                getPracticalTasksForSubject(assignmentId),
                PRACTICAL_COUNT,
                new Random()
        );
    }

    /**
     * Hybrid constructor used by GameWindow to open the Mini Java IDE dialog via TextAsker.
     */
    public CodeTask(String assignmentId, String name, int hours, Asker asker, TextAsker textAsker) {
        this(
                assignmentId,
                name,
                hours,
                asker,
                textAsker,
                getQuestionsForSubject(assignmentId),
                MULTIPLE_CHOICE_COUNT,
                getPracticalTasksForSubject(assignmentId),
                PRACTICAL_COUNT,
                new Random()
        );
    }

    /**
     * Backwards-compatible constructor for multiple-choice-only scripted tests.
     */
    public CodeTask(
            String assignmentId,
            String name,
            int hours,
            Asker asker,
            List<Puzzle> questionPool,
            int questionCount,
            Random random) {
        this(assignmentId, name, hours, asker, null, questionPool, questionCount, List.of(), 0, random);
    }

    /**
     * Full constructor allowing tests to supply custom multiple-choice and practical pools.
     */
    public CodeTask(
            String assignmentId,
            String name,
            int hours,
            Asker asker,
            TextAsker textAsker,
            List<Puzzle> questionPool,
            int questionCount,
            List<PracticalTask> practicalPool,
            int practicalCount,
            Random random) {
        // needsEnergy = true so Task.perform throws TaskBlockedException at 0 energy.
        super(Objects.requireNonNull(name, "name"), hours, true);
        if (assignmentId == null || assignmentId.isBlank()) {
            throw new IllegalArgumentException("assignmentId is required.");
        }
        Objects.requireNonNull(questionPool, "questionPool");
        Objects.requireNonNull(practicalPool, "practicalPool");
        if (questionCount < 0 || practicalCount < 0 || (questionCount + practicalCount == 0)) {
            throw new IllegalArgumentException("At least one question or practical task is required.");
        }
        if (questionCount > 0 && questionPool.isEmpty()) {
            throw new IllegalArgumentException("questionPool must not be empty when questionCount > 0.");
        }
        if (practicalCount > 0 && practicalPool.isEmpty()) {
            throw new IllegalArgumentException("practicalPool must not be empty when practicalCount > 0.");
        }
        this.assignmentId = assignmentId;
        this.asker = Objects.requireNonNull(asker, "asker");
        this.textAsker = textAsker;
        this.questionPool = new ArrayList<>(questionPool);
        this.questionCount = Math.min(questionCount, this.questionPool.size());
        this.practicalPool = new ArrayList<>(practicalPool);
        this.practicalCount = Math.min(practicalCount, this.practicalPool.size());
        this.random = Objects.requireNonNull(random, "random");
    }

    public String getAssignmentId() {
        return assignmentId;
    }

    public static List<Puzzle> getQuestionPool() {
        return DEFAULT_QUESTIONS;
    }

    public static List<PracticalTask> getPracticalPool() {
        return DEFAULT_PRACTICALS;
    }

    /**
     * Maps assignment IDs (e.g., "cs101-a1") or subject IDs ("cs-101") to a subject key.
     */
    public static String resolveSubjectId(String assignmentOrSubjectId) {
        if (assignmentOrSubjectId == null) {
            return "";
        }
        String lower = assignmentOrSubjectId.toLowerCase();
        if (lower.startsWith("cs101") || lower.equals("cs-101")) {
            return "cs-101";
        }
        if (lower.startsWith("cs102") || lower.equals("cs-102")) {
            return "cs-102";
        }
        if (lower.startsWith("cs103") || lower.equals("cs-103")) {
            return "cs-103";
        }
        if (lower.startsWith("cs104") || lower.equals("cs-104")) {
            return "cs-104";
        }
        return "";
    }

    public static List<Puzzle> getQuestionsForSubject(String assignmentOrSubjectId) {
        String subject = resolveSubjectId(assignmentOrSubjectId);
        if (subject.isEmpty()) {
            return DEFAULT_QUESTIONS;
        }
        List<Puzzle> matched = new ArrayList<>();
        for (Puzzle puzzle : DEFAULT_QUESTIONS) {
            if (puzzle.getSubjectId().equals(subject)) {
                matched.add(puzzle);
            }
        }
        return matched.isEmpty() ? DEFAULT_QUESTIONS : Collections.unmodifiableList(matched);
    }

    public static List<PracticalTask> getPracticalTasksForSubject(String assignmentOrSubjectId) {
        String subject = resolveSubjectId(assignmentOrSubjectId);
        if (subject.isEmpty()) {
            return DEFAULT_PRACTICALS;
        }
        List<PracticalTask> matched = new ArrayList<>();
        for (PracticalTask task : DEFAULT_PRACTICALS) {
            if (task.getSubjectId().equals(subject)) {
                matched.add(task);
            }
        }
        return matched.isEmpty() ? DEFAULT_PRACTICALS : Collections.unmodifiableList(matched);
    }

    @Override
    protected String apply(Player player, int hourNow) {
        return applyTurn(player, hourNow).message();
    }

    @Override
    protected Outcome applyTurn(Player player, int hourNow) {
        List<Puzzle> selectedQuestions = pickSubset(questionPool, questionCount);
        List<PracticalTask> selectedPracticals = pickSubset(practicalPool, practicalCount);
        int totalItems = selectedQuestions.size() + selectedPracticals.size();

        boolean isNight = hourNow >= NIGHT_HOUR;
        int sanityPenalty = isNight ? WRONG_SANITY_NIGHT : WRONG_SANITY_DAY;
        int correctCount = 0;
        int wrongCount = 0;
        int totalSanityLoss = 0;
        int totalMotivationLoss = 0;
        int itemNumber = 1;
        String feedback = "";

        // Phase 1: Multiple-choice questions
        for (Puzzle puzzle : selectedQuestions) {
            int retries = 0;
            while (true) {
                String prompt = feedback
                        + getName() + " — Multiple Choice (" + itemNumber + " of " + totalItems + ")\n\n"
                        + puzzle.getQuestion();
                String[] options = puzzle.getOptions();
                int choice = asker.ask(prompt, options);

                // Negative or out-of-range index means the player canceled or closed the dialog.
                if (choice < 0 || choice >= options.length) {
                    return new Outcome(getName() + " canceled. No work credit earned.", false);
                }

                if (choice == puzzle.getCorrectIndex()) {
                    correctCount++;
                    player.gradeMajorItem(true, 0, 0);
                    feedback = "Correct! (+" + RIGHT_SANITY_GAIN + " Sanity, +"
                            + RIGHT_MOTIVATION_GAIN + " Motivation)\n\n";
                    itemNumber++;
                    break;
                }

                if (retries < MAX_RETRIES) {
                    retries++;
                    feedback = buildRetryFeedback(retries, "");
                } else {
                    // Only the final failed attempt counts as 1 wrong answer and deducts stats.
                    wrongCount++;
                    var loss = player.gradeMajorItem(false, sanityPenalty, WRONG_MOTIVATION);
                    totalSanityLoss += loss.get(Stat.SANITY);
                    totalMotivationLoss += loss.get(Stat.MOTIVATION);
                    if (player.isBurnedOut()) {
                        return new Outcome(getName() + " failed — sanity hit 0!", false);
                    }
                    feedback = buildFailedItemFeedback(loss.get(Stat.SANITY), loss.get(Stat.MOTIVATION), isNight);
                    itemNumber++;
                    break;
                }
            }
        }

        // Phase 2: Practical coding tasks (Mini Java IDE via TextAsker, else fallback choices)
        for (PracticalTask practical : selectedPracticals) {
            int retries = 0;
            String currentCode = practical.getStarterCode();

            while (true) {
                String prompt = feedback
                        + getName() + " — Practical Coding (" + itemNumber + " of " + totalItems + ")\n\n"
                        + practical.getPrompt()
                        + "\nExpected output:\n" + practical.getExpectedOutput();

                boolean solved;
                String checkHint = "";
                if (textAsker != null) {
                    String typed = textAsker.askCode(prompt, currentCode);
                    if (typed == null) {
                        return new Outcome(getName() + " canceled. No work credit earned.", false);
                    }
                    // Keep the player's latest code in the editor across retries.
                    currentCode = typed;
                    PracticalTask.CheckResult check = practical.checkCode(typed);
                    solved = check.isPassed();
                    checkHint = check.getFeedback();
                } else {
                    String[] options = practical.getFallbackOptions();
                    int choice = asker.ask(prompt, options);
                    if (choice < 0 || choice >= options.length) {
                        return new Outcome(getName() + " canceled. No work credit earned.", false);
                    }
                    solved = (choice == practical.getCorrectOptionIndex());
                }

                if (solved) {
                    correctCount++;
                    player.gradeMajorItem(true, 0, 0);
                    feedback = "Correct! Code passed (+" + RIGHT_SANITY_GAIN + " Sanity, +"
                            + RIGHT_MOTIVATION_GAIN + " Motivation).\n\n";
                    itemNumber++;
                    break;
                }

                if (retries < MAX_RETRIES) {
                    retries++;
                    feedback = buildRetryFeedback(retries, checkHint);
                } else {
                    wrongCount++;
                    var loss = player.gradeMajorItem(false, sanityPenalty, WRONG_MOTIVATION);
                    totalSanityLoss += loss.get(Stat.SANITY);
                    totalMotivationLoss += loss.get(Stat.MOTIVATION);
                    if (player.isBurnedOut()) {
                        return new Outcome(getName() + " failed — sanity hit 0!", false);
                    }
                    feedback = buildFailedItemFeedback(loss.get(Stat.SANITY), loss.get(Stat.MOTIVATION), isNight);
                    itemNumber++;
                    break;
                }
            }
        }

        if (correctCount == 0) {
            return new Outcome("Finished " + getName() + " with 0/" + totalItems + " right ("
                    + wrongCount + " wrong | Total loss: " + totalSanityLoss + " Sanity, "
                    + totalMotivationLoss + " Motivation). No work credit earned.", true);
        }

        // Player.completeWork returns false if this assignmentId was already finished.
        boolean firstTime = player.completeWork(assignmentId);
        if (!firstTime) {
            return new Outcome("Practiced " + getName() + " again (" + correctCount + "/" + totalItems
                    + " right, " + wrongCount + " wrong — already completed, no extra credit).", true);
        }

        boolean cleanPass = (wrongCount == 0 && correctCount == totalItems);
        int sanityGain = correctCount * RIGHT_SANITY_GAIN;
        int motivationGain = (correctCount * RIGHT_MOTIVATION_GAIN) + (cleanPass ? CLEAN_PASS_BONUS : 0);
        player.change(Stat.SANITY, sanityGain);
        player.change(Stat.MOTIVATION, motivationGain);

        String lossNote = (wrongCount > 0)
                ? " Loss: " + totalSanityLoss + " Sanity, " + totalMotivationLoss + " Motivation."
                : "";
        String bonusText = cleanPass ? " Clean pass bonus!" : "";
        return new Outcome("Completed " + getName() + " (" + correctCount + "/" + totalItems + " right, "
                + wrongCount + " wrong)." + lossNote + " Gain: +" + sanityGain + " Sanity, +"
                + motivationGain + " Motivation." + bonusText + " Work done: " + player.getWorkDone() + ".", true);
    }

    private <T> List<T> pickSubset(List<T> pool, int count) {
        if (count == 0) {
            return List.of();
        }
        List<T> picked = new ArrayList<>(pool);
        // Shuffle only when drawing a subset so small fixed test lists keep their order.
        if (picked.size() > count) {
            Collections.shuffle(picked, random);
        }
        return picked.subList(0, count);
    }

    private static String buildRetryFeedback(int retries, String checkHint) {
        String tryText = (retries == MAX_RETRIES) ? "final try!" : "try again!";
        String hintLine = (checkHint == null || checkHint.isBlank()) ? "" : "\n" + checkHint;
        return "Not quite — " + tryText + " (Retry " + retries + " of " + MAX_RETRIES + ")"
                + hintLine + "\n\n";
    }

    private static String buildFailedItemFeedback(int sanityPenalty, int motivationPenalty, boolean isNight) {
        String nightText = isNight ? " [Night fatigue]" : "";
        return "Incorrect — out of retries (" + sanityPenalty + " Sanity, " + motivationPenalty
                + " Motivation)" + nightText + ". Moving to the next item.\n\n";
    }

    private static List<Puzzle> createQuestionPool() {
        List<Puzzle> pool = new ArrayList<>();

        // --- Subject 1: cs-101 (Java Basics, 15 beginner questions) ---
        pool.add(new Puzzle("cs-101",
                "Which statement prints Hello to the console with a new line?",
                new String[]{"print(\"Hello\");", "System.out.println(\"Hello\");", "echo(\"Hello\");", "Console.write(\"Hello\");"}, 1));
        pool.add(new Puzzle("cs-101",
                "Which data type stores whole numbers like 10 or -3?",
                new String[]{"String", "double", "int", "boolean"}, 2));
        pool.add(new Puzzle("cs-101",
                "Which data type stores decimal numbers like 3.5?",
                new String[]{"int", "double", "char", "boolean"}, 1));
        pool.add(new Puzzle("cs-101",
                "Which data type stores text inside double quotes like \"Java\"?",
                new String[]{"char", "int", "String", "boolean"}, 2));
        pool.add(new Puzzle("cs-101",
                "Which data type can only be true or false?",
                new String[]{"boolean", "int", "String", "double"}, 0));
        pool.add(new Puzzle("cs-101",
                "What symbol ends most Java statements?",
                new String[]{":", ".", ";", ","}, 2));
        pool.add(new Puzzle("cs-101",
                "How do you write a single-line comment in Java?",
                new String[]{"// comment", "# comment", "-- comment", "<!-- comment -->"}, 0));
        pool.add(new Puzzle("cs-101",
                "What is printed?\nint x = 4 + 6;\nSystem.out.println(x);",
                new String[]{"46", "10", "4 + 6", "Error"}, 1));
        pool.add(new Puzzle("cs-101",
                "What is printed?\nSystem.out.println(\"Hi \" + \"Ana\");",
                new String[]{"HiAna", "Hi Ana", "Hi + Ana", "Error"}, 1));
        pool.add(new Puzzle("cs-101",
                "What does 10 % 3 give in Java?",
                new String[]{"3", "1", "0", "10"}, 1));
        pool.add(new Puzzle("cs-101",
                "Which operator checks if two int values are equal?",
                new String[]{"=", "==", "!=", "<>"}, 1));
        pool.add(new Puzzle("cs-101",
                "What is the starting point method of a Java program?",
                new String[]{"start()", "run()", "main(String[] args)", "begin()"}, 2));
        pool.add(new Puzzle("cs-101",
                "Which line creates an int variable named age set to 18?",
                new String[]{"int age = 18;", "age = int 18;", "18 = int age;", "var int age = 18;"}, 0));
        pool.add(new Puzzle("cs-101",
                "What is printed?\nint a = 5;\na = a + 2;\nSystem.out.println(a);",
                new String[]{"5", "2", "7", "52"}, 2));
        pool.add(new Puzzle("cs-101",
                "Which keyword makes a variable's value constant (cannot be changed)?",
                new String[]{"const", "final", "fixed", "locked"}, 1));

        // --- Subject 2: cs-102 (Control Flow & Loops, 15 beginner questions) ---
        pool.add(new Puzzle("cs-102",
                "Which keyword starts a conditional branch in Java?",
                new String[]{"when", "if", "check", "case"}, 1));
        pool.add(new Puzzle("cs-102",
                "Which keyword runs when the 'if' condition is false?",
                new String[]{"then", "other", "else", "skip"}, 2));
        pool.add(new Puzzle("cs-102",
                "What does '&&' mean in an if condition?",
                new String[]{"OR", "AND", "NOT", "EQUALS"}, 1));
        pool.add(new Puzzle("cs-102",
                "What does '||' mean in an if condition?",
                new String[]{"AND", "NOT", "OR", "DIVIDE"}, 2));
        pool.add(new Puzzle("cs-102",
                "What does '!true' evaluate to?",
                new String[]{"true", "false", "0", "Error"}, 1));
        pool.add(new Puzzle("cs-102",
                "What is printed?\nint score = 80;\nif (score >= 75) {\n    System.out.println(\"Pass\");\n} else {\n    System.out.println(\"Fail\");\n}",
                new String[]{"Pass", "Fail", "80", "Nothing"}, 0));
        pool.add(new Puzzle("cs-102",
                "Which loop is best when you already know how many times to repeat?",
                new String[]{"if", "for", "switch", "try"}, 1));
        pool.add(new Puzzle("cs-102",
                "How many times does this loop print Hi?\nfor (int i = 0; i < 3; i++) {\n    System.out.println(\"Hi\");\n}",
                new String[]{"2", "3", "4", "0"}, 1));
        pool.add(new Puzzle("cs-102",
                "What does i++ do in a loop?",
                new String[]{"Subtracts 1 from i", "Adds 1 to i", "Doubles i", "Resets i to 0"}, 1));
        pool.add(new Puzzle("cs-102",
                "What does this loop print?\nfor (int i = 1; i <= 3; i++) {\n    System.out.print(i);\n}",
                new String[]{"012", "123", "1234", "321"}, 1));
        pool.add(new Puzzle("cs-102",
                "When does a while loop stop running?",
                new String[]{"After 10 loops", "When its condition becomes false", "When its condition becomes true", "Never"}, 1));
        pool.add(new Puzzle("cs-102",
                "Which loop always runs its body at least one time?",
                new String[]{"for", "while", "do-while", "if"}, 2));
        pool.add(new Puzzle("cs-102",
                "What does 'break;' do inside a loop?",
                new String[]{"Exits the loop right away", "Skips one print", "Restarts the program", "Adds 1 to the counter"}, 0));
        pool.add(new Puzzle("cs-102",
                "What does 'continue;' do inside a loop?",
                new String[]{"Ends the whole program", "Exits the loop", "Jumps to the next loop round", "Pauses for 1 second"}, 2));
        pool.add(new Puzzle("cs-102",
                "What is printed?\nint x = 2;\nwhile (x <= 4) {\n    x = x + 2;\n}\nSystem.out.println(x);",
                new String[]{"2", "4", "6", "8"}, 2));

        // --- Subject 3: cs-103 (Methods & Arrays, 10 beginner questions) ---
        pool.add(new Puzzle("cs-103",
                "What does 'void' mean on a method like public void greet()?",
                new String[]{"It returns an int", "It returns nothing", "It takes no parameters", "It runs forever"}, 1));
        pool.add(new Puzzle("cs-103",
                "Which keyword sends a value back from a method?",
                new String[]{"send", "give", "return", "output"}, 2));
        pool.add(new Puzzle("cs-103",
                "What is printed?\nint[] nums = {10, 20, 30};\nSystem.out.println(nums[0]);",
                new String[]{"10", "20", "30", "0"}, 0));
        pool.add(new Puzzle("cs-103",
                "What index is the VERY FIRST item in any Java array?",
                new String[]{"1", "0", "-1", "length"}, 1));
        pool.add(new Puzzle("cs-103",
                "What does nums.length give for int[] nums = {5, 10, 15, 20};?",
                new String[]{"3", "4", "20", "5"}, 1));
        pool.add(new Puzzle("cs-103",
                "What is printed?\nString word = \"Cat\";\nSystem.out.println(word.length());",
                new String[]{"2", "3", "4", "Cat"}, 1));
        pool.add(new Puzzle("cs-103",
                "How do you compare the text of two Strings a and b?",
                new String[]{"a == b", "a.equals(b)", "a = b", "a.same(b)"}, 1));
        pool.add(new Puzzle("cs-103",
                "What happens if you access arr[arr.length]?",
                new String[]{"Prints the last item", "Prints 0", "ArrayIndexOutOfBoundsException", "Compiles faster"}, 2));
        pool.add(new Puzzle("cs-103",
                "What does \"hi\".toUpperCase() return?",
                new String[]{"\"hi\"", "\"Hi\"", "\"HI\"", "\"hI\""}, 2));
        pool.add(new Puzzle("cs-103",
                "If static int doubleIt(int n) returns n * 2, what is doubleIt(6)?",
                new String[]{"6", "8", "12", "3"}, 2));

        // --- Subject 4: cs-104 (Intro to OOP, 10 beginner questions) ---
        pool.add(new Puzzle("cs-104",
                "In OOP, a class is like a blueprint, and an object is...",
                new String[]{"A comment", "A thing built from that blueprint", "A loop", "A semicolon"}, 1));
        pool.add(new Puzzle("cs-104",
                "Which keyword creates a new object from a class?",
                new String[]{"make", "create", "new", "build"}, 2));
        pool.add(new Puzzle("cs-104",
                "What is a constructor in Java?",
                new String[]{"A special method that sets up a new object", "A loop that prints numbers", "A type of array", "An error message"}, 0));
        pool.add(new Puzzle("cs-104",
                "Inside a constructor, what does 'this.name = name;' do?",
                new String[]{"Deletes name", "Saves the parameter into the object's field", "Creates a new class", "Prints name"}, 1));
        pool.add(new Puzzle("cs-104",
                "Why do we mark fields 'private' in a class?",
                new String[]{"So the code runs twice as fast", "To hide and protect data (encapsulation)", "So main() cannot run", "To turn ints into Strings"}, 1));
        pool.add(new Puzzle("cs-104",
                "What is a getter method (like getAge()) used for?",
                new String[]{"Deleting a field", "Reading a private field safely", "Creating a loop", "Stopping the program"}, 1));
        pool.add(new Puzzle("cs-104",
                "Which keyword lets Dog inherit from Animal?",
                new String[]{"implements", "extends", "inherits", "uses"}, 1));
        pool.add(new Puzzle("cs-104",
                "Which keyword calls the parent class constructor?",
                new String[]{"this()", "parent()", "super()", "base()"}, 2));
        pool.add(new Puzzle("cs-104",
                "What does @Override above a method show?",
                new String[]{"The method replaces a method from the parent class", "The method cannot be called", "The method is private", "The method is a variable"}, 0));
        pool.add(new Puzzle("cs-104",
                "Which concept lets one Task variable hold a SleepTask or CodeTask?",
                new String[]{"Polymorphism", "Recursion", "Syntax error", "Looping"}, 0));

        return Collections.unmodifiableList(pool);
    }

    private static List<PracticalTask> createPracticalPool() {
        List<PracticalTask> pool = new ArrayList<>();

        // --- Subject 1: cs-101 (Java Basics, 8 beginner tasks) ---
        pool.add(new PracticalTask(
                "cs-101",
                "Print exactly: Hello, Java!",
                "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        // TODO: print Hello, Java!\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "Hello, Java!",
                "",
                new String[]{
                        "System.out.println(\"Hello, Java!\");",
                        "System.out.print(\"Hello Java\");",
                        "print(\"Hello, Java!\");",
                        "System.out.println(Hello, Java!);"
                },
                0));
        pool.add(new PracticalTask(
                "cs-101",
                "Add variables a and b, then print the sum.",
                "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        int a = 5;\n"
                        + "        int b = 3;\n"
                        + "        // TODO: print a + b\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "8",
                "",
                new String[]{
                        "System.out.println(a - b);",
                        "System.out.println(a + b);",
                        "System.out.println(\"a + b\");",
                        "int sum = a + b;"
                },
                1));
        pool.add(new PracticalTask(
                "cs-101",
                "Print a greeting using the variable name so it outputs: Hi, Ana",
                "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        String name = \"Ana\";\n"
                        + "        // TODO: print \"Hi, \" + name\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "Hi, Ana",
                "",
                new String[]{
                        "System.out.println(\"Hi, name\");",
                        "System.out.println(\"Hi \" + name);",
                        "System.out.println(\"Hi, \" + name);",
                        "System.out.println(name);"
                },
                2));
        pool.add(new PracticalTask(
                "cs-101",
                "Multiply x and y and print the result.",
                "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        int x = 4;\n"
                        + "        int y = 6;\n"
                        + "        // TODO: print x * y\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "24",
                "",
                new String[]{
                        "System.out.println(x + y);",
                        "System.out.println(x * y);",
                        "System.out.println(x / y);",
                        "System.out.println(\"24\");"
                },
                1));
        pool.add(new PracticalTask(
                "cs-101",
                "Print Line 1 on the first line and Line 2 on the second line.",
                "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        // TODO: print Line 1 and Line 2 on separate lines\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "Line 1\nLine 2",
                "",
                new String[]{
                        "System.out.println(\"Line 1\"); System.out.println(\"Line 2\");",
                        "System.out.print(\"Line 1 Line 2\");",
                        "System.out.println(\"Line 1, Line 2\");",
                        "System.out.println(\"Line 1\");"
                },
                0));
        pool.add(new PracticalTask(
                "cs-101",
                "Print the remainder when 10 is divided by 3 (using %).",
                "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        // TODO: print 10 % 3\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "1",
                "",
                new String[]{
                        "System.out.println(10 / 3);",
                        "System.out.println(10 % 3);",
                        "System.out.println(10 * 3);",
                        "System.out.println(3 % 10);"
                },
                1));
        pool.add(new PracticalTask(
                "cs-101",
                "Declare a double named price with value 9.5, then print it.",
                "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        // TODO: declare double price = 9.5; and print it\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "9.5",
                "double",
                new String[]{
                        "int price = 9.5; System.out.println(price);",
                        "double price = 9.5; System.out.println(price);",
                        "String price = 9.5; System.out.println(price);",
                        "double price = \"9.5\"; System.out.println(price);"
                },
                1));
        pool.add(new PracticalTask(
                "cs-101",
                "Increase age by 2 and print the updated value.",
                "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        int age = 18;\n"
                        + "        // TODO: add 2 to age and print age\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "20",
                "",
                new String[]{
                        "age = age + 1; System.out.println(age);",
                        "age = age - 2; System.out.println(age);",
                        "age = age + 2; System.out.println(age);",
                        "System.out.println(\"age + 2\");"
                },
                2));

        // --- Subject 2: cs-102 (Control Flow & Loops, 8 beginner tasks) ---
        pool.add(new PracticalTask(
                "cs-102",
                "Write a simple for loop that prints numbers 1 to 5 (one per line).",
                "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        // TODO: write a for loop from 1 to 5\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "1\n2\n3\n4\n5",
                "for",
                new String[]{
                        "for (int i = 1; i <= 5; i++) { System.out.println(i); }",
                        "for (int i = 0; i < 5; i++) { System.out.println(i); }",
                        "for (int i = 1; i < 5; i++) { System.out.println(i); }",
                        "for (int i = 5; i >= 1; i--) { System.out.println(i); }"
                },
                0));
        pool.add(new PracticalTask(
                "cs-102",
                "Use a for loop to print Hello 3 times (one per line).",
                "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        // TODO: print \"Hello\" 3 times using a for loop\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "Hello\nHello\nHello",
                "for",
                new String[]{
                        "for (int i = 0; i <= 3; i++) { System.out.println(\"Hello\"); }",
                        "for (int i = 0; i < 3; i++) { System.out.println(\"Hello\"); }",
                        "for (int i = 1; i < 3; i++) { System.out.println(\"Hello\"); }",
                        "System.out.println(\"Hello\");"
                },
                1));
        pool.add(new PracticalTask(
                "cs-102",
                "Use a for loop to print even numbers 2, 4, 6, 8 (one per line).",
                "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        // TODO: print 2, 4, 6, 8 using a for loop\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "2\n4\n6\n8",
                "for",
                new String[]{
                        "for (int i = 2; i < 8; i += 2) { System.out.println(i); }",
                        "for (int i = 1; i <= 8; i++) { System.out.println(i); }",
                        "for (int i = 2; i <= 8; i += 2) { System.out.println(i); }",
                        "for (int i = 2; i <= 8; i++) { System.out.println(i); }"
                },
                2));
        pool.add(new PracticalTask(
                "cs-102",
                "Use a for loop to count down from 3 to 1 (one per line).",
                "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        // TODO: count down 3, 2, 1\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "3\n2\n1",
                "for",
                new String[]{
                        "for (int i = 3; i >= 1; i--) { System.out.println(i); }",
                        "for (int i = 3; i > 1; i--) { System.out.println(i); }",
                        "for (int i = 1; i <= 3; i++) { System.out.println(i); }",
                        "for (int i = 3; i >= 0; i--) { System.out.println(i); }"
                },
                0));
        pool.add(new PracticalTask(
                "cs-102",
                "Use a while loop to print 1, 2, 3 (one per line).",
                "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        int i = 1;\n"
                        + "        // TODO: write a while loop while i <= 3\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "1\n2\n3",
                "while",
                new String[]{
                        "while (i < 3) { System.out.println(i); i++; }",
                        "while (i <= 3) { System.out.println(i); i++; }",
                        "while (i <= 3) { i++; }",
                        "if (i <= 3) { System.out.println(i); }"
                },
                1));
        pool.add(new PracticalTask(
                "cs-102",
                "Write an if/else that prints Pass if score >= 60, otherwise Fail.",
                "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        int score = 75;\n"
                        + "        // TODO: check if score >= 60\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "Pass",
                "if",
                new String[]{
                        "if (score < 60) { System.out.println(\"Pass\"); } else { System.out.println(\"Fail\"); }",
                        "if (score >= 60) { System.out.println(\"Pass\"); } else { System.out.println(\"Fail\"); }",
                        "if (score == 60) { System.out.println(\"Pass\"); } else { System.out.println(\"Fail\"); }",
                        "System.out.println(score);"
                },
                1));
        pool.add(new PracticalTask(
                "cs-102",
                "Write an if/else that prints Even if n % 2 == 0, otherwise Odd.",
                "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        int n = 4;\n"
                        + "        // TODO: print Even or Odd using if/else\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "Even",
                "if",
                new String[]{
                        "if (n % 2 == 1) { System.out.println(\"Even\"); } else { System.out.println(\"Odd\"); }",
                        "if (n / 2 == 0) { System.out.println(\"Even\"); } else { System.out.println(\"Odd\"); }",
                        "if (n % 2 == 0) { System.out.println(\"Even\"); } else { System.out.println(\"Odd\"); }",
                        "System.out.println(n % 2);"
                },
                2));
        pool.add(new PracticalTask(
                "cs-102",
                "Use a for loop to add numbers 1 through 4 into sum, then print sum.",
                "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        int sum = 0;\n"
                        + "        // TODO: loop i from 1 to 4 and add i to sum, then print sum\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "10",
                "for",
                new String[]{
                        "for (int i = 1; i <= 4; i++) { sum += i; } System.out.println(sum);",
                        "for (int i = 1; i < 4; i++) { sum += i; } System.out.println(sum);",
                        "for (int i = 1; i <= 4; i++) { sum = i; } System.out.println(sum);",
                        "System.out.println(1 + 2 + 3);"
                },
                0));

        // --- Subject 3: cs-103 (Methods & Arrays, 8 beginner tasks) ---
        pool.add(new PracticalTask(
                "cs-103",
                "Print the FIRST item in the nums array.",
                "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        int[] nums = {10, 20, 30};\n"
                        + "        // TODO: print the first element of nums\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "10",
                "",
                new String[]{
                        "System.out.println(nums[1]);",
                        "System.out.println(nums[0]);",
                        "System.out.println(nums[3]);",
                        "System.out.println(nums.length);"
                },
                1));
        pool.add(new PracticalTask(
                "cs-103",
                "Print how many items are inside the nums array (its length).",
                "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        int[] nums = {5, 10, 15, 20};\n"
                        + "        // TODO: print nums.length\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "4",
                "",
                new String[]{
                        "System.out.println(nums.size());",
                        "System.out.println(nums.length());",
                        "System.out.println(nums.length);",
                        "System.out.println(nums[3]);"
                },
                2));
        pool.add(new PracticalTask(
                "cs-103",
                "Use a for loop to print every number in nums (one per line).",
                "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        int[] nums = {2, 4, 6};\n"
                        + "        // TODO: loop through nums and print each item\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "2\n4\n6",
                "for",
                new String[]{
                        "for (int i = 0; i < nums.length; i++) { System.out.println(nums[i]); }",
                        "for (int i = 1; i < nums.length; i++) { System.out.println(nums[i]); }",
                        "for (int i = 0; i <= nums.length; i++) { System.out.println(nums[i]); }",
                        "System.out.println(nums);"
                },
                0));
        pool.add(new PracticalTask(
                "cs-103",
                "Use a for loop to add all values in nums and print the total.",
                "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        int[] nums = {1, 2, 3};\n"
                        + "        int sum = 0;\n"
                        + "        // TODO: add every element of nums into sum, then print sum\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "6",
                "for",
                new String[]{
                        "for (int i = 0; i < nums.length; i++) { sum += i; } System.out.println(sum);",
                        "for (int i = 0; i < nums.length; i++) { sum += nums[i]; } System.out.println(sum);",
                        "for (int i = 1; i < nums.length; i++) { sum += nums[i]; } System.out.println(sum);",
                        "System.out.println(nums[0]);"
                },
                1));
        pool.add(new PracticalTask(
                "cs-103",
                "Print the length of the String word.",
                "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        String word = \"Java\";\n"
                        + "        // TODO: print word.length()\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "4",
                "",
                new String[]{
                        "System.out.println(word.length);",
                        "System.out.println(word.size());",
                        "System.out.println(word.length());",
                        "System.out.println(word);"
                },
                2));
        pool.add(new PracticalTask(
                "cs-103",
                "Print the String word in all UPPERCASE letters.",
                "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        String word = \"hello\";\n"
                        + "        // TODO: print word.toUpperCase()\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "HELLO",
                "",
                new String[]{
                        "System.out.println(word.toUpperCase());",
                        "word.toUpperCase(); System.out.println(word);",
                        "System.out.println(word.upper());",
                        "System.out.println(word.toLowerCase());"
                },
                0));
        pool.add(new PracticalTask(
                "cs-103",
                "Complete the add method so it returns a + b.",
                "public class Solution {\n"
                        + "    static int add(int a, int b) {\n"
                        + "        // TODO: return a + b\n"
                        + "        return 0;\n"
                        + "    }\n"
                        + "    public static void main(String[] args) {\n"
                        + "        System.out.println(add(3, 4));\n"
                        + "    }\n"
                        + "}",
                "7",
                "return",
                new String[]{
                        "return a - b;",
                        "return a + b;",
                        "System.out.println(a + b);",
                        "return 0;"
                },
                1));
        pool.add(new PracticalTask(
                "cs-103",
                "Complete doubleNum(int n) so it returns n * 2.",
                "public class Solution {\n"
                        + "    static int doubleNum(int n) {\n"
                        + "        // TODO: return n * 2\n"
                        + "        return 0;\n"
                        + "    }\n"
                        + "    public static void main(String[] args) {\n"
                        + "        System.out.println(doubleNum(5));\n"
                        + "    }\n"
                        + "}",
                "10",
                "return",
                new String[]{
                        "return n + 2;",
                        "return n / 2;",
                        "return n * 2;",
                        "return n;"
                },
                2));

        // --- Subject 4: cs-104 (Intro to OOP, 8 beginner tasks) ---
        pool.add(new PracticalTask(
                "cs-104",
                "Create a new Dog object and call its bark() method.",
                "class Dog {\n"
                        + "    void bark() { System.out.println(\"Woof!\"); }\n"
                        + "}\n"
                        + "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        // TODO: create a Dog and call bark()\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "Woof!",
                "new",
                new String[]{
                        "Dog d = new Dog(); d.bark();",
                        "Dog d = Dog(); d.bark();",
                        "Dog.bark();",
                        "Dog d = new Dog();"
                },
                0));
        pool.add(new PracticalTask(
                "cs-104",
                "Create a Student object, set its name to \"Sam\", and print its name.",
                "class Student {\n"
                        + "    String name;\n"
                        + "}\n"
                        + "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        // TODO: create a Student, set name = \"Sam\", and print it\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "Sam",
                "new",
                new String[]{
                        "Student s = new Student(); s.name = \"Sam\";",
                        "Student s = new Student(); s.name = \"Sam\"; System.out.println(s.name);",
                        "Student.name = \"Sam\"; System.out.println(Student.name);",
                        "Student s = Student(); s.name = \"Sam\"; System.out.println(s.name);"
                },
                1));
        pool.add(new PracticalTask(
                "cs-104",
                "Fix the Book constructor so it saves parameter title into this.title.",
                "class Book {\n"
                        + "    String title;\n"
                        + "    Book(String title) {\n"
                        + "        // TODO: assign parameter title to this.title\n"
                        + "        \n"
                        + "    }\n"
                        + "}\n"
                        + "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        System.out.println(new Book(\"Java\").title);\n"
                        + "    }\n"
                        + "}",
                "Java",
                "this",
                new String[]{
                        "title = title;",
                        "title = this.title;",
                        "this.title = title;",
                        "this = title;"
                },
                2));
        pool.add(new PracticalTask(
                "cs-104",
                "Complete the getter getHp() so it returns the private hp field.",
                "class Hero {\n"
                        + "    private int hp = 50;\n"
                        + "    int getHp() {\n"
                        + "        // TODO: return hp\n"
                        + "        return 0;\n"
                        + "    }\n"
                        + "}\n"
                        + "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        System.out.println(new Hero().getHp());\n"
                        + "    }\n"
                        + "}",
                "50",
                "return",
                new String[]{
                        "return hp;",
                        "return 0;",
                        "hp = 50;",
                        "System.out.println(hp);"
                },
                0));
        pool.add(new PracticalTask(
                "cs-104",
                "Complete setScore(int s) so it updates score to s.",
                "class GameScore {\n"
                        + "    int score = 0;\n"
                        + "    void setScore(int s) {\n"
                        + "        // TODO: set score to s\n"
                        + "        \n"
                        + "    }\n"
                        + "}\n"
                        + "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        GameScore g = new GameScore();\n"
                        + "        g.setScore(90);\n"
                        + "        System.out.println(g.score);\n"
                        + "    }\n"
                        + "}",
                "90",
                "",
                new String[]{
                        "s = score;",
                        "score = s;",
                        "int score = s;",
                        "score = 0;"
                },
                1));
        pool.add(new PracticalTask(
                "cs-104",
                "Inside Cat's constructor, call the parent constructor with \"Cat\".",
                "class Pet {\n"
                        + "    String kind;\n"
                        + "    Pet(String kind) { this.kind = kind; }\n"
                        + "}\n"
                        + "class Cat extends Pet {\n"
                        + "    Cat() {\n"
                        + "        // TODO: call super(\"Cat\")\n"
                        + "        super(\"\");\n"
                        + "    }\n"
                        + "}\n"
                        + "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        System.out.println(new Cat().kind);\n"
                        + "    }\n"
                        + "}",
                "Cat",
                "super",
                new String[]{
                        "this(\"Cat\");",
                        "Pet(\"Cat\");",
                        "super(\"Cat\");",
                        "super(\"\");"
                },
                2));
        pool.add(new PracticalTask(
                "cs-104",
                "Make Cat extend Animal and override speak() to print Meow.",
                "class Animal {\n"
                        + "    void speak() { System.out.println(\"...\"); }\n"
                        + "}\n"
                        + "class Cat extends Animal {\n"
                        + "    // TODO: override speak() to print \"Meow\"\n"
                        + "    \n"
                        + "}\n"
                        + "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        new Cat().speak();\n"
                        + "    }\n"
                        + "}",
                "Meow",
                "extends",
                new String[]{
                        "void speak() { System.out.println(\"Meow\"); }",
                        "void talk() { System.out.println(\"Meow\"); }",
                        "void speak() { System.out.println(\"Woof\"); }",
                        "String speak() { return \"Meow\"; }"
                },
                0));
        pool.add(new PracticalTask(
                "cs-104",
                "Call c.addOne() twice, then print c.count.",
                "class Counter {\n"
                        + "    int count = 0;\n"
                        + "    void addOne() { count++; }\n"
                        + "}\n"
                        + "public class Solution {\n"
                        + "    public static void main(String[] args) {\n"
                        + "        Counter c = new Counter();\n"
                        + "        // TODO: call c.addOne() twice and print c.count\n"
                        + "        \n"
                        + "    }\n"
                        + "}",
                "2",
                "",
                new String[]{
                        "c.addOne(); System.out.println(c.count);",
                        "c.addOne(); c.addOne(); System.out.println(c.count);",
                        "c.addOne(); c.addOne();",
                        "System.out.println(c.count);"
                },
                1));

        return Collections.unmodifiableList(pool);
    }
}
