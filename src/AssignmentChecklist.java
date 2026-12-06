import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;

final class AssignmentChecklist extends JPanel {

    // The header and footer keep their proportions while the blue area fits the list.
    private static final int ART_LEFT = 68;
    private static final int ART_RIGHT = 1972;
    private static final int ART_TOP = 142;
    private static final int SCREEN_TOP = 580;
    private static final int SCREEN_BOTTOM = 1818;
    private static final int ART_BOTTOM = 1900;
    private static final int CONTENT_INSET = 18;

    private static final Color TEXT = new Color(249, 247, 239);
    private static final Color SECTION_TEXT = new Color(188, 222, 255);
    private static final Color DONE_MARK = new Color(115, 211, 168);
    private static final Font ROW_FONT = new Font("SansSerif", Font.PLAIN, 13);
    private static final Font SECTION_FONT = JournalTheme.mono(12);

    private final BufferedImage art;
    private final JLabel summary = new JLabel();
    private final JProgressBar progress = new JProgressBar();
    private final JPanel list = new JPanel();
    private final JScrollPane scroll;
    private final List<AssignmentRow> rows = new ArrayList<>();

    AssignmentChecklist(BufferedImage art) {
        this.art = art;
        setOpaque(false);
        setLayout(null);
        setAlignmentX(LEFT_ALIGNMENT);
        setPreferredSize(new Dimension(282, 466));
        setMaximumSize(new Dimension(282, 466));
        setMinimumSize(new Dimension(282, 0));
        getAccessibleContext().setAccessibleName("Assignment checklist");

        summary.setFont(new Font("SansSerif", Font.BOLD, 14));
        summary.setForeground(TEXT);
        summary.setLabelFor(progress);
        progress.setBorderPainted(false);
        progress.setBackground(new Color(62, 76, 99));
        progress.setForeground(SECTION_TEXT);

        list.setOpaque(false);
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        scroll = new JScrollPane(list, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(20);
        JournalTheme.styleScrollbar(scroll.getVerticalScrollBar());

        add(summary);
        add(progress);
        add(scroll);
    }

    void setAssignments(Map<String, List<CodeTask>> subjects) {
        rows.clear();
        list.removeAll();
        subjects.forEach((subject, assignments) -> {
            if (list.getComponentCount() > 0) {
                list.add(Box.createVerticalStrut(8));
            }
            JLabel heading = new JLabel(subject);
            heading.setFont(SECTION_FONT);
            heading.setForeground(SECTION_TEXT);
            heading.setAlignmentX(LEFT_ALIGNMENT);
            list.add(heading);
            list.add(Box.createVerticalStrut(3));
            for (CodeTask assignment : assignments) {
                AssignmentRow row = new AssignmentRow(assignment);
                rows.add(row);
                list.add(row);
            }
        });
        scroll.getVerticalScrollBar().setValue(0);
        progress.setMaximum(rows.size());
        list.revalidate();
        list.repaint();
    }

    void refresh(Player player) {
        int remaining = 0;
        for (AssignmentRow row : rows) {
            boolean completed = player.hasCompletedWork(row.assignmentId);
            row.setCompleted(completed);
            if (!completed) {
                remaining++;
            }
        }
        summary.setText(switch (remaining) {
            case 0 -> "All assignments complete";
            case 1 -> "1 assignment remaining";
            default -> remaining + " assignments remaining";
        });
        progress.setValue(rows.size() - remaining);
    }

    @Override
    public void doLayout() {
        int headerHeight = headerHeight();
        int footerHeight = footerHeight();
        int contentWidth = Math.max(0, getWidth() - 2 * CONTENT_INSET);
        summary.setBounds(CONTENT_INSET, headerHeight - 26, contentWidth, 21);
        progress.setBounds(CONTENT_INSET, headerHeight + 10, contentWidth, 5);
        int listTop = headerHeight + 24;
        int listHeight = Math.max(0, getHeight() - listTop - footerHeight - 12);
        scroll.setBounds(CONTENT_INSET, listTop, contentWidth, listHeight);
    }

    private int headerHeight() {
        return Math.round(getWidth() * (SCREEN_TOP - ART_TOP) / (float) (ART_RIGHT - ART_LEFT));
    }

    private int footerHeight() {
        return Math.round(getWidth() * (ART_BOTTOM - SCREEN_BOTTOM) / (float) (ART_RIGHT - ART_LEFT));
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        int width = getWidth();
        int height = getHeight();
        int headerHeight = headerHeight();
        int footerStart = height - footerHeight();
        if (footerStart <= headerHeight) {
            return;
        }
        Graphics2D g2 = (Graphics2D) graphics.create();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        if (art == null) {
            g2.setColor(new Color(60, 60, 60));
            g2.fillRect(0, 0, width, height);
            g2.setColor(new Color(11, 53, 153));
            g2.fillRect(8, headerHeight, width - 16, footerStart - headerHeight);
            g2.setColor(TEXT);
            g2.setFont(new Font("SansSerif", Font.BOLD, 25));
            g2.drawString("CHECKLIST", CONTENT_INSET, 34);
        } else {
            g2.drawImage(art, 0, 0, width, headerHeight,
                    ART_LEFT, ART_TOP, ART_RIGHT, SCREEN_TOP, null);
            g2.drawImage(art, 0, headerHeight, width, footerStart,
                    ART_LEFT, SCREEN_TOP, ART_RIGHT, SCREEN_BOTTOM, null);
            g2.drawImage(art, 0, footerStart, width, height,
                    ART_LEFT, SCREEN_BOTTOM, ART_RIGHT, ART_BOTTOM, null);
        }
        g2.dispose();
    }

    private static final class AssignmentRow extends JPanel {
        private final String assignmentId;
        private final String assignmentName;
        private final JLabel marker = new JLabel();
        private final JLabel title;

        private AssignmentRow(CodeTask assignment) {
            super(new BorderLayout(8, 0));
            assignmentId = assignment.getAssignmentId();
            assignmentName = assignment.getName().replaceFirst("^Assignment \\d+:\\s*", "")
                    .replaceFirst("\\s*\\(\\d+h\\)$", "");
            title = new JLabel(assignmentName);
            title.setFont(ROW_FONT);
            title.setToolTipText(assignmentName);
            marker.setFont(new Font("Dialog", Font.PLAIN, 15));
            marker.setPreferredSize(new Dimension(16, 20));
            setOpaque(false);
            setAlignmentX(LEFT_ALIGNMENT);
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
            setPreferredSize(new Dimension(244, 22));
            add(marker, BorderLayout.WEST);
            add(title, BorderLayout.CENTER);
        }

        void setCompleted(boolean completed) {
            marker.setText(completed ? "\u2713" : "\u25a1");
            marker.setForeground(completed ? DONE_MARK : SECTION_TEXT);
            title.setForeground(completed ? DONE_MARK : TEXT);
            title.getAccessibleContext().setAccessibleName(assignmentName + (completed ? ", complete" : ", remaining"));
        }
    }
}
