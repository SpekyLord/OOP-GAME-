import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.JTextArea;
import javax.swing.JToggleButton;
import javax.swing.SwingConstants;
import javax.swing.Timer;

final class GameMenu extends JPanel {

    private static final String TITLE = "TITLE";
    private static final String PICKER = "PICKER";
    private static final String SETTINGS = "SETTINGS";
    private static final String INTRO = "INTRO";
    private static final Color INK = JournalTheme.INK;
    private static final Color SURFACE = JournalTheme.SURFACE;
    private static final Color STROKE = JournalTheme.RULE;
    private static final Color TEXT = JournalTheme.TEXT;
    private static final Color MUTED = JournalTheme.MUTED;
    private static final Color GOLD = JournalTheme.BRASS;
    private static final String ANNOUNCEMENT = """
            Attention, students.

            Due to a nationwide event hosted by our university, the Commission on Higher Education has directed our professors to serve as event chairs and coordinators.

            Classes will continue through modular learning this week. Your professors will provide activities, assignments, and projects for you to complete independently.

            The semester break will begin next week, as scheduled. We wish you all the best. Thank you.
            """.strip();

    private final CardLayout cards = new CardLayout();
    private final GameSoundtrack soundtrack;
    private final Consumer<StudentProgram> startDay;
    private final BufferedImage morningArt;
    private final BufferedImage afternoonArt;
    private final BufferedImage nightArt;
    private final Map<StudentProgram, JToggleButton> programButtons = new EnumMap<>(StudentProgram.class);
    private final Map<StudentProgram, ImageIcon> fullArt = new EnumMap<>(StudentProgram.class);
    private final JLabel fullPreview = new JLabel("", SwingConstants.CENTER);
    private final JLabel programName = new JLabel();
    private final JLabel abilityName = new JLabel();
    private final JTextArea abilityDescription = copy("", 2, 36);
    private final JSlider volume = new JSlider(0, 100);
    private final JLabel volumeLabel = new JLabel();
    private final JCheckBox mute = new JCheckBox("Mute music");
    private final JTextArea announcement = copy("", 9, 54);
    private final JButton continueIntro = button("Continue", true);
    private final Timer revealTimer = new Timer(18, event -> revealNext());
    private StudentProgram selected = StudentProgram.BSIT;
    private int revealed;

    GameMenu(GameSoundtrack soundtrack, Function<String, BufferedImage> loadArt,
            Consumer<StudentProgram> startDay, Runnable exit) {
        this.soundtrack = soundtrack;
        this.startDay = startDay;
        morningArt = roomArt(loadArt, "Morning");
        afternoonArt = roomArt(loadArt, "Afternoon");
        nightArt = roomArt(loadArt, "Night");
        setLayout(cards);
        add(buildTitle(exit), TITLE);
        add(buildPicker(loadArt), PICKER);
        add(buildSettings(), SETTINGS);
        add(buildIntro(), INTRO);
        selectProgram(StudentProgram.BSIT);
    }

    private static BufferedImage roomArt(Function<String, BufferedImage> loadArt, String period) {
        BufferedImage background = loadArt.apply("assets/backgrounds/" + period + "F.jpg");
        return background != null && background.getWidth() == 2048 && background.getHeight() == 2048
                ? background.getSubimage(32, 340, 1976, 1352) : background;
    }

    void showTitle() {
        revealTimer.stop();
        cards.show(this, TITLE);
    }

    void showPicker() {
        revealTimer.stop();
        cards.show(this, PICKER);
        programButtons.get(selected).requestFocusInWindow();
    }

