package mx.parchis;

import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;

final class GameBoardPanel extends JPanel {
    private static final int BOARD = 600;
    private static final Point2D.Double[] TRACK = makeTrack();
    private final IntConsumer onSelect;
    private final Map<String, Point2D.Double> displayed = new HashMap<>();
    private final Map<String, Motion> motions = new HashMap<>();
    private final Timer animation;
    private GameSnapshot state;
    private String playerId = "";
    private Set<Integer> legalPieces = Set.of();
    private int selectedPiece = -1;
    private long motionStart;

    GameBoardPanel(IntConsumer onSelect) {
        this.onSelect = onSelect;
        setOpaque(false);
        setPreferredSize(new Dimension(670, 670));
        setMinimumSize(new Dimension(430, 430));
        animation = new Timer(16, e -> updateMotion());
        addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent event) { selectAt(event.getX(), event.getY()); }
        });
    }

    void setState(GameSnapshot next, String myId, List<Integer> legal, int selected) {
        state = next;
        playerId = myId == null ? "" : myId;
        legalPieces = new HashSet<>(legal == null ? List.of() : legal);
        selectedPiece = selected;
        Map<String, Point2D.Double> targets = tokenPositions(next);
        if (displayed.isEmpty()) {
            displayed.putAll(targets);
            motions.clear();
        } else {
            motions.clear();
            for (Map.Entry<String, Point2D.Double> entry : targets.entrySet()) {
                Point2D.Double start = displayed.get(entry.getKey());
                if (start == null) start = entry.getValue();
                Point2D.Double target = entry.getValue();
                if (start.distance(target) > 0.5) motions.put(entry.getKey(), new Motion(start, target));
                else displayed.put(entry.getKey(), target);
            }
            motionStart = System.currentTimeMillis();
            if (!motions.isEmpty()) animation.restart();
        }
        repaint();
    }

    void setSelection(int selected) {
        selectedPiece = selected;
        repaint();
    }

    private void updateMotion() {
        double elapsed = (System.currentTimeMillis() - motionStart) / 280.0;
        double t = Math.min(1.0, Math.max(0.0, elapsed));
        double eased = 1 - Math.pow(1 - t, 3);
        for (Map.Entry<String, Motion> entry : motions.entrySet()) {
            Motion motion = entry.getValue();
            double x = motion.from.x + (motion.to.x - motion.from.x) * eased;
            double y = motion.from.y + (motion.to.y - motion.from.y) * eased;
            displayed.put(entry.getKey(), new Point2D.Double(x, y));
        }
        repaint();
        if (t >= 1.0) {
            for (Map.Entry<String, Motion> entry : motions.entrySet()) displayed.put(entry.getKey(), entry.getValue().to);
            motions.clear();
            animation.stop();
        }
    }

    private void selectAt(int mouseX, int mouseY) {
        if (state == null || !"PLAYING".equals(state.status) || !state.hasRolled
                || !state.currentPlayerId.equals(playerId) || legalPieces.isEmpty()) return;
        double scale = Math.min((getWidth() - 18.0) / BOARD, (getHeight() - 18.0) / BOARD);
        double left = (getWidth() - BOARD * scale) / 2.0;
        double top = (getHeight() - BOARD * scale) / 2.0;
        double x = (mouseX - left) / scale;
        double y = (mouseY - top) / scale;
        PlayerSnapshot mine = state.player(playerId);
        if (mine == null) return;
        int closest = -1;
        double best = 19 * 19;
        for (int piece : legalPieces) {
            Point2D.Double point = displayed.get(tokenKey(mine, piece));
            if (point == null) point = tokenPositions(state).get(tokenKey(mine, piece));
            if (point == null) continue;
            double distance = point.distanceSq(x, y);
            if (distance < best) {
                best = distance;
                closest = piece;
            }
        }
        if (closest >= 0) {
            selectedPiece = closest;
            onSelect.accept(closest);
            repaint();
        }
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        if (state == null) return;
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        double scale = Math.min((getWidth() - 18.0) / BOARD, (getHeight() - 18.0) / BOARD);
        g.translate((getWidth() - BOARD * scale) / 2.0, (getHeight() - BOARD * scale) / 2.0);
        g.scale(scale, scale);

        g.setColor(new Color(209, 221, 234, 110));
        g.fill(new RoundRectangle2D.Double(7, 10, 586, 582, 28, 28));
        g.setColor(new Color(250, 252, 255));
        g.fill(new RoundRectangle2D.Double(6, 5, 588, 582, 25, 25));
        g.setColor(new Color(220, 231, 243));
        g.setStroke(new BasicStroke(1.2f));
        g.draw(new RoundRectangle2D.Double(6, 5, 588, 582, 25, 25));

        drawBase(g, PlayerColor.AZUL, 24, 24);
        drawBase(g, PlayerColor.ROJO, 426, 24);
        drawBase(g, PlayerColor.AMARILLO, 426, 426);
        drawBase(g, PlayerColor.VERDE, 24, 426);
        drawTrack(g);
        drawHomeLanes(g);
        drawCenter(g);
        drawTokens(g);
        g.dispose();
    }

    private void drawBase(Graphics2D g, PlayerColor color, int x, int y) {
        g.setColor(color.tint);
        g.fill(new RoundRectangle2D.Double(x, y, 150, 150, 20, 20));
        g.setColor(color.paint);
        g.setStroke(new BasicStroke(1.4f));
        g.draw(new RoundRectangle2D.Double(x + 0.7, y + 0.7, 148.6, 148.6, 20, 20));
        g.fill(new Ellipse2D.Double(x + 14, y + 12, 9, 9));
        g.setFont(new Font("Segoe UI", Font.BOLD, 11));
        g.setColor(UITheme.TEXT);
        g.drawString(color.label.toUpperCase() + "  ·  CASA", x + 28, y + 21);
        g.setColor(Color.WHITE);
        g.fill(new RoundRectangle2D.Double(x + 17, y + 38, 116, 94, 15, 15));
        g.setColor(new Color(232, 239, 247));
        g.draw(new RoundRectangle2D.Double(x + 17, y + 38, 116, 94, 15, 15));
        int[][] slots = baseSlots(color);
        for (int[] slot : slots) {
            g.setColor(color.tint);
            g.fill(new Ellipse2D.Double(slot[0] - 15, slot[1] - 15, 30, 30));
            g.setColor(new Color(color.paint.getRed(), color.paint.getGreen(), color.paint.getBlue(), 65));
            g.draw(new Ellipse2D.Double(slot[0] - 15, slot[1] - 15, 30, 30));
        }
    }

    private void drawTrack(Graphics2D g) {
        for (int i = 0; i < TRACK.length; i++) {
            Point2D.Double point = TRACK[i];
            PlayerColor startColor = colorForStart(i);
            boolean safe = GameRules.safeCell(i);
            g.setColor(new Color(225, 232, 240));
            g.fill(new Ellipse2D.Double(point.x - 10, point.y - 10, 20, 20));
            g.setColor(Color.WHITE);
            g.fill(new Ellipse2D.Double(point.x - 8.4, point.y - 8.4, 16.8, 16.8));
            g.setColor(new Color(204, 216, 230));
            g.setStroke(new BasicStroke(1f));
            g.draw(new Ellipse2D.Double(point.x - 8.4, point.y - 8.4, 16.8, 16.8));
            if (safe) {
                g.setColor(startColor == null ? new Color(154, 174, 199) : startColor.paint);
                if (startColor != null) {
                    g.fill(new Ellipse2D.Double(point.x - 4.2, point.y - 4.2, 8.4, 8.4));
                } else {
                    drawStar(g, point.x, point.y, 4.6, g.getColor());
                }
            }
        }
        drawDirection(g, 300, 157, 0);
        drawDirection(g, 443, 300, 90);
        drawDirection(g, 300, 443, 180);
        drawDirection(g, 157, 300, 270);
    }

    private void drawHomeLanes(Graphics2D g) {
        for (PlayerColor color : PlayerColor.values()) {
            for (int progress = GameRules.TRACK_LENGTH; progress < GameRules.FINISH; progress++) {
                Point2D.Double point = homeLane(color, progress);
                g.setColor(color.paint);
                g.fill(new RoundRectangle2D.Double(point.x - 10, point.y - 10, 20, 20, 5, 5));
                g.setColor(new Color(255, 255, 255, 115));
                g.draw(new RoundRectangle2D.Double(point.x - 7.8, point.y - 7.8, 15.6, 15.6, 4, 4));
            }
        }
    }

    private void drawCenter(Graphics2D g) {
        double cx = 300, cy = 300, r = 37;
        fillTriangle(g, new double[]{cx, cy, cx - r, cy - r, cx + r, cy - r}, PlayerColor.AZUL.paint);
        fillTriangle(g, new double[]{cx, cy, cx + r, cy - r, cx + r, cy + r}, PlayerColor.ROJO.paint);
        fillTriangle(g, new double[]{cx, cy, cx + r, cy + r, cx - r, cy + r}, PlayerColor.AMARILLO.paint);
        fillTriangle(g, new double[]{cx, cy, cx - r, cy + r, cx - r, cy - r}, PlayerColor.VERDE.paint);
        g.setColor(Color.WHITE);
        g.fill(new Ellipse2D.Double(cx - 22, cy - 22, 44, 44));
        g.setColor(new Color(222, 232, 242));
        g.setStroke(new BasicStroke(1.3f));
        g.draw(new Ellipse2D.Double(cx - 22, cy - 22, 44, 44));
        g.setFont(new Font("Segoe UI", Font.BOLD, 8));
        g.setColor(UITheme.TEXT);
        drawCentered(g, "META", cx, cy + 3);
    }

    private void drawTokens(Graphics2D g) {
        Map<String, Point2D.Double> targets = tokenPositions(state);
        for (PlayerSnapshot player : state.players) {
            for (int piece = 0; piece < player.positions.length; piece++) {
                String key = tokenKey(player, piece);
                Point2D.Double target = displayed.getOrDefault(key, targets.get(key));
                if (target == null) continue;
                boolean canMove = player.id.equals(playerId) && legalPieces.contains(piece);
                boolean selected = player.id.equals(playerId) && selectedPiece == piece;
                drawToken(g, player.color, piece, target, canMove, selected);
            }
        }
    }

    private void drawToken(Graphics2D g, PlayerColor color, int piece, Point2D.Double point,
                           boolean canMove, boolean selected) {
        if (canMove) {
            float pulse = (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 240.0));
            g.setColor(new Color(color.paint.getRed(), color.paint.getGreen(), color.paint.getBlue(),
                    (int) (45 + 60 * pulse)));
            g.fill(new Ellipse2D.Double(point.x - 17, point.y - 17, 34, 34));
        }
        if (selected) {
            g.setColor(new Color(255, 193, 54));
            g.setStroke(new BasicStroke(3));
            g.draw(new Ellipse2D.Double(point.x - 16.5, point.y - 16.5, 33, 33));
        }
        g.setColor(new Color(25, 49, 78, 55));
        g.fill(new Ellipse2D.Double(point.x - 12, point.y - 9, 24, 23));
        g.setColor(Color.WHITE);
        g.fill(new Ellipse2D.Double(point.x - 12, point.y - 12, 24, 24));
        g.setColor(color.paint);
        g.fill(new Ellipse2D.Double(point.x - 9.2, point.y - 9.2, 18.4, 18.4));
        g.setColor(new Color(255, 255, 255, 170));
        g.setStroke(new BasicStroke(1));
        g.draw(new Ellipse2D.Double(point.x - 9.2, point.y - 9.2, 18.4, 18.4));
        g.setFont(new Font("Segoe UI", Font.BOLD, 8));
        g.setColor(Color.WHITE);
        drawCentered(g, Integer.toString(piece + 1), point.x, point.y + 3);
    }

    private Map<String, Point2D.Double> tokenPositions(GameSnapshot snapshot) {
        Map<String, Point2D.Double> result = new LinkedHashMap<>();
        if (snapshot == null) return result;
        Map<Integer, List<TokenRef>> trackGroups = new HashMap<>();
        Map<String, List<TokenRef>> homeGroups = new HashMap<>();
        for (PlayerSnapshot player : snapshot.players) {
            for (int piece = 0; piece < player.positions.length; piece++) {
                int position = player.positions[piece];
                TokenRef ref = new TokenRef(player, piece);
                if (position >= 0 && position < GameRules.TRACK_LENGTH) {
                    int cell = GameRules.trackCell(player.color, position);
                    trackGroups.computeIfAbsent(cell, ignored -> new ArrayList<>()).add(ref);
                } else if (position >= GameRules.TRACK_LENGTH && position < GameRules.FINISH) {
                    String key = player.color.name() + ":" + position;
                    homeGroups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(ref);
                }
            }
        }
        for (PlayerSnapshot player : snapshot.players) {
            for (int piece = 0; piece < player.positions.length; piece++) {
                int position = player.positions[piece];
                Point2D.Double point;
                if (position < 0) {
                    int[] slot = baseSlots(player.color)[piece];
                    point = new Point2D.Double(slot[0], slot[1]);
                } else if (position >= GameRules.FINISH) {
                    point = goalSlot(player.color, piece);
                } else if (position >= GameRules.TRACK_LENGTH) {
                    Point2D.Double lane = homeLane(player.color, position);
                    List<TokenRef> group = homeGroups.get(player.color.name() + ":" + position);
                    point = addOffset(lane, group, player, piece);
                } else {
                    int cell = GameRules.trackCell(player.color, position);
                    Point2D.Double base = TRACK[cell];
                    point = addOffset(base, trackGroups.get(cell), player, piece);
                }
                result.put(tokenKey(player, piece), point);
            }
        }
        return result;
    }

    private Point2D.Double addOffset(Point2D.Double base, List<TokenRef> group, PlayerSnapshot player, int piece) {
        if (group == null || group.size() < 2) return new Point2D.Double(base.x, base.y);
        int slot = 0;
        for (int i = 0; i < group.size(); i++) {
            if (group.get(i).player.id.equals(player.id) && group.get(i).piece == piece) {
                slot = i;
                break;
            }
        }
        double angle = 2 * Math.PI * slot / group.size();
        double radius = group.size() == 2 ? 8 : Math.min(11, 7 + group.size());
        return new Point2D.Double(base.x + Math.cos(angle) * radius, base.y + Math.sin(angle) * radius);
    }

    private static Point2D.Double goalSlot(PlayerColor color, int piece) {
        double[][] centers = {
                {291, 291}, {309, 291}, {309, 309}, {291, 309}
        };
        double x = centers[color.ordinal()][0];
        double y = centers[color.ordinal()][1];
        int col = piece % 2;
        int row = piece / 2;
        return new Point2D.Double(x + (col == 0 ? -4 : 4), y + (row == 0 ? -4 : 4));
    }

    private static int[][] baseSlots(PlayerColor color) {
        int left = color == PlayerColor.AZUL || color == PlayerColor.VERDE ? 24 : 426;
        int top = color == PlayerColor.AZUL || color == PlayerColor.ROJO ? 24 : 426;
        int x1 = left + 48, x2 = left + 102, y1 = top + 76, y2 = top + 116;
        return new int[][]{{x1, y1}, {x2, y1}, {x1, y2}, {x2, y2}};
    }

    private static Point2D.Double homeLane(PlayerColor color, int progress) {
        int step = progress - GameRules.TRACK_LENGTH + 1;
        return switch (color) {
            case AZUL -> new Point2D.Double(300, 180 + step * 20);
            case ROJO -> new Point2D.Double(420 - step * 20, 300);
            case AMARILLO -> new Point2D.Double(300, 420 - step * 20);
            case VERDE -> new Point2D.Double(180 + step * 20, 300);
        };
    }

    private static Point2D.Double[] makeTrack() {
        Point2D.Double[] points = new Point2D.Double[GameRules.TRACK_LENGTH];
        double spacing = 240.0 / 13.0;
        for (int i = 0; i < 13; i++) {
            double offset = (i + 0.5) * spacing;
            points[i] = new Point2D.Double(180 + offset, 180);
            points[13 + i] = new Point2D.Double(420, 180 + offset);
            points[26 + i] = new Point2D.Double(420 - offset, 420);
            points[39 + i] = new Point2D.Double(180, 420 - offset);
        }
        return points;
    }

    private static PlayerColor colorForStart(int cell) {
        for (PlayerColor color : PlayerColor.values()) if (GameRules.startCell(color) == cell) return color;
        return null;
    }

    private static String tokenKey(PlayerSnapshot player, int piece) {
        return player.id + ":" + piece;
    }

    private static void fillTriangle(Graphics2D g, double[] points, Color color) {
        Path2D path = new Path2D.Double();
        path.moveTo(points[0], points[1]);
        path.lineTo(points[2], points[3]);
        path.lineTo(points[4], points[5]);
        path.closePath();
        g.setColor(color);
        g.fill(path);
    }

    private static void drawStar(Graphics2D g, double x, double y, double radius, Color color) {
        Path2D star = new Path2D.Double();
        for (int i = 0; i < 10; i++) {
            double angle = -Math.PI / 2 + i * Math.PI / 5;
            double r = i % 2 == 0 ? radius : radius * 0.45;
            double px = x + Math.cos(angle) * r;
            double py = y + Math.sin(angle) * r;
            if (i == 0) star.moveTo(px, py); else star.lineTo(px, py);
        }
        star.closePath();
        g.setColor(color);
        g.fill(star);
    }

    private static void drawDirection(Graphics2D g, double x, double y, int degrees) {
        Graphics2D arrow = (Graphics2D) g.create();
        arrow.translate(x, y);
        arrow.rotate(Math.toRadians(degrees));
        Path2D path = new Path2D.Double();
        path.moveTo(-5, -4);
        path.lineTo(4, -4);
        path.lineTo(4, -8);
        path.lineTo(12, 0);
        path.lineTo(4, 8);
        path.lineTo(4, 4);
        path.lineTo(-5, 4);
        path.closePath();
        arrow.setColor(new Color(173, 187, 204));
        arrow.fill(path);
        arrow.dispose();
    }

    private static void drawCentered(Graphics2D g, String text, double x, double y) {
        FontMetrics metrics = g.getFontMetrics();
        g.drawString(text, (float) (x - metrics.stringWidth(text) / 2.0), (float) y);
    }

    private static final class TokenRef {
        final PlayerSnapshot player;
        final int piece;
        TokenRef(PlayerSnapshot player, int piece) {
            this.player = player;
            this.piece = piece;
        }
    }

    private static final class Motion {
        final Point2D.Double from;
        final Point2D.Double to;
        Motion(Point2D.Double from, Point2D.Double to) {
            this.from = new Point2D.Double(from.x, from.y);
            this.to = new Point2D.Double(to.x, to.y);
        }
    }
}
