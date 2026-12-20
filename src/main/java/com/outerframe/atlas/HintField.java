package com.outerframe.atlas;

import java.awt.*;
import java.awt.event.*;
import java.util.function.*;
import javax.swing.*;
import javax.swing.event.*;
import javax.swing.text.*;
import lombok.*;

/** A single place field with a painted search hint and a trailing clear action. */
@RequiredArgsConstructor
class HintField extends JTextField {
    static final Color HINT = new Color(0xd6c9ac);
    static final int GLYPH_SPACE = 18;
    private static final Image MAGNIFIER = PoiIcons.icon(14, "ALL");

    final Supplier<String> hint;
    /** Run once the cross has emptied the field. */
    Runnable cleared = () -> {};

    {
        addMouseListener(new MouseAdapter() {
            public void mousePressed(MouseEvent e) {
                if (!getText().isEmpty() && e.getX() >= getWidth() - getInsets().right) {
                    setText("");
                    cleared.run();
                }
            }
        });
    }

    @Override protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Insets insets = getInsets();
        Graphics2D g2 = (Graphics2D) g.create();
        GameSkin.crisp(g2);
        // This is part of the field. Its entire leading edge gets the ordinary text cursor and focus.
        Composite original = g2.getComposite();
        g2.setComposite(AlphaComposite.SrcOver.derive(0.78f));
        g2.drawImage(MAGNIFIER, insets.left - GLYPH_SPACE, (getHeight() - MAGNIFIER.getHeight(null)) / 2, null);
        g2.setComposite(original);
        if (!getText().isEmpty()) {
            g2.setColor(HINT);
            PoiIcons.glyph(g2, "CLEAR", getWidth() - insets.right + GLYPH_SPACE / 2, getHeight() / 2);
        } else if (!isFocusOwner()) {
            int room = getWidth() - insets.left - 7;
            String prompt = hint.get();
            FontMetrics fm = g2.getFontMetrics();
            if (fm.stringWidth(prompt) > room) prompt = "Search...";
            if (fm.stringWidth(prompt) <= room) {
                GameSkin.text(g2, prompt, insets.left, getHeight() / 2, HINT);
            }
        }
        g2.dispose();
    }

    static void onEdit(JTextComponent field, Runnable edited) {
        field.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) {
                edited.run();
            }

            public void removeUpdate(DocumentEvent e) {
                edited.run();
            }

            public void changedUpdate(DocumentEvent e) {
                edited.run();
            }
        });
    }

    /** A key of a focused field: {@code action} when {@code when} holds, else the key is left to the window. */
    static void bind(JComponent field, int key, String name, Runnable action, BooleanSupplier when) {
        field.getInputMap().put(KeyStroke.getKeyStroke(key, 0), name);
        field.getActionMap().put(name, new AbstractAction() {
            public boolean isEnabled() {
                return when.getAsBoolean();
            }

            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }
}
