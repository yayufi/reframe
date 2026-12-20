package com.outerframe.atlas;

import static com.outerframe.atlas.MapSidebar.*;
import static javax.swing.BorderFactory.*;
import java.awt.*;
import javax.swing.*;
import javax.swing.plaf.basic.*;

/** Local painters for the map's filters and search results. */
final class SidebarSkin {
    private static final Color WOOD = new Color(0x594f3e);
    private static final Color LIP = new Color(0x897c63), EDGE = new Color(0x15120e);
    private static final Color TICK = new Color(0x79ce44), TICK_LIGHT = new Color(0xbded71);
    private static final Font REGULAR = GameSkin.BODY;

    /** One-pixel bevels leave enough room even on the small stepper arrows. */
    private static void bevel(Graphics g, int w, int h, boolean inset, boolean hot) {
        g.setColor(EDGE);
        g.drawRect(0, 0, w - 1, h - 1);
        g.setColor(inset ? INK : hot ? BRONZE : LIP);
        g.drawLine(1, 1, w - 2, 1);
        g.drawLine(1, 1, 1, h - 2);
        g.setColor(inset ? hot ? BRONZE : LIP : INK);
        g.drawLine(1, h - 2, w - 2, h - 2);
        g.drawLine(w - 2, 1, w - 2, h - 2);
        g.setColor(inset ? hot ? SHADE : INK : hot ? LIP : WOOD);
        g.fillRect(2, 2, w - 4, h - 4);
    }

