import java.util.Random;

public class GameTest {

    public static void main(String[] args) throws TaskBlockedException {
        drinkWaterRestoresHydration();
        gameRunAppliesWaterActionAndTimeCosts();
        drinkWaterIsAvailableAtZeroEnergy();
        socialActionIsBlockedAtZeroEnergy();
        sleepStartingBeforeNoonRemainsANap();
        sleepStartingAtNoonIsOvernight();
        bathroomTripUsesTimeButNoActionPoints();
        holdingItKeepsTimeAndApButCostsStats();
        lateBathroomTripRollsOverAndCanEndTheBreak();
        waterPreviewIncludesTimeDrainAndStatCap();
        sleepPreviewHandlesNapAndOvernight();
        coffeeUsesSharedSupplyAcrossDays();
        colaAndLeftoversRunOutIndependently();
        blockedActionDoesNotUseAFridgeServing();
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
        game.run(waitTask(targetHour - game.getHour()));
        clearBathroomChoice(game);
    }

    private static void bathroomTripUsesTimeButNoActionPoints() throws TaskBlockedException {
        Game game = gameWithBathroomEvents();
        game.run(waitTask(3));
        assert game.bathroomUrge();
        int actionPoints = game.getActionPoints();
        int hydration = game.getPlayer().get(Stat.HYDRATION);

        game.bathroom(true);

        assert game.getDay() == 1 && game.getHour() == 12;
        assert game.getActionPoints() == actionPoints;
        assert game.getPlayer().get(Stat.HYDRATION) == hydration;
        assert game.getPlayer().get(Stat.MOTIVATION) == 70;
        assert game.getPlayer().get(Stat.SANITY) == 70;
        assert !game.bathroomUrge() : "Resolving the prompt must not trigger another one";
    }

    private static void holdingItKeepsTimeAndApButCostsStats() throws TaskBlockedException {
        Game game = gameWithBathroomEvents();
        game.run(waitTask(3));
        assert game.bathroomUrge();
        int actionPoints = game.getActionPoints();

        game.bathroom(false);

        assert game.getDay() == 1 && game.getHour() == 11;
        assert game.getActionPoints() == actionPoints;
        assert game.getPlayer().get(Stat.MOTIVATION) == 67;
        assert game.getPlayer().get(Stat.SANITY) == 65;
        assert !game.bathroomUrge();
    }

    private static void lateBathroomTripRollsOverAndCanEndTheBreak() throws TaskBlockedException {
        Game game = gameWithBathroomEvents();
        for (int day = 1; day <= 5; day++) {
            game.run(waitTask(15));
            assert game.getDay() == day && game.getHour() == 23 && game.bathroomUrge();
            game.bathroom(true);
            if (day < 5) {
                assert game.getDay() == day + 1 && game.getHour() == 8;
                assert game.getActionPoints() == game.getMaxActionPoints();
                assert !game.isOver();
            }
        }
        assert game.getDay() == 5 && game.getHour() == 24 && game.isOver();
        assert game.ending() == Ending.BAD;
    }

    private static Game gameWithBathroomEvents() {
        return new Game(new Random() {
            @Override
            public int nextInt(int bound) {
                return 0;
            }
        });
    }

    private static void waterPreviewIncludesTimeDrainAndStatCap() throws TaskBlockedException {
        Game game = new Game(new Random(0));
        Task water = PhysiologicalTask.drinkWater();
        Game.ActionPreview normal = game.previewAction(water);
        assert normal.hours() == 1;
        assert normal.statChanges().get(Stat.HYDRATION) == 18;
        assert normal.statChanges().get(Stat.HUNGER) == -1;
        assert normal.statChanges().get(Stat.ENERGY) == -2;
        assert game.getPlayer().get(Stat.HYDRATION) == 70 : "Preview must be read-only";
        assert game.getHour() == 8;

        game.getPlayer().change(Stat.HYDRATION, 25);
        Game.ActionPreview nearFull = game.previewAction(water);
        assert nearFull.statChanges().get(Stat.HYDRATION) == 3;
        game.run(water);
        assert game.getPlayer().get(Stat.HYDRATION) == 98;
    }

