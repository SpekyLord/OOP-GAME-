import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.Point;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowEvent;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;

final class GameDialog extends JDialog {
    private final JPanel frame = new JPanel(new BorderLayout(0, 12));

    GameDialog(Frame owner, String title) {
        super(owner, title, true);
        setUndecorated(true);
        setResizable(false);
        frame.setBackground(JournalTheme.PANEL);
        frame.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(JournalTheme.RULE),
                BorderFactory.createEmptyBorder(12, 16, 12, 16)));

        JLabel heading = new JLabel(title, SwingConstants.CENTER);
        heading.setFont(JournalTheme.display(30));
        heading.setForeground(JournalTheme.BRASS);
        JButton close = button("×", false);
        close.getAccessibleContext().setAccessibleName("Close dialog");
        close.addActionListener(event -> requestClose());
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, JournalTheme.RULE));
        JLabel balance = new JLabel();
        balance.setPreferredSize(close.getPreferredSize());
        header.add(balance, BorderLayout.WEST);
        header.add(heading, BorderLayout.CENTER);
        header.add(close, BorderLayout.EAST);
        MouseAdapter drag = new MouseAdapter() {
            private Point offset;

            @Override public void mousePressed(MouseEvent event) { offset = event.getPoint(); }

            @Override public void mouseDragged(MouseEvent event) {
                Point cursor = event.getLocationOnScreen();
                Point headingLocation = heading.getLocationOnScreen();
                setLocation(getX() + cursor.x - headingLocation.x - offset.x,
                        getY() + cursor.y - headingLocation.y - offset.y);
            }
        };
        heading.addMouseListener(drag);
        heading.addMouseMotionListener(drag);
        frame.add(header, BorderLayout.NORTH);
        setContentPane(frame);
        getRootPane().registerKeyboardAction(event -> requestClose(), KeyStroke.getKeyStroke("ESCAPE"),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    private void requestClose() {
        dispatchEvent(new WindowEvent(this, WindowEvent.WINDOW_CLOSING));
    }

    void setBody(JComponent body) {
        frame.add(body, BorderLayout.CENTER);
    }

    void addResizeGrip(JPanel buttonBar) {
        setResizable(true);
        JLabel grip = new JLabel(" ◢");
        grip.setForeground(JournalTheme.MUTED);
        grip.setToolTipText("Drag to resize");
        grip.setCursor(Cursor.getPredefinedCursor(Cursor.SE_RESIZE_CURSOR));
        MouseAdapter resize = new MouseAdapter() {
            private Point start;
            private Dimension size;

            @Override public void mousePressed(MouseEvent event) {
                start = event.getLocationOnScreen();
                size = getSize();
            }

            @Override public void mouseDragged(MouseEvent event) {
                Point cursor = event.getLocationOnScreen();
                Dimension minimum = getMinimumSize();
                setSize(Math.max(minimum.width, size.width + cursor.x - start.x),
                        Math.max(minimum.height, size.height + cursor.y - start.y));
            }
        };
        grip.addMouseListener(resize);
        grip.addMouseMotionListener(resize);
        buttonBar.add(grip);
    }

    static JButton button(String text, boolean primary) {
        JButton button = new JButton(text);
        button.setFont(JournalTheme.mono(13));
        button.setForeground(primary ? JournalTheme.INK : JournalTheme.TEXT);
        button.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(JournalTheme.RULE),
                BorderFactory.createEmptyBorder(7, 11, 7, 11)));
        button.setContentAreaFilled(false);
        button.setOpaque(true);
        button.setRolloverEnabled(true);
        button.addChangeListener(event -> button.setBackground(!button.isEnabled() ? JournalTheme.PANEL
                : primary ? (button.getModel().isRollover() ? JournalTheme.TEXT : JournalTheme.BRASS)
                : button.getModel().isRollover() ? JournalTheme.RULE.darker() : JournalTheme.SURFACE));
        button.setBackground(primary ? JournalTheme.BRASS : JournalTheme.SURFACE);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return button;
    }

    static int choose(Frame owner, String title, String message, ImageIcon icon, String... options) {
        GameDialog dialog = new GameDialog(owner, title);
        dialog.setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        JPanel body = new JPanel(new BorderLayout(12, 12));
        body.setOpaque(false);
        JTextArea copy = new JTextArea(message);
        copy.setColumns(47);
        copy.setLineWrap(true);
        copy.setWrapStyleWord(true);
        copy.setEditable(false);
        copy.setFocusable(false);
        copy.setOpaque(false);
        copy.setFont(new java.awt.Font("SansSerif", java.awt.Font.PLAIN, 15));
        copy.setForeground(JournalTheme.TEXT);
        body.add(copy, BorderLayout.CENTER);
        if (icon != null) {
            body.add(new JLabel(icon), BorderLayout.WEST);
        }
        int[] choice = {-1};
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));
        actions.setOpaque(false);
        for (int index = 0; index < options.length; index++) {
            int value = index;
            JButton button = button(options[index], index == 0);
            button.addActionListener(event -> {
                choice[0] = value;
                dialog.dispose();
            });
            actions.add(button);
            if (index == 0) dialog.getRootPane().setDefaultButton(button);
        }
        body.add(actions, BorderLayout.SOUTH);
        dialog.setBody(body);
        dialog.pack();
        dialog.setLocationRelativeTo(owner);
        dialog.getRootPane().getDefaultButton().requestFocusInWindow();
        dialog.setVisible(true);
        return choice[0];
    }
}
