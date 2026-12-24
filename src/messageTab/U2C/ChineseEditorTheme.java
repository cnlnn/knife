package messageTab.U2C;

import java.awt.Color;
import java.awt.event.HierarchyEvent;
import java.io.IOException;
import java.io.InputStream;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.text.DefaultHighlighter;

import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.Theme;

/** Keeps the RSyntaxTextArea palette in step with the host Swing theme. */
final class ChineseEditorTheme {
    private static final Logger LOGGER = Logger.getLogger(ChineseEditorTheme.class.getName());
    private final RSyntaxTextArea editor;
    private final JTextField hostField;
    private boolean pending;

    static ChineseEditorTheme install(RSyntaxTextArea editor, JTextField hostField) {
        return new ChineseEditorTheme(editor, hostField);
    }

    private ChineseEditorTheme(RSyntaxTextArea editor, JTextField hostField) {
        this.editor = editor;
        this.hostField = hostField;

        // The ordinary search field receives Burp's UI customization.
        // Defer application until the host has finished updating its Swing tree.
        hostField.addPropertyChangeListener("background", e -> scheduleRefresh());
        hostField.addPropertyChangeListener("UI", e -> scheduleRefresh());
        editor.addPropertyChangeListener("UI", e -> scheduleRefresh());
        hostField.addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && hostField.isShowing()) {
                scheduleRefresh();
            }
        });

        scheduleRefresh();
    }

    private void scheduleRefresh() {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(this::scheduleRefresh);
            return;
        }
        if (pending) {
            return;
        }
        pending = true;
        SwingUtilities.invokeLater(() -> {
            pending = false;
            refresh();
        });
    }

    private void refresh() {
        Color background = hostField.getBackground();
        if (background == null) {
            background = UIManager.getColor("TextField.background");
        }
        String name = isDark(background) ? "dark" : "default";
        String path = "/org/fife/ui/rsyntaxtextarea/themes/" + name + ".xml";
        try (InputStream in = Theme.class.getResourceAsStream(path)) {
            if (in == null) {
                LOGGER.warning("Missing editor theme: " + name);
                return;
            }
            // Keep Burp's configured editor font and size.
            Theme.load(in, editor.getFont()).apply(editor);
            editor.repaint();
        } catch (IOException ex) {
            LOGGER.log(Level.WARNING, "Unable to apply editor theme", ex);
        }
    }

    static boolean isDark(Color color) {
        return color != null && (0.2126 * color.getRed() + 0.7152 * color.getGreen()
                + 0.0722 * color.getBlue()) < 128;
    }

    DefaultHighlighter.DefaultHighlightPainter searchPainter() {
        // Existing matches also acquire the new palette after a theme change.
        return new DefaultHighlighter.DefaultHighlightPainter(null) {
            @Override
            public Color getColor() {
                return editor.getMarkAllHighlightColor();
            }
        };
    }
}
