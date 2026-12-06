/*
 * GameWindow — the Swing gameplay interface. Extends JFrame.
 *
 * Purpose:   Everything the player sees and clicks. Holds NO game rules; it only
 *            calls Game and shows the result.
 * Layout:    NORTH  = day/clock label + 5 status bars (hunger, hydration, energy, motivation, sanity)
 *            CENTER = bedroom panel with clickable objects (bed, phone, desk/laptop, fridge, door)
 *                     and the character sprite showing the current mood
 *            ACTIVITY LOG = right rail on wide displays, footer on smaller displays
 * Behaviour: Clicking an object opens a popup menu of its Tasks (kept in a Map<String, List<Task>>).
 *            Picking one calls Game.run(task). Shows dialogs for code puzzles (via CodeTask.Asker),
 *            the random bathroom pop-up, blocked tasks (TaskBlockedException) and the ending.
 * Talks to:  Game, Task and subclasses, Ending, TaskBlockedException.
 */

import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JProgressBar;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import javax.swing.plaf.basic.BasicMenuItemUI;
import javax.swing.plaf.basic.BasicMenuUI;
import javax.swing.plaf.basic.BasicSplitPaneUI;
import java.awt.AWTEvent;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.KeyboardFocusManager;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.AWTEventListener;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

public class GameWindow extends JFrame {

    private static final String CARD_ROOM = "ROOM";
    private static final String CARD_ENDING = "ENDING";
    private static final String FRONT_SCREEN = "FRONT";
    private static final String GAME_SCREEN = "GAME";

    private static final Color BG_DARK = JournalTheme.INK;
    private static final Color BG_PANEL = JournalTheme.PANEL;
    private static final Color BG_CARD = JournalTheme.SURFACE;
    private static final Color TEXT_LIGHT = JournalTheme.TEXT;
    private static final Color TEXT_MUTED = JournalTheme.MUTED;
    private static final Color GOLD = JournalTheme.BRASS;
    private static final Color STROKE = JournalTheme.RULE;
    private static final Color INK = new Color(33, 40, 52);
    private static final Color HEALTHY_GREEN = new Color(115, 211, 168);
    private static final Color WARN_AMBER = GOLD;
    private static final Color DANGER_RED = new Color(255, 140, 139);
    private static final int WIDE_LAYOUT_MIN_WIDTH = 1440;
    private static final int AFK_DELAY_MS = 5000;
    private static final int AFK_FRAME_MS = 100;
    private static final int AFK_FRAME_COUNT = 26;

    private Game game;
    private final Map<Stat, JProgressBar> statBars = new EnumMap<>(Stat.class);
    private final Map<Stat, JLabel> statValues = new EnumMap<>(Stat.class);
    private final Map<String, List<Task>> taskMenus = new LinkedHashMap<>();
    private final Map<String, List<CodeTask>> subjectAssignments = new LinkedHashMap<>();
    private final Map<String, String> subjectIconKeys = new LinkedHashMap<>();
    private final Map<String, BufferedImage> characterSprites = new LinkedHashMap<>();
    private final Map<StudentProgram, Map<String, BufferedImage>> programSprites =
            new EnumMap<>(StudentProgram.class);
    private final Map<StudentProgram, List<BufferedImage>> programAfkFrames =
            new EnumMap<>(StudentProgram.class);
    private final Map<String, BufferedImage> itemSprites = new LinkedHashMap<>();
    private final Map<String, ImageIcon> taskIcons = new HashMap<>();
    private final Set<String> completedAssignmentIds = new HashSet<>();
    private final GameSoundtrack soundtrack = new GameSoundtrack(resolveAssetPath("assets/audio"));
    private final ImageIcon bathroomNotificationIcon = createMenuIcon(
            cropToOpaqueBounds(loadImage("assets/ui/Notif.png"), 12, 150), 72);

    private JLabel dayClockLabel;
    private JLabel programLabel;
    private JLabel apLabel;
    private JProgressBar apMeter;
    private JLabel moodLabel;
    private final ActivityJournal activity = new ActivityJournal();
    private CardLayout centerCards;
    private JPanel centerPanel;
    private BedroomPanel bedroomPanel;
    private AssignmentChecklist assignmentChecklist;
    private JPanel endingContainer;
    private final CardLayout screenCards = new CardLayout();
    private final JPanel screens = new JPanel(screenCards);
    private GameMenu gameMenu;
    private JButton muteButton;
    private boolean playing;
    private final Timer afkIdleTimer = new Timer(AFK_DELAY_MS, e -> startAfkAnimation());
    private final Timer afkAnimTimer = new Timer(AFK_FRAME_MS, e -> stepAfkAnimation());
    private AWTEventListener activityListener;
    private boolean afkActive;
    private int afkFrameIndex;

    public GameWindow() {
        super("CICTrouble — A Student Life RPG");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setUndecorated(true);
        setResizable(false);
        afkIdleTimer.setRepeats(false);
        activityListener = event -> {
            int id = event.getID();
            if (id == MouseEvent.MOUSE_PRESSED || id == MouseEvent.MOUSE_CLICKED || id == KeyEvent.KEY_PRESSED) {
                if (SwingUtilities.isEventDispatchThread()) {
                    resetAfkTimer();
                } else {
                    SwingUtilities.invokeLater(this::resetAfkTimer);
                }
            }
        };
        Toolkit.getDefaultToolkit().addAWTEventListener(
                activityListener, AWTEvent.MOUSE_EVENT_MASK | AWTEvent.KEY_EVENT_MASK);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent event) {
                soundtrack.play("morning", true);
            }