    private JPanel buildTitle(Runnable exit) {
        JPanel background = illustratedScreen(morningArt, 252, 22);
        JPanel top = new JPanel(new FlowLayout(FlowLayout.RIGHT, 24, 16));
        top.setOpaque(false);
        JButton exitButton = button("Exit Game", false);
        exitButton.addActionListener(event -> exit.run());
        top.add(exitButton);
        background.add(top, BorderLayout.NORTH);

        JPanel hero = stack();
        hero.setBorder(BorderFactory.createEmptyBorder(0, 82, 70, 36));
        JLabel title = label("CICTrouble", 88, TEXT);
        title.setFont(new Font("Segoe UI Black", Font.BOLD, 88));
        hero.add(title);
        JLabel subtitle = new JLabel("A Student Life RPG");
        subtitle.setFont(JournalTheme.mono(22));
        subtitle.setForeground(GOLD);
        hero.add(subtitle);
        hero.add(Box.createVerticalStrut(18));
        JLabel premise = new JLabel("Five days to finish ten assignments.");
        premise.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 18));
        premise.setForeground(TEXT);
        hero.add(premise);
        hero.add(Box.createVerticalStrut(34));
        JButton play = button("Play", true);
        JButton settings = button("Settings", false);
        Dimension titleButtonSize = new Dimension(185, 48);
        play.setPreferredSize(titleButtonSize);
        play.setMaximumSize(titleButtonSize);
        settings.setPreferredSize(titleButtonSize);
        settings.setMaximumSize(titleButtonSize);
        play.addActionListener(event -> showPicker());
        settings.addActionListener(event -> showSettings());
        hero.add(actions(play, settings));
        placeOnArtwork(background, hero, BorderLayout.WEST);
        return background;
    }

    private JPanel buildPicker(Function<String, BufferedImage> loadArt) {
        JPanel content = framedStack(26);
        content.add(label("Choose your program", 40, TEXT));
        content.add(Box.createVerticalStrut(5));
        JLabel pickerInstructions = new JLabel("Your ability lasts the whole run. All desk assignments count as Major.");
        pickerInstructions.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 15));
        pickerInstructions.setForeground(MUTED);
        content.add(pickerInstructions);
        content.add(Box.createVerticalStrut(23));

        JPanel row = new JPanel(new GridLayout(1, 5, 10, 0));
        row.setOpaque(false);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setPreferredSize(new Dimension(618, 142));
        ButtonGroup group = new ButtonGroup();
        for (StudentProgram program : StudentProgram.values()) {
            if (program == StudentProgram.NONE) continue;
            JToggleButton option = new JToggleButton(program.name(), icon(loadArt.apply(program.portrait()), 83, 83));
            option.setHorizontalTextPosition(SwingConstants.CENTER);
            option.setVerticalTextPosition(SwingConstants.BOTTOM);
            option.setIconTextGap(7);
            option.setFont(JournalTheme.mono(15));
            option.setRolloverEnabled(true);
            option.getAccessibleContext().setAccessibleDescription(program.title() + ". " + program.description());
            option.addActionListener(event -> selectProgram(program));
            option.addChangeListener(event -> styleProgramCard(option));
            group.add(option);
            row.add(option);
            programButtons.put(program, option);
            fullArt.put(program, icon(loadArt.apply(program.fullArt()), 215, 301));
        }
        JPanel controls = stack();
        controls.add(row);
        controls.add(Box.createVerticalStrut(12));
        JPanel description = framedStack(15);
        description.setPreferredSize(new Dimension(618, 145));
        programName.setFont(JournalTheme.display(25));
        programName.setForeground(TEXT);
        programName.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        abilityName.setFont(JournalTheme.mono(16));
        abilityName.setForeground(GOLD);
        abilityName.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
        description.add(programName);
        description.add(Box.createVerticalStrut(7));
        description.add(abilityName);
        description.add(Box.createVerticalStrut(5));
        description.add(abilityDescription);
        controls.add(description);

        JPanel detail = new JPanel(new BorderLayout(14, 0));
        detail.setOpaque(false);
        detail.setAlignmentX(Component.LEFT_ALIGNMENT);
        detail.add(controls, BorderLayout.CENTER);
        fullPreview.setPreferredSize(new Dimension(237, 299));
        fullPreview.setOpaque(true);
        fullPreview.setBackground(new Color(241, 233, 218));
        fullPreview.setBorder(BorderFactory.createLineBorder(new Color(197, 171, 132), 2));
        detail.add(fullPreview, BorderLayout.EAST);
        content.add(detail);
        content.add(Box.createVerticalStrut(18));

        JButton back = button("Back", false);
        JButton confirm = button("Continue", true);
        back.addActionListener(event -> showTitle());
        confirm.addActionListener(event -> showIntro());
        content.add(actions(back, confirm));
        JPanel background = illustratedScreen(afternoonArt, 122, 105);
        placeOnArtwork(background, content, BorderLayout.CENTER);
        return background;
    }

    private void selectProgram(StudentProgram program) {
        selected = program;
        for (var entry : programButtons.entrySet()) {
            JToggleButton button = entry.getValue();
            button.setSelected(entry.getKey() == program);
            styleProgramCard(button);
        }
        fullPreview.setIcon(fullArt.get(program));
        programName.setText(program.title());
        abilityName.setText(program.ability());
        abilityDescription.setText(program.description());
    }

    private static void styleProgramCard(JToggleButton card) {
        boolean selected = card.isSelected();
        boolean hovered = card.getModel().isRollover();
        card.setBackground(selected ? GOLD : hovered ? new Color(48, 67, 91) : SURFACE);
        card.setForeground(selected ? INK : TEXT);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(selected ? GOLD.darker() : hovered ? MUTED : STROKE, 2),
                BorderFactory.createEmptyBorder(8, 8, 8, 8)));
        card.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        card.setOpaque(true);
        card.setContentAreaFilled(false);
    }

    private JPanel buildSettings() {
        JPanel content = framedStack(28);
        content.add(label("Audio settings", 40, TEXT));
        content.add(Box.createVerticalStrut(24));
        volumeLabel.setFont(JournalTheme.mono(16));
        volumeLabel.setForeground(TEXT);
        content.add(volumeLabel);
        volume.setOpaque(false);
        volume.setForeground(GOLD);
        volume.setAlignmentX(Component.LEFT_ALIGNMENT);
        volume.setPreferredSize(new Dimension(460, 42));
        volume.getAccessibleContext().setAccessibleName("Music volume");
        volume.addChangeListener(event -> {
            soundtrack.setVolume(volume.getValue());
            volumeLabel.setText("Music volume · " + volume.getValue() + "%");
        });
        content.add(volume);
        mute.setOpaque(false);
        mute.setForeground(TEXT);
        mute.setFont(JournalTheme.mono(14));
        mute.addActionListener(event -> soundtrack.setMuted(mute.isSelected()));
        content.add(mute);
        content.add(Box.createVerticalStrut(20));
        JButton back = button("Back", false);
        back.addActionListener(event -> showTitle());
        content.add(back);
        JPanel background = illustratedScreen(nightArt, 218, 25);
        JPanel inset = new JPanel(new BorderLayout());
        inset.setOpaque(false);
        inset.setBorder(BorderFactory.createEmptyBorder(0, 80, 0, 30));
        inset.add(content);
        placeOnArtwork(background, inset, BorderLayout.WEST);
        return background;
    }

    private void showSettings() {
        volume.setValue(soundtrack.volume());
        volumeLabel.setText("Music volume · " + soundtrack.volume() + "%");
        mute.setSelected(soundtrack.isMuted());
        cards.show(this, SETTINGS);
        volume.requestFocusInWindow();
    }

    private JPanel buildIntro() {
        JPanel content = stack();
        content.add(label("University announcement", 27, GOLD));
        content.add(Box.createVerticalStrut(18));
        content.add(announcement);
        content.add(Box.createVerticalStrut(18));
        continueIntro.addActionListener(event -> {
            if (revealed < ANNOUNCEMENT.length()) {
                revealAll();
            } else {
                revealTimer.stop();
                startDay.accept(selected);
            }
        });
        content.add(continueIntro);
        return center(content, INK);
    }

    private void showIntro() {
        revealed = 0;
        announcement.setText("");
        continueIntro.setText("Show full announcement");
        cards.show(this, INTRO);
        continueIntro.requestFocusInWindow();
        revealTimer.restart();
    }

    private void revealNext() {
        revealed = Math.min(ANNOUNCEMENT.length(), revealed + 8);
        if (revealed == ANNOUNCEMENT.length()) {
            revealAll();
        } else {
            announcement.setText(ANNOUNCEMENT.substring(0, revealed));
        }
    }

    private void revealAll() {
        revealTimer.stop();
        revealed = ANNOUNCEMENT.length();
        announcement.setText(ANNOUNCEMENT);
        continueIntro.setText("Continue");
    }

    private static JPanel stack() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setOpaque(false);
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);
        return panel;
    }

    private static JPanel framedStack(int padding) {
        JPanel panel = new JPanel() {
            @Override
            protected void paintComponent(Graphics graphics) {
                graphics.setColor(new Color(19, 39, 54, 244));
                graphics.fillRect(0, 0, getWidth(), getHeight());
            }
        };
        panel.setOpaque(false);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(STROKE),
                BorderFactory.createEmptyBorder(padding, padding, padding, padding)));
        return panel;
    }

    private static void placeOnArtwork(JPanel background, JPanel content, String location) {
        JPanel placement = new JPanel(new GridBagLayout());
        placement.setOpaque(false);
        placement.add(content);
        background.add(placement, location);
    }

    private static JPanel illustratedScreen(BufferedImage art, int leftShade, int rightShade) {
        JPanel background = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                Graphics2D g2 = (Graphics2D) graphics.create();
                if (art != null) {
                    g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                            RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    double scale = Math.max(getWidth() / (double) art.getWidth(),
                            getHeight() / (double) art.getHeight());
                    int width = (int) Math.ceil(art.getWidth() * scale);
                    int height = (int) Math.ceil(art.getHeight() * scale);
                    g2.drawImage(art, (getWidth() - width) / 2, (getHeight() - height) / 2, width, height, null);
                }
                g2.setPaint(new GradientPaint(0, 0, new Color(13, 27, 39, leftShade),
                        Math.max(1, getWidth()), 0, new Color(13, 27, 39, rightShade)));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.dispose();
            }
        };
        background.setBackground(INK);
        return background;
    }

    private static JPanel center(JPanel content, Color background) {
        JPanel container = new JPanel(new GridBagLayout());
        container.setBackground(background);
        container.add(content);
        return container;
    }

    private static JPanel actions(JButton... buttons) {
        JPanel row = new JPanel();
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        row.setOpaque(false);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        for (JButton button : buttons) {
            if (row.getComponentCount() > 0) row.add(Box.createHorizontalStrut(10));
            row.add(button);
        }
        return row;
    }

    private static JLabel label(String text, int size, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(JournalTheme.display(size));
        label.setForeground(color);
        return label;
    }

    private static JTextArea copy(String text, int rows, int columns) {
        JTextArea copy = new JTextArea(text, rows, columns);
        copy.setEditable(false);
        copy.setFocusable(false);
        copy.setOpaque(false);
        copy.setLineWrap(true);
        copy.setWrapStyleWord(true);
        copy.setForeground(TEXT);
        copy.setFont(new Font("SansSerif", Font.PLAIN, 16));
        copy.setAlignmentX(Component.LEFT_ALIGNMENT);
        return copy;
    }

    private static JButton button(String name, boolean primary) {
        JButton button = new JButton(name);
        button.setFont(JournalTheme.mono(15));
        button.setForeground(primary ? INK : TEXT);
        button.setBackground(primary ? GOLD : SURFACE);
        button.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(primary ? GOLD : STROKE),
                BorderFactory.createEmptyBorder(10, 22, 10, 22)));
        button.setContentAreaFilled(false);
        button.setOpaque(true);
        button.setRolloverEnabled(true);
        button.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        button.addChangeListener(event -> button.setBackground(button.getModel().isRollover()
                ? (primary ? GOLD.brighter() : STROKE) : (primary ? GOLD : SURFACE)));
        button.setAlignmentX(Component.LEFT_ALIGNMENT);
        return button;
    }

    private static ImageIcon icon(BufferedImage image, int maxWidth, int maxHeight) {
        if (image == null) return null;
        double scale = Math.min(maxWidth / (double) image.getWidth(), maxHeight / (double) image.getHeight());
        int width = Math.max(1, (int) Math.round(image.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(image.getHeight() * scale));
        BufferedImage result = new BufferedImage(maxWidth, maxHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = result.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        graphics.drawImage(image, (maxWidth - width) / 2, (maxHeight - height) / 2, width, height, null);
        graphics.dispose();
        return new ImageIcon(result);
    }
}
