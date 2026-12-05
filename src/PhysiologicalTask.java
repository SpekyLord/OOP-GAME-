import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

public class PhysiologicalTask extends Task {

    private final Map<Stat, Integer> effects;
    private final String completionMessage;
    private final FridgeItem fridgeItem;

    /**
     * Ace's default recovery action: Drink water (+20 Hydration, 1 hour).
     */
    public PhysiologicalTask() {
        this(
                "Drink water",
                1,
                Map.of(Stat.HYDRATION, 20),
                "You drank water. Hydration +20."
        );
    }

    public PhysiologicalTask(String name, int hours, Map<Stat, Integer> effects, String completionMessage) {
        this(name, hours, effects, completionMessage, null);
    }

    private PhysiologicalTask(String name, int hours, Map<Stat, Integer> effects, String completionMessage,
            FridgeItem fridgeItem) {
        super(Objects.requireNonNull(name, "name"), hours, false);
        Objects.requireNonNull(effects, "effects");
        EnumMap<Stat, Integer> fixedEffects = new EnumMap<>(Stat.class);
        fixedEffects.putAll(effects);
        this.effects = Collections.unmodifiableMap(fixedEffects);
        this.completionMessage = Objects.requireNonNull(completionMessage, "completionMessage");
        this.fridgeItem = fridgeItem;
    }

    FridgeItem getFridgeItem() {
        return fridgeItem;
    }

    @Override
    public Map<Stat, Integer> directStatChanges(int hourNow) {
        return effects;
    }

    @Override
    protected String apply(Player player, int hourNow) {
        for (Map.Entry<Stat, Integer> entry : effects.entrySet()) {
            player.change(entry.getKey(), entry.getValue());
        }
        return completionMessage;
    }

    public static PhysiologicalTask eatLeftovers() {
        return new PhysiologicalTask(
                "Eat Leftovers (1h)",
                1,
                Map.of(Stat.HUNGER, 25, Stat.MOTIVATION, 2),
                "Heated up leftovers from the fridge (+25 Hunger, +2 Motivation).",
                FridgeItem.LEFTOVERS
        );
    }

    public static PhysiologicalTask orderFoodOnline() {
        return new PhysiologicalTask(
                "Order Food Online (2h)",
                2,
                Map.of(Stat.HUNGER, 45, Stat.MOTIVATION, 8, Stat.SANITY, 3),
                "Ordered a warm meal online (+45 Hunger, +8 Motivation, +3 Sanity)."
        );
    }

    public static PhysiologicalTask drinkWater() {
        return new PhysiologicalTask();
    }

    public static PhysiologicalTask drinkCoffee() {
        return new PhysiologicalTask(
                "Drink Iced Coffee (1h)",
                1,
                Map.of(Stat.HYDRATION, 15, Stat.ENERGY, 15, Stat.SANITY, -3),
                "Chugged an iced coffee (+15 Hydration, +15 Energy, -3 Sanity).",
                FridgeItem.COFFEE
        );
    }

    public static PhysiologicalTask drinkHotCoffee() {
        return new PhysiologicalTask(
                "Brew Coffee in a Mug (1h)",
                1,
                Map.of(Stat.HYDRATION, 10, Stat.ENERGY, 12, Stat.MOTIVATION, 4),
                "Brewed a warm mug of coffee (+10 Hydration, +12 Energy, +4 Motivation).",
                FridgeItem.COFFEE
        );
    }

    public static PhysiologicalTask drinkCola() {
        return new PhysiologicalTask(
                "Drink 1.5L Cola (1h)",
                1,
                Map.of(Stat.HYDRATION, 20, Stat.MOTIVATION, 6, Stat.ENERGY, 6, Stat.SANITY, -2),
                "Poured a cold glass of 1.5L Cola (+20 Hydration, +6 Motivation, +6 Energy, -2 Sanity).",
                FridgeItem.COLA
        );
    }

    public static PhysiologicalTask stepOutside() {
        return new PhysiologicalTask(
                "Step Outside (1h)",
                1,
                Map.of(Stat.MOTIVATION, 10, Stat.SANITY, 12, Stat.ENERGY, 5),
                "Stepped outside for fresh air and sunlight (+10 Motivation, +12 Sanity, +5 Energy)."
        );
    }
}