            @Override
            public void windowClosed(WindowEvent event) {
                stopAfk();
                if (activityListener != null) {
                    Toolkit.getDefaultToolkit().removeAWTEventListener(activityListener);
                }
                soundtrack.close();
            }
        });

        loadCharacterSprites();
        loadItemSprites();
        initComponents();
        setBounds(getGraphicsConfiguration().getBounds());
    }

    private void loadCharacterSprites() {
        String[] moods = {"happy", "sad", "tired", "stressed", "burnout"};
        Map<String, BufferedImage> rawSprites = new LinkedHashMap<>();
        for (String mood : moods) {
            rawSprites.put(mood, loadImage("assets/characters/" + mood + ".png"));
        }
        characterSprites.putAll(cropCharacterMargins(rawSprites));

        for (StudentProgram program : StudentProgram.values()) {
            if (program == StudentProgram.NONE) {
                continue;
            }
            String folder = "assets/characters/programs/" + program.name().toLowerCase(Locale.ROOT) + "/";
            String stressFile = program == StudentProgram.BSCS ? "Stressed.jpg" : "Stress.jpg";
            Map<String, BufferedImage> sprites = new LinkedHashMap<>();
            sprites.put("happy", loadProgramMoodSprite(folder + "Happy.jpg"));
            sprites.put("stressed", loadProgramMoodSprite(folder + stressFile));
            sprites.put("burnout", loadProgramMoodSprite(folder + "Burnout.jpg"));
            programSprites.put(program, sprites);
            programAfkFrames.put(program, loadAfkFrames(folder + "afk_sheet.png"));
        }
    }

    private static List<BufferedImage> loadAfkFrames(String path) {
        BufferedImage sheet = loadImage(path);
        if (sheet == null || sheet.getWidth() < AFK_FRAME_COUNT || sheet.getHeight() <= 0) {
            return List.of();
        }
        int frameW = sheet.getWidth() / AFK_FRAME_COUNT;
        int frameH = sheet.getHeight();
        List<BufferedImage> frames = new ArrayList<>(AFK_FRAME_COUNT);
        for (int i = 0; i < AFK_FRAME_COUNT; i++) {
            frames.add(sheet.getSubimage(i * frameW, 0, frameW, frameH));
        }
        return frames;
    }

    private void resetAfkTimer() {
        afkAnimTimer.stop();
        if (afkActive) {
            afkActive = false;
            if (playing && game != null && !game.isOver()) {
                Player player = game.getPlayer();
                bedroomPanel.setSpriteOnly(resolveCharacterSprite(player.getProgram(), resolveMood(player)));
            }
        }
        if (playing && game != null && !game.isOver()) {
            afkIdleTimer.restart();
        } else {
            afkIdleTimer.stop();
        }
    }

    private void stopAfk() {
        afkIdleTimer.stop();
        afkAnimTimer.stop();
        afkActive = false;
    }

    private void startAfkAnimation() {
        if (!playing || game == null || game.isOver() || !isShowing()) {
            return;
        }
        Window active = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
        if (active instanceof JDialog) {
            return;
        }
        List<BufferedImage> frames = programAfkFrames.get(game.getPlayer().getProgram());
        if (frames == null || frames.isEmpty()) {
            return;
        }
        afkActive = true;
        afkFrameIndex = 0;
        bedroomPanel.setSpriteOnly(frames.get(0));
        afkAnimTimer.start();
    }

    private void stepAfkAnimation() {
        if (!afkActive || !playing || game == null || game.isOver()) {
            stopAfk();
            return;
        }
        List<BufferedImage> frames = programAfkFrames.get(game.getPlayer().getProgram());
        if (frames == null || frames.isEmpty()) {
            stopAfk();
            return;
        }
        afkFrameIndex = (afkFrameIndex + 1) % frames.size();
        bedroomPanel.setSpriteOnly(frames.get(afkFrameIndex));
    }

    private static BufferedImage loadProgramMoodSprite(String path) {
        BufferedImage raw = loadImage(path);
        if (raw == null) {
            return null;
        }
        return cropToOpaqueBounds(stripOuterBlackBackground(raw), 4);
    }

    private BufferedImage resolveCharacterSprite(StudentProgram program, String mood) {
        Map<String, BufferedImage> sprites = programSprites.get(program);
        if (sprites != null) {
            String key = switch (mood) {
                case "happy" -> "happy";
                case "burnout" -> "burnout";
                default -> "stressed";
            };
            BufferedImage programSprite = sprites.get(key);
            if (programSprite != null) {
                return programSprite;
            }
        }
        return characterSprites.get(mood);
    }

    private void loadItemSprites() {
        Map<String, String> itemFiles = Map.of(
                "coke", "assets/items/1.5 Coke.aseprite",
                "mug", "assets/items/Coffee in a Mug.aseprite",
                "coffee", "assets/items/Coffee.aseprite",
                "laptop", "assets/items/Laptop.aseprite",
                "notebook-english", "assets/items/Notebook(English).aseprite",
                "notebook-math", "assets/items/Notebook(Math).aseprite",
                "notebook-science", "assets/items/Notebook(Science).aseprite"
        );
        for (Map.Entry<String, String> entry : itemFiles.entrySet()) {
            BufferedImage raw = loadAsepriteImage(entry.getValue());
            itemSprites.put(entry.getKey(), cropToOpaqueBounds(raw, 2));
        }
    }

    private void initComponents() {
        gameMenu = new GameMenu(soundtrack, GameWindow::loadImage, this::startNewGame, this::dispose);
        JPanel gameplay = new JPanel(new BorderLayout(14, 14));
        gameplay.setBackground(BG_DARK);
        gameplay.setBorder(new EmptyBorder(14, 16, 14, 16));
        gameplay.add(buildNorthPanel(), BorderLayout.NORTH);
        gameplay.add(buildCenterPanel(), BorderLayout.CENTER);
        gameplay.add(activity, BorderLayout.SOUTH);
        gameplay.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent event) {
                boolean wide = gameplay.getWidth() >= WIDE_LAYOUT_MIN_WIDTH;
                String position = wide ? BorderLayout.EAST : BorderLayout.SOUTH;
                BorderLayout layout = (BorderLayout) gameplay.getLayout();
                if (!position.equals(layout.getConstraints(activity))) {
                    activity.setPreferredSize(wide ? new Dimension(300, 0) : new Dimension(0, 132));
                    gameplay.add(activity, position);
                    gameplay.revalidate();
                    gameplay.repaint();
                }
            }
        });
        screens.add(gameMenu, FRONT_SCREEN);
        screens.add(gameplay, GAME_SCREEN);
        setContentPane(screens);
    }

    private JPanel buildNorthPanel() {
        JPanel north = new JPanel(new BorderLayout(0, 12));
        north.setBackground(BG_PANEL);
        north.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(STROKE), new EmptyBorder(12, 14, 12, 14)));

        JPanel headerRow = new JPanel(new BorderLayout(12, 0));
        headerRow.setOpaque(false);

        dayClockLabel = new JLabel();
        dayClockLabel.setFont(JournalTheme.mono(20));
        dayClockLabel.setForeground(TEXT_LIGHT);

        JPanel rightHeader = new JPanel();
        rightHeader.setOpaque(false);
        rightHeader.setLayout(new BoxLayout(rightHeader, BoxLayout.X_AXIS));

        programLabel = new JLabel();
        programLabel.setOpaque(true);
        programLabel.setBackground(BG_CARD);
        programLabel.setForeground(GOLD);
        programLabel.setFont(JournalTheme.mono(14));
        programLabel.setBorder(new EmptyBorder(7, 10, 7, 10));

        JPanel actionPoints = new JPanel(new BorderLayout(0, 3));
        actionPoints.setOpaque(false);
        apLabel = new JLabel();
        apLabel.setFont(JournalTheme.mono(13));
        apMeter = new JProgressBar();
        apMeter.setBackground(BG_CARD);
        apMeter.setBorderPainted(false);
        apMeter.setPreferredSize(new Dimension(82, 5));
        apLabel.setLabelFor(apMeter);
        actionPoints.add(apLabel, BorderLayout.NORTH);
        actionPoints.add(apMeter, BorderLayout.SOUTH);

        JButton newGameButton = new JButton("New Game");
        styleHudControl(newGameButton);
        newGameButton.addActionListener(e -> confirmNewGame());

        muteButton = new JButton("Mute Music");
        styleHudControl(muteButton);
        muteButton.addActionListener(e -> {
            soundtrack.setMuted(!soundtrack.isMuted());
            refreshMuteLabel();
        });

        JButton exitButton = new JButton("Exit Game");
        styleHudControl(exitButton);
        exitButton.addActionListener(e -> dispose());

        rightHeader.add(programLabel);
        rightHeader.add(Box.createHorizontalStrut(12));
        rightHeader.add(actionPoints);
        rightHeader.add(Box.createHorizontalStrut(16));
        rightHeader.add(muteButton);
        rightHeader.add(Box.createHorizontalStrut(8));
        rightHeader.add(newGameButton);
        rightHeader.add(Box.createHorizontalStrut(8));
        rightHeader.add(exitButton);

        headerRow.add(dayClockLabel, BorderLayout.WEST);
        headerRow.add(rightHeader, BorderLayout.EAST);

        JPanel barsPanel = new JPanel(new GridLayout(1, 5, 10, 0));
        barsPanel.setOpaque(false);

        for (Stat stat : Stat.values()) {
            JPanel statBox = new JPanel(new BorderLayout(0, 7));
            statBox.setBackground(BG_CARD);
            statBox.setBorder(new EmptyBorder(8, 10, 8, 10));
            JPanel statHeading = new JPanel(new BorderLayout(4, 0));
            statHeading.setOpaque(false);

            JLabel label = new JLabel(statDisplayName(stat));
            label.setFont(new Font("SansSerif", Font.BOLD, 13));
            label.setForeground(TEXT_MUTED);
            JLabel value = new JLabel();
            value.setFont(JournalTheme.mono(14));
            value.setForeground(TEXT_LIGHT);

            JProgressBar bar = new JProgressBar(0, 100);
            bar.setBackground(BG_DARK);
            bar.setBorderPainted(false);
            bar.setPreferredSize(new Dimension(100, 6));
            label.setLabelFor(bar);

            statBars.put(stat, bar);
            statValues.put(stat, value);
            statHeading.add(label, BorderLayout.WEST);
            statHeading.add(value, BorderLayout.EAST);
            statBox.add(statHeading, BorderLayout.NORTH);
            statBox.add(bar, BorderLayout.CENTER);
            barsPanel.add(statBox);
        }

        north.add(headerRow, BorderLayout.NORTH);
        north.add(barsPanel, BorderLayout.CENTER);
        return north;
    }

    private static void styleHudControl(AbstractButton button) {
        button.setFont(new Font("SansSerif", Font.BOLD, 13));
        button.setBackground(BG_CARD);
        button.setForeground(TEXT_LIGHT);
        button.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(STROKE), new EmptyBorder(7, 10, 7, 10)));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }

    private void refreshMuteLabel() {
        muteButton.setText(soundtrack.isMuted() ? "Unmute Music" : "Mute Music");
    }

    private JPanel buildCenterPanel() {
        centerCards = new CardLayout();
        centerPanel = new JPanel(centerCards);
        centerPanel.setBackground(BG_DARK);
        bedroomPanel = new BedroomPanel();
        assignmentChecklist = new AssignmentChecklist(loadImage("assets/ui/Checklist.jpg"));
        JPanel checklistRail = new JPanel();
        checklistRail.setOpaque(false);
        checklistRail.setLayout(new BoxLayout(checklistRail, BoxLayout.Y_AXIS));
        checklistRail.add(assignmentChecklist);
        checklistRail.add(Box.createVerticalGlue());

        JPanel roomCard = new JPanel(new BorderLayout(14, 0));
        roomCard.setOpaque(false);
        roomCard.add(checklistRail, BorderLayout.WEST);
        JPanel scene = new JPanel(new BorderLayout(0, 8));
        scene.setOpaque(false);
        JLabel roomHint = new JLabel("Bedroom  ·  Hover or use Tab to explore");
        roomHint.setFont(JournalTheme.mono(13));
        roomHint.setForeground(TEXT_MUTED);
        scene.add(roomHint, BorderLayout.NORTH);
        scene.add(bedroomPanel, BorderLayout.CENTER);
        roomCard.add(scene, BorderLayout.CENTER);

        endingContainer = new JPanel(new BorderLayout());
        endingContainer.setBackground(BG_PANEL);

        centerPanel.add(roomCard, CARD_ROOM);
        centerPanel.add(endingContainer, CARD_ENDING);
        return centerPanel;
    }

    private void confirmNewGame() {
        if (game != null && !game.isOver()) {
            int choice = GameDialog.choose(this, "New Game",
                    "Restart the five-day modular learning period from Day 1?", null, "Restart", "Keep Playing");
            if (choice != 0) {
                return;
            }
        }
        chooseNewProgram();
    }

    private void chooseNewProgram() {
        stopAfk();
        playing = false;
        screenCards.show(screens, FRONT_SCREEN);
        gameMenu.showPicker();
        soundtrack.play("morning", true);
    }

    private void startNewGame(StudentProgram program) {
        stopAfk();
        game = new Game(program);
        completedAssignmentIds.clear();
        buildTaskMenus();
        assignmentChecklist.setAssignments(subjectAssignments);
        activity.clear();
        activity.append("Day 1 · 08:00", "Complete all 10 assignments and finish Day 5 with every stat at 50 or higher.");
        activity.append(program.name() + " · " + program.ability(), program.description());
        refreshMuteLabel();
        bedroomPanel.moveTo("Center", false);
        centerCards.show(centerPanel, CARD_ROOM);
        playing = true;
        screenCards.show(screens, GAME_SCREEN);
        refreshUI();
        resetAfkTimer();
        fadeIntoBedroom();
    }

    private void fadeIntoBedroom() {
        long started = System.nanoTime();
        int duration = 700;
        JPanel curtain = new JPanel() {
            @Override
            protected void paintComponent(Graphics graphics) {
                double progress = Math.min(1.0, (System.nanoTime() - started) / (duration * 1_000_000.0));
                graphics.setColor(new Color(0, 0, 0, (int) (255 * (1 - progress))));
                graphics.fillRect(0, 0, getWidth(), getHeight());
            }
        };
        curtain.setOpaque(false);
        curtain.addMouseListener(new MouseAdapter() {});
        curtain.setFocusable(true);
        curtain.setFocusTraversalKeysEnabled(false);
        setGlassPane(curtain);
        curtain.setVisible(true);
        curtain.requestFocusInWindow();
        new Timer(20, event -> {
            if ((System.nanoTime() - started) / 1_000_000 < duration && isDisplayable()) {
                curtain.repaint();
                return;
            }
            ((Timer) event.getSource()).stop();
            curtain.setVisible(false);
            if (!isShowing()) return;
            GameDialog.choose(this, "Day 1 · Modular learning",
                    """
                    Finish all 10 assignments by the end of Day 5.
                    Keep all five stats at 50+ for SIGNAL: CONNECTED.

                    Most actions cost time and AP. Rest at the bed to recover AP.
                    Use the checklist to see what's left.
                    """.strip(), null, "Start Day 1");
        }).start();
    }

    private void buildTaskMenus() {
        taskMenus.clear();
        taskIcons.clear();
        subjectAssignments.clear();
        subjectIconKeys.clear();

        // Pass modal Swing handlers as CodeTask.Asker and CodeTask.TextAsker so CodeTask stays free of Swing code.
        CodeTask.Asker dialogAsker = this::askCodeQuestion;
        CodeTask.TextAsker typedAsker = this::askTypedCode;

        taskMenus.put("Bed", List.of(
                new SleepTask("Nap / Sleep")
        ));

        Task drinkWater = PhysiologicalTask.drinkWater();
        Task icedCoffee = PhysiologicalTask.drinkCoffee();
        Task mugCoffee = PhysiologicalTask.drinkHotCoffee();
        Task cola = PhysiologicalTask.drinkCola();
        Task leftovers = PhysiologicalTask.eatLeftovers();

        registerTaskIcon(icedCoffee, "coffee");
        registerTaskIcon(mugCoffee, "mug");
        registerTaskIcon(cola, "coke");

        taskMenus.put("Mini-Fridge", List.of(
                drinkWater,
                icedCoffee,
                mugCoffee,
                cola,
                leftovers
        ));

        taskMenus.put("Phone", List.of(
                PhysiologicalTask.orderFoodOnline(),
                SocialTask.chatWithFriends(),
                SocialTask.doomscrollReels()
        ));

        taskMenus.put("Door", List.of(
                PhysiologicalTask.stepOutside()
        ));

        // 4 subjects with 10 total assignments distributed 3, 3, 2, 2
        List<CodeTask> cs101 = List.of(
                new CodeTask("cs101-a1", "Assignment 1: Variables & Print (2h)", 2, dialogAsker, typedAsker),
                new CodeTask("cs101-a2", "Assignment 2: Simple Math & Strings (2h)", 2, dialogAsker, typedAsker),
                new CodeTask("cs101-a3", "Assignment 3: Input & Basics Review (2h)", 2, dialogAsker, typedAsker)
        );
        List<CodeTask> cs102 = List.of(
                new CodeTask("cs102-a1", "Assignment 1: If / Else Decisions (2h)", 2, dialogAsker, typedAsker),
                new CodeTask("cs102-a2", "Assignment 2: For Loops Practice (2h)", 2, dialogAsker, typedAsker),
                new CodeTask("cs102-a3", "Assignment 3: While Loops & Counters (2h)", 2, dialogAsker, typedAsker)
        );
        List<CodeTask> cs103 = List.of(
                new CodeTask("cs103-a1", "Assignment 1: Arrays & Loops (2h)", 2, dialogAsker, typedAsker),
                new CodeTask("cs103-a2", "Assignment 2: Methods & Strings (2h)", 2, dialogAsker, typedAsker)
        );
        List<CodeTask> cs104 = List.of(
                new CodeTask("cs104-a1", "Assignment 1: Classes & Objects (2h)", 2, dialogAsker, typedAsker),
                new CodeTask("cs104-a2", "Assignment 2: Constructors & Inheritance (2h)", 2, dialogAsker, typedAsker)
        );

        subjectAssignments.put("CS-101: Java Basics", cs101);
        subjectAssignments.put("CS-102: Control Flow & Loops", cs102);
        subjectAssignments.put("CS-103: Methods & Arrays", cs103);
        subjectAssignments.put("CS-104: Intro to OOP", cs104);

        subjectIconKeys.put("CS-101: Java Basics", "laptop");
        subjectIconKeys.put("CS-102: Control Flow & Loops", "notebook-english");
        subjectIconKeys.put("CS-103: Methods & Arrays", "notebook-math");
        subjectIconKeys.put("CS-104: Intro to OOP", "notebook-science");

        List<Task> allAssignments = new ArrayList<>();
        allAssignments.addAll(cs101);
        allAssignments.addAll(cs102);
        allAssignments.addAll(cs103);
        allAssignments.addAll(cs104);
        taskMenus.put("Desk & Laptop", allAssignments);
    }

    private void registerTaskIcon(Task task, String itemKey) {
        BufferedImage sprite = itemSprites.get(itemKey);
        if (sprite == null) {
            return;
        }
        ImageIcon icon = createMenuIcon(sprite, 22);
        if (icon != null) {
            taskIcons.put(task.getName(), icon);
        }
    }

    private static ImageIcon createMenuIcon(BufferedImage sprite, int size) {
        if (sprite == null || sprite.getWidth() <= 0 || sprite.getHeight() <= 0) {
            return null;
        }
        BufferedImage canvas = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = canvas.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        double scale = Math.min((double) size / sprite.getWidth(), (double) size / sprite.getHeight());
        int drawW = Math.max(1, (int) Math.round(sprite.getWidth() * scale));
        int drawH = Math.max(1, (int) Math.round(sprite.getHeight() * scale));
        int x = (size - drawW) / 2;
        int y = (size - drawH) / 2;
        g2.drawImage(sprite, x, y, drawW, drawH, null);
        g2.dispose();
        return new ImageIcon(canvas);
    }

    private void showObjectMenu(String objectKey, JButton sourceButton) {
        if (game.isOver()) {
            return;
        }
        bedroomPanel.moveTo(objectKey, true, () -> openObjectMenu(objectKey, sourceButton));
    }

    private void openObjectMenu(String objectKey, JButton sourceButton) {
        if (!sourceButton.isShowing() || game.isOver()) {
            return;
        }
        List<Task> tasks = taskMenus.get(objectKey);
        if (tasks == null || tasks.isEmpty()) {
            return;
        }

        final boolean[] taskPicked = {false};
        JPopupMenu popup = new JPopupMenu();
        stylePopup(popup);
        JPanel menuHeading = new JPanel(new BorderLayout());
        menuHeading.setAlignmentX(JPanel.LEFT_ALIGNMENT);
        menuHeading.setOpaque(false);
        menuHeading.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, STROKE));
        JLabel menuTitle = new JLabel(objectKey, SwingConstants.CENTER);
        menuTitle.setFont(JournalTheme.display(24));
        menuTitle.setForeground(GOLD);
        menuTitle.setBorder(new EmptyBorder(6, 10, 8, 10));
        menuHeading.add(menuTitle, BorderLayout.CENTER);
        popup.add(menuHeading);
        if ("Desk & Laptop".equals(objectKey)) {
            for (Map.Entry<String, List<CodeTask>> subjectEntry : subjectAssignments.entrySet()) {
                String subjectName = subjectEntry.getKey();
                List<CodeTask> assignments = subjectEntry.getValue();
                int doneCount = 0;
                for (CodeTask assignment : assignments) {
                    if (completedAssignmentIds.contains(assignment.getAssignmentId())) {
                        doneCount++;
                    }
                }

                JMenu subjectMenu = new JMenu(subjectName + " (" + doneCount + "/" + assignments.size() + ")");
                styleActionMenuItem(subjectMenu);
                stylePopup(subjectMenu.getPopupMenu());
                BufferedImage subjectSprite = itemSprites.get(subjectIconKeys.get(subjectName));
                ImageIcon subjectIcon = createMenuIcon(subjectSprite, 22);
                if (subjectIcon != null) {
                    subjectMenu.setIcon(subjectIcon);
                }

                for (CodeTask assignment : assignments) {
                    boolean done = completedAssignmentIds.contains(assignment.getAssignmentId());
                    JMenuItem item = done ? new JMenuItem(assignment.getName() + " [Completed]")
                            : createActionMenuItem(assignment);
                    if (done) {
                        styleActionMenuItem(item);
                        item.setEnabled(false);
                    } else {
                        item.addActionListener(e -> {
                            taskPicked[0] = true;
                            executeTask(assignment, objectKey);
                        });
                    }
                    subjectMenu.add(item);
                }
                addPreviewNote(subjectMenu.getPopupMenu(), "Motivation and Sanity depend on answers.");
                if (assignments.stream().anyMatch(this::previewMayVary)) {
                    addPreviewNote(subjectMenu.getPopupMenu(), "* Your program ability may change the effects.");
                }
                popup.add(subjectMenu);
            }
        } else {
            for (Task task : tasks) {
                JMenuItem item = createActionMenuItem(task);
                ImageIcon icon = taskIcons.get(task.getName());
                if (icon != null) {
                    item.setIcon(icon);
                }
                item.addActionListener(e -> {
                    taskPicked[0] = true;
                    executeTask(task, objectKey);
                });
                popup.add(item);
            }
            if (tasks.stream().anyMatch(this::previewMayVary)) {
                addPreviewNote(popup, "* Your program ability may change the effects.");
            }
        }
        popup.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
            }

            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
                if (!taskPicked[0]) {
                    bedroomPanel.scheduleReturnToCenter(250);
                }
            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent e) {
                if (!taskPicked[0]) {
                    bedroomPanel.scheduleReturnToCenter(250);
                }
            }
        });
        Dimension menuSize = popup.getPreferredSize();
        int preferredX = bedroomPanel.destinationIsOnLeft(objectKey)
                ? sourceButton.getX() + sourceButton.getWidth() + 6
                : sourceButton.getX() - menuSize.width - 6;
        int menuX = Math.max(0, Math.min(preferredX, bedroomPanel.getWidth() - menuSize.width));
        int preferredY = sourceButton.getY() + sourceButton.getHeight() / 2;
        int menuY = Math.max(0, Math.min(preferredY, bedroomPanel.getHeight() - menuSize.height));
        popup.show(sourceButton, menuX - sourceButton.getX(), menuY - sourceButton.getY());
    }

    private static void stylePopup(JPopupMenu popup) {
        popup.setBackground(BG_PANEL);
        popup.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(STROKE), new EmptyBorder(5, 6, 5, 6)));
    }

    private static void addPreviewNote(JPopupMenu popup, String text) {
        JLabel note = new JLabel(text);
        note.setAlignmentX(JLabel.LEFT_ALIGNMENT);
        note.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        note.setForeground(TEXT_MUTED);
        note.setBorder(new EmptyBorder(5, 9, 5, 9));
        popup.add(note);
    }

    private static void styleActionMenuItem(JMenuItem item) {
        if (item instanceof JMenu) {
            item.setUI(new BasicMenuUI() {
                @Override protected void installDefaults() {
                    super.installDefaults();
                    selectionBackground = BG_CARD;
                    selectionForeground = TEXT_LIGHT;
                }
            });
        } else {
            item.setUI(new BasicMenuItemUI() {
                @Override protected void installDefaults() {
                    super.installDefaults();
                    selectionBackground = BG_CARD;
                    selectionForeground = TEXT_LIGHT;
                    disabledForeground = TEXT_MUTED;
                }
            });
        }
        item.setAlignmentX(JMenuItem.LEFT_ALIGNMENT);
        item.setFont(new Font("SansSerif", Font.PLAIN, 14));
        item.setBackground(BG_PANEL);
        item.setForeground(TEXT_LIGHT);
        item.setBorder(new EmptyBorder(7, 10, 7, 10));
    }

    private boolean previewMayVary(Task task) {
        StudentProgram program = game.getPlayer().getProgram();
        return program == StudentProgram.BSEMC || program == StudentProgram.BLIS
                || (task instanceof CodeTask && (program == StudentProgram.BSIT || program == StudentProgram.BSCS));
    }

    private JMenuItem createActionMenuItem(Task task) {
        String name = task.getName().replaceFirst("\\s*\\(\\d+h\\)$", "");
        OptionalInt servings = game.servingsRemaining(task);
        if (servings.orElse(-1) == 0) {
            JMenuItem item = new JMenuItem(name + " — Out of stock");
            styleActionMenuItem(item);
            item.setEnabled(false);
            return item;
        }
        Game.ActionPreview preview = game.previewAction(task);
        String title = task.isSleep() ? (preview.overnight() ? "Sleep Overnight" : "Take a Nap") : name;
        String cost = preview.hours() + "h · " + task.actionPointCost() + " AP";
        if (preview.immediateBurnout()) {
            cost = "Burnout ends the game";
        } else if (preview.overnight()) {
            cost = preview.nextMorning() ? "Next day 08:00 · 0 AP · Refills AP" : "Ends Day 5 · 0 AP";
        } else if (task.actionPointRestore(game.getHour()) > 0) {
            cost += " · Up to +" + task.actionPointRestore(game.getHour()) + " AP";
        }
        if (servings.isPresent()) {
            cost += " · " + servings.getAsInt() + " left";
        }

        List<String> plainEffects = new ArrayList<>();
        List<String> coloredEffects = new ArrayList<>();
        for (Stat stat : Stat.values()) {
            int change = preview.statChanges().getOrDefault(stat, 0);
            if (change == 0) {
                continue;
            }
            String signedChange = (change > 0 ? "+" : "−") + Math.abs(change);
            String effect = signedChange + " " + statDisplayName(stat);
            plainEffects.add(effect);
            String shortName = stat == Stat.HUNGER ? "Fed" : statDisplayName(stat);
            coloredEffects.add("<font style='font-size: 13pt' color='" + (change > 0 ? "#8DE2BC" : "#FFAAA3") + "'>"
                    + escapeHtml(shortName) + "&nbsp;<b>" + signedChange + "</b></font>");
        }
        if (coloredEffects.isEmpty()) {
            coloredEffects.add("No fixed stat changes");
            plainEffects.add("No fixed stat changes");
        }
        if (task instanceof CodeTask) {
            plainEffects.add("Motivation and Sanity depend on answers");
        }
        boolean mayVary = previewMayVary(task);
        if (mayVary) {
            plainEffects.add("Your program ability may change the effects");
        }

        JMenuItem item = new JMenuItem("<html><table width='382' cellspacing='0' cellpadding='0'>"
                + "<tr><td><b>" + escapeHtml(title) + (mayVary ? " *" : "") + "</b></td>"
                + "<td align='right'><font color='#EBC396'>" + escapeHtml(cost) + "</font></td></tr>"
                + "<tr><td colspan='2'>" + String.join("&nbsp; ", coloredEffects) + "</td></tr>"
                + "</table></html>");
        styleActionMenuItem(item);
        item.setActionCommand(task.getName());
        item.getAccessibleContext().setAccessibleName(title + ". " + cost + ". " + String.join(", ", plainEffects));
        return item;
    }

    private void executeTask(Task task, String areaKey) {
        if (game.isOver()) {
            return;
        }

        bedroomPanel.moveTo(areaKey, !(task instanceof CodeTask));
        String stamp = String.format("Day %d · %02d:00", game.getDay(), game.getHour());
        int workBefore = game.getPlayer().getWorkDone();
        try {
            String outcome = game.run(task);
            if (task instanceof CodeTask codeTask && game.getPlayer().getWorkDone() > workBefore) {
                completedAssignmentIds.add(codeTask.getAssignmentId());
            }
            activity.append(stamp, outcome);
            game.getPlayer().takeProgramNotices().forEach(this::appendLog);
            refreshUI();

            // Engine flags a bathroom event after non-terminal tasks; resolve it before the next action.
            if (!game.isOver() && game.bathroomUrge()) {
                promptBathroomChoice();
                refreshUI();
            }

            if (game.isOver()) {
                showEndingScreen();
            } else {
                bedroomPanel.scheduleReturnToCenter(1100);
            }
        } catch (TaskBlockedException blocked) {
            activity.append(stamp + " · Blocked", blocked.getMessage());
            GameDialog.choose(this, "Action Blocked", blocked.getMessage(), null, "OK");
            bedroomPanel.scheduleReturnToCenter(600);
        } catch (IllegalStateException ex) {
            activity.append(stamp + " · Notice", ex.getMessage());
            GameDialog.choose(this, "Notice", ex.getMessage(), null, "OK");
            bedroomPanel.scheduleReturnToCenter(600);
        }
    }

    private void promptBathroomChoice() {
        Player player = game.getPlayer();
        StudentProgram program = player.getProgram();
        int motivationBefore = player.get(Stat.MOTIVATION);
        int sanityBefore = player.get(Stat.SANITY);
        int motivationCost = Math.max(-motivationBefore,
                program.deterministicChange(Stat.MOTIVATION, Game.BATHROOM_HOLD_MOTIVATION));
        int sanityCost = Math.max(-sanityBefore,
                program.deterministicChange(Stat.SANITY, Game.BATHROOM_HOLD_SANITY));
        String stamp = String.format("Day %d · %02d:00 · Bathroom", game.getDay(), game.getHour());
        GameDialog dialog = new GameDialog(this, "Bathroom Break");
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        JPanel body = new JPanel(new BorderLayout(0, 10));
        body.setOpaque(false);
        body.add(new JLabel(bathroomNotificationIcon, SwingConstants.CENTER), BorderLayout.NORTH);

        JButton go = bathroomOption("Go to Bathroom", Game.BATHROOM_BREAK_HOURS, "No stat changes", false);
        String holdEffects = ("Motivation " + motivationCost + " · Sanity " + sanityCost).replace('-', '−');
        JButton hold = bathroomOption("Hold It In", 0, holdEffects, true);
        JPanel choices = new JPanel(new GridLayout(1, 2, 10, 0));
        choices.setOpaque(false);
        choices.add(go);
        choices.add(hold);
        body.add(choices, BorderLayout.CENTER);
        if (program == StudentProgram.BLIS) {
            JLabel note = new JLabel("Damage Control may reduce the penalty for holding it in.", SwingConstants.CENTER);
            note.setForeground(TEXT_MUTED);
            note.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
            body.add(note, BorderLayout.SOUTH);
        }

        boolean[] choseHold = {false};
        go.addActionListener(event -> dialog.dispose());
        hold.addActionListener(event -> {
            choseHold[0] = true;
            dialog.dispose();
        });
        dialog.setBody(body);
        dialog.getRootPane().setDefaultButton(go);
        dialog.pack();
        dialog.setLocationRelativeTo(this);
        go.requestFocusInWindow();
        dialog.setVisible(true);

        boolean goesToBathroom = !choseHold[0];
        game.bathroom(goesToBathroom);
        if (goesToBathroom) {
            activity.append(stamp, "Took a bathroom break (" + Game.BATHROOM_BREAK_HOURS + "h, 0 AP).");
        } else {
            activity.append(stamp, "Held it in (" + (player.get(Stat.MOTIVATION) - motivationBefore)
                    + " Motivation, " + (player.get(Stat.SANITY) - sanityBefore) + " Sanity).");
        }
        player.takeProgramNotices().forEach(this::appendLog);
    }

    private static JButton bathroomOption(String title, int hours, String effects, boolean penalty) {
        String cost = hours + "h · 0 AP";
        String effectColor = penalty ? "#FFAAA3" : "#B6C7CA";
        JButton button = GameDialog.button("<html><div style='width: 200px; text-align: center'>"
                + "<b>" + title + "</b><br><font color='#EBC396'>" + cost + "</font><br>"
                + "<font color='" + effectColor + "'>" + effects + "</font></div></html>", false);
        button.setActionCommand(title);
        button.getAccessibleContext().setAccessibleName(title + ". " + cost + ". " + effects);
        return button;
    }

    private int askCodeQuestion(String question, String[] options) {
        final int[] selectedIndex = {-1};

        GameDialog dialog = new GameDialog(this, "Java Coding Puzzle");
        dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);

        JPanel content = new JPanel(new BorderLayout(10, 10));
        content.setBackground(BG_PANEL);

        JTextArea questionArea = new JTextArea(question);
        questionArea.setEditable(false);
        questionArea.setLineWrap(true);
        questionArea.setWrapStyleWord(true);
        questionArea.setFont(JournalTheme.mono(14));
        questionArea.setBackground(BG_DARK);
        questionArea.setForeground(TEXT_LIGHT);
        questionArea.setBorder(new EmptyBorder(10, 10, 10, 10));

        JScrollPane questionScroll = new JScrollPane(questionArea);
        questionScroll.setPreferredSize(new Dimension(500, 140));
        styleDialogScroll(questionScroll);

        JPanel optionsPanel = new JPanel();
        optionsPanel.setLayout(new BoxLayout(optionsPanel, BoxLayout.Y_AXIS));
        optionsPanel.setBackground(BG_PANEL);
        optionsPanel.setBorder(new EmptyBorder(6, 4, 6, 4));

        ButtonGroup group = new ButtonGroup();
        JButton submitBtn = GameDialog.button("Submit Answer", true);
        submitBtn.setEnabled(false);

        for (int i = 0; i < options.length; i++) {
            final int optionIdx = i;
            JRadioButton radio = new JRadioButton((i + 1) + ". " + options[i]);
            radio.setOpaque(false);
            radio.setForeground(TEXT_LIGHT);
            radio.setFont(new Font("SansSerif", Font.PLAIN, 13));
            radio.addActionListener(e -> {
                selectedIndex[0] = optionIdx;
                submitBtn.setEnabled(true);
            });
            group.add(radio);
            optionsPanel.add(radio);
            optionsPanel.add(Box.createVerticalStrut(6));
        }

        JPanel buttonBar = new JPanel();
        buttonBar.setOpaque(false);
        buttonBar.setLayout(new BoxLayout(buttonBar, BoxLayout.X_AXIS));

        JButton cancelBtn = GameDialog.button("Cancel Attempt", false);

        submitBtn.addActionListener(e -> dialog.dispose());
        cancelBtn.addActionListener(e -> {
            selectedIndex[0] = -1;
            dialog.dispose();
        });

        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                selectedIndex[0] = -1;
                dialog.dispose();
            }
        });

        buttonBar.add(Box.createHorizontalGlue());
        buttonBar.add(cancelBtn);
        buttonBar.add(Box.createHorizontalStrut(10));
        buttonBar.add(submitBtn);

        content.add(questionScroll, BorderLayout.NORTH);
        content.add(optionsPanel, BorderLayout.CENTER);
        content.add(buttonBar, BorderLayout.SOUTH);

        dialog.setBody(content);
        dialog.getRootPane().setDefaultButton(submitBtn);
        dialog.pack();
        dialog.setMinimumSize(new Dimension(540, 340));
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);

        return selectedIndex[0];
    }

    private String askTypedCode(String prompt, String starterCode) {
        final String[] typedResult = {null};
        final String initialCode = starterCode == null ? "" : starterCode;

        GameDialog dialog = new GameDialog(this, "Mini Java IDE — Practical Coding");
        dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);

        JPanel content = new JPanel(new BorderLayout(10, 10));
        content.setBackground(BG_PANEL);

        JTextArea promptArea = new JTextArea(prompt);
        promptArea.setEditable(false);
        promptArea.setLineWrap(true);
        promptArea.setWrapStyleWord(true);
        promptArea.setFont(JournalTheme.mono(14));
        promptArea.setBackground(BG_DARK);
        promptArea.setForeground(TEXT_LIGHT);
        promptArea.setBorder(new EmptyBorder(10, 10, 10, 10));

        JScrollPane promptScroll = new JScrollPane(promptArea);
        promptScroll.setPreferredSize(new Dimension(660, 125));
        styleDialogScroll(promptScroll);

        // --- Top IDE pane: Solution.java editor ---
        JPanel editorPanel = new JPanel(new BorderLayout(0, 6));
        editorPanel.setBackground(BG_PANEL);

        JPanel editorToolbar = new JPanel(new BorderLayout());
        editorToolbar.setOpaque(false);

        JLabel fileLabel = new JLabel("Solution.java");
        fileLabel.setFont(JournalTheme.mono(13));
        fileLabel.setForeground(TEXT_MUTED);

        JPanel editorActions = new JPanel();
        editorActions.setOpaque(false);
        editorActions.setLayout(new BoxLayout(editorActions, BoxLayout.X_AXIS));

        JButton resetBtn = GameDialog.button("Reset Code", false);
        JButton runBtn = GameDialog.button("Run Code", false);

        editorActions.add(resetBtn);
        editorActions.add(Box.createHorizontalStrut(8));
        editorActions.add(runBtn);

        editorToolbar.add(fileLabel, BorderLayout.WEST);
        editorToolbar.add(editorActions, BorderLayout.EAST);

        JTextArea codeEditor = new JTextArea(initialCode);
        codeEditor.setTabSize(4);
        codeEditor.setFont(JournalTheme.mono(14));
        codeEditor.setBackground(BG_DARK);
        codeEditor.setForeground(TEXT_LIGHT);
        codeEditor.setCaretColor(TEXT_LIGHT);
        codeEditor.setBorder(new EmptyBorder(10, 10, 10, 10));

        JScrollPane editorScroll = new JScrollPane(codeEditor);
        editorScroll.setPreferredSize(new Dimension(660, 195));
        styleDialogScroll(editorScroll);

        editorPanel.add(editorToolbar, BorderLayout.NORTH);
        editorPanel.add(editorScroll, BorderLayout.CENTER);

        // --- Bottom IDE pane: Mini Terminal ---
        JPanel terminalPanel = new JPanel(new BorderLayout(0, 6));
        terminalPanel.setBackground(BG_PANEL);

        JPanel terminalHeader = new JPanel(new BorderLayout());
        terminalHeader.setOpaque(false);

        JLabel terminalLabel = new JLabel("Mini Terminal");
        terminalLabel.setFont(JournalTheme.mono(13));
        terminalLabel.setForeground(TEXT_MUTED);

        JButton clearTermBtn = GameDialog.button("Clear", false);

        terminalHeader.add(terminalLabel, BorderLayout.WEST);
        terminalHeader.add(clearTermBtn, BorderLayout.EAST);

        JTextArea terminalArea = new JTextArea("Click 'Run Code' to test your Java code before submitting.");
        terminalArea.setEditable(false);
        terminalArea.setLineWrap(true);
        terminalArea.setWrapStyleWord(true);
        terminalArea.setFont(JournalTheme.mono(13));
        terminalArea.setBackground(BG_DARK);
        terminalArea.setForeground(TEXT_MUTED);
        terminalArea.setBorder(new EmptyBorder(8, 10, 8, 10));

        JScrollPane terminalScroll = new JScrollPane(terminalArea);
        terminalScroll.setPreferredSize(new Dimension(660, 120));
        styleDialogScroll(terminalScroll);

        terminalPanel.add(terminalHeader, BorderLayout.NORTH);
        terminalPanel.add(terminalScroll, BorderLayout.CENTER);

        JSplitPane ideSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, editorPanel, terminalPanel);
        BasicSplitPaneUI splitStyle = new BasicSplitPaneUI();
        ideSplit.setUI(splitStyle);
        splitStyle.getDivider().setBackground(BG_CARD);
        splitStyle.getDivider().setBorder(BorderFactory.createMatteBorder(1, 0, 1, 0, STROKE));
        ideSplit.setDividerSize(7);
        ideSplit.setResizeWeight(0.62);
        ideSplit.setBorder(null);
        ideSplit.setBackground(BG_PANEL);

        // --- Bottom dialog bar ---
        JPanel buttonBar = new JPanel();
        buttonBar.setOpaque(false);
        buttonBar.setLayout(new BoxLayout(buttonBar, BoxLayout.X_AXIS));

        JButton cancelBtn = GameDialog.button("Cancel Attempt", false);
        JButton submitBtn = GameDialog.button("Submit Code", true);

        resetBtn.addActionListener(e -> {
            codeEditor.setText(initialCode);
            codeEditor.requestFocusInWindow();
        });

        clearTermBtn.addActionListener(e -> {
            terminalArea.setForeground(TEXT_MUTED);
            terminalArea.setText("");
        });

        runBtn.addActionListener(e -> {
            String source = codeEditor.getText();
            runBtn.setEnabled(false);
            submitBtn.setEnabled(false);
            terminalArea.setForeground(TEXT_MUTED);
            terminalArea.setText("Compiling and running Solution.java...\n");

            new SwingWorker<JavaCodeRunner.RunResult, Void>() {
                @Override
                protected JavaCodeRunner.RunResult doInBackground() {
                    return JavaCodeRunner.run(source);
                }

                @Override
                protected void done() {
                    try {
                        JavaCodeRunner.RunResult result = get();
                        if (!result.isCompiled()) {
                            terminalArea.setForeground(DANGER_RED);
                            terminalArea.setText("[Compile Error]\n" + result.getErrorOutput());
                        } else if (result.isTimedOut()) {
                            terminalArea.setForeground(WARN_AMBER);
                            String out = result.getStdout().isEmpty() ? "" : "\nPartial output:\n" + result.getStdout();
                            terminalArea.setText("[Timed Out]\n" + result.getErrorOutput() + out);
                        } else if (!result.isSuccess()) {
                            terminalArea.setForeground(DANGER_RED);
                            String out = result.getStdout().isEmpty() ? "" : "\nOutput before error:\n" + result.getStdout();
                            terminalArea.setText("[Runtime Error]\n" + result.getErrorOutput() + out);
                        } else {
                            terminalArea.setForeground(HEALTHY_GREEN);
                            String out = result.getStdout().isBlank() ? "(program finished with no output)" : result.getStdout();
                            terminalArea.setText("[Program Output]\n" + out);
                        }
                    } catch (Exception ex) {
                        terminalArea.setForeground(DANGER_RED);
                        terminalArea.setText("[Runner Error]\n" + ex.getMessage());
                    } finally {
                        terminalArea.setCaretPosition(0);
                        runBtn.setEnabled(true);
                        submitBtn.setEnabled(true);
                    }
                }
            }.execute();
        });

        submitBtn.addActionListener(e -> {
            if (codeEditor.getText().isBlank()) {
                codeEditor.requestFocusInWindow();
                return;
            }
            typedResult[0] = codeEditor.getText();
            dialog.dispose();
        });

        cancelBtn.addActionListener(e -> {
            typedResult[0] = null;
            dialog.dispose();
        });

        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                typedResult[0] = null;
                dialog.dispose();
            }
        });

        buttonBar.add(Box.createHorizontalGlue());
        buttonBar.add(cancelBtn);
        buttonBar.add(Box.createHorizontalStrut(10));
        buttonBar.add(submitBtn);

        content.add(promptScroll, BorderLayout.NORTH);
        content.add(ideSplit, BorderLayout.CENTER);
        content.add(buttonBar, BorderLayout.SOUTH);

        dialog.addResizeGrip(buttonBar);
        dialog.setBody(content);
        dialog.pack();
        dialog.setMinimumSize(new Dimension(720, 560));
        dialog.setLocationRelativeTo(this);
        codeEditor.requestFocusInWindow();
        dialog.setVisible(true);

        return typedResult[0];
    }

    private static void styleDialogScroll(JScrollPane scroll) {
        scroll.setBorder(BorderFactory.createLineBorder(STROKE));
        JournalTheme.styleScrollbar(scroll.getVerticalScrollBar());
        JournalTheme.styleScrollbar(scroll.getHorizontalScrollBar());
    }

    private void refreshUI() {
        Player player = game.getPlayer();
        String hourText = game.isOver() && game.getHour() == 24
                ? "24:00 (Day 5 Ended)"
                : String.format("%02d:00 (%s)", game.getHour(), game.period());
        dayClockLabel.setText("Day " + game.getDay() + " / 5  ·  " + hourText);
        programLabel.setText(game.getPlayer().getProgram().name());
        programLabel.setToolTipText(game.getPlayer().getProgram().description());

        int ap = game.getActionPoints();
        int maxAp = game.getMaxActionPoints();
        apLabel.setText(ap + " / " + maxAp + " AP");
        Color apColor = ap >= 4 ? HEALTHY_GREEN : ap >= 1 ? WARN_AMBER : DANGER_RED;
        apLabel.setForeground(apColor);
        apMeter.setMaximum(maxAp);
        apMeter.setValue(ap);
        apMeter.setForeground(apColor);
        assignmentChecklist.refresh(player);

        for (Stat stat : Stat.values()) {
            int val = player.get(stat);
            JProgressBar bar = statBars.get(stat);
            bar.setValue(val);
            statValues.get(stat).setText(val + "%");
            if (val >= 50) {
                bar.setForeground(HEALTHY_GREEN);
            } else if (val >= 25) {
                bar.setForeground(WARN_AMBER);
            } else {
                bar.setForeground(DANGER_RED);
            }
        }

        String mood = resolveMood(player);
        moodLabel.setText("Mood: " + capitalize(mood));
        bedroomPanel.updateState(resolveCharacterSprite(player.getProgram(), mood), mood, game.period());
        refreshRoomMusic();
    }

    private void refreshRoomMusic() {
        if (playing && isShowing() && !game.isOver()) {
            soundtrack.play(game.period().toLowerCase(Locale.ROOT), true);
        }
    }

    private void showEndingScreen() {
        stopAfk();
        Ending ending = game.ending();
        Player player = game.getPlayer();

        if (isShowing()) {
            String endingTrack = switch (ending) {
                case GOOD -> "signal-connected";
                case NEUTRAL -> "another-day";
                case BAD -> "burned-out";
            };
            soundtrack.play(endingTrack, false);
        }

        activity.append(ending.getTitle(), ending.getClosingText());

        endingContainer.removeAll();
        endingContainer.setBorder(new EmptyBorder(18, 22, 18, 22));

        JPanel card = new JPanel(new BorderLayout(16, 12));
        card.setBackground(BG_CARD);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(85, 98, 130), 2),
                new EmptyBorder(18, 22, 18, 22)
        ));

        JLabel title = new JLabel(ending.getTitle(), SwingConstants.CENTER);
        title.setFont(new Font("SansSerif", Font.BOLD, 28));
        title.setForeground(switch (ending) {
            case GOOD -> HEALTHY_GREEN;
            case NEUTRAL -> WARN_AMBER;
            case BAD -> DANGER_RED;
        });

        String path = switch (ending) {
            case GOOD -> "assets/endings/connected.png";
            case NEUTRAL -> "assets/endings/Another Day.png";
            case BAD -> "assets/endings/burned-out.png";
        };
        ScaledImagePanel artPanel = new ScaledImagePanel(
                loadImage(path),
                ending.getTitle() + " illustration unavailable (" + path + ")"
        );
        artPanel.setBackground(BG_DARK);
        artPanel.setPreferredSize(new Dimension(480, 290));
        card.add(artPanel, BorderLayout.CENTER);

        JPanel bottomPanel = new JPanel(new BorderLayout(0, 10));
        bottomPanel.setOpaque(false);

        String reasonNote = switch (ending) {
            case GOOD -> "All 5 stats finished at 50 or above and all 10 assignments were completed.";
            case NEUTRAL -> "Completed " + player.getWorkDone() + "/10 assignments, but at least one stat fell below 50.";
            case BAD -> player.isBurnedOut()
                    ? "Sanity dropped to 0 before Day 5 ended."
                    : "Finished only " + player.getWorkDone() + " of 10 required assignments.";
        };

        JLabel summary = new JLabel(
                "<html><div style='text-align:center;'>"
                        + escapeHtml(ending.getClosingText()) + "<br/>"
                        + "<span style='color:#B0B9CA;'>" + escapeHtml(reasonNote)
                        + " | Assignments: " + player.getWorkDone()
                        + " | Hunger: " + player.get(Stat.HUNGER)
                        + ", Hydration: " + player.get(Stat.HYDRATION)
                        + ", Energy: " + player.get(Stat.ENERGY)
                        + ", Motivation: " + player.get(Stat.MOTIVATION)
                        + ", Sanity: " + player.get(Stat.SANITY)
                        + "</span></div></html>",
                SwingConstants.CENTER
        );
        summary.setFont(new Font("SansSerif", Font.PLAIN, 13));
        summary.setForeground(TEXT_LIGHT);

        JButton playAgainBtn = new JButton("Play Again");
        styleHudControl(playAgainBtn);
        playAgainBtn.setBackground(GOLD);
        playAgainBtn.setForeground(INK);
        playAgainBtn.addActionListener(e -> chooseNewProgram());

        JPanel btnRow = new JPanel();
        btnRow.setOpaque(false);
        btnRow.add(playAgainBtn);

        bottomPanel.add(summary, BorderLayout.CENTER);
        bottomPanel.add(btnRow, BorderLayout.SOUTH);

        card.add(title, BorderLayout.NORTH);
        card.add(bottomPanel, BorderLayout.SOUTH);

        endingContainer.add(card, BorderLayout.CENTER);
        endingContainer.revalidate();
        endingContainer.repaint();
        centerCards.show(centerPanel, CARD_ENDING);
    }

    private String resolveMood(Player player) {
        if (player.isBurnedOut() || player.get(Stat.SANITY) < 25) {
            return "burnout";
        }
        if (player.get(Stat.SANITY) < 50 || (player.get(Stat.MOTIVATION) < 40 && player.get(Stat.ENERGY) < 50)) {
            return "stressed";
        }
        if (player.get(Stat.ENERGY) < 35) {
            return "tired";
        }
        if (player.get(Stat.MOTIVATION) < 45 || player.get(Stat.HUNGER) < 30 || player.get(Stat.HYDRATION) < 30) {
            return "sad";
        }
        return "happy";
    }

    private static String statDisplayName(Stat stat) {
        return switch (stat) {
            case HUNGER -> "Hunger (Fed)";
            case HYDRATION -> "Hydration";
            case ENERGY -> "Energy";
            case MOTIVATION -> "Motivation";
            case SANITY -> "Sanity";
        };
    }

    private static String capitalize(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    private static String escapeHtml(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private void appendLog(String line) {
        activity.append("", line);
    }

    /**
     * Trims transparent margins around each character PNG so the model fills its bounds
     * cleanly and stays centered regardless of surrounding canvas padding.
     */
    private static BufferedImage stripOuterBlackBackground(BufferedImage raw) {
        int w = raw.getWidth();
        int h = raw.getHeight();
        BufferedImage argb = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = argb.createGraphics();
        g2.drawImage(raw, 0, 0, null);
        g2.dispose();

        boolean[] visited = new boolean[w * h];
        int[] queue = new int[w * h];
        int head = 0;
        int tail = 0;

        for (int x = 0; x < w; x++) {
            tail = enqueueIfDark(argb, x, 0, w, visited, queue, tail);
            tail = enqueueIfDark(argb, x, h - 1, w, visited, queue, tail);
        }
        for (int y = 0; y < h; y++) {
            tail = enqueueIfDark(argb, 0, y, w, visited, queue, tail);
            tail = enqueueIfDark(argb, w - 1, y, w, visited, queue, tail);
        }

        while (head < tail) {
            int pos = queue[head++];
            int px = pos % w;
            int py = pos / w;
            if (px > 0) tail = enqueueIfDark(argb, px - 1, py, w, visited, queue, tail);
            if (px + 1 < w) tail = enqueueIfDark(argb, px + 1, py, w, visited, queue, tail);
            if (py > 0) tail = enqueueIfDark(argb, px, py - 1, w, visited, queue, tail);
            if (py + 1 < h) tail = enqueueIfDark(argb, px, py + 1, w, visited, queue, tail);
        }

        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int pos = y * w + x;
                if (!visited[pos]) {
                    continue;
                }
                // Preserve a crisp 1px dark outline right against lighter character fills.
                boolean bordersCharacter = hasBrightNeighbor(argb, x, y, w, h, visited);
                if (bordersCharacter) {
                    int rgb = argb.getRGB(x, y) & 0x00FFFFFF;
                    argb.setRGB(x, y, 0xC8000000 | rgb);
                } else {
                    argb.setRGB(x, y, 0);
                }
            }
        }
        return argb;
    }

    private static int enqueueIfDark(
            BufferedImage img, int x, int y, int w, boolean[] visited, int[] queue, int tail) {
        int pos = y * w + x;
        if (visited[pos]) {
            return tail;
        }
        int rgb = img.getRGB(x, y);
        int r = (rgb >>> 16) & 0xFF;
        int g = (rgb >>> 8) & 0xFF;
        int b = rgb & 0xFF;
        if (r <= 24 && g <= 24 && b <= 24) {
            visited[pos] = true;
            queue[tail++] = pos;
        }
        return tail;
    }

    private static boolean hasBrightNeighbor(
            BufferedImage img, int x, int y, int w, int h, boolean[] visited) {
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dy == 0) {
                    continue;
                }
                int nx = x + dx;
                int ny = y + dy;
                if (nx < 0 || nx >= w || ny < 0 || ny >= h || visited[ny * w + nx]) {
                    continue;
                }
                int rgb = img.getRGB(nx, ny);
                int r = (rgb >>> 16) & 0xFF;
                int g = (rgb >>> 8) & 0xFF;
                int b = rgb & 0xFF;
                if (r > 40 || g > 40 || b > 40) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Map<String, BufferedImage> cropCharacterMargins(Map<String, BufferedImage> rawSprites) {
        Map<String, BufferedImage> cropped = new LinkedHashMap<>();
        for (Map.Entry<String, BufferedImage> entry : rawSprites.entrySet()) {
            cropped.put(entry.getKey(), cropToOpaqueBounds(entry.getValue(), 4));
        }
        return cropped;
    }

    private static BufferedImage cropToOpaqueBounds(BufferedImage img, int padding) {
        return cropToOpaqueBounds(img, padding, 24);
    }

    private static BufferedImage cropToOpaqueBounds(BufferedImage img, int padding, int alphaThreshold) {
        if (img == null) {
            return null;
        }
        int[] bounds = findOpaqueBounds(img, alphaThreshold);
        if (bounds == null) {
            return img;
        }
        int x1 = Math.max(0, bounds[0] - padding);
        int y1 = Math.max(0, bounds[1] - padding);
        int x2 = Math.min(img.getWidth() - 1, bounds[2] + padding);
        int y2 = Math.min(img.getHeight() - 1, bounds[3] + padding);
        return img.getSubimage(x1, y1, x2 - x1 + 1, y2 - y1 + 1);
    }

    private static int[] findOpaqueBounds(BufferedImage img, int alphaThreshold) {
        int minX = img.getWidth();
        int minY = img.getHeight();
        int maxX = -1;
        int maxY = -1;
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                int alpha = (img.getRGB(x, y) >>> 24) & 0xFF;
                if (alpha > alphaThreshold) {
                    if (x < minX) minX = x;
                    if (y < minY) minY = y;
                    if (x > maxX) maxX = x;
                    if (y > maxY) maxY = y;
                }
            }
        }
        return maxX >= minX ? new int[]{minX, minY, maxX, maxY} : null;
    }

    private static Path resolveAssetPath(String relativePath) {
        Path primary = Path.of(relativePath);
        if (Files.exists(primary)) {
            return primary;
        }
        Path fallback = Path.of("..", relativePath);
        return Files.exists(fallback) ? fallback : null;
    }

    private static BufferedImage loadImage(String relativePath) {
        Path target = resolveAssetPath(relativePath);
        if (target == null) {
            return null;
        }
        try {
            return ImageIO.read(target.toFile());
        } catch (IOException ex) {
            return null;
        }
    }

    /**
     * Decodes a 32-bit RGBA {@code .aseprite} pixel-art asset (frame 0) using standard JDK APIs.
     * Returns {@code null} if the file is missing, unreadable, or uses an unsupported format.
     */
    static BufferedImage loadAsepriteImage(String relativePath) {
        Path target = resolveAssetPath(relativePath);
        if (target == null) {
            return null;
        }
        try {
            byte[] data = Files.readAllBytes(target);
            if (data.length < 144) {
                return null;
            }
            ByteBuffer buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
            int magic = buf.getShort(4) & 0xFFFF;
            int width = buf.getShort(8) & 0xFFFF;
            int height = buf.getShort(10) & 0xFFFF;
            int bpp = buf.getShort(12) & 0xFFFF;
            if (magic != 0xA5E0 || bpp != 32 || width <= 0 || height <= 0) {
                return null;
            }

            int framePos = 128;
            int frameMagic = buf.getShort(framePos + 4) & 0xFFFF;
            if (frameMagic != 0xF1FA) {
                return null;
            }
            int oldChunks = buf.getShort(framePos + 6) & 0xFFFF;
            int newChunks = buf.getInt(framePos + 12);
            int chunkCount = newChunks > 0 ? newChunks : oldChunks;

            BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            List<Boolean> layerVisible = new ArrayList<>();
            int pos = framePos + 16;

            for (int c = 0; c < chunkCount && pos + 6 <= data.length; c++) {
                int chunkSize = buf.getInt(pos);
                int chunkType = buf.getShort(pos + 4) & 0xFFFF;
                if (chunkSize < 6 || pos + chunkSize > data.length) {
                    break;
                }

                if (chunkType == 0x2004 && chunkSize >= 8) {
                    int flags = buf.getShort(pos + 6) & 0xFFFF;
                    layerVisible.add((flags & 1) != 0);
                } else if (chunkType == 0x2005 && chunkSize >= 26) {
                    int layerIdx = buf.getShort(pos + 6) & 0xFFFF;
                    boolean visible = layerIdx >= layerVisible.size() || layerVisible.get(layerIdx);
                    int celX = buf.getShort(pos + 8);
                    int celY = buf.getShort(pos + 10);
                    int celOpacity = buf.get(pos + 12) & 0xFF;
                    int celType = buf.getShort(pos + 13) & 0xFFFF;

                    if (visible && celOpacity > 0 && (celType == 0 || celType == 2)) {
                        int celW = buf.getShort(pos + 22) & 0xFFFF;
                        int celH = buf.getShort(pos + 24) & 0xFFFF;
                        byte[] pixels = celType == 2
                                ? inflateBytes(data, pos + 26, chunkSize - 26)
                                : copyBytes(data, pos + 26, chunkSize - 26);
                        if (pixels != null && pixels.length >= celW * celH * 4) {
                            compositeRgbaCel(image, pixels, celX, celY, celW, celH, celOpacity);
                        }
                    }
                }
                pos += chunkSize;
            }
            return image;
        } catch (IOException ex) {
            return null;
        }
    }

    private static byte[] copyBytes(byte[] src, int offset, int length) {
        if (length < 0 || offset + length > src.length) {
            return null;
        }
        byte[] out = new byte[length];
        System.arraycopy(src, offset, out, 0, length);
        return out;
    }

    private static byte[] inflateBytes(byte[] src, int offset, int length) {
        if (length <= 0 || offset + length > src.length) {
            return null;
        }
        Inflater inflater = new Inflater();
        inflater.setInput(src, offset, length);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        try {
            while (!inflater.finished()) {
                int count = inflater.inflate(buffer);
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) {
                        break;
                    }
                } else {
                    out.write(buffer, 0, count);
                }
            }
            return out.toByteArray();
        } catch (DataFormatException ex) {
            return null;
        } finally {
            inflater.end();
        }
    }

    private static void compositeRgbaCel(
            BufferedImage target,
            byte[] rgba,
            int celX,
            int celY,
            int celW,
            int celH,
            int celOpacity) {
        int imgW = target.getWidth();
        int imgH = target.getHeight();
        for (int py = 0; py < celH; py++) {
            int dy = celY + py;
            if (dy < 0 || dy >= imgH) {
                continue;
            }
            for (int px = 0; px < celW; px++) {
                int dx = celX + px;
                if (dx < 0 || dx >= imgW) {
                    continue;
                }
                int idx = (py * celW + px) * 4;
                int srcR = rgba[idx] & 0xFF;
                int srcG = rgba[idx + 1] & 0xFF;
                int srcB = rgba[idx + 2] & 0xFF;
                int srcA = ((rgba[idx + 3] & 0xFF) * celOpacity) / 255;
                if (srcA == 0) {
                    continue;
                }
                if (srcA == 255) {
                    target.setRGB(dx, dy, (srcA << 24) | (srcR << 16) | (srcG << 8) | srcB);
                    continue;
                }
                int dstArgb = target.getRGB(dx, dy);
                int dstA = (dstArgb >>> 24) & 0xFF;
                int dstR = (dstArgb >>> 16) & 0xFF;
                int dstG = (dstArgb >>> 8) & 0xFF;
                int dstB = dstArgb & 0xFF;
                int invA = 255 - srcA;
                int outA = srcA + (dstA * invA) / 255;
                int outR = (srcR * srcA + dstR * dstA * invA / 255) / Math.max(1, outA);
                int outG = (srcG * srcA + dstG * dstA * invA / 255) / Math.max(1, outA);
                int outB = (srcB * srcA + dstB * dstA * invA / 255) / Math.max(1, outA);
                target.setRGB(dx, dy, (outA << 24) | (outR << 16) | (outG << 8) | outB);
            }
        }
    }

    /**
     * Interactive bedroom canvas with clickable room objects and a movable character sprite.
     */
    private class BedroomPanel extends JPanel {

        private static final double ANIM_DURATION_MS = 280.0;
        private static final int ROOM_PADDING = 8;
        private static final int ART_WIDTH = 900;
        private static final int ART_HEIGHT = 616;
        private static final int GLOW_PADDING = 7;
        private static final double CENTER_X = 0.50;
        private static final double CENTER_FLOOR_Y = 0.83;
        private static final Rectangle BEDROOM_ART_BOUNDS = new Rectangle(32, 340, 1976, 1352);
        private static final Font HOTSPOT_FONT = new Font("SansSerif", Font.BOLD, 13);
        private static final AffineTransform PHONE_PLACEMENT = phonePlacement();
        private static final Shape PHONE_BODY = new RoundRectangle2D.Double(0, 0, 42, 58, 9, 9);
        private static final Shape PHONE_OUTLINE = PHONE_PLACEMENT.createTransformedShape(PHONE_BODY);
        private static final Shape FRIDGE_OUTLINE = outline(13, 448, 174, 445, 180, 450, 180, 616, 12, 616);

        private final ScaledImagePanel spritePanel;
        private final RoomHotspot bedButton;
        private final RoomHotspot deskButton;
        private final RoomHotspot fridgeButton;
        private final RoomHotspot phoneButton;
        private final RoomHotspot doorButton;
        private final List<RoomHotspot> hotspots;
        private final Map<String, BufferedImage> bedroomBackgrounds = new HashMap<>();
        // Each hotspot has a standing point on the floor of the bedroom artwork.
        private final Map<String, double[]> areaAnchors = Map.of(
                "Center", new double[]{CENTER_X, CENTER_FLOOR_Y},
                "Mini-Fridge", new double[]{0.22, 0.93},
                "Bed", new double[]{0.32, 0.88},
                "Door", new double[]{0.92, 0.91},
                "Desk & Laptop", new double[]{0.78, 0.82},
                "Phone", new double[]{0.80, 0.91}
        );

        private String currentPeriod = "Morning";
        private double currentRelX = CENTER_X;
        private double currentRelY = CENTER_FLOOR_Y;
        private double startRelX;
        private double startRelY;
        private double targetRelX = CENTER_X;
        private double targetRelY = CENTER_FLOOR_Y;
        private long animStartNanos;
        private Runnable afterMove;
        private final Timer moveTimer;
        private final Timer returnToCenterTimer;

        BedroomPanel() {
            setLayout(null);
            setBackground(BG_DARK);
            setBorder(BorderFactory.createLineBorder(STROKE));

            for (String period : List.of("Morning", "Afternoon", "Night")) {
                BufferedImage background = loadImage("assets/backgrounds/" + period + "F.jpg");
                if (background != null && background.getWidth() == 2048 && background.getHeight() == 2048) {
                    // The shared crop removes the margins around the room in the square exports.
                    background = background.getSubimage(BEDROOM_ART_BOUNDS.x, BEDROOM_ART_BOUNDS.y,
                            BEDROOM_ART_BOUNDS.width, BEDROOM_ART_BOUNDS.height);
                }
                bedroomBackgrounds.put(period, background);
            }

            spritePanel = new ScaledImagePanel(null, "Character art unavailable");
            spritePanel.setOpaque(false);

            moodLabel = new JLabel("Mood: Happy", SwingConstants.CENTER);
            moodLabel.setFont(new Font("SansSerif", Font.BOLD, 13));
            moodLabel.setForeground(TEXT_LIGHT);
            moodLabel.setOpaque(true);
            moodLabel.setBackground(BG_DARK);
            moodLabel.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(STROKE),
                    new EmptyBorder(3, 10, 3, 10)
            ));

            Area bedOutline = new Area(outline(
                    371, 293, 374, 273, 499, 271, 509, 280, 507, 441, 291, 544, 278, 548,
                    181, 533, 180, 447, 13, 447, 13, 393, 26, 392, 32, 369, 44, 359,
                    110, 351, 159, 341, 245, 335, 267, 330, 303, 326, 358, 328));
            bedOutline.subtract(new Area(FRIDGE_OUTLINE));
            bedButton = new RoomHotspot("Bed", "Nap before noon or sleep overnight", bedOutline);
            deskButton = new RoomHotspot("Desk & Laptop", "Work on Java assignments", deskOutline());
            fridgeButton = new RoomHotspot("Mini-Fridge", "Eat leftovers or get a drink", FRIDGE_OUTLINE);
            phoneButton = new RoomHotspot("Phone", "Order food, chat, or doomscroll", PHONE_OUTLINE);
            doorButton = new RoomHotspot("Door", "Step outside", outline(
                    855, 0, 900, 0, 900, 616, 891, 616, 873, 564, 852, 509,
                    850, 482, 855, 337, 855, 225));
            hotspots = List.of(bedButton, deskButton, fridgeButton, phoneButton, doorButton);

            // Add hotspot buttons before the sprite so buttons always stay clickable and on top.
            hotspots.forEach(this::add);
            add(moodLabel);
            add(spritePanel);

            moveTimer = new Timer(15, e -> stepAnimation());
            returnToCenterTimer = new Timer(1100, e -> moveTo("Center", true));
            returnToCenterTimer.setRepeats(false);
        }

        private static AffineTransform phonePlacement() {
            AffineTransform position = AffineTransform.getTranslateInstance(782, 365);
            position.rotate(Math.toRadians(8), 21, 29);
            return position;
        }

        private static Shape outline(int... points) {
            Path2D path = new Path2D.Double();
            path.moveTo(points[0], points[1]);
            for (int i = 2; i < points.length; i += 2) {
                path.lineTo(points[i], points[i + 1]);
            }
            path.closePath();
            return path;
        }

        private static Shape deskOutline() {
            Area shape = new Area(outline(
                    512, 324, 536, 320, 650, 323, 665, 332, 710, 332, 718, 325,
                    842, 323, 851, 329, 850, 493, 841, 508, 831, 504, 831, 345,
                    708, 345, 659, 342, 631, 345, 632, 460, 622, 472, 615, 466,
                    617, 345, 553, 345, 551, 442, 534, 458, 519, 461, 523, 345, 513, 339));
            shape.add(new Area(outline(532, 289, 599, 288, 608, 328, 537, 332)));
            shape.add(new Area(outline(704, 268, 712, 263, 776, 263, 783, 270,
                    783, 318, 776, 327, 680, 329, 685, 317, 703, 310)));
            shape.add(new Area(outline(
                    629, 258, 629, 255, 635, 248, 636, 241, 639, 237, 649, 238,
                    653, 246, 652, 313, 662, 314, 668, 318, 671, 324, 668, 327,
                    632, 327, 632, 320, 638, 316, 648, 313, 649, 247, 646, 242,
                    643, 242, 643, 248, 648, 255, 647, 258)));
            shape.add(chairOutline());
            shape.add(new Area(outline(
                    788, 376, 796, 374, 825, 375, 833, 385, 832, 480, 786, 481, 786, 388)));
            shape.subtract(new Area(PHONE_OUTLINE));
            return shape;
        }

        private static Area chairOutline() {
            Area chair = new Area(outline(
                    654, 325, 662, 322, 689, 322, 702, 325, 711, 334, 713, 344,
                    709, 355, 699, 366, 682, 372, 684, 384, 697, 382, 716, 384,
                    752, 386, 764, 389, 768, 394, 765, 400, 754, 407, 738, 411,
                    721, 414, 696, 413, 679, 408, 670, 404, 663, 399, 663, 394,
                    670, 390, 676, 389, 672, 373, 666, 371, 662, 366, 655, 341));
            chair.add(new Area(outline(
                    672, 402, 687, 406, 695, 411, 699, 417, 690, 420, 684, 426,
                    680, 444, 673, 465, 664, 492, 661, 496, 656, 494, 658, 479,
                    667, 451, 672, 429, 675, 419, 670, 410)));
            chair.add(new Area(outline(
                    709, 409, 714, 410, 709, 446, 707, 471, 702, 472, 702, 461, 706, 438)));
            chair.add(new Area(outline(
                    726, 409, 740, 408, 744, 418, 744, 505, 740, 508, 736, 505, 736, 473,
                    737, 441, 736, 420, 733, 416, 726, 416)));
            chair.add(new Area(outline(
                    748, 408, 754, 403, 760, 415, 763, 439, 771, 459, 778, 480,
                    774, 483, 769, 478, 762, 458, 755, 438, 752, 420)));
            return chair;
        }

        private double[] destinationFor(String areaKey) {
            return areaAnchors.getOrDefault(areaKey, areaAnchors.get("Center"));
        }

        boolean destinationIsOnLeft(String areaKey) {
            return destinationFor(areaKey)[0] < CENTER_X;
        }

        void moveTo(String areaKey, boolean animate) {
            moveTo(areaKey, animate, null);
        }

        void moveTo(String areaKey, boolean animate, Runnable onArrival) {
            returnToCenterTimer.stop();
            afterMove = onArrival;
            double[] anchor = destinationFor(areaKey);
            if (!animate) {
                moveTimer.stop();
                currentRelX = anchor[0];
                currentRelY = anchor[1];
                targetRelX = anchor[0];
                targetRelY = anchor[1];
                positionCharacter();
                repaint();
                finishMove();
                return;
            }
            if (Math.abs(targetRelX - anchor[0]) < 1e-4 && Math.abs(targetRelY - anchor[1]) < 1e-4) {
                if (!moveTimer.isRunning()) {
                    finishMove();
                }
                return;
            }
            startRelX = currentRelX;
            startRelY = currentRelY;
            targetRelX = anchor[0];
            targetRelY = anchor[1];
            animStartNanos = System.nanoTime();
            moveTimer.start();
        }

        void scheduleReturnToCenter(int delayMs) {
            returnToCenterTimer.setInitialDelay(Math.max(0, delayMs));
            returnToCenterTimer.restart();
        }

        private void stepAnimation() {
            double elapsedMs = (System.nanoTime() - animStartNanos) / 1_000_000.0;
            double t = Math.min(1.0, elapsedMs / ANIM_DURATION_MS);
            double eased = 1.0 - Math.pow(1.0 - t, 3);
            currentRelX = startRelX + (targetRelX - startRelX) * eased;
            currentRelY = startRelY + (targetRelY - startRelY) * eased;
            positionCharacter();
            repaint();
            if (t >= 1.0) {
                moveTimer.stop();
                finishMove();
            }
        }

        private void finishMove() {
            Runnable action = afterMove;
            afterMove = null;
            if (action != null) {
                action.run();
            }
        }

        void updateState(BufferedImage sprite, String mood, String period) {
            if ((bedroomBackgrounds.get(currentPeriod) == null) != (bedroomBackgrounds.get(period) == null)) {
                revalidate();
            }
            this.currentPeriod = period;
            spritePanel.setImage(sprite, "Mood: " + capitalize(mood));
            repaint();
        }

        void setSpriteOnly(BufferedImage sprite) {
            spritePanel.setImage(sprite, moodLabel.getText());
        }

        @Override
        public void doLayout() {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }

            Rectangle room = roomBounds();
            if (bedroomBackgrounds.get(currentPeriod) == null) {
                layoutFallbackHotspots(room);
            } else {
                AffineTransform coordinates = artTransform(room);
                for (RoomHotspot hotspot : hotspots) {
                    hotspot.place(coordinates.createTransformedShape(hotspot.artShape));
                }
            }

            positionCharacter();
        }

        private void layoutFallbackHotspots(Rectangle room) {
            int w = room.width;
            int h = room.height;
            fridgeButton.place(new Rectangle(room.x + (int) (w * .06), room.y + (int) (h * .27), 78, 108));
            bedButton.place(new Rectangle(room.x + (int) (w * .04), room.y + (int) (h * .67), 185, 88));
            doorButton.place(new Rectangle(room.x + (int) (w * .80), room.y + (int) (h * .17), 86, 114));
            deskButton.place(new Rectangle(room.x + Math.min((int) (w * .72), w - 234),
                    room.y + (int) (h * .66) - 48, 216, 90));
            phoneButton.place(new Rectangle(room.x + (int) (w * .79) + 36, room.y + (int) (h * .86) - 12, 24, 30));
        }

        private Rectangle roomBounds() {
            int availableWidth = Math.max(0, getWidth() - 2 * ROOM_PADDING);
            int availableHeight = Math.max(0, getHeight() - 2 * ROOM_PADDING);
            BufferedImage bedroom = bedroomBackgrounds.get(currentPeriod);
            if (bedroom == null) {
                return new Rectangle(ROOM_PADDING, ROOM_PADDING, availableWidth, availableHeight);
            }

            double scale = Math.min((double) availableWidth / bedroom.getWidth(),
                    (double) availableHeight / bedroom.getHeight());
            int width = (int) Math.round(bedroom.getWidth() * scale);
            int height = (int) Math.round(bedroom.getHeight() * scale);
            return new Rectangle((getWidth() - width) / 2,
                    ROOM_PADDING + (availableHeight - height) / 2, width, height);
        }

        private static AffineTransform artTransform(Rectangle room) {
            AffineTransform transform = AffineTransform.getTranslateInstance(room.x, room.y);
            transform.scale(room.width / (double) ART_WIDTH, room.height / (double) ART_HEIGHT);
            return transform;
        }

        private void positionCharacter() {
            Rectangle room = roomBounds();
            if (room.isEmpty()) {
                return;
            }

            int spriteW = Math.max(130, Math.min(270, (int) (room.width * 0.27)));
            int spriteH = Math.max(130, Math.min(265, (int) (room.height * 0.56)));
            int centerX = room.x + (int) Math.round(room.width * currentRelX);
            int floorY = room.y + (int) Math.round(room.height * currentRelY);
            int spriteX = Math.max(room.x, Math.min(room.x + room.width - spriteW, centerX - spriteW / 2));
            int spriteY = Math.max(room.y, floorY - spriteH);

            spritePanel.setBounds(spriteX, spriteY, spriteW, spriteH);
            int labelW = 148;
            int labelX = Math.max(room.x, Math.min(room.x + room.width - labelW, spriteX + (spriteW - labelW) / 2));
            moodLabel.setBounds(labelX, spriteY + spriteH + 2, labelW, 26);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            Rectangle room = roomBounds();
            BufferedImage bedroom = bedroomBackgrounds.get(currentPeriod);
            if (!room.isEmpty() && bedroom == null) {
                Graphics2D fallback = (Graphics2D) g2.create(room.x, room.y, room.width, room.height);
                paintFallbackBedroom(fallback, room.width, room.height);
                fallback.dispose();
            } else if (!room.isEmpty()) {
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g2.drawImage(bedroom, room.x, room.y, room.width, room.height, null);
                paintPhone(g2, room);
            }
            for (RoomHotspot hotspot : hotspots) {
                hotspot.paintOutline(g2);
            }

            // Soft ground shadow under the character's current location.
            int shadowW = Math.max(96, spritePanel.getWidth() / 2);
            int shadowH = 18;
            int shadowX = spritePanel.getX() + (spritePanel.getWidth() - shadowW) / 2;
            int shadowY = spritePanel.getY() + spritePanel.getHeight() - 12;
            g2.setColor(new Color(12, 15, 22, 110));
            g2.fillOval(shadowX, shadowY, shadowW, shadowH);
            g2.dispose();
        }

        private void paintPhone(Graphics2D graphics, Rectangle room) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.transform(artTransform(room));
            g2.transform(PHONE_PLACEMENT);
            g2.setColor(new Color(17, 23, 32));
            g2.fill(PHONE_BODY);
            g2.setColor(new Color(57, 91, 115));
            g2.fillRoundRect(4, 5, 34, 44, 6, 6);
            g2.setColor(new Color(160, 201, 215));
            g2.fillRoundRect(12, 20, 18, 11, 5, 5);
            g2.fillPolygon(new int[]{15, 16, 22}, new int[]{29, 34, 29}, 3);
            g2.setColor(new Color(172, 186, 193));
            g2.fillRoundRect(16, 53, 10, 2, 2, 2);
            g2.dispose();
        }

        @Override
        public boolean isOptimizedDrawingEnabled() {
            return false; // Glow bounds and the sprite can overlap.
        }

        @Override
        protected void paintChildren(Graphics graphics) {
            super.paintChildren(graphics);
            RoomHotspot active = null;
            for (RoomHotspot hotspot : hotspots) {
                if (hotspot.getModel().isRollover()) {
                    active = hotspot;
                    break;
                }
                if (hotspot.hasFocus()) {
                    active = hotspot;
                }
            }
            if (active != null) {
                paintHotspotLabel(graphics, active);
            }
        }

        private void paintHotspotLabel(Graphics graphics, RoomHotspot hotspot) {
            Rectangle room = roomBounds();
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setFont(HOTSPOT_FONT);
            FontMetrics metrics = g2.getFontMetrics();
            String text = hotspot.getText();
            int width = metrics.stringWidth(text) + 22;
            int height = metrics.getHeight() + 10;
            Point hover = hotspot.getModel().isRollover() ? hotspot.hoverPoint : null;
            int x = hover == null ? hotspot.getX() + (hotspot.getWidth() - width) / 2
                    : hotspot.getX() + hover.x + 12;
            x = Math.max(room.x + 4, Math.min(x, room.x + room.width - width - 4));
            int y = (hover == null ? hotspot.getY() : hotspot.getY() + hover.y) - height - 6;
            y = Math.max(room.y + 6, y);
            g2.setColor(new Color(12, 19, 32, 230));
            g2.fillRoundRect(x, y, width, height, 14, 14);
            g2.setColor(GOLD);
            g2.drawString(text, x + 11, y + 5 + metrics.getAscent());
            g2.dispose();
        }

        private class RoomHotspot extends JButton {
            private final Shape artShape;
            private Shape hitShape;
            private Point hoverPoint;

            RoomHotspot(String name, String description, Shape artShape) {
                super(name);
                this.artShape = artShape;
                getAccessibleContext().setAccessibleDescription(description);
                setContentAreaFilled(false);
                setBorderPainted(false);
                setFocusPainted(false);
                setOpaque(false);
                setRolloverEnabled(true);
                setRequestFocusEnabled(false);
                setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                addActionListener(event -> showObjectMenu(name, this));
                addChangeListener(event -> BedroomPanel.this.repaint());
                MouseAdapter trackPointer = new MouseAdapter() {
                    @Override public void mouseEntered(MouseEvent event) { mouseMoved(event); }

                    @Override public void mouseMoved(MouseEvent event) {
                        hoverPoint = event.getPoint();
                        BedroomPanel.this.repaint();
                    }
                };
                addMouseListener(trackPointer);
                addMouseMotionListener(trackPointer);
                addFocusListener(new FocusAdapter() {
                    @Override public void focusGained(FocusEvent event) { BedroomPanel.this.repaint(); }
                    @Override public void focusLost(FocusEvent event) { BedroomPanel.this.repaint(); }
                });
            }

            void place(Shape panelShape) {
                Rectangle bounds = panelShape.getBounds();
                bounds.grow(GLOW_PADDING, GLOW_PADDING);
                hitShape = AffineTransform.getTranslateInstance(-bounds.x, -bounds.y)
                        .createTransformedShape(panelShape);
                setBounds(bounds);
            }

            @Override
            public boolean contains(int x, int y) {
                return hitShape != null && hitShape.contains(x + 0.5, y + 0.5);
            }

            @Override
            protected void paintComponent(Graphics graphics) {
                // The bedroom paints the outlines behind the character.
            }

            private void paintOutline(Graphics2D graphics) {
                if (hitShape == null) {
                    return;
                }
                Graphics2D g2 = (Graphics2D) graphics.create();
                g2.translate(getX(), getY());
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                boolean active = getModel().isRollover() || hasFocus();
                if (active) {
                    g2.setColor(new Color(251, 201, 122, getModel().isPressed() ? 65 : 35));
                    g2.fill(hitShape);
                    stroke(g2, 11, new Color(251, 185, 92, 55));
                    stroke(g2, 6, new Color(251, 201, 122, 115));
                    stroke(g2, 2, new Color(255, 241, 199));
                } else {
                    stroke(g2, 3, new Color(19, 33, 52, 138));
                    stroke(g2, 1, new Color(222, 239, 248, 150));
                }
                g2.dispose();
            }

            private void stroke(Graphics2D g2, float width, Color color) {
                g2.setColor(color);
                g2.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.draw(hitShape);
            }
        }

        private void paintFallbackBedroom(Graphics2D g2, int w, int h) {
            // Wall & floor colors shift subtly by time of day.
            Color wallTop;
            Color wallBottom;
            Color floorColor;
            Color skyColor;
            if ("Morning".equals(currentPeriod)) {
                wallTop = new Color(56, 68, 92);
                wallBottom = new Color(45, 54, 74);
                floorColor = new Color(76, 60, 52);
                skyColor = new Color(135, 198, 245);
            } else if ("Afternoon".equals(currentPeriod)) {
                wallTop = new Color(64, 58, 78);
                wallBottom = new Color(48, 44, 62);
                floorColor = new Color(72, 54, 48);
                skyColor = new Color(235, 154, 92);
            } else {
                wallTop = new Color(30, 35, 52);
                wallBottom = new Color(24, 28, 42);
                floorColor = new Color(52, 42, 40);
                skyColor = new Color(20, 26, 56);
            }

            g2.setPaint(new GradientPaint(0, 0, wallTop, 0, h * 0.65f, wallBottom));
            g2.fillRect(0, 0, w, (int) (h * 0.65));

            g2.setColor(floorColor);
            g2.fillRect(0, (int) (h * 0.65), w, h - (int) (h * 0.65));

            // Baseboard line
            g2.setColor(new Color(32, 26, 26));
            g2.fillRect(0, (int) (h * 0.64), w, 6);

            // Center rug
            g2.setColor(new Color(62, 82, 112, 180));
            g2.fillRoundRect((int) (w * 0.27), (int) (h * 0.72), (int) (w * 0.46), (int) (h * 0.20), 22, 22);

            // Window in background
            int winX = (int) (w * 0.40);
            int winY = (int) (h * 0.08);
            int winW = (int) (w * 0.20);
            int winH = (int) (h * 0.26);
            g2.setColor(skyColor);
            g2.fillRect(winX, winY, winW, winH);
            if ("Night".equals(currentPeriod)) {
                g2.setColor(new Color(248, 240, 190));
                g2.fillOval(winX + winW - 36, winY + 14, 20, 20);
            } else {
                g2.setColor(new Color(255, 232, 130));
                g2.fillOval(winX + 16, winY + 14, 24, 24);
            }
            g2.setColor(new Color(40, 44, 58));
            g2.drawRect(winX, winY, winW, winH);
            g2.drawLine(winX + winW / 2, winY, winX + winW / 2, winY + winH);
            g2.drawLine(winX, winY + winH / 2, winX + winW, winY + winH / 2);

            // Mini-fridge silhouette + snack counter (left wall)
            int fridgeX = (int) (w * 0.06);
            int fridgeY = (int) (h * 0.27);
            g2.setColor(new Color(185, 198, 214));
            g2.fillRoundRect(fridgeX, fridgeY, 78, 108, 8, 8);
            g2.setColor(new Color(120, 132, 150));
            g2.drawLine(fridgeX, fridgeY + (int) (h * 0.08), fridgeX + 78, fridgeY + (int) (h * 0.08));

            int counterX = fridgeX + 86;
            int counterY = fridgeY + 62;
            g2.setColor(new Color(98, 72, 54));
            g2.fillRoundRect(counterX, counterY, 88, 46, 6, 6);
            g2.setColor(new Color(124, 92, 68));
            g2.fillRect(counterX - 2, counterY, 92, 8);
            drawItemSprite(g2, itemSprites.get("coffee"), counterX + 6, counterY - 46, 36, 46);
            drawItemSprite(g2, itemSprites.get("coke"), counterX + 48, counterY - 46, 34, 46);

            // Bed silhouette (bottom-left)
            g2.setColor(new Color(105, 76, 58));
            g2.fillRoundRect((int) (w * 0.04), (int) (h * 0.67), 185, 88, 10, 10);
            g2.setColor(new Color(92, 128, 178));
            g2.fillRoundRect((int) (w * 0.09), (int) (h * 0.69), 135, 72, 8, 8);
            g2.setColor(new Color(235, 238, 244));
            g2.fillRoundRect((int) (w * 0.05), (int) (h * 0.70), 34, 48, 8, 8);

            // Door silhouette (top-right)
            g2.setColor(new Color(115, 82, 60));
            g2.fillRect((int) (w * 0.80), (int) (h * 0.17), 86, 114);
            g2.setColor(new Color(230, 195, 95));
            g2.fillOval((int) (w * 0.80) + 12, (int) (h * 0.17) + 54, 9, 9);

            // Desk + laptop, coffee mug, and notebooks (mid-right)
            int deskW = 216;
            int deskX = Math.min((int) (w * 0.72), w - deskW - 18);
            int deskY = (int) (h * 0.66);
            g2.setColor(new Color(98, 72, 54));
            g2.fillRect(deskX, deskY, deskW, 18);
            g2.setColor(new Color(74, 54, 40));
            g2.fillRect(deskX + 10, deskY + 18, 14, 28);
            g2.fillRect(deskX + deskW - 24, deskY + 18, 14, 28);

            drawItemSprite(g2, itemSprites.get("mug"), deskX + 8, deskY - 34, 36, 36);
            BufferedImage laptopImg = itemSprites.get("laptop");
            if (laptopImg != null) {
                drawItemSprite(g2, laptopImg, deskX + 50, deskY - 48, 66, 50);
            } else {
                g2.setColor(new Color(45, 52, 68));
                g2.fillRect(deskX + 56, deskY - 38, 62, 40);
                g2.setColor(new Color(120, 190, 245));
                g2.fillRect(deskX + 60, deskY - 34, 54, 30);
            }
            drawItemSprite(g2, itemSprites.get("notebook-english"), deskX + 122, deskY - 38, 28, 38);
            drawItemSprite(g2, itemSprites.get("notebook-math"), deskX + 150, deskY - 38, 28, 38);
            drawItemSprite(g2, itemSprites.get("notebook-science"), deskX + 178, deskY - 38, 28, 38);

            // Phone & nightstand silhouette (bottom-right, below Phone button)
            int standX = (int) (w * 0.79);
            int standY = (int) (h * 0.86);
            g2.setColor(new Color(88, 66, 52));
            g2.fillRoundRect(standX, standY, 96, 28, 6, 6);
            g2.setColor(new Color(32, 38, 52));
            g2.fillRoundRect(standX + 36, standY - 12, 24, 30, 5, 5);
            g2.setColor(new Color(130, 205, 250));
            g2.fillRect(standX + 40, standY - 8, 16, 20);
        }

        private void drawItemSprite(Graphics2D g2, BufferedImage sprite, int x, int y, int boxW, int boxH) {
            if (sprite == null || sprite.getWidth() <= 0 || sprite.getHeight() <= 0) {
                return;
            }
            Object prevHint = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            double scale = Math.min((double) boxW / sprite.getWidth(), (double) boxH / sprite.getHeight());
            int drawW = Math.max(1, (int) Math.round(sprite.getWidth() * scale));
            int drawH = Math.max(1, (int) Math.round(sprite.getHeight() * scale));
            int drawX = x + (boxW - drawW) / 2;
            int drawY = y + (boxH - drawH);
            g2.drawImage(sprite, drawX, drawY, drawW, drawH, null);
            if (prevHint != null) {
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, prevHint);
            }
        }
    }

    /**
     * Draws a {@link BufferedImage} centered inside its bounds while preserving aspect ratio,
     * or renders a clean text fallback when the image is unavailable.
     */
    private static class ScaledImagePanel extends JPanel {

        private BufferedImage image;
        private String fallbackText;

        ScaledImagePanel(BufferedImage image, String fallbackText) {
            this.image = image;
            this.fallbackText = fallbackText;
        }

        void setImage(BufferedImage image, String fallbackText) {
            this.image = image;
            this.fallbackText = fallbackText;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int pad = 8;
            int availW = Math.max(1, getWidth() - pad * 2);
            int availH = Math.max(1, getHeight() - pad * 2);

            if (image != null && image.getWidth() > 0 && image.getHeight() > 0) {
                double scale = Math.min((double) availW / image.getWidth(), (double) availH / image.getHeight());
                int drawW = Math.max(1, (int) Math.round(image.getWidth() * scale));
                int drawH = Math.max(1, (int) Math.round(image.getHeight() * scale));
                int x = (getWidth() - drawW) / 2;
                int y = (getHeight() - drawH) / 2;
                g2.drawImage(image, x, y, drawW, drawH, null);
            } else {
                g2.setColor(new Color(45, 52, 70, 210));
                g2.fillRoundRect(pad, pad, availW, availH, 14, 14);
                g2.setColor(new Color(140, 154, 180));
                g2.drawRoundRect(pad, pad, availW, availH, 14, 14);
                g2.setColor(TEXT_MUTED);
                g2.setFont(new Font("SansSerif", Font.BOLD, 13));
                int textWidth = g2.getFontMetrics().stringWidth(fallbackText);
                g2.drawString(fallbackText, Math.max(pad + 6, (getWidth() - textWidth) / 2), getHeight() / 2);
            }
            g2.dispose();
        }

        private void drawItemSprite(Graphics2D g2, BufferedImage sprite, int x, int y, int boxW, int boxH) {
            if (sprite == null || sprite.getWidth() <= 0 || sprite.getHeight() <= 0) {
                return;
            }
            Object prevHint = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            double scale = Math.min((double) boxW / sprite.getWidth(), (double) boxH / sprite.getHeight());
            int drawW = Math.max(1, (int) Math.round(sprite.getWidth() * scale));
            int drawH = Math.max(1, (int) Math.round(sprite.getHeight() * scale));
            int drawX = x + (boxW - drawW) / 2;
            int drawY = y + (boxH - drawH);
            g2.drawImage(sprite, drawX, drawY, drawW, drawH, null);
            if (prevHint != null) {
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, prevHint);
            }
        }
    }
}
