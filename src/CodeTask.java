/*
 * CodeTask — extends Task (STUB, no code yet).
 *
 * Purpose:  Coding puzzles, assignments and studying: multiple-choice "fill in the missing code".
 *           Blocked when energy is 0.
 * Rules:    A few questions per task, picked at random from a List of Puzzle (question, options, answer).
 *           Each wrong answer lowers sanity (and a bit of motivation). Correct answers give nothing
 *           by themselves; sanity is only rewarded when the whole task is finished, and the
 *           player's work-done counter goes up.
 * Design:   Nested interface Asker { int ask(String question, String[] options); } lets the GUI
 *           supply the dialog, so this class stays free of Swing code.
 */

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Random;

public class CodeTask extends Task {

    public interface Asker {
        int ask(String question, String[] options);
    }

    public static final class Puzzle {
        private final String question;
        private final String[] options;
        private final int answerIndex;

        public Puzzle(String question, String[] options, int answerIndex) {
            this.question = Objects.requireNonNull(question, "question");
            Objects.requireNonNull(options, "options");
            if (options.length < 2) {
                throw new IllegalArgumentException("At least two options are required.");
            }
            if (answerIndex < 0 || answerIndex >= options.length) {
                throw new IllegalArgumentException("answerIndex out of bounds.");
            }
            this.options = options.clone();
            this.answerIndex = answerIndex;
        }

        public String getQuestion() {
            return question;
        }

        public String[] getOptions() {
            return options.clone();
        }

        public int getAnswerIndex() {
            return answerIndex;
        }
    }

    private static final int DEFAULT_QUESTIONS_PER_TASK = 3;
    private static final int WRONG_SANITY_PENALTY = -6;
    private static final int WRONG_MOTIVATION_PENALTY = -4;
    private static final int COMPLETION_SANITY_BONUS = 10;
    private static final int COMPLETION_MOTIVATION_BONUS = 5;
    private static final int COMPLETION_ENERGY_COST = -8;

    private static final List<Puzzle> DEFAULT_POOL = List.of(
            new Puzzle(
                    "Which keyword prevents a subclass from overriding a method in Java?",
                    new String[]{"static", "final", "abstract", "private"},
                    1
            ),
            new Puzzle(
                    "Fill in the blank so Dog inherits from Animal:\n\nclass Dog _____ Animal { }",
                    new String[]{"implements", "inherits", "extends", "super"},
                    2
            ),
            new Puzzle(
                    "Which collection in java.util is specifically optimized for enum keys?",
                    new String[]{"HashMap", "TreeMap", "EnumMap", "LinkedList"},
                    2
            ),
            new Puzzle(
                    "What happens when an abstract class defines an abstract method?",
                    new String[]{
                            "It must provide a method body inside the abstract class",
                            "Concrete subclasses must implement that method",
                            "The method cannot be called polymorphically",
                            "The class can still be instantiated directly with new"
                    },
                    1
            ),
            new Puzzle(
                    "Which block always executes whether an exception is thrown or caught (unless the JVM exits)?",
                    new String[]{"catch", "throw", "finally", "else"},
                    2
            ),
            new Puzzle(
                    "Fill in the blank to throw a custom checked exception:\n\npublic void run() _____ TaskBlockedException",
                    new String[]{"throw", "throws", "catch", "raises"},
                    1
            ),
            new Puzzle(
                    "Which access modifier restricts a field so only code inside the same class can read or modify it?",
                    new String[]{"protected", "public", "package-private (default)", "private"},
                    3
            ),
            new Puzzle(
                    "What does @Override help the Java compiler verify?",
                    new String[]{
                            "That the method matches a superclass or interface signature",
                            "That the method runs faster at runtime",
                            "That the method cannot throw exceptions",
                            "That the method is automatically synchronized"
                    },
                    0
            ),
            new Puzzle(
                    "In Swing, which thread should create and update GUI components?",
                    new String[]{
                            "The main thread directly",
                            "The Event Dispatch Thread (EDT)",
                            "The garbage collector thread",
                            "Any background worker thread"
                    },
                    1
            ),
            new Puzzle(
                    "Which statement about a Java Set (such as HashSet) is true?",
                    new String[]{
                            "It allows duplicate elements by default",
                            "It stores elements strictly by numeric index",
                            "add() returns false if an equal element is already present",
                            "It automatically sorts elements alphabetically"
                    },
                    2
            ),
            new Puzzle(
                    "Fill in the blank to call a parent class constructor from a subclass:\n\npublic SubTask() { ____(\"Sub\", 1, true); }",
                    new String[]{"this", "parent", "base", "super"},
                    3
            ),
            new Puzzle(
                    "What is polymorphism in object-oriented programming?",
                    new String[]{
                            "Hiding all fields inside one giant class",
                            "Treating subclass objects through a shared superclass or interface type",
                            "Copying the same method code into every class",
                            "Converting all primitives into Strings"
                    },
                    1
            )
    );

