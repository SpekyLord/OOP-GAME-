/*
 * CodeTask — coding assignments, Java multiple-choice puzzles, and practical coding tasks.
 *
 * Purpose:  Lets the player work on programming assignments by answering 3 multiple-choice
 *           questions plus 2 subject-matched practical coding tasks (5 items per run).
 *           Blocked when energy is 0 (enforced by Task.perform before apply runs).
 * Rules:    Up to 2 wrong retries are allowed per item (3 attempts total).
 *           Failed retries do not count as a wrong answer or subtract stats until the
 *           final retry fails, so each item ends as either 1 right or 1 wrong.
 *           If all retries on an item fail, that item counts as 1 wrong answer (applying
 *           sanity/motivation loss, extra at night hour >= 18) and moves to the next item.
 *           Canceling ends the attempt with no work credit (Option A: clock still advances).
 *           Finishing with at least 1 right answer awards work credit once per assignmentId
 *           via Player.completeWork, plus per-right-answer rewards (and a clean-pass bonus).
 * Design:   Uses Asker for multiple-choice dialogs (and fallback practical choices in
 *           GameWindow) and optional TextAsker for typed hand-coded answers.
 */

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Random;

public class CodeTask extends Task {

    /**
     * Bridge between CodeTask and the UI for multiple-choice prompts.
     * GameWindow passes this::askCodeQuestion so CodeTask stays free of Swing code.
     */
    public interface Asker {
        int ask(String question, String[] options);
    }

    /**
     * Optional bridge for typed hand-coded answers (returns null if canceled).
     * When not supplied, CodeTask falls back to Asker code-completion choices.
     */
    public interface TextAsker {
        String askCode(String prompt);
    }

    /**
     * Stores one multiple-choice Java question, its answer choices, and the 0-based
     * index of the correct option.
     */
    public static class Puzzle {
        private final String question;
        private final String[] options;
        private final int correctIndex;

        public Puzzle(String question, String[] options, int correctIndex) {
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

        public String getQuestion() {
            return question;
        }

        public String[] getOptions() {
            // Return a copy so callers cannot mutate the puzzle's choices.
            return options.clone();
        }

        public int getCorrectIndex() {
            return correctIndex;
        }
    }

    /**
     * Stores one practical hand-coded task tied to a subject ID.
     * Supports both typed Java input (via TextAsker) and 4 code choices (via Asker).
     */
    public static class PracticalTask {
        private final String subjectId;
        private final String prompt;
        private final String[] acceptedAnswers;
        private final String[] fallbackOptions;
        private final int correctOptionIndex;

