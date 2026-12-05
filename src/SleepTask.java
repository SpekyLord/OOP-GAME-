/*
 * SleepTask — extends Task (STUB, no code yet).
 *
 * Purpose:  Restores energy. Overrides cost() and apply() to behave by time of day:
 *           before noon  = short nap (does not end the day);
 *           noon onward  = sleeps until 8:00 the next day, i.e. the only way to advance the day.
 *           Stats drain slowly while asleep (low drainFactor). isSleep() returns true.
 */

import java.util.Map;

public class SleepTask extends Task {

    private static final int NOON = 12;
    private static final int MIDNIGHT = 24;
    private static final int NAP_HOURS = 2;
    private static final int NAP_AP_RESTORE = 2;
    private static final double SLEEP_DRAIN_FACTOR = 0.25;
    private static final Map<Stat, Integer> NAP_EFFECTS = Map.of(Stat.ENERGY, 25, Stat.SANITY, 5);
    private static final Map<Stat, Integer> OVERNIGHT_EFFECTS =
            Map.of(Stat.ENERGY, 75, Stat.SANITY, 10, Stat.MOTIVATION, 5);

    public SleepTask() {
        this("Nap / Sleep");
    }

    public SleepTask(String name) {
        super(name, NAP_HOURS, false);
    }

    @Override
    public int cost(int hourNow) {
        if (hourNow < NOON) {
            return NAP_HOURS;
        }
        return Math.max(1, MIDNIGHT - hourNow);
    }

    @Override
    public double drainFactor() {
        return SLEEP_DRAIN_FACTOR;
    }

    @Override
    public boolean isSleep() {
        return true;
    }

    @Override
    public int actionPointCost() {
        return 0;
    }

    @Override
    public int actionPointRestore(int hourNow) {
        return hourNow < NOON ? NAP_AP_RESTORE : 0;
    }

    @Override
    public Map<Stat, Integer> directStatChanges(int hourNow) {
        return hourNow < NOON ? NAP_EFFECTS : OVERNIGHT_EFFECTS;
    }

    @Override
    protected String apply(Player player, int hourNow) {
        directStatChanges(hourNow).forEach(player::change);
        if (hourNow < NOON) {
            return "Took a 2-hour daytime nap (+25 Energy, +5 Sanity, +2 AP).";
        }
        return "Slept through the night until morning (+75 Energy, +10 Sanity, +5 Motivation, AP refilled).";
    }
}
