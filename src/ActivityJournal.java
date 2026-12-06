import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultCaret;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;

final class ActivityJournal extends JPanel {
    private final JTextPane entries = new JTextPane();
    private final JScrollPane scroll = new JScrollPane(entries);
    private final SimpleAttributeSet bodyStyle = new SimpleAttributeSet();
    private final SimpleAttributeSet dateStyle = new SimpleAttributeSet();
    private boolean followingLatest;

    ActivityJournal() {
        super(new BorderLayout(0, 8));
        setBackground(JournalTheme.PANEL);
        setPreferredSize(new Dimension(0, 132));
        setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(JournalTheme.RULE),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));

        JLabel title = new JLabel("Activity Log");
        title.setForeground(JournalTheme.TEXT);
        title.setFont(JournalTheme.display(27));
        title.setLabelFor(entries);
        JButton latest = new JButton("Latest");
        latest.setFont(JournalTheme.mono(13));
        latest.setForeground(JournalTheme.TEXT);
        latest.setBackground(JournalTheme.SURFACE);
        latest.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(JournalTheme.RULE),
                BorderFactory.createEmptyBorder(3, 8, 3, 8)));
        latest.addActionListener(event -> followLatest());
        JPanel header = new JPanel(new BorderLayout(8, 0));
        header.setOpaque(false);
        header.add(title, BorderLayout.WEST);
        header.add(latest, BorderLayout.EAST);

        entries.setEditable(false);
        entries.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 15));
        entries.setForeground(JournalTheme.TEXT);
        entries.setBackground(JournalTheme.PANEL);
        StyleConstants.setFontFamily(bodyStyle, Font.SANS_SERIF);
        StyleConstants.setFontSize(bodyStyle, 15);
        StyleConstants.setForeground(bodyStyle, JournalTheme.TEXT);
        StyleConstants.setFontFamily(dateStyle, JournalTheme.mono(12).getFamily());
        StyleConstants.setFontSize(dateStyle, 12);
        StyleConstants.setForeground(dateStyle, JournalTheme.BRASS);
        entries.setBorder(BorderFactory.createEmptyBorder(8, 1, 0, 9));
        ((DefaultCaret) entries.getCaret()).setUpdatePolicy(DefaultCaret.NEVER_UPDATE);
        scroll.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, JournalTheme.RULE));
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setUnitIncrement(20);
        JournalTheme.styleScrollbar(scroll.getVerticalScrollBar());

        add(header, BorderLayout.NORTH);
        add(scroll, BorderLayout.CENTER);
    }

    void clear() {
        entries.setText("");
        scroll.getVerticalScrollBar().setValue(0);
    }

    void append(String heading, String message) {
        JScrollBar bar = scroll.getVerticalScrollBar();
        boolean nearEnd = bar.getMaximum() - bar.getVisibleAmount() - bar.getValue() <= 12;
        StyledDocument document = entries.getStyledDocument();
        try {
            if (!heading.isEmpty()) {
                int dateStart = document.getLength();
                document.insertString(dateStart, heading + "\n", dateStyle);
                SimpleAttributeSet dateSpacing = new SimpleAttributeSet();
                StyleConstants.setSpaceBelow(dateSpacing, 3f);
                document.setParagraphAttributes(dateStart, heading.length(), dateSpacing, true);
            }
            int entryStart = document.getLength();
            document.insertString(entryStart, message + "\n", bodyStyle);
            SimpleAttributeSet spacing = new SimpleAttributeSet();
            StyleConstants.setLineSpacing(spacing, 0.16f);
            StyleConstants.setSpaceBelow(spacing, 12f);
            document.setParagraphAttributes(entryStart, message.length(), spacing, true);
        } catch (BadLocationException exception) {
            throw new IllegalStateException("Could not add activity entry", exception);
        }
        if (nearEnd) {
            followLatest();
        }
    }

    private void followLatest() {
        if (!followingLatest) {
            followingLatest = true;
            SwingUtilities.invokeLater(() -> {
                scroll.validate();
                JScrollBar bar = scroll.getVerticalScrollBar();
                bar.setValue(bar.getMaximum());
                followingLatest = false;
            });
        }
    }
}
