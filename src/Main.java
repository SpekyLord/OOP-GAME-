/*
 * Main — program entry point (STUB, no code yet).
 *
 * Purpose:   Start the game. Creates the Swing window on the Event Dispatch Thread.
 * Talks to:  GameWindow.
 * Planned:   public static void main(String[] args) -> SwingUtilities.invokeLater(new GameWindow().setVisible(true)).
 */

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

public class Main {

    public static void main(String[] args) {
        // Swing components must be created and shown on the Event Dispatch Thread (EDT).
        SwingUtilities.invokeLater(() -> {
            try {
                // Cross-platform L&F ensures custom progress bar colors render consistently on Windows.
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } catch (Exception ignored) {
                // Fall back to default Swing look and feel if unavailable.
            }
            GameWindow window = new GameWindow();
            window.setVisible(true);
        });
    }
}
