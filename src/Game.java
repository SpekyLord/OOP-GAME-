import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Random;

public class Game {

    static final int BATHROOM_BREAK_HOURS = 1;
    static final int BATHROOM_HOLD_MOTIVATION = -3;
    static final int BATHROOM_HOLD_SANITY = -5;

    private static final int TOTAL_DAYS = 5;
    private static final int STARTING_HOUR = 8;
    private static final int NOON = 12;
    private static final int EVENING = 18;
    private static final int MIDNIGHT = 24;
    private static final int REQUIRED_ASSIGNMENTS = 10;
    private static final int HEALTHY_STAT_VALUE = 50;
    private static final int BATHROOM_CHANCE_PERCENT = 15;
    private static final int MAX_ACTION_POINTS = 8;

    private final Player player;
    private final Random random;
    private final EnumMap<FridgeItem, Integer> fridgeStock = new EnumMap<>(FridgeItem.class);
    private int day = 1;
    private int hour = STARTING_HOUR;
    private int actionPoints = MAX_ACTION_POINTS;
    private boolean breakFinished;
    private boolean bathroomPending;

    public Game() {
        this(new Random());
    }

    Game(Random random) {
        this(StudentProgram.NONE, random, new Random());
    }

    Game(StudentProgram program) {
        this(program, new Random(), new Random());
    }

    Game(StudentProgram program, Random random, Random programRandom) {
        this.random = Objects.requireNonNull(random, "random");
        player = new Player(program, programRandom);
        for (FridgeItem item : FridgeItem.values()) {
            fridgeStock.put(item, item.startingServings());
        }
    }

    public Player getPlayer() {
        return player;
    }

    public int getDay() {
        return day;
    }

    public int getHour() {
        return hour;
    }

    public int getActionPoints() {
        return actionPoints;
    }

    public int getMaxActionPoints() {
        return MAX_ACTION_POINTS;
    }

    OptionalInt servingsRemaining(Task task) {
        FridgeItem item = fridgeItemFor(task);
        return item == null ? OptionalInt.empty() : OptionalInt.of(fridgeStock.get(item));
    }

    private static FridgeItem fridgeItemFor(Task task) {
        return task instanceof PhysiologicalTask action ? action.getFridgeItem() : null;
    }

    record ActionPreview(int hours, boolean overnight, boolean nextMorning,
            boolean immediateBurnout, Map<Stat, Integer> statChanges) {}

    ActionPreview previewAction(Task task) {
        TaskTiming timing = timingFor(task);
        Map<Stat, Integer> directChanges = task.directStatChanges(hour);
        StudentProgram program = player.getProgram();
        int sanityChange = program.deterministicChange(Stat.SANITY, directChanges.getOrDefault(Stat.SANITY, 0));
        int strongestSurvivalChance = program == StudentProgram.BLIS && sanityChange < 0
                ? Math.floorDiv(sanityChange, 2) : sanityChange;
        boolean immediateBurnout = !isOver() && Player.clampStatValue(
                (long) player.get(Stat.SANITY) + strongestSurvivalChance) == 0;
        double drainFactor = task.drainFactor();
        Map<Stat, Integer> statChanges = new EnumMap<>(Stat.class);
        for (Stat stat : Stat.values()) {
            int before = player.get(stat);
            int baseChange = program.deterministicChange(stat, directChanges.getOrDefault(stat, 0));
            int afterTask = Player.clampStatValue((long) before + baseChange);
            int drain = immediateBurnout ? 0 : timeDrain(stat, timing.hoursElapsed(), drainFactor);
            int netChange = Player.clampStatValue((long) afterTask - drain) - before;
            if (netChange != 0) {
                statChanges.put(stat, netChange);
            }
        }
        return new ActionPreview(immediateBurnout ? 0 : timing.hoursElapsed(), timing.overnight(),
                timing.overnight() && day < TOTAL_DAYS, immediateBurnout, Map.copyOf(statChanges));
    }

