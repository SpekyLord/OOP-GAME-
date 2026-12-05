import java.util.Objects;
import java.util.Random;

public class Game {

    static final int BATHROOM_BREAK_HOURS = 1;

    private static final int TOTAL_DAYS = 5;
    private static final int STARTING_HOUR = 8;
    private static final int NOON = 12;
    private static final int EVENING = 18;
    private static final int MIDNIGHT = 24;
    private static final int REQUIRED_ASSIGNMENTS = 10;
    private static final int HEALTHY_STAT_VALUE = 50;
    private static final int BATHROOM_CHANCE_PERCENT = 15;
    private static final int MAX_ACTION_POINTS = 8;

    private final Player player = new Player();
    private final Random random;
    private int day = 1;
    private int hour = STARTING_HOUR;
    private int actionPoints = MAX_ACTION_POINTS;
    private boolean breakFinished;
    private boolean bathroomPending;

    public Game() {
        this(new Random());
    }

    Game(Random random) {
        this.random = Objects.requireNonNull(random, "random");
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

        boolean sleepsOvernight = task.isSleep() && hour >= NOON;
        int hoursUntilMidnight = MIDNIGHT - hour;
        int hoursToAdvance = sleepsOvernight
                ? hoursUntilMidnight
                : Math.min(task.cost(hour), hoursUntilMidnight);
        double drainFactor = task.drainFactor();
        int apCost = task.actionPointCost();
        int apRestore = task.actionPointRestore(hour);
        if (hoursToAdvance < 0 || !Double.isFinite(drainFactor) || drainFactor < 0 || drainFactor > 1) {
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

        String message = task.perform(player, hour);
        if (isOver()) {
            return message;
        }

        actionPoints = Math.min(MAX_ACTION_POINTS, Math.max(0, actionPoints - apCost + apRestore));

        // After the final midnight, the break is over, so there are no more overnight hours.
        int hoursToDrain = hoursToAdvance;
        if (sleepsOvernight && day < TOTAL_DAYS) {
            hoursToDrain += STARTING_HOUR;
        }
        drainStats(hoursToDrain, drainFactor);

        advanceClock(hoursToAdvance);
        bathroomPending = !isOver() && random.nextInt(100) < BATHROOM_CHANCE_PERCENT;
        return message;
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
        player.change(Stat.HUNGER, -(int) Math.round(hoursElapsed * drainFactor));
        player.change(Stat.HYDRATION, -(int) Math.round(hoursElapsed * drainFactor * 2));
        player.change(Stat.ENERGY, -(int) Math.round(hoursElapsed * drainFactor * 2));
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
            player.change(Stat.MOTIVATION, -3);
            player.change(Stat.SANITY, -5);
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
