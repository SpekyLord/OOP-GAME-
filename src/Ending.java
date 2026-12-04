public enum Ending {
    GOOD("SIGNAL: CONNECTED", "You finished your assignments and made time to take care of yourself."),
    NEUTRAL("ANOTHER DAY", "You met your deadlines. A cup of coffee and an open laptop are still waiting."),
    BAD("BURNED OUT", "The break took more out of you than you had left to give.");

    private final String title;
    private final String closingText;

    Ending(String title, String closingText) {
        this.title = title;
        this.closingText = closingText;
    }

    public String getTitle() {
        return title;
    }

    public String getClosingText() {
        return closingText;
    }
}
