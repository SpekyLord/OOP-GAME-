import java.util.EnumMap;
import java.util.HashSet;
import java.util.Set;

public class Player {

    private static final int MIN_STAT_VALUE = 0;
    private static final int MAX_STAT_VALUE = 100;
    private static final int STARTING_STAT_VALUE = 70;

    private final EnumMap<Stat, Integer> stats = new EnumMap<>(Stat.class);

    private final Set<String> completedAssignmentIds = new HashSet<>();

    public Player() {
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
