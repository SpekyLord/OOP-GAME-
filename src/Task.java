import java.util.Map;

public abstract class Task {

    private final String name;
    private final int hours;
    private final boolean needsEnergy;

    protected Task(String name, int hours, boolean needsEnergy) {
        this.name = name;
        this.hours = hours;
        this.needsEnergy = needsEnergy;
    }

    public final String getName() {
        return name;
    }

    public final String perform(Player player, int hourNow) throws TaskBlockedException {
        return performTurn(player, hourNow).message();
    }

    record Outcome(String message, boolean completed) {}

    final Outcome performTurn(Player player, int hourNow) throws TaskBlockedException {
        if (needsEnergy && player.get(Stat.ENERGY) == 0) {
            throw new TaskBlockedException(name + " requires energy. Rest before trying again.");
        }

        return applyTurn(player, hourNow);
    }

    protected Outcome applyTurn(Player player, int hourNow) {
        return new Outcome(apply(player, hourNow), true);
    }

    protected abstract String apply(Player player, int hourNow);

    // Fixed effects applied before the game charges time-based drain.
    public Map<Stat, Integer> directStatChanges(int hourNow) {
        return Map.of();
    }

    public int cost(int hourNow) {
        return hours;
    }

    public double drainFactor() {
        return 1.0;
    }

    public boolean isSleep() {
        return false;
    }

    public int actionPointCost() {
        return 1;
    }

    public int actionPointRestore(int hourNow) {
        return 0;
    }
}
