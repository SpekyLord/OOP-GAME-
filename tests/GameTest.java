import java.util.Random;

public class GameTest {

    public static void main(String[] args) throws TaskBlockedException {
        drinkWaterRestoresHydration();
        gameRunAppliesWaterActionAndTimeCosts();
        drinkWaterIsAvailableAtZeroEnergy();
        socialActionIsBlockedAtZeroEnergy();
        sleepStartingBeforeNoonRemainsANap();
        sleepStartingAtNoonIsOvernight();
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

    private static void socialActionIsBlockedAtZeroEnergy() throws TaskBlockedException {
        Game game = new Game(new Random(0));
        Player player = game.getPlayer();
        player.change(Stat.ENERGY, -70);
        int motivationBefore = player.get(Stat.MOTIVATION);
        int sanityBefore = player.get(Stat.SANITY);

        boolean blocked = false;
        try {
            game.run(SocialTask.chatWithFriends());
        } catch (TaskBlockedException e) {
            blocked = true;
        }

        assert blocked : "Expected a social action to be blocked at zero energy";
        assert game.getHour() == 8 : "A blocked action must not advance time";
        assert game.getActionPoints() == game.getMaxActionPoints() : "A blocked action must not spend AP";
        assert player.get(Stat.ENERGY) == 0;
        assert player.get(Stat.MOTIVATION) == motivationBefore;
        assert player.get(Stat.SANITY) == sanityBefore;
    }

    private static void sleepStartingBeforeNoonRemainsANap() throws TaskBlockedException {
        Game game = new Game(new Random(0));
        advanceToHour(game, 11);

        game.run(new SleepTask());
        clearBathroomChoice(game);

        assert game.getDay() == 1 : "Sleep starting before noon should remain a nap";
        assert game.getHour() == 13 : "The nap should use its two-hour cost";
    }

    private static void sleepStartingAtNoonIsOvernight() throws TaskBlockedException {
        Game game = new Game(new Random(0));
        advanceToHour(game, 12);

        game.run(new SleepTask());
        clearBathroomChoice(game);

        assert game.getDay() == 2 : "Sleep starting at noon should advance the day";
        assert game.getHour() == 8 : "Overnight sleep should wake at 08:00";
    }

    private static void advanceToHour(Game game, int targetHour) throws TaskBlockedException {
        int hours = targetHour - game.getHour();
        Task wait = new Task("Wait", hours, false) {
            @Override
            protected String apply(Player player, int hourNow) {
                return "Waited.";
            }
        };
        game.run(wait);
        clearBathroomChoice(game);
    }

    private static void clearBathroomChoice(Game game) {
        if (game.bathroomUrge()) {
            game.bathroom(true);
        }
    }
}
