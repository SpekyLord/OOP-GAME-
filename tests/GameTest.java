import java.util.Random;

public class GameTest {

    public static void main(String[] args) throws TaskBlockedException {
        drinkWaterRestoresHydration();
        gameRunAppliesWaterActionAndTimeCosts();
        drinkWaterIsAvailableAtZeroEnergy();
    }

    private static void drinkWaterRestoresHydration() throws TaskBlockedException {
        Player player = new Player();
        new PhysiologicalTask().perform(player, 8);

        assert player.get(Stat.HYDRATION) == 90;
    }

    private static void gameRunAppliesWaterActionAndTimeCosts() throws TaskBlockedException {
        Game game = new Game(new Random(0));
        game.run(new PhysiologicalTask());

        assert game.getHour() == 9;
        assert game.getPlayer().get(Stat.HYDRATION) == 88;
        assert game.getPlayer().get(Stat.ENERGY) == 68;
    }

    private static void drinkWaterIsAvailableAtZeroEnergy() throws TaskBlockedException {
        Game game = new Game(new Random(0));
        game.getPlayer().change(Stat.ENERGY, -70);
        game.run(new PhysiologicalTask());

        assert game.getHour() == 9;
        assert game.getPlayer().get(Stat.HYDRATION) == 88;
        assert game.getPlayer().get(Stat.ENERGY) == 0;
    }
}