        public PracticalTask(
                String subjectId,
                String prompt,
                String[] acceptedAnswers,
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
            Objects.requireNonNull(acceptedAnswers, "acceptedAnswers");
            if (acceptedAnswers.length == 0) {
                throw new IllegalArgumentException("At least one accepted answer is required.");
            }
            this.acceptedAnswers = acceptedAnswers.clone();
            for (String ans : this.acceptedAnswers) {
                if (ans == null || ans.isBlank()) {
                    throw new IllegalArgumentException("Accepted answers must not be blank.");
                }
            }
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

        public String[] getAcceptedAnswers() {
            return acceptedAnswers.clone();
        }

        public String[] getFallbackOptions() {
            return fallbackOptions.clone();
        }

        public int getCorrectOptionIndex() {
            return correctOptionIndex;
        }

        /**
         * Checks typed user code against accepted answers while ignoring extra whitespace
         * around spaces and punctuation.
         */
        public boolean matchesTypedAnswer(String userInput) {
            if (userInput == null || userInput.isBlank()) {
                return false;
            }
            String cleanedInput = normalizeCode(userInput);
            for (String expected : acceptedAnswers) {
                if (cleanedInput.equals(normalizeCode(expected))) {
                    return true;
                }
            }
            return false;
        }

        private static String normalizeCode(String code) {
            String clean = code.trim().replaceAll("\\s+", " ");
            clean = clean.replaceAll("\\s*([(){}\\[\\];,=+\\-*/<>!.:])\\s*", "$1");
            return clean;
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
     * Primary constructor used by GameWindow for the Desk & Laptop assignments.
     * Selects 3 multiple-choice questions and 2 subject-matched practical tasks.
     */
    public CodeTask(String assignmentId, String name, int hours, Asker asker) {
        this(
                assignmentId,
                name,
                hours,
                asker,
                null,
                DEFAULT_QUESTIONS,
                MULTIPLE_CHOICE_COUNT,
                getPracticalTasksForSubject(assignmentId),
                PRACTICAL_COUNT,
                new Random()
        );
    }

    /**
     * Hybrid constructor for UI integrations that provide a typed-code dialog via TextAsker.
     */
    public CodeTask(String assignmentId, String name, int hours, Asker asker, TextAsker textAsker) {
        this(
                assignmentId,
                name,
                hours,
                asker,
                textAsker,
                DEFAULT_QUESTIONS,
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
     * Returns practical coding tasks matching the given subject ID, or the full
     * 32-task library if the subject ID has no dedicated entries.
     */
    public static List<PracticalTask> getPracticalTasksForSubject(String subjectId) {
        if (subjectId == null || subjectId.isBlank()) {
            return DEFAULT_PRACTICALS;
        }
        List<PracticalTask> matched = new ArrayList<>();
        for (PracticalTask task : DEFAULT_PRACTICALS) {
            if (task.getSubjectId().equals(subjectId)) {
                matched.add(task);
            }
        }
        return matched.isEmpty() ? DEFAULT_PRACTICALS : Collections.unmodifiableList(matched);
    }

    @Override
    protected String apply(Player player, int hourNow) {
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
                    return getName() + " canceled. No work credit earned.";
                }

                if (choice == puzzle.getCorrectIndex()) {
                    correctCount++;
                    feedback = "Correct! (+" + RIGHT_SANITY_GAIN + " Sanity, +"
                            + RIGHT_MOTIVATION_GAIN + " Motivation)\n\n";
                    itemNumber++;
                    break;
                }

                if (retries < MAX_RETRIES) {
                    retries++;
                    feedback = buildRetryFeedback(retries);
                } else {
                    // Only the final failed attempt counts as 1 wrong answer and deducts stats.
                    wrongCount++;
                    totalSanityLoss += sanityPenalty;
                    totalMotivationLoss += WRONG_MOTIVATION;
                    String failMessage = applyWrongPenalty(player, sanityPenalty);
                    if (failMessage != null) {
                        return failMessage;
                    }
                    feedback = buildFailedItemFeedback(sanityPenalty, isNight);
                    itemNumber++;
                    break;
                }
            }
        }

        // Phase 2: Practical coding tasks (typed via TextAsker if present, else Asker choices)
        for (PracticalTask practical : selectedPracticals) {
            int retries = 0;
            while (true) {
                String prompt = feedback
                        + getName() + " — Practical Coding (" + itemNumber + " of " + totalItems + ")\n\n"
                        + practical.getPrompt();

                boolean solved;
                if (textAsker != null) {
                    String typed = textAsker.askCode(prompt);
                    if (typed == null) {
                        return getName() + " canceled. No work credit earned.";
                    }
                    solved = practical.matchesTypedAnswer(typed);
                } else {
                    String[] options = practical.getFallbackOptions();
                    int choice = asker.ask(prompt, options);
                    if (choice < 0 || choice >= options.length) {
                        return getName() + " canceled. No work credit earned.";
                    }
                    solved = (choice == practical.getCorrectOptionIndex());
                }

                if (solved) {
                    correctCount++;
                    feedback = "Correct! Code accepted (+" + RIGHT_SANITY_GAIN + " Sanity, +"
                            + RIGHT_MOTIVATION_GAIN + " Motivation).\n\n";
                    itemNumber++;
                    break;
                }

                if (retries < MAX_RETRIES) {
                    retries++;
                    feedback = buildRetryFeedback(retries);
                } else {
                    // Only the final failed attempt counts as 1 wrong answer and deducts stats.
                    wrongCount++;
                    totalSanityLoss += sanityPenalty;
                    totalMotivationLoss += WRONG_MOTIVATION;
                    String failMessage = applyWrongPenalty(player, sanityPenalty);
                    if (failMessage != null) {
                        return failMessage;
                    }
                    feedback = buildFailedItemFeedback(sanityPenalty, isNight);
                    itemNumber++;
                    break;
                }
            }
        }

        if (correctCount == 0) {
            return "Finished " + getName() + " with 0/" + totalItems + " right ("
                    + wrongCount + " wrong | Total loss: " + totalSanityLoss + " Sanity, "
                    + totalMotivationLoss + " Motivation). No work credit earned.";
        }

        // Player.completeWork returns false if this assignmentId was already finished.
        boolean firstTime = player.completeWork(assignmentId);
        if (!firstTime) {
            return "Practiced " + getName() + " again (" + correctCount + "/" + totalItems
                    + " right, " + wrongCount + " wrong — already completed, no extra credit).";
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
        return "Completed " + getName() + " (" + correctCount + "/" + totalItems + " right, "
                + wrongCount + " wrong)." + lossNote + " Gain: +" + sanityGain + " Sanity, +"
                + motivationGain + " Motivation." + bonusText + " Work done: " + player.getWorkDone() + ".";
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

    private String applyWrongPenalty(Player player, int sanityPenalty) {
        player.change(Stat.SANITY, sanityPenalty);
        player.change(Stat.MOTIVATION, WRONG_MOTIVATION);
        if (player.isBurnedOut()) {
            return getName() + " failed — sanity hit 0!";
        }
        return null;
    }

    private static String buildRetryFeedback(int retries) {
        String tryText = (retries == MAX_RETRIES) ? "final try!" : "try again!";
        return "Not quite — " + tryText + " (Retry " + retries + " of " + MAX_RETRIES + ")\n\n";
    }

    private static String buildFailedItemFeedback(int sanityPenalty, boolean isNight) {
        String nightText = isNight ? " [Night fatigue]" : "";
        return "Incorrect — out of retries (" + sanityPenalty + " Sanity, " + WRONG_MOTIVATION
                + " Motivation)" + nightText + ". Moving to the next item.\n\n";
    }

    private static List<Puzzle> createQuestionPool() {
        List<Puzzle> pool = new ArrayList<>();

        // --- 1. Basics, Types & Operators (1-10) ---
        pool.add(new Puzzle(
                "What is printed?\nint x = 7 / 2;\nSystem.out.println(x);",
                new String[]{"3.5", "3", "4", "Compilation error"}, 1));
        pool.add(new Puzzle(
                "What value is stored in d?\ndouble d = 5 / 2;",
                new String[]{"2.5", "2.0", "2", "3.0"}, 1));
        pool.add(new Puzzle(
                "Which primitive type holds a single 16-bit Unicode character?",
                new String[]{"String", "byte", "char", "Character"}, 2));
        pool.add(new Puzzle(
                "What is the value of b?\nint a = 5;\nint b = a++;",
                new String[]{"4", "5", "6", "Compilation error"}, 1));
        pool.add(new Puzzle(
                "What does System.out.println(10 % 3); print?",
                new String[]{"0", "1", "3", "3.33"}, 1));
        pool.add(new Puzzle(
                "Which operator compares two int values for equality?",
                new String[]{"=", "==", "===", ".equals()"}, 1));
        pool.add(new Puzzle(
                "What does (true && false || true) evaluate to?",
                new String[]{"true", "false", "null", "Compilation error"}, 0));
        pool.add(new Puzzle(
                "Which line correctly declares an unchangeable constant in Java?",
                new String[]{"const int MAX = 100;", "static int MAX = 100;", "final int MAX = 100;", "readonly int MAX = 100;"}, 2));
        pool.add(new Puzzle(
                "What is the default value of an uninitialized int instance field?",
                new String[]{"null", "0", "-1", "Compilation error"}, 1));
        pool.add(new Puzzle(
                "What happens with: int n = 3.14; (without casting)?",
                new String[]{"n becomes 3", "n becomes 4", "Runtime exception", "Compilation error"}, 3));

        // --- 2. Control Flow & Loops (11-20) ---
        pool.add(new Puzzle(
                "Which loop is guaranteed to execute its body at least once?",
                new String[]{"for", "while", "do-while", "enhanced for"}, 2));
        pool.add(new Puzzle(
                "What does 'break;' do inside a for loop?",
                new String[]{"Skips to next iteration", "Exits the innermost loop", "Restarts from 0", "Exits the program"}, 1));
        pool.add(new Puzzle(
                "What does 'continue;' do inside a while loop?",
                new String[]{"Exits the loop", "Skips the rest of the current iteration", "Pauses execution", "Throws an exception"}, 1));
        pool.add(new Puzzle(
                "How many times does this loop run?\nfor (int i = 0; i < 4; i++) { }",
                new String[]{"3", "4", "5", "Infinite"}, 1));
        pool.add(new Puzzle(
                "In a switch statement, what happens if a matching case omits 'break'?",
                new String[]{"Compilation error", "Exits switch automatically", "Falls through to the next case", "Throws IllegalStateException"}, 2));
        pool.add(new Puzzle(
                "Which condition checks if hour is between 8 and 12 inclusive?",
                new String[]{"8 <= hour <= 12", "hour >= 8 || hour <= 12", "hour >= 8 && hour <= 12", "hour > 8 && hour < 12"}, 2));
        pool.add(new Puzzle(
                "What is printed?\nint s = 0;\nfor (int i = 1; i <= 3; i++) s += i;\nSystem.out.println(s);",
                new String[]{"3", "5", "6", "7"}, 2));
        pool.add(new Puzzle(
                "What does 'return;' do inside a void method?",
                new String[]{"Returns 0", "Exits the method immediately", "Restarts the method", "Compilation error"}, 1));
        pool.add(new Puzzle(
                "Which ternary expression returns \"Day\" if h < 18 else \"Night\"?",
                new String[]{"h < 18 : \"Day\" ? \"Night\"", "h < 18 ? \"Day\" : \"Night\"", "if h < 18 ? \"Day\" : \"Night\"", "h < 18 -> \"Day\" : \"Night\""}, 1));
        pool.add(new Puzzle(
                "What is printed?\nint x = 10;\nwhile (x < 5) { x++; }\nSystem.out.println(x);",
                new String[]{"0", "5", "10", "11"}, 2));

        // --- 3. Arrays & Strings (21-30) ---
        pool.add(new Puzzle(
                "What is printed?\nint[] a = {2, 4, 6};\nSystem.out.println(a.length);",
                new String[]{"2", "3", "4", "6"}, 1));
        pool.add(new Puzzle(
                "How do you access the last element of a non-empty array arr?",
                new String[]{"arr[arr.length]", "arr[arr.length - 1]", "arr.get(-1)", "arr[arr.size() - 1]"}, 1));
        pool.add(new Puzzle(
                "Which exception occurs if you read arr[arr.length]?",
                new String[]{"NullPointerException", "IllegalArgumentException", "ArrayIndexOutOfBoundsException", "NoSuchElementException"}, 2));
        pool.add(new Puzzle(
                "How should you compare the text of two String objects a and b?",
                new String[]{"a == b", "a.equals(b)", "a.compare(b)", "a === b"}, 1));
        pool.add(new Puzzle(
                "What does \"Java\".length() return?",
                new String[]{"3", "4", "5", "Compilation error"}, 1));
        pool.add(new Puzzle(
                "What does \"Code\".charAt(1) return?",
                new String[]{"'C'", "'o'", "'d'", "1"}, 1));
        pool.add(new Puzzle(
                "What is printed?\nString s = \"hi\";\ns.toUpperCase();\nSystem.out.println(s);",
                new String[]{"\"HI\"", "\"hi\"", "\"Hi\"", "Compilation error"}, 1));
        pool.add(new Puzzle(
                "What does \"  lab  \".trim().isBlank() return?",
                new String[]{"true", "false", "null", "0"}, 1));
        pool.add(new Puzzle(
                "Which enhanced for-loop iterates over every int in nums?",
                new String[]{"for (int n in nums)", "for (int n : nums)", "foreach (n : nums)", "for (nums -> int n)"}, 1));
        pool.add(new Puzzle(
                "What is the default value of each element in new String[3]?",
                new String[]{"\"\"", "\"0\"", "null", "Compilation error"}, 2));

        // --- 4. OOP, Inheritance & Polymorphism (31-40) ---
        pool.add(new Puzzle(
                "Which keyword prevents a subclass from overriding a method?\npublic ____ void perform() { }",
                new String[]{"static", "final", "abstract", "private"}, 1));
        pool.add(new Puzzle(
                "Which keyword calls the parent class constructor?",
                new String[]{"this(...)", "parent(...)", "super(...)", "base(...)"}, 2));
        pool.add(new Puzzle(
                "Can you instantiate an abstract class Task directly with new Task(...)?",
                new String[]{"Yes, always", "Yes, if it has fields", "No, abstract classes cannot be instantiated", "Only inside main()"}, 2));
        pool.add(new Puzzle(
                "Making stats 'private' in Player primarily demonstrates which OOP principle?",
                new String[]{"Polymorphism", "Encapsulation", "Overloading", "Recursion"}, 1));
        pool.add(new Puzzle(
                "What does the @Override annotation verify at compile time?",
                new String[]{"The method runs faster", "The method matches a parent or interface method", "The method is private", "The method catches exceptions"}, 1));
        pool.add(new Puzzle(
                "Which OOP feature lets Game.run(Task t) run CodeTask, SleepTask, or SocialTask?",
                new String[]{"Polymorphism", "Recursion", "Serialization", "Static binding"}, 0));
        pool.add(new Puzzle(
                "How many direct superclasses can a Java class extend?",
                new String[]{"0", "1", "2", "Unlimited"}, 1));
        pool.add(new Puzzle(
                "How many interfaces can a single Java class implement?",
                new String[]{"At most 1", "At most 2", "As many as needed", "None if extending a class"}, 2));
        pool.add(new Puzzle(
                "What defines method overloading in Java?",
                new String[]{"Same signature in a subclass", "Same method name with different parameter lists", "Making a method static", "Hiding a private field"}, 1));
        pool.add(new Puzzle(
                "In a constructor, what does this.name = name; do?",
                new String[]{"Calls the parent constructor", "Assigns the parameter to the instance field", "Creates a static variable", "Causes infinite recursion"}, 1));

        // --- 5. Collections, Exceptions & Swing/Java 17 (41-50) ---
        pool.add(new Puzzle(
                "What does HashSet.add(id) return if 'id' is already in the set?",
                new String[]{"true", "false", "null", "Throws an exception"}, 1));
        pool.add(new Puzzle(
                "Which Map implementation is specialized for enum keys like Stat?",
                new String[]{"HashMap", "TreeMap", "EnumMap", "LinkedHashMap"}, 2));
        pool.add(new Puzzle(
                "Which collection preserves insertion order and allows duplicates?",
                new String[]{"HashSet", "ArrayList", "EnumMap", "HashMap"}, 1));
        pool.add(new Puzzle(
                "If TaskBlockedException extends Exception, what kind of exception is it?",
                new String[]{"Checked exception", "Unchecked runtime exception", "Error", "Syntax error"}, 0));
        pool.add(new Puzzle(
                "Which block always executes after try/catch (unless the JVM exits)?",
                new String[]{"always", "finally", "ensure", "after"}, 1));
        pool.add(new Puzzle(
                "What does List.copyOf(list) return?",
                new String[]{"A mutable ArrayList", "An unmodifiable copy of the list", "A sorted TreeSet", "Null if empty"}, 1));
        pool.add(new Puzzle(
                "What happens when calling Objects.requireNonNull(null, \"asker\")?",
                new String[]{"Returns an empty object", "Throws IllegalArgumentException", "Throws NullPointerException", "Logs a warning and continues"}, 2));
        pool.add(new Puzzle(
                "In Java 17, what does 'public record Puzzle(String q, int ans) {}' generate?",
                new String[]{"Mutable setters", "Constructor, accessors, equals, hashCode, and toString", "A Swing dialog", "An abstract superclass"}, 1));
        pool.add(new Puzzle(
                "What is a @FunctionalInterface?",
                new String[]{"An interface with no methods", "An interface with exactly one abstract method", "A class with static methods only", "Any class with a main method"}, 1));
        pool.add(new Puzzle(
                "Which exception is thrown when invoking a method on a null reference?",
                new String[]{"IllegalStateException", "NullPointerException", "ClassCastException", "ArithmeticException"}, 1));

        return Collections.unmodifiableList(pool);
    }

    private static List<PracticalTask> createPracticalPool() {
        List<PracticalTask> pool = new ArrayList<>();

        // --- Subject 1: oop-lab-1 (OOP Fundamentals, 8 tasks) ---
        pool.add(new PracticalTask(
                "oop-lab-1",
                "Write a private int field named health for a Player class.",
                new String[]{"private int health;"},
                new String[]{"public int health;", "private int health;", "int private health;", "private health int;"},
                1));
        pool.add(new PracticalTask(
                "oop-lab-1",
                "Inside constructor Task(String name), assign parameter name to the instance field name.",
                new String[]{"this.name = name;"},
                new String[]{"name = name;", "this.name = name;", "super.name = name;", "this = name;"},
                1));
        pool.add(new PracticalTask(
                "oop-lab-1",
                "Complete the getter method:\npublic int getEnergy() { /* write return statement */ }",
                new String[]{"return energy;", "return this.energy;"},
                new String[]{"return int energy;", "energy;", "return energy;", "System.out.println(energy);"},
                2));
        pool.add(new PracticalTask(
                "oop-lab-1",
                "Create a new Player object and store it in a variable named player.",
                new String[]{"Player player = new Player();"},
                new String[]{"Player player = new Player();", "Player player = Player();", "new Player() = player;", "Player = new player();"},
                0));
        pool.add(new PracticalTask(
                "oop-lab-1",
                "Write a one-line if statement that clamps value to 0 when value is less than 0.",
                new String[]{"if (value < 0) value = 0;", "if (value < 0) { value = 0; }"},
                new String[]{"if (value <= 0) value == 0;", "if (value < 0) value = 0;", "while (value < 0) value = 0;", "if value < 0 then value = 0;"},
                1));
        pool.add(new PracticalTask(
                "oop-lab-1",
                "Declare a private class constant MAX_STAT of type int set to 100.",
                new String[]{"private static final int MAX_STAT = 100;", "static final private int MAX_STAT = 100;"},
                new String[]{"private const int MAX_STAT = 100;", "private final int MAX_STAT == 100;", "public static int MAX_STAT = 100;", "private static final int MAX_STAT = 100;"},
                3));
        pool.add(new PracticalTask(
                "oop-lab-1",
                "Write the if header that checks if String id has the same text as String otherId.",
                new String[]{"if (id.equals(otherId))", "if (otherId.equals(id))"},
                new String[]{"if (id == otherId)", "if (id.equals(otherId))", "if (id = otherId)", "if (id.compare(otherId))"},
                1));
        pool.add(new PracticalTask(
                "oop-lab-1",
                "Write the standard for-loop header to visit every index i in int[] nums.",
                new String[]{"for (int i = 0; i < nums.length; i++)", "for (int i = 0; i < nums.length; ++i)"},
                new String[]{"for (int i = 0; i <= nums.length; i++)", "for (int i = 1; i < nums.length; i++)", "for (int i = 0; i < nums.length; i++)", "for (int i = 0; i < nums.size(); i++)"},
                2));

        // --- Subject 2: oop-lab-2 (Inheritance & Polymorphism, 8 tasks) ---
        pool.add(new PracticalTask(
                "oop-lab-2",
                "Write the class header so public class SleepTask inherits from Task.",
                new String[]{"public class SleepTask extends Task"},
                new String[]{"public class SleepTask implements Task", "public class SleepTask extends Task", "public class Task extends SleepTask", "public class SleepTask inherits Task"},
                1));
        pool.add(new PracticalTask(
                "oop-lab-2",
                "Inside CodeTask's constructor, call Task's constructor with name, hours, and true.",
                new String[]{"super(name, hours, true);"},
                new String[]{"this(name, hours, true);", "Task(name, hours, true);", "super(name, hours, true);", "parent(name, hours, true);"},
                2));
        pool.add(new PracticalTask(
                "oop-lab-2",
                "Write the abstract method declaration in Task named apply returning String with parameters (Player player, int hourNow).",
                new String[]{"protected abstract String apply(Player player, int hourNow);", "public abstract String apply(Player player, int hourNow);"},
                new String[]{"protected abstract String apply(Player player, int hourNow);", "protected void apply(Player player, int hourNow);", "protected abstract apply(Player player, int hourNow);", "abstract String apply(Player player, int hourNow) { }"},
                0));
        pool.add(new PracticalTask(
                "oop-lab-2",
                "Write the annotation placed above apply(...) to verify it overrides Task.apply.",
                new String[]{"@Override"},
                new String[]{"@Overload", "@Implements", "@Override", "@Super"},
                2));
        pool.add(new PracticalTask(
                "oop-lab-2",
                "Write the method header for getName() returning String so subclasses cannot override it.",
                new String[]{"public final String getName()", "final public String getName()"},
                new String[]{"public static String getName()", "public abstract String getName()", "public private String getName()", "public final String getName()"},
                3));
        pool.add(new PracticalTask(
                "oop-lab-2",
                "Write the class header so public class QuizBox implements CodeTask.Asker.",
                new String[]{"public class QuizBox implements CodeTask.Asker"},
                new String[]{"public class QuizBox extends CodeTask.Asker", "public class QuizBox implements CodeTask.Asker", "public class QuizBox uses CodeTask.Asker", "public interface QuizBox implements CodeTask.Asker"},
                1));
        pool.add(new PracticalTask(
                "oop-lab-2",
                "Declare a polymorphic Task variable named action holding a new SleepTask().",
                new String[]{"Task action = new SleepTask();"},
                new String[]{"SleepTask action = new Task();", "Task action = new SleepTask();", "Task action = SleepTask();", "Object action = new Task();"},
                1));
        pool.add(new PracticalTask(
                "oop-lab-2",
                "Write the Java 17 pattern-matching if header checking if task is a CodeTask named codeTask.",
                new String[]{"if (task instanceof CodeTask codeTask)"},
                new String[]{"if (task extends CodeTask codeTask)", "if (task == CodeTask codeTask)", "if (task instanceof CodeTask codeTask)", "if (CodeTask instanceof task)"},
                2));

        // --- Subject 3: oop-lab-3 (Exception Handling, 8 tasks) ---
        pool.add(new PracticalTask(
                "oop-lab-3",
                "Write the class header so public class TaskBlockedException is a checked exception.",
                new String[]{"public class TaskBlockedException extends Exception"},
                new String[]{"public class TaskBlockedException extends Exception", "public class TaskBlockedException implements Exception", "public class TaskBlockedException extends Error", "public class TaskBlockedException throws Exception"},
                0));
        pool.add(new PracticalTask(
                "oop-lab-3",
                "Inside TaskBlockedException(String message), pass message to Exception's constructor.",
                new String[]{"super(message);"},
                new String[]{"this(message);", "throw message;", "super(message);", "Exception(message);"},
                2));
        pool.add(new PracticalTask(
                "oop-lab-3",
                "Write the method header for run(Task task) returning String that declares TaskBlockedException.",
                new String[]{"public String run(Task task) throws TaskBlockedException"},
                new String[]{"public String run(Task task) throw TaskBlockedException", "public String run(Task task) throws TaskBlockedException", "public throws TaskBlockedException String run(Task task)", "public String run(Task task) catch TaskBlockedException"},
                1));
        pool.add(new PracticalTask(
                "oop-lab-3",
                "Write the statement that throws a new TaskBlockedException with message \"No energy\".",
                new String[]{"throw new TaskBlockedException(\"No energy\");"},
                new String[]{"throws new TaskBlockedException(\"No energy\");", "throw TaskBlockedException(\"No energy\");", "return new TaskBlockedException(\"No energy\");", "throw new TaskBlockedException(\"No energy\");"},
                3));
        pool.add(new PracticalTask(
                "oop-lab-3",
                "Write the statement that throws an IllegalArgumentException with message \"ID required\".",
                new String[]{"throw new IllegalArgumentException(\"ID required\");"},
                new String[]{"throw new IllegalArgumentException(\"ID required\");", "throws new IllegalArgumentException(\"ID required\");", "throw IllegalArgumentException(\"ID required\");", "catch (IllegalArgumentException \"ID required\");"},
                0));
        pool.add(new PracticalTask(
                "oop-lab-3",
                "Write the catch header that catches a TaskBlockedException in variable e.",
                new String[]{"catch (TaskBlockedException e)"},
                new String[]{"catch e (TaskBlockedException)", "catch (TaskBlockedException e)", "throws (TaskBlockedException e)", "except (TaskBlockedException e)"},
                1));
        pool.add(new PracticalTask(
                "oop-lab-3",
                "Write the if header checking whether String id is null or blank.",
                new String[]{"if (id == null || id.isBlank())"},
                new String[]{"if (id.isBlank() || id == null)", "if (id == null && id.isBlank())", "if (id == null || id.isBlank())", "if (id != null || id.isBlank())"},
                2));
        pool.add(new PracticalTask(
                "oop-lab-3",
                "Write a finally block that calls scanner.close();",
                new String[]{"finally { scanner.close(); }"},
                new String[]{"always { scanner.close(); }", "finally { scanner.close(); }", "after { scanner.close(); }", "final { scanner.close(); }"},
                1));

        // --- Subject 4: oop-lab-4 (Collections & Swing, 8 tasks) ---
        pool.add(new PracticalTask(
                "oop-lab-4",
                "Declare a Set<String> variable named done initialized with a new HashSet<>().",
                new String[]{"Set<String> done = new HashSet<>();", "HashSet<String> done = new HashSet<>();"},
                new String[]{"Set<String> done = new Set<>();", "Set<String> done = new HashSet<>();", "List<String> done = new HashSet<>();", "Set<String> done = HashSet();"},
                1));
        pool.add(new PracticalTask(
                "oop-lab-4",
                "Declare a Map<Stat, Integer> named stats initialized as new EnumMap<>(Stat.class).",
                new String[]{"Map<Stat, Integer> stats = new EnumMap<>(Stat.class);", "EnumMap<Stat, Integer> stats = new EnumMap<>(Stat.class);"},
                new String[]{"Map<Stat, Integer> stats = new EnumMap<>();", "Map<Stat, Integer> stats = new EnumMap<>(Stat.class);", "EnumMap<Stat> stats = new EnumMap<>(Stat.class);", "Map<Stat, int> stats = new EnumMap<>(Stat.class);"},
                1));
        pool.add(new PracticalTask(
                "oop-lab-4",
                "Declare a List<Task> variable named tasks initialized with a new ArrayList<>().",
                new String[]{"List<Task> tasks = new ArrayList<>();", "ArrayList<Task> tasks = new ArrayList<>();"},
                new String[]{"List<Task> tasks = new List<>();", "List<Task> tasks = new ArrayList<>();", "ArrayList<Task> tasks = new Task[];", "List<Task> tasks = ArrayList();"},
                1));
        pool.add(new PracticalTask(
                "oop-lab-4",
                "Add assignmentId to Set<String> completedIds and return the boolean result.",
                new String[]{"return completedIds.add(assignmentId);"},
                new String[]{"return completedIds.put(assignmentId);", "return completedIds.push(assignmentId);", "return completedIds.add(assignmentId);", "completedIds.add(assignmentId); return true;"},
                2));
        pool.add(new PracticalTask(
                "oop-lab-4",
                "Return how many items are stored in Set<String> completedIds.",
                new String[]{"return completedIds.size();"},
                new String[]{"return completedIds.length;", "return completedIds.count();", "return completedIds.length();", "return completedIds.size();"},
                3));
        pool.add(new PracticalTask(
                "oop-lab-4",
                "Write the if header checking whether Set<String> completedIds already contains id.",
                new String[]{"if (completedIds.contains(id))"},
                new String[]{"if (completedIds.contains(id))", "if (completedIds.has(id))", "if (completedIds.includes(id))", "if (completedIds.get(id))"},
                0));
        pool.add(new PracticalTask(
                "oop-lab-4",
                "Schedule new GameWindow().setVisible(true) on the Swing EDT using SwingUtilities.invokeLater.",
                new String[]{"SwingUtilities.invokeLater(() -> new GameWindow().setVisible(true));"},
                new String[]{"SwingUtilities.runNow(() -> new GameWindow().setVisible(true));", "SwingUtilities.invokeLater(() -> new GameWindow().setVisible(true));", "SwingUtilities.invokeLater(new GameWindow().setVisible(true));", "GameWindow.invokeLater(() -> setVisible(true));"},
                1));
        pool.add(new PracticalTask(
                "oop-lab-4",
                "Attach a lambda ActionListener to JButton btn that calls runTask().",
                new String[]{"btn.addActionListener(e -> runTask());"},
                new String[]{"btn.onClick(e -> runTask());", "btn.setAction(e -> runTask());", "btn.addActionListener(e -> runTask());", "btn.addListener(runTask());"},
                2));

        return Collections.unmodifiableList(pool);
    }
}
