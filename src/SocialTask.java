/*
 * SocialTask — extends Task (STUB, no code yet).
 *
 * Purpose:  Social and entertainment actions. Raise motivation; may cost sanity and energy.
 *           Blocked when energy is 0.
 * Examples: Chat with friends (good for mood), Doomscroll reels (fun but drains sanity/energy).
 */

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

public class SocialTask extends Task {

    private final EnumMap<Stat, Integer> effects;
    private final String completionMessage;

    public SocialTask(String name, int hours, Map<Stat, Integer> effects, String completionMessage) {
        super(Objects.requireNonNull(name, "name"), hours, true);
        Objects.requireNonNull(effects, "effects");
        this.effects = new EnumMap<>(Stat.class);
        this.effects.putAll(effects);
        this.completionMessage = Objects.requireNonNull(completionMessage, "completionMessage");
    }

    @Override
    protected String apply(Player player, int hourNow) {
        for (Map.Entry<Stat, Integer> entry : effects.entrySet()) {
            player.change(entry.getKey(), entry.getValue());
        }
        return completionMessage;
    }

    public static SocialTask chatWithFriends() {
        return new SocialTask(
                "Chat with Friends (1h)",
                1,
                Map.of(Stat.MOTIVATION, 15, Stat.SANITY, 8, Stat.ENERGY, -5),
                "Caught up with friends on chat (+15 Motivation, +8 Sanity, -5 Energy)."
        );
    }

    public static SocialTask doomscrollReels() {
        return new SocialTask(
                "Doomscroll Reels (2h)",
                2,
                Map.of(Stat.MOTIVATION, 12, Stat.SANITY, -10, Stat.ENERGY, -8),
                "Scrolled short videos for two hours (+12 Motivation, -10 Sanity, -8 Energy)."
        );
    }
}
