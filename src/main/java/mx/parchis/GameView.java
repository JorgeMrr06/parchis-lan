package mx.parchis;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.util.ArrayList;
import java.util.List;

final class GameView extends JPanel {
    private final Runnable onLeave;
    private final GameBoardPanel board;
    private final DiceView die = new DiceView();
    private final JLabel roomLabel = UITheme.label("SALA ----", 12, true, UITheme.BLUE);
    private final JLabel turnLabel = UITheme.label("Esperando turno…", 16, true, UITheme.TEXT);
    private final JLabel diceResult = UITheme.label("Lanza el dado para comenzar.", 12, false, UITheme.MUTED);
    private final JLabel selectionLabel = UITheme.label("Selecciona una ficha del tablero.", 12, false, UITheme.MUTED);
    private final JLabel topStatus = UITheme.label(" ", 12, true, UITheme.MUTED);
    private final JTextArea message = new JTextArea(3, 20);
    private final JPanel roster = new JPanel();
    private final UITheme.ActionButton rollButton = UITheme.button("Lanzar dado", true);
    private final UITheme.ActionButton moveButton = UITheme.button("Mover ficha", true);
    private final UITheme.ActionButton endButton = UITheme.button("Terminar turno", false);
    private GameSnapshot state;
    private GameClient client;
    private List<Integer> legal = List.of();
    private int selected = -1;
    private int lastDice;
    private boolean lastHasRolled;