    private static void sleepPreviewHandlesNapAndOvernight() throws TaskBlockedException {
        Game game = new Game(new Random(0));
        SleepTask sleep = new SleepTask();
        Game.ActionPreview nap = game.previewAction(sleep);
        assert !nap.overnight() && nap.hours() == 2;
        assert nap.statChanges().get(Stat.ENERGY) == 24;

        advanceToHour(game, 12);
        Game.ActionPreview overnight = game.previewAction(sleep);
        assert overnight.overnight() && overnight.nextMorning() && overnight.hours() == 20;
        int energyBefore = game.getPlayer().get(Stat.ENERGY);
        game.run(sleep);
        assert game.getPlayer().get(Stat.ENERGY) - energyBefore == overnight.statChanges().get(Stat.ENERGY);
    }

    private static void coffeeUsesSharedSupplyAcrossDays() throws TaskBlockedException {
        Game game = gameWithoutBathroomEvents();
        Task icedCoffee = PhysiologicalTask.drinkCoffee();
        Task hotCoffee = PhysiologicalTask.drinkHotCoffee();
        Task water = PhysiologicalTask.drinkWater();

        assert game.servingsRemaining(icedCoffee).orElseThrow() == 3;
        game.run(icedCoffee);
        assert game.servingsRemaining(hotCoffee).orElseThrow() == 2;
        game.run(hotCoffee);
        game.run(hotCoffee);
        assert game.servingsRemaining(icedCoffee).orElseThrow() == 0;
        assert game.servingsRemaining(hotCoffee).orElseThrow() == 0;
        assertOutOfStock(game, icedCoffee);

        assert game.servingsRemaining(water).isEmpty();
        game.run(water);
        game.run(new SleepTask());
        assert game.getDay() == 2;
        assertOutOfStock(game, hotCoffee);
        game.run(water);
        assert game.servingsRemaining(water).isEmpty();
        assert new Game().servingsRemaining(hotCoffee).orElseThrow() == 3;
    }

    private static void colaAndLeftoversRunOutIndependently() throws TaskBlockedException {
        Game game = gameWithoutBathroomEvents();
        Task cola = PhysiologicalTask.drinkCola();
        Task leftovers = PhysiologicalTask.eatLeftovers();
        for (int i = 0; i < 3; i++) {
            game.run(cola);
        }
        assertOutOfStock(game, cola);
        assert game.servingsRemaining(leftovers).orElseThrow() == 3;

        for (int i = 0; i < 3; i++) {
            game.run(leftovers);
        }
        assertOutOfStock(game, leftovers);
        assert game.servingsRemaining(PhysiologicalTask.drinkCoffee()).orElseThrow() == 3;
    }

    private static void blockedActionDoesNotUseAFridgeServing() throws TaskBlockedException {
        Game game = gameWithoutBathroomEvents();
        Task water = PhysiologicalTask.drinkWater();
        for (int i = 0; i < 8; i++) {
            game.run(water);
        }
        Task coffee = PhysiologicalTask.drinkCoffee();
        try {
            game.run(coffee);
            throw new AssertionError("Coffee should be blocked at zero AP");
        } catch (TaskBlockedException blocked) {
            assert blocked.getMessage().contains("requires 1 AP");
        }
        assert game.servingsRemaining(coffee).orElseThrow() == 3;
    }

    private static Game gameWithoutBathroomEvents() {
        return new Game(new Random() {
            @Override
            public int nextInt(int bound) {
                return bound - 1;
            }
        });
    }

    private static void assertOutOfStock(Game game, Task task) {
        int hour = game.getHour();
        int actionPoints = game.getActionPoints();
        int hydration = game.getPlayer().get(Stat.HYDRATION);
        try {
            game.run(task);
            throw new AssertionError("Expected out of stock task to be blocked");
        } catch (TaskBlockedException blocked) {
            assert blocked.getMessage().contains("out of stock");
        }
        assert game.getHour() == hour && game.getActionPoints() == actionPoints;
        assert game.getPlayer().get(Stat.HYDRATION) == hydration;
    }

    private static Task waitTask(int hours) {
        return new Task("Wait", hours, false) {
            @Override
            protected String apply(Player player, int hourNow) {
                return "Waited.";
            }
        };
    }

    private static void clearBathroomChoice(Game game) {
        if (game.bathroomUrge()) {
            game.bathroom(true);
        }
    }
}
