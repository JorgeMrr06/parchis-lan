package mx.parchis;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

final class UITheme {
    static final Color NAVY = new Color(21, 43, 68);
    static final Color NAVY_LIGHT = new Color(34, 62, 93);
    static final Color BLUE = new Color(38, 116, 244);
    static final Color BLUE_DARK = new Color(27, 96, 215);
    static final Color TEXT = new Color(32, 51, 76);
    static final Color MUTED = new Color(112, 130, 151);
    static final Color LINE = new Color(222, 232, 243);
    static final Color BG = new Color(244, 248, 252);
    static final Color GREEN = new Color(43, 170, 109);
    static final Font NORMAL = new Font("Segoe UI", Font.PLAIN, 14);
    static final Font MEDIUM = new Font("Segoe UI", Font.PLAIN, 15);
    static final Font SEMIBOLD = new Font("Segoe UI", Font.BOLD, 14);
    static final Font TITLE = new Font("Segoe UI", Font.BOLD, 25);
    static final Font SUBTITLE = new Font("Segoe UI", Font.BOLD, 18);

    private UITheme() {}

    static JLabel label(String text, int size, boolean bold, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(new Font("Segoe UI", bold ? Font.BOLD : Font.PLAIN, size));
        label.setForeground(color);
        return label;
    }

    static JLabel centered(String text, int size, boolean bold, Color color) {
        JLabel label = label(text, size, bold, color);
        label.setHorizontalAlignment(SwingConstants.CENTER);
        return label;
    }

    static JPanel card() {
        return new CardPanel();
    }

    static void styleField(JTextField field) {
        field.setFont(MEDIUM);
        field.setForeground(TEXT);
        field.setCaretColor(BLUE);
        field.setBackground(Color.WHITE);
        field.setBorder(BorderFactory.createCompoundBorder(
                new RoundedBorder(LINE, 10),
                BorderFactory.createEmptyBorder(9, 12, 9, 12)));
        field.setPreferredSize(new java.awt.Dimension(260, 42));
    }

    static ActionButton button(String text, boolean primary) {
        return new ActionButton(text, primary);
    }

    static final class ActionButton extends JButton {
        private final boolean primary;

        ActionButton(String text, boolean primary) {
            super(text);
            this.primary = primary;
            setFont(SEMIBOLD);
            setForeground(primary ? Color.WHITE : TEXT);
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(10, 18, 10, 18));
            setPreferredSize(new java.awt.Dimension(150, 42));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color fill = primary ? BLUE : new Color(238, 244, 250);
            if (!isEnabled()) fill = new Color(206, 216, 228);
            else if (getModel().isPressed()) fill = primary ? BLUE_DARK : new Color(223, 232, 241);
            else if (getModel().isRollover()) fill = primary ? new Color(56, 132, 250) : new Color(230, 239, 248);
            g.setColor(fill);
            g.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    static final class NavButton extends JButton {
        private boolean selected;

        NavButton(String text) {
            super(text);
            setFont(MEDIUM);
            setHorizontalAlignment(SwingConstants.LEFT);
            setForeground(new Color(216, 229, 244));
            setFocusPainted(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 12));
            setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
            setPreferredSize(new java.awt.Dimension(190, 44));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { repaint(); }
                @Override public void mouseExited(MouseEvent e) { repaint(); }
            });
        }

        @Override
        public void setSelected(boolean selected) {
            this.selected = selected;
            setForeground(selected ? Color.WHITE : new Color(216, 229, 244));
            setFont(selected ? UITheme.SEMIBOLD : UITheme.MEDIUM);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (selected) {
                g.setColor(NAVY_LIGHT);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
                g.setColor(BLUE);
                g.fillRoundRect(0, 8, 4, getHeight() - 16, 4, 4);
            } else if (getModel().isRollover()) {
                g.setColor(new Color(255, 255, 255, 18));
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
            }
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    static final class ColorChoice extends JButton {
        private final PlayerColor color;
        private boolean chosen;

        ColorChoice(PlayerColor color) {
            this.color = color;
            setText(color.label);
            setFont(SEMIBOLD);
            setForeground(TEXT);
            setFocusPainted(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setOpaque(false);
            setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
            setPreferredSize(new java.awt.Dimension(122, 44));
        }

        void setChosen(boolean chosen) {
            this.chosen = chosen;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(chosen ? color.tint : Color.WHITE);
            g.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
            g.setColor(chosen ? color.paint : LINE);
            g.setStroke(new BasicStroke(chosen ? 2f : 1f));
            g.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 12, 12);
            g.setColor(color.paint);
            g.fillOval(12, (getHeight() - 14) / 2, 14, 14);
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    static final class RoundedBorder extends javax.swing.border.AbstractBorder {
        private final Color color;
        private final int radius;

        RoundedBorder(Color color, int radius) {
            this.color = color;
            this.radius = radius;
        }

        @Override
        public void paintBorder(java.awt.Component c, Graphics graphics, int x, int y, int width, int height) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(color);
            g.drawRoundRect(x, y, width - 1, height - 1, radius, radius);
            g.dispose();
        }
    }

    private static final class CardPanel extends JPanel {
        CardPanel() {
            setOpaque(false);
            setBorder(BorderFactory.createCompoundBorder(
                    new RoundedBorder(LINE, 16),
                    BorderFactory.createEmptyBorder(20, 22, 20, 22)));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(Color.WHITE);
            g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
            g.dispose();
        }
    }
}