    private static final Icon MARK = new Icon() {
        public int getIconWidth() { return 14; }
        public int getIconHeight() { return 14; }

        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            var model = ((JCheckBox) component).getModel();
            Graphics2D g = (Graphics2D) graphics.create(x, y, 14, 14);
            try {
                GameSkin.crisp(g);
                bevel(g, 14, 14, true, model.isRollover());
                if (Boolean.TRUE.equals(((JCheckBox) component).getClientProperty("mixed"))) {
                    g.setColor(GOLD);
                    g.fillRect(3, 6, 8, 3);
                } else if (model.isSelected()) {
                    for (int i = 3; i >= 0; i--) {
                        g.setColor(i == 3 ? EDGE : !model.isEnabled() ? BRONZE : i == 0 ? TICK_LIGHT : TICK);
                        g.drawLine(3, 6 + i, 5, 8 + i);
                        g.drawLine(5, 8 + i, 10, 3 + i);
                    }
                }
            } finally {
                g.dispose();
            }
        }
    };

    private static JButton arrow(int direction) {
        var arrow = new BasicArrowButton(direction) {
            @Override public void paint(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                try {
                    int w = getWidth(), h = getHeight();
                    GameSkin.crisp(g);
                    var model = getModel();
                    boolean down = model.isPressed() && model.isArmed();
                    int offset = down ? 1 : 0;
                    bevel(g, w, h, down, model.isRollover());
                    g.translate(w / 2 + offset, h / 2 + offset);
                    // Start with the downward arrow used by the game's dropdown, then turn it as needed.
                    g.rotate((getDirection() - SOUTH) * Math.PI / 4);
                    int r = Math.max(1, Math.min(5, (Math.min(w, h) - 4) / 2));
                    g.setColor(!model.isEnabled() ? SHADE : down ? GOLD : EDGE);
                    g.fillRect(-1, -r, 3, r + 1);
                    for (int i = 0; i <= r; i++) {
                        g.drawLine(i - r, i, r - i, i);
                    }
                } finally {
                    g.dispose();
                }
            }
        };
        arrow.setRolloverEnabled(true);
        return arrow;
    }

    static void scrollBar(JScrollBar bar) {
        bar.setUI(new BasicScrollBarUI() {
            @Override protected JButton createDecreaseButton(int direction) { return arrow(direction); }
            @Override protected JButton createIncreaseButton(int direction) { return arrow(direction); }

            @Override protected void configureScrollBarColors() {
                trackColor = INK;
                trackHighlightColor = SHADE;
                thumbColor = WOOD;
                thumbDarkShadowColor = SHADE;
                thumbHighlightColor = BRONZE;
                thumbLightShadowColor = WOOD;
            }
        });
        bar.setUnitIncrement(16);
    }

    /** Swing lays out and clips the text, keeping room for icons. HTML keeps its normal Swing renderer. */
    private static void paintLabel(Graphics graphics, AbstractButton button, Rectangle bounds, String text) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setFont(button.getFont());
            Color color = !button.isEnabled() ? GameSkin.UNAVAILABLE
                : button.getModel().isRollover() ? Color.WHITE : button.getForeground();
            GameSkin.text(g, text, bounds.x, bounds.y + bounds.height / 2, color);
        } finally {
            g.dispose();
        }
    }

    static void apply(Component widget) {
        if (widget instanceof MapSidebar.RuneButton) {
            return; // Already paints its own skin and focus states.
        }
        if (widget instanceof JCheckBox) {
            JCheckBox box = (JCheckBox) widget;
            if (box.getIcon() != null && box.getIcon() != MARK) {
                return;
            }
            box.setUI(new BasicCheckBoxUI() {
                @Override public void paint(Graphics g, JComponent c) {
                    JCheckBox row = (JCheckBox) c;
                    Icon icon = (Icon) row.getClientProperty("keyPicture");
                    if (icon == null) {
                        super.paint(g, c);
                        return;
                    }
                    int w = row.getWidth(), h = row.getHeight();
                    if (row.getModel().isRollover() || row.getModel().isPressed()) {
                        g.setColor(row.getModel().isPressed() ? INK : WOOD);
                        g.fillRect(0, 0, w, h);
                    }
                    MARK.paintIcon(row, g, 2, (h - 14) / 2);
                    icon.paintIcon(row, g, 26 - icon.getIconWidth() / 2, (h - icon.getIconHeight()) / 2);
                    var bounds = new Rectangle(36, 0, Math.max(0, w - 38), h);
                    var label = new Rectangle();
                    String text = SwingUtilities.layoutCompoundLabel(row, g.getFontMetrics(row.getFont()),
                        row.getText(), null, SwingConstants.CENTER, SwingConstants.LEFT,
                        SwingConstants.CENTER, SwingConstants.RIGHT, bounds, new Rectangle(), label, 0);
                    paintLabel(g, row, label, text);
                }

                @Override protected void paintText(Graphics g, AbstractButton button, Rectangle bounds, String text) {
                    paintLabel(g, button, bounds, text);
                }
            });
            box.setIcon(MARK);
            box.setSelectedIcon(MARK);
            box.setRolloverEnabled(true);
            if (!GOLD.equals(box.getForeground())) {
                box.setForeground(PAPER);
            }
            box.setFont(REGULAR);
            if (box.getClientProperty("keyPicture") != null) {
                box.setForeground(box.isSelected() ? GOLD : GameSkin.UNAVAILABLE);
            }
        } else if (widget instanceof JTextField) {
            JTextField field = (JTextField) widget;
            field.setBackground(INK);
            field.setForeground(PAPER);
            field.setCaretColor(GOLD);
            field.setFont(REGULAR);
            field.setBorder(createEmptyBorder(3, 4, 3, 4));
        } else if (widget instanceof JSpinner) {
            JSpinner size = (JSpinner) widget;
            size.setUI(new BasicSpinnerUI() {
                @Override protected Component createPreviousButton() {
                    JButton previous = arrow(SwingConstants.SOUTH);
                    installPreviousButtonListeners(previous);
                    return previous;
                }

                @Override protected Component createNextButton() {
                    JButton next = arrow(SwingConstants.NORTH);
                    installNextButtonListeners(next);
                    return next;
                }
            });
            size.setBorder(createLineBorder(EDGE));
            if (size.getEditor() instanceof JSpinner.DefaultEditor) {
                var number = ((JSpinner.DefaultEditor) size.getEditor()).getTextField();
                apply(number);
                number.setHorizontalAlignment(SwingConstants.CENTER);
                number.setForeground(GOLD);
            }
            size.setPreferredSize(new Dimension(54, 26));
            size.setMaximumSize(size.getPreferredSize());
        } else if (widget instanceof JComboBox) {
            JComboBox<?> choice = (JComboBox<?>) widget;
            choice.setUI(new BasicComboBoxUI() {
                @Override protected JButton createArrowButton() { return arrow(SwingConstants.SOUTH); }
            });
            // Installing the combo UI may have replaced its plain-text renderer.
            SearchResults.plainChoices(choice);
            choice.setBackground(SHADE);
            choice.setForeground(GOLD);
            choice.setFont(REGULAR);
            choice.setBorder(createLineBorder(EDGE));
        } else if (widget instanceof JButton) {
            JButton button = (JButton) widget;
            if (!button.isContentAreaFilled() || !button.isBorderPainted()) {
                return; // Text links keep their own rollover colors and decorations.
            }
            button.setUI(new BasicButtonUI() {
                @Override public void paint(Graphics graphics, JComponent c) {
                    var model = ((AbstractButton) c).getModel();
                    Graphics2D g = (Graphics2D) graphics.create();
                    try {
                        GameSkin.button(g, c.getWidth(), c.getHeight(), false, model.isRollover(),
                            model.isPressed() && model.isArmed(), model.isEnabled());
                    } finally {
                        g.dispose();
                    }
                    super.paint(graphics, c);
                }

                @Override protected void paintText(Graphics g, AbstractButton b, Rectangle bounds, String text) {
                    paintLabel(g, b, bounds, text);
                }
            });
            button.setOpaque(false);
            button.setRolloverEnabled(true);
            button.setFont(LABEL);
            button.setForeground(PAPER);
            button.setBorder(createEmptyBorder(4, 6, 4, 6));
        } else if (widget instanceof JLabel) {
            if (SearchResults.LINK.equals(widget.getForeground())) {
                widget.setForeground(GOLD);
            }
        } else if (widget instanceof JPanel || widget instanceof Box) {
            for (Component child : ((Container) widget).getComponents()) {
                apply(child);
            }
        }
    }
}
