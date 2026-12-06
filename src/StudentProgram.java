import java.util.Locale;

enum StudentProgram {
    NONE("", "", "", "", ""),
    BSIT("Information Technology", "Error Buffer",
            "50% chance to cut a failed Major item's Sanity and Motivation losses by 2%, rounded down.", "jpg", "jpg"),
    BSCS("Computer Science", "Think It Through",
            "50% chance to gain 1 Sanity and 1 Motivation when a Major answer is graded.", "png", "png"),
    BSIS("Information Systems", "Steady Routine",
            "Psychological losses are reduced by 2%, rounded down.", "jpg", "png"),
    BSEMC("Entertainment & Multimedia Computing", "Creative Spark",
            "25% chance to add 2 to your biggest stat gain. If none, gain 2 Motivation.", "jpg", "png"),
    BLIS("Library & Information Science", "Damage Control",
            "75% chance to halve a group of stat losses, rounding each loss up.", "png", "png");

    private final String title;
    private final String ability;
    private final String description;
    private final String fullExtension;
    private final String portraitExtension;

    StudentProgram(String title, String ability, String description, String fullExtension, String portraitExtension) {
        this.title = title;
        this.ability = ability;
        this.description = description;
        this.fullExtension = fullExtension;
        this.portraitExtension = portraitExtension;
    }

    String title() { return title; }
    String ability() { return ability; }
    String description() { return description; }
    String fullArt() { return asset("full." + fullExtension); }
    String portrait() { return asset("portrait." + portraitExtension); }

    private String asset(String file) {
        return "assets/characters/programs/" + name().toLowerCase(Locale.ROOT) + "/" + file;
    }

    int deterministicChange(Stat stat, int change) {
        return this == BSIS && isPsychological(stat) && change < 0 ? reducePsychologicalLoss(change) : change;
    }

    static int reducePsychologicalLoss(int change) {
        return (int) ((long) change * 98 / 100);
    }

    static boolean isPsychological(Stat stat) {
        return stat == Stat.MOTIVATION || stat == Stat.SANITY;
    }
}
