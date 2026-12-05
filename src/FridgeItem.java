enum FridgeItem {
    COFFEE(3),
    COLA(3),
    LEFTOVERS(3);

    private final int startingServings;

    FridgeItem(int startingServings) {
        this.startingServings = startingServings;
    }

    int startingServings() {
        return startingServings;
    }
}