    GameView(Runnable onLeave) {
        this.onLeave = onLeave;
        setOpaque(false);
        setLayout(new BorderLayout(14, 0));
        board = new GameBoardPanel(this::selectPiece);
        JPanel boardCard = UITheme.card();
        boardCard.setLayout(new BorderLayout());
        boardCard.setBorder(BorderFactory.createCompoundBorder(
                new UITheme.RoundedBorder(UITheme.LINE, 18),
                BorderFactory.createEmptyBorder(9, 9, 9, 9)));
        boardCard.add(board, BorderLayout.CENTER);
        add(boardCard, BorderLayout.CENTER);

        JPanel side = new JPanel(new BorderLayout(0, 12));
        side.setOpaque(false);
        side.setPreferredSize(new Dimension(305, 0));
        side.add(buildInfoCard(), BorderLayout.NORTH);
        JScrollPane controls = new JScrollPane(buildControlCard(),
                JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        controls.setBorder(BorderFactory.createEmptyBorder());
        controls.setOpaque(false);
        controls.getViewport().setOpaque(false);
        side.add(controls, BorderLayout.CENTER);
        side.add(buildLeaveRow(), BorderLayout.SOUTH);
        add(side, BorderLayout.EAST);
    }

    private JPanel buildInfoCard() {
        JPanel card = UITheme.card();
        card.setLayout(new BorderLayout(0, 9));
        card.setBorder(BorderFactory.createCompoundBorder(
                new UITheme.RoundedBorder(UITheme.LINE, 16),
                BorderFactory.createEmptyBorder(12, 14, 12, 14)));
        JPanel top = new JPanel(new BorderLayout(8, 0));
        top.setOpaque(false);
        top.add(roomLabel, BorderLayout.WEST);
        top.add(topStatus, BorderLayout.EAST);
        card.add(top, BorderLayout.NORTH);
        JPanel body = new JPanel();
        body.setOpaque(false);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.add(turnLabel);
        body.add(Box.createVerticalStrut(6));
        body.add(UITheme.label("TURNO ACTUAL", 9, true, UITheme.MUTED));
        card.add(body, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildControlCard() {
        JPanel card = UITheme.card();
        card.setLayout(new BorderLayout(0, 10));
        card.setBorder(BorderFactory.createCompoundBorder(
                new UITheme.RoundedBorder(UITheme.LINE, 16),
                BorderFactory.createEmptyBorder(12, 14, 12, 14)));
        JPanel heading = new JPanel();
        heading.setOpaque(false);
        heading.setLayout(new BoxLayout(heading, BoxLayout.Y_AXIS));
        heading.add(UITheme.label("Tu jugada", 17, true, UITheme.TEXT));
        heading.add(Box.createVerticalStrut(5));
        JPanel dieRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        dieRow.setOpaque(false);
        dieRow.add(die);
        JPanel resultBox = new JPanel();
        resultBox.setOpaque(false);
        resultBox.setLayout(new BoxLayout(resultBox, BoxLayout.Y_AXIS));
        resultBox.add(UITheme.label("DADO", 9, true, UITheme.MUTED));
        resultBox.add(Box.createVerticalStrut(5));
        resultBox.add(diceResult);
        dieRow.add(resultBox);
        heading.add(dieRow);
        card.add(heading, BorderLayout.NORTH);

        JPanel center = new JPanel();
        center.setOpaque(false);
        center.setLayout(new BoxLayout(center, BoxLayout.Y_AXIS));
        center.add(UITheme.label("JUGADORES", 10, true, UITheme.MUTED));
        center.add(Box.createVerticalStrut(5));
        roster.setOpaque(false);
        roster.setLayout(new BoxLayout(roster, BoxLayout.Y_AXIS));
        center.add(roster);
        center.add(Box.createVerticalStrut(6));
        selectionLabel.setBorder(BorderFactory.createCompoundBorder(
                new UITheme.RoundedBorder(UITheme.LINE, 9),
                BorderFactory.createEmptyBorder(6, 9, 6, 9)));
        center.add(selectionLabel);
        center.add(Box.createVerticalStrut(5));
        message.setEditable(false);
        message.setLineWrap(true);
        message.setWrapStyleWord(true);
        message.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        message.setForeground(UITheme.TEXT);
        message.setBackground(new Color(242, 247, 252));
        message.setBorder(BorderFactory.createEmptyBorder(8, 9, 8, 9));
        message.setFocusable(false);
        JScrollPane messageScroll = new JScrollPane(message);
        messageScroll.setBorder(BorderFactory.createEmptyBorder());
        messageScroll.setOpaque(false);
        messageScroll.setPreferredSize(new Dimension(255, 54));
        center.add(messageScroll);
        card.add(center, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new GridLayout(0, 1, 0, 5));
        buttons.setOpaque(false);
        rollButton.setPreferredSize(new Dimension(260, 38));
        rollButton.addActionListener(this::roll);
        moveButton.setPreferredSize(new Dimension(260, 38));
        moveButton.addActionListener(e -> move());
        endButton.setPreferredSize(new Dimension(260, 36));
        endButton.addActionListener(e -> { if (client != null) client.endTurn(); });
        buttons.add(rollButton);
        buttons.add(moveButton);
        buttons.add(endButton);
        card.add(buttons, BorderLayout.SOUTH);
        return card;
    }

    private JPanel buildLeaveRow() {
        JPanel row = new JPanel(new BorderLayout());
        row.setOpaque(false);
        JLabel hint = UITheme.label("Las reglas se validan en el anfitrión.", 10, false, UITheme.MUTED);
        row.add(hint, BorderLayout.WEST);
        UITheme.ActionButton leave = UITheme.button("Abandonar", false);
        leave.setPreferredSize(new Dimension(118, 38));
        leave.addActionListener(e -> {
            if (state != null && "PLAYING".equals(state.status)) {
                int answer = JOptionPane.showConfirmDialog(this, "¿Quieres abandonar la partida? Tus fichas se retirarán.",
                        "Abandonar partida", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                if (answer != JOptionPane.YES_OPTION) return;
            }
            onLeave.run();
        });
        row.add(leave, BorderLayout.EAST);
        return row;
    }

    private void roll(ActionEvent ignored) {
        if (client == null) return;
        die.animatePending();
        client.roll();
    }

    private void move() {
        if (client != null && selected >= 0) client.move(selected);
    }

    private void selectPiece(int piece) {
        selected = piece;
        if (state != null) board.setState(state, state.yourPlayerId, legal, selected);
        refreshControls();
    }

    void setSnapshot(GameSnapshot next, GameClient client) {
        this.state = next;
        this.client = client;
        this.legal = GameRules.legalMoves(next, next.yourPlayerId);
        if (!legal.contains(selected)) selected = -1;
        board.setState(next, next.yourPlayerId, legal, selected);
        if (next.diceValue > 0 && next.hasRolled && (!lastHasRolled || next.diceValue != lastDice))
            die.animateTo(next.diceValue);
        else die.setValue(next.diceValue);
        lastDice = next.diceValue;
        lastHasRolled = next.hasRolled;
        roomLabel.setText("SALA  " + next.roomCode);
        message.setText(next.message == null ? "" : next.message);
        message.setCaretPosition(0);
        PlayerSnapshot current = next.currentPlayer();
        boolean myTurn = current != null && current.id.equals(next.yourPlayerId)
                && "PLAYING".equals(next.status);
        if ("FINISHED".equals(next.status)) {
            turnLabel.setText(current == null ? "Partida finalizada" : current.name + " ganó");
            topStatus.setText("PARTIDA FINALIZADA");
            topStatus.setForeground(UITheme.GREEN);
        } else if (current != null) {
            turnLabel.setText(myTurn ? "Es tu turno" : "Turno de " + current.name);
            topStatus.setText(myTurn ? "TU TURNO" : "EN JUEGO");
            topStatus.setForeground(myTurn ? UITheme.BLUE : UITheme.MUTED);
        }
        if (!"PLAYING".equals(next.status)) {
            diceResult.setText("Tirada " + next.diceValue);
        } else if (next.hasRolled) {
            diceResult.setText("Resultado: " + next.diceValue);
        } else if (myTurn && next.diceValue == 6) {
            diceResult.setText("¡Tienes tiro extra!");
        } else {
            diceResult.setText(myTurn ? "Listo para lanzar" : "Espera tu turno");
        }
        selectionLabel.setText(selected < 0 ? "Selecciona una ficha del tablero."
                : "Ficha " + (selected + 1) + " seleccionada");
        updateRoster(next);
        refreshControls();
    }

    private void refreshControls() {
        if (state == null) return;
        PlayerSnapshot current = state.currentPlayer();
        boolean myTurn = current != null && current.id.equals(state.yourPlayerId)
                && "PLAYING".equals(state.status);
        boolean finished = "FINISHED".equals(state.status);
        rollButton.setVisible(!finished);
        moveButton.setVisible(!finished);
        endButton.setVisible(!finished && myTurn && state.hasRolled && legal.isEmpty());
        rollButton.setEnabled(myTurn && !state.hasRolled);
        moveButton.setEnabled(myTurn && state.hasRolled && legal.contains(selected));
        if (myTurn && !state.hasRolled && state.diceValue == 6) rollButton.setText("Lanzar otra vez");
        else rollButton.setText("Lanzar dado");
        if (finished) {
            selectionLabel.setText("La partida ha terminado.");
            diceResult.setText("Resultado final");
        }
    }

    private void updateRoster(GameSnapshot next) {
        roster.removeAll();
        for (PlayerSnapshot player : next.players) {
            boolean active = player.id.equals(next.currentPlayerId) && "PLAYING".equals(next.status);
            JPanel row = new JPanel(new BorderLayout(8, 0));
            row.setOpaque(true);
            row.setBackground(active ? new Color(239, 246, 255) : Color.WHITE);
            row.setBorder(BorderFactory.createCompoundBorder(new UITheme.RoundedBorder(
                            active ? new Color(190, 217, 251) : UITheme.LINE, 9),
                    BorderFactory.createEmptyBorder(6, 8, 6, 8)));
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
            JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 7, 0));
            left.setOpaque(false);
            JLabel dot = UITheme.centered("●", 12, true, player.color.paint);
            JLabel name = UITheme.label(player.name + (player.id.equals(next.yourPlayerId) ? " (tú)" : ""),
                    11, active, UITheme.TEXT);
            left.add(dot);
            left.add(name);
            row.add(left, BorderLayout.WEST);
            JLabel progress = UITheme.label(player.arrived() + "/4", 10, true, UITheme.MUTED);
            row.add(progress, BorderLayout.EAST);
            roster.add(row);
            roster.add(Box.createVerticalStrut(3));
        }
        roster.revalidate();
        roster.repaint();
    }

    private static final class DiceView extends JPanel {
        private int value;
        private int target;
        private Timer timer;

        DiceView() {
            setOpaque(false);
            setPreferredSize(new Dimension(82, 82));
            setMinimumSize(new Dimension(82, 82));
        }

        void setValue(int value) {
            this.value = value;
            this.target = value;
            repaint();
        }

        void animatePending() {
            animateTo(0);
        }

        void animateTo(int value) {
            target = value;
            if (timer != null && timer.isRunning()) timer.stop();
            long started = System.currentTimeMillis();
            timer = new Timer(70, event -> {
                if (value == 0) {
                    if (System.currentTimeMillis() - started > 900) {
                        this.value = 0;
                        timer.stop();
                    } else {
                        this.value = 1 + (int) (Math.random() * 6);
                    }
                } else if (System.currentTimeMillis() - started > 520) {
                    this.value = value;
                    timer.stop();
                } else {
                    this.value = 1 + (int) (Math.random() * 6);
                }
                repaint();
            });
            timer.start();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int size = Math.min(getWidth(), getHeight()) - 5;
            int x = (getWidth() - size) / 2, y = (getHeight() - size) / 2;
            g.setColor(new Color(205, 219, 235, 95));
            g.fillRoundRect(x + 2, y + 4, size, size, 17, 17);
            g.setColor(Color.WHITE);
            g.fillRoundRect(x, y, size, size, 17, 17);
            g.setColor(new Color(221, 232, 244));
            g.drawRoundRect(x, y, size - 1, size - 1, 17, 17);
            if (value >= 1 && value <= 6) {
                g.setColor(UITheme.BLUE);
                int centerX = x + size / 2, centerY = y + size / 2;
                int dx = size / 4, dy = size / 4;
                if (value == 1 || value == 3 || value == 5) pip(g, centerX, centerY);
                if (value >= 2) {
                    pip(g, centerX - dx, centerY - dy);
                    pip(g, centerX + dx, centerY + dy);
                }
                if (value >= 4) {
                    pip(g, centerX + dx, centerY - dy);
                    pip(g, centerX - dx, centerY + dy);
                }
                if (value == 6) {
                    pip(g, centerX - dx, centerY);
                    pip(g, centerX + dx, centerY);
                }
            } else {
                g.setFont(new Font("Segoe UI", Font.BOLD, 10));
                g.setColor(UITheme.MUTED);
                String start = "LANZA";
                java.awt.FontMetrics metrics = g.getFontMetrics();
                g.drawString(start, (getWidth() - metrics.stringWidth(start)) / 2, getHeight() / 2 + 4);
            }
            g.dispose();
        }

        private void pip(Graphics2D g, int x, int y) {
            g.fillOval(x - 4, y - 4, 8, 8);
        }
    }
}
