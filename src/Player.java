import java.util.EnumMap;

public class Player {

    private static final int MIN_STAT_VALUE = 0;
    private static final int MAX_STAT_VALUE = 100;
    private static final int STARTING_STAT_VALUE = 70;

    private final EnumMap<Stat, Integer> stats = new EnumMap<>(Stat.class);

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

        if (updatedValue < MIN_STAT_VALUE) {
            updatedValue = MIN_STAT_VALUE;
        } else if (updatedValue > MAX_STAT_VALUE) {
            updatedValue = MAX_STAT_VALUE;
        }

        stats.put(stat, (int) updatedValue);
    }
}