    public String run(Task task) throws TaskBlockedException {
        if (isOver()) {
            throw new IllegalStateException("The game has already ended.");
        }
        if (bathroomPending) {
            throw new IllegalStateException("Resolve the bathroom choice before starting another task.");
        }
        if (task instanceof CodeTask codeTask && player.hasCompletedWork(codeTask.getAssignmentId())) {
            throw new TaskBlockedException(codeTask.getName() + " is already completed and cannot be chosen again.");
        }
        FridgeItem fridgeItem = fridgeItemFor(task);
        if (fridgeItem != null && fridgeStock.get(fridgeItem) == 0) {
            throw new TaskBlockedException(task.getName() + " is out of stock.");
        }

        TaskTiming timing = timingFor(task);
        double drainFactor = task.drainFactor();
        int apCost = task.actionPointCost();
        int apRestore = task.actionPointRestore(hour);
        if (timing.hoursToAdvance() < 0 || !Double.isFinite(drainFactor) || drainFactor < 0 || drainFactor > 1) {
            throw new IllegalArgumentException("Task cost must be nonnegative and its drain factor must be between 0 and 1.");
        }
        if (apCost < 0 || apRestore < 0) {
            throw new IllegalArgumentException("Action point cost and restore values must be nonnegative.");
        }
        if (apCost > actionPoints) {
            throw new TaskBlockedException(
                    task.getName() + " requires " + apCost + " AP (you have " + actionPoints
                    + " AP left). Take a nap or sleep to recover AP."
            );
        }

        Map<Stat, Integer> before = player.captureCreativeSparkBaseline();
        Task.Outcome outcome = task.performTurn(player, hour);
        if (fridgeItem != null) {
            fridgeStock.put(fridgeItem, fridgeStock.get(fridgeItem) - 1);
        }
        if (isOver()) {
            return outcome.message();
        }
        if (outcome.completed()) {
            player.awardCreativeSpark(before);
        }

        actionPoints = Math.min(MAX_ACTION_POINTS, Math.max(0, actionPoints - apCost + apRestore));

        drainStats(timing.hoursElapsed(), drainFactor);
        advanceClock(timing.hoursToAdvance());
        bathroomPending = !isOver() && random.nextInt(100) < BATHROOM_CHANCE_PERCENT;
        return outcome.message();
    }

    private record TaskTiming(int hoursToAdvance, int hoursElapsed, boolean overnight) {}

    private TaskTiming timingFor(Task task) {
        boolean overnight = task.isSleep() && hour >= NOON;
        int hoursUntilMidnight = MIDNIGHT - hour;
        int hoursToAdvance = overnight ? hoursUntilMidnight : Math.min(task.cost(hour), hoursUntilMidnight);
        // Overnight sleep includes the hours after midnight except on the last day of the break.
        int hoursElapsed = overnight && day < TOTAL_DAYS ? hoursToAdvance + STARTING_HOUR : hoursToAdvance;
        return new TaskTiming(hoursToAdvance, hoursElapsed, overnight);
    }

    private void advanceClock(int hoursElapsed) {
        hour += hoursElapsed;
        if (hour == MIDNIGHT) {
            if (day == TOTAL_DAYS) {
                breakFinished = true;
            } else {
                day++;
                hour = STARTING_HOUR;
                actionPoints = MAX_ACTION_POINTS;
            }
        }
    }

    private void drainStats(int hoursElapsed, double drainFactor) {
        Map<Stat, Integer> drainEffects = new EnumMap<>(Stat.class);
        for (Stat stat : Stat.values()) {
            int drain = timeDrain(stat, hoursElapsed, drainFactor);
            if (drain != 0) {
                drainEffects.put(stat, -drain);
            }
        }
        player.applyEffects(drainEffects);
    }

    private static int timeDrain(Stat stat, int hoursElapsed, double drainFactor) {
        int pointsPerHour = switch (stat) {
            case HUNGER -> 1;
            case HYDRATION, ENERGY -> 2;
            case MOTIVATION, SANITY -> 0;
        };
        return (int) Math.round(hoursElapsed * drainFactor * pointsPerHour);
    }

    public String period() {
        if (hour < NOON) {
            return "Morning";
        }
        if (hour < EVENING) {
            return "Afternoon";
        }
        return "Night";
    }

    public boolean bathroomUrge() {
        return bathroomPending;
    }

    public void bathroom(boolean goesToBathroom) {
        if (!bathroomPending || isOver()) {
            throw new IllegalStateException("There is no bathroom choice to resolve.");
        }

        bathroomPending = false;
        if (goesToBathroom) {
            advanceClock(BATHROOM_BREAK_HOURS);
        } else {
            player.applyEffects(Map.of(Stat.MOTIVATION, BATHROOM_HOLD_MOTIVATION,
                    Stat.SANITY, BATHROOM_HOLD_SANITY));
        }
    }

    public boolean isOver() {
        return breakFinished || player.isBurnedOut();
    }

    public Ending ending() {
        if (!isOver()) {
            throw new IllegalStateException("The ending is available after the game ends.");
        }
        if (player.isBurnedOut() || player.getWorkDone() < REQUIRED_ASSIGNMENTS) {
            return Ending.BAD;
        }

        for (Stat stat : Stat.values()) {
            if (player.get(stat) < HEALTHY_STAT_VALUE) {
                return Ending.NEUTRAL;
            }
        }
        return Ending.GOOD;
    }
}
