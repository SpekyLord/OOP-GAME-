import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

public class Player {

    private static final int MIN_STAT_VALUE = 0;
    private static final int MAX_STAT_VALUE = 100;
    private static final int STARTING_STAT_VALUE = 70;

    private final EnumMap<Stat, Integer> stats = new EnumMap<>(Stat.class);

    private final Set<String> completedAssignmentIds = new HashSet<>();
    private final StudentProgram program;
    private final Random programRandom;
    private final List<String> programNotices = new ArrayList<>();

    public Player() {
        this(StudentProgram.NONE, new Random());
    }

    Player(StudentProgram program, Random programRandom) {
        this.program = Objects.requireNonNull(program, "program");
        this.programRandom = Objects.requireNonNull(programRandom, "programRandom");
        for (Stat stat : Stat.values()) {
            stats.put(stat, STARTING_STAT_VALUE);
        }
    }

    public int get(Stat stat) {
        return stats.get(stat);
    }

    public void change(Stat stat, int delta) {
        long updatedValue = (long) get(stat) + delta;
        stats.put(stat, clampStatValue(updatedValue));
    }

    StudentProgram getProgram() {
        return program;
    }

    Map<Stat, Integer> applyEffects(Map<Stat, Integer> effects) {
        return applyEffects(effects, false);
    }

    private Map<Stat, Integer> applyEffects(Map<Stat, Integer> effects, boolean failedMajorItem) {
        boolean hasLoss = effects.values().stream().anyMatch(value -> value < 0);
        boolean reduceMajorLoss = failedMajorItem && program == StudentProgram.BSIT && roll(50);
        boolean halveLosses = hasLoss && program == StudentProgram.BLIS && roll(75);
        Map<Stat, Integer> applied = new EnumMap<>(Stat.class);
        boolean reduced = false;
        for (Stat stat : Stat.values()) {
            int originalChange = effects.getOrDefault(stat, 0);
            if (originalChange == 0) continue;
            int change = program.deterministicChange(stat, originalChange);
            if (reduceMajorLoss && change < 0 && StudentProgram.isPsychological(stat)) {
                change = StudentProgram.reducePsychologicalLoss(change);
            }
            if (halveLosses && change < 0) {
                change = Math.floorDiv(change, 2);
            }
            reduced |= change != originalChange;
            int before = get(stat);
            change(stat, change);
            applied.put(stat, get(stat) - before);
        }
        if (reduced) {
            programNotices.add(program.name() + " · " + program.ability() + " softened a stat loss.");
        }
        return applied;
    }

    Map<Stat, Integer> gradeMajorItem(boolean correct, int sanityPenalty, int motivationPenalty) {
        Map<Stat, Integer> applied = correct ? Map.of()
                : applyEffects(Map.of(Stat.SANITY, sanityPenalty, Stat.MOTIVATION, motivationPenalty), true);
        if (program == StudentProgram.BSCS && !isBurnedOut() && roll(50)) {
            change(Stat.SANITY, 1);
            change(Stat.MOTIVATION, 1);
            programNotices.add("BSCS · Think It Through: +1 Sanity and +1 Motivation (up to 100).");
        }
        return applied;
    }

    Map<Stat, Integer> captureCreativeSparkBaseline() {
        return program == StudentProgram.BSEMC ? new EnumMap<>(stats) : Map.of();
    }

    void awardCreativeSpark(Map<Stat, Integer> before) {
        if (before.isEmpty() || !roll(25)) return;
        Stat target = Stat.MOTIVATION;
        int bestGain = 0;
        for (Stat stat : Stat.values()) {
            int gain = get(stat) - before.get(stat);
            if (gain > bestGain) {
                target = stat;
                bestGain = gain;
            }
        }
        change(target, 2);
        programNotices.add("BSEMC · Creative Spark: +2 " + target.name().toLowerCase(java.util.Locale.ROOT)
                + " (up to 100).");
    }

    List<String> takeProgramNotices() {
        List<String> notices = List.copyOf(programNotices);
        programNotices.clear();
        return notices;
    }

    private boolean roll(int chance) {
        return programRandom.nextInt(100) < chance;
    }

    static int clampStatValue(long updatedValue) {
        if (updatedValue < MIN_STAT_VALUE) {
            return MIN_STAT_VALUE;
        }
        if (updatedValue > MAX_STAT_VALUE) {
            return MAX_STAT_VALUE;
        }
        return (int) updatedValue;
    }

    public boolean completeWork(String assignmentId) {
        if (assignmentId == null || assignmentId.isBlank()) {
            throw new IllegalArgumentException("An assignment ID is required.");
        }
        return completedAssignmentIds.add(assignmentId);
    }

    public boolean hasCompletedWork(String assignmentId) {
        return assignmentId != null && completedAssignmentIds.contains(assignmentId);
    }

    public int getWorkDone() {
        return completedAssignmentIds.size();
    }

    public boolean isBurnedOut() {
        return get(Stat.SANITY) == 0;
    }
}
