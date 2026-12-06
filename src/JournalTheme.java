import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.swing.JButton;
import javax.swing.JScrollBar;
import javax.swing.plaf.basic.BasicArrowButton;
import javax.swing.plaf.basic.BasicScrollBarUI;

final class JournalTheme {
    static final Color INK = new Color(13, 27, 39);
    static final Color PANEL = new Color(19, 39, 54);
    static final Color SURFACE = new Color(28, 51, 67);
    static final Color RULE = new Color(101, 120, 131);
    static final Color TEXT = new Color(246, 237, 221);
    static final Color MUTED = new Color(182, 199, 202);
    static final Color BRASS = new Color(235, 195, 150);

    private static final Font DISPLAY = loadFont("InstrumentSerif-Regular.ttf", Font.SERIF);
    private static final Font MONO = loadFont("IBMPlexMono-Regular.ttf", Font.MONOSPACED);

    private JournalTheme() {
    }

    static Font display(int size) {
        return DISPLAY.deriveFont((float) size);
    }

    static Font mono(int size) {
        return MONO.deriveFont((float) size);
    }

    private static Font loadFont(String filename, String fallbackFamily) {
        Path path = Path.of("assets", "fonts", filename);
        if (!Files.isRegularFile(path)) {
            path = Path.of("..").resolve(path);
        }
        try {
            Font font = Font.createFont(Font.TRUETYPE_FONT, path.toFile());
            GraphicsEnvironment.getLocalGraphicsEnvironment().registerFont(font);
            return font;
        } catch (IOException | FontFormatException exception) {
            return new Font(fallbackFamily, Font.PLAIN, 14);
        }
    }

    static void styleScrollbar(JScrollBar scrollbar) {
        scrollbar.setUI(new BasicScrollBarUI() {
            @Override
            protected void configureScrollBarColors() {
                thumbColor = RULE;
                thumbDarkShadowColor = PANEL;
                thumbHighlightColor = MUTED;
                thumbLightShadowColor = RULE;
                trackColor = INK;
                trackHighlightColor = SURFACE;
            }

            @Override
            protected JButton createDecreaseButton(int orientation) {
                return arrow(orientation);
            }

            @Override
            protected JButton createIncreaseButton(int orientation) {
                return arrow(orientation);
            }

            private JButton arrow(int orientation) {
                return new BasicArrowButton(orientation, SURFACE, PANEL, MUTED, RULE);
            }
        });
    }
}