    private final String assignmentId;
    private final Asker asker;
    private final List<Puzzle> puzzlePool;
    private final int questionCount;
    private final Random random;

    public CodeTask(String assignmentId, String name, int hours, Asker asker) {
        this(assignmentId, name, hours, asker, DEFAULT_POOL, DEFAULT_QUESTIONS_PER_TASK, new Random());
    }

    public CodeTask(
            String assignmentId,
            String name,
            int hours,
            Asker asker,
            List<Puzzle> puzzlePool,
            int questionCount,
            Random random) {
        super(Objects.requireNonNull(name, "name"), hours, true);
        if (assignmentId == null || assignmentId.isBlank()) {
            throw new IllegalArgumentException("assignmentId is required.");
        }
        Objects.requireNonNull(puzzlePool, "puzzlePool");
        if (puzzlePool.isEmpty()) {
            throw new IllegalArgumentException("puzzlePool must not be empty.");
        }
        if (questionCount <= 0) {
            throw new IllegalArgumentException("questionCount must be positive.");
        }
        this.assignmentId = assignmentId;
        this.asker = Objects.requireNonNull(asker, "asker");
        this.puzzlePool = List.copyOf(puzzlePool);
        this.questionCount = Math.min(questionCount, this.puzzlePool.size());
        this.random = Objects.requireNonNull(random, "random");
    }

    public String getAssignmentId() {
        return assignmentId;
    }

    @Override
    protected String apply(Player player, int hourNow) {
        List<Puzzle> picked = new ArrayList<>(puzzlePool);
        Collections.shuffle(picked, random);
        List<Puzzle> selected = picked.subList(0, questionCount);

        int wrongAttempts = 0;
        String feedback = "";

        for (int i = 0; i < selected.size(); i++) {
            Puzzle puzzle = selected.get(i);
            while (true) {
                String prompt = feedback
                        + getName() + " (Question " + (i + 1) + " of " + selected.size() + ")\n\n"
                        + puzzle.getQuestion();
                String[] options = puzzle.getOptions();
                int choice = asker.ask(prompt, options);

                if (choice < 0 || choice >= options.length) {
                    return getName() + " canceled. No assignment credit awarded"
                            + (wrongAttempts > 0 ? " (wrong-answer penalties remain)." : ".");
                }

                if (choice == puzzle.getAnswerIndex()) {
                    feedback = "Correct! Keep going.\n\n";
                    break;
                }

                wrongAttempts++;
                player.change(Stat.SANITY, WRONG_SANITY_PENALTY);
                player.change(Stat.MOTIVATION, WRONG_MOTIVATION_PENALTY);
                if (player.isBurnedOut()) {
                    return getName() + " ended — sanity reached 0 after a wrong answer!";
                }
                feedback = "Incorrect (" + WRONG_SANITY_PENALTY + " Sanity, "
                        + WRONG_MOTIVATION_PENALTY + " Motivation). Try again or cancel.\n\n";
            }
        }

        player.change(Stat.ENERGY, COMPLETION_ENERGY_COST);
        boolean newlyCompleted = player.completeWork(assignmentId);
        if (!newlyCompleted) {
            return "Reviewed " + getName()
                    + " (already completed earlier — no duplicate assignment credit).";
        }

        player.change(Stat.SANITY, COMPLETION_SANITY_BONUS);
        player.change(Stat.MOTIVATION, COMPLETION_MOTIVATION_BONUS);
        return "Completed " + getName() + "! (+" + COMPLETION_SANITY_BONUS + " Sanity, +"
                + COMPLETION_MOTIVATION_BONUS + " Motivation, " + COMPLETION_ENERGY_COST + " Energy"
                + (wrongAttempts > 0 ? ", " + wrongAttempts + " wrong attempt(s)" : "")
                + "). Total work done: " + player.getWorkDone() + ".";
    }
}
