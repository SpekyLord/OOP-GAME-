public class PhysiologicalTask extends Task {

    public PhysiologicalTask() {
        super("Drink water", 1, false);
    }

    @Override
    protected String apply(Player player, int hourNow) {
        player.change(Stat.HYDRATION, 20);
        return "You drank water. Hydration +20.";
    }
}
