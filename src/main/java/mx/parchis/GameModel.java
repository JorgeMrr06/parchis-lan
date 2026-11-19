package mx.parchis;

import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

enum PlayerColor {
    AZUL("Azul", new Color(40, 119, 245), new Color(220, 237, 255)),
    ROJO("Rojo", new Color(239, 74, 83), new Color(255, 228, 229)),
    AMARILLO("Amarillo", new Color(245, 174, 33), new Color(255, 243, 211)),
    VERDE("Verde", new Color(40, 176, 106), new Color(219, 246, 231));

    final String label;
    final Color paint;
    final Color tint;

    PlayerColor(String label, Color paint, Color tint) {
        this.label = label;
        this.paint = paint;
        this.tint = tint;
    }

    static PlayerColor parse(String value) {
        if (value == null) return AZUL;
        try {
            return PlayerColor.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return AZUL;
        }
    }
}

final class PlayerProfile {
    final String id;
    final String name;
    final String email;
    final PlayerColor preferredColor;

    PlayerProfile(String id, String name, String email, PlayerColor preferredColor) {
        this.id = id;
        this.name = name;
        this.email = email == null ? "" : email;
        this.preferredColor = preferredColor == null ? PlayerColor.AZUL : preferredColor;
    }
}

final class PlayerSnapshot {
    String id;
    String name;
    PlayerColor color;
    boolean ready;
    boolean online;
    int[] positions = {-1, -1, -1, -1};

    PlayerSnapshot() {}

    PlayerSnapshot(String id, String name, PlayerColor color) {
        this.id = id;
        this.name = name;
        this.color = color;
        this.online = true;
    }

    int arrived() {
        int count = 0;
        for (int position : positions) if (position >= GameRules.FINISH) count++;
        return count;
    }

    PlayerSnapshot copy() {
        PlayerSnapshot result = new PlayerSnapshot(id, name, color);
        result.ready = ready;
        result.online = online;
        result.positions = positions.clone();
        return result;
    }
}

final class GameSnapshot {
    String roomCode = "";
    String status = "WAITING";
    String currentPlayerId = "";
    String yourPlayerId = "";
    String message = "Esperando jugadores.";
    int maxPlayers = 4;
    int diceValue;
    boolean hasRolled;
    int consecutiveSixes;
    final List<PlayerSnapshot> players = new ArrayList<>();

    PlayerSnapshot player(String id) {
        if (id == null) return null;
        for (PlayerSnapshot player : players) if (id.equals(player.id)) return player;
        return null;
    }

    PlayerSnapshot currentPlayer() {
        return player(currentPlayerId);
    }

    GameSnapshot copyFor(String playerId) {
        GameSnapshot copy = new GameSnapshot();
        copy.roomCode = roomCode;
        copy.status = status;
        copy.currentPlayerId = currentPlayerId;
        copy.yourPlayerId = playerId == null ? "" : playerId;
        copy.message = message;
        copy.maxPlayers = maxPlayers;
        copy.diceValue = diceValue;
        copy.hasRolled = hasRolled;
        copy.consecutiveSixes = consecutiveSixes;
        for (PlayerSnapshot player : players) copy.players.add(player.copy());
        return copy;
    }

    String encode() {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeUTF(roomCode);
            out.writeUTF(status);
            out.writeUTF(currentPlayerId == null ? "" : currentPlayerId);
            out.writeUTF(yourPlayerId == null ? "" : yourPlayerId);
            out.writeUTF(message == null ? "" : message);
            out.writeInt(maxPlayers);
            out.writeInt(diceValue);
            out.writeBoolean(hasRolled);
            out.writeInt(consecutiveSixes);
            out.writeInt(players.size());
            for (PlayerSnapshot player : players) {
                out.writeUTF(player.id);
                out.writeUTF(player.name);
                out.writeUTF(player.color.name());
                out.writeBoolean(player.ready);
                out.writeBoolean(player.online);
                for (int position : player.positions) out.writeInt(position);
            }
            out.flush();
            return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo preparar el estado de la partida.", ex);
        }
    }

    static GameSnapshot decode(String encoded) throws IOException {
        byte[] payload = Base64.getUrlDecoder().decode(encoded);
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
        GameSnapshot snapshot = new GameSnapshot();
        snapshot.roomCode = in.readUTF();
        snapshot.status = in.readUTF();
        snapshot.currentPlayerId = in.readUTF();
        snapshot.yourPlayerId = in.readUTF();
        snapshot.message = in.readUTF();
        snapshot.maxPlayers = in.readInt();
        snapshot.diceValue = in.readInt();
        snapshot.hasRolled = in.readBoolean();
        snapshot.consecutiveSixes = in.readInt();
        int count = in.readInt();
        if (count < 0 || count > 4) throw new IOException("Estado de sala no válido.");
        for (int i = 0; i < count; i++) {
            PlayerSnapshot player = new PlayerSnapshot();
            player.id = in.readUTF();
            player.name = in.readUTF();
            player.color = PlayerColor.parse(in.readUTF());
            player.ready = in.readBoolean();
            player.online = in.readBoolean();
            for (int piece = 0; piece < player.positions.length; piece++) {
                player.positions[piece] = in.readInt();
            }
            snapshot.players.add(player);
        }
        return snapshot;
    }
}

final class GameRules {
    static final int TRACK_LENGTH = 52;
    static final int FINISH = 57;
    private static final Set<Integer> SAFE_CELLS = Set.of(1, 6, 14, 19, 27, 32, 40, 45);

    private GameRules() {}

    static int startCell(PlayerColor color) {
        return switch (color) {
            case AZUL -> 6;
            case ROJO -> 19;
            case AMARILLO -> 32;
            case VERDE -> 45;
        };
    }

    static int trackCell(PlayerColor color, int progress) {
        return Math.floorMod(startCell(color) + progress, TRACK_LENGTH);
    }

    static boolean safeCell(int cell) {
        return SAFE_CELLS.contains(cell);
    }

    static List<Integer> legalMoves(GameSnapshot state, String playerId) {
        List<Integer> moves = new ArrayList<>();
        if (state == null || !"PLAYING".equals(state.status) || !state.hasRolled
                || !state.currentPlayerId.equals(playerId)) return moves;
        PlayerSnapshot player = state.player(playerId);
        if (player == null || !player.online) return moves;
        for (int piece = 0; piece < player.positions.length; piece++) {
            if (isLegalMove(state, player, piece, state.diceValue)) moves.add(piece);
        }
        return moves;
    }

    static boolean isLegalMove(GameSnapshot state, PlayerSnapshot player, int piece, int steps) {
        if (piece < 0 || piece >= player.positions.length || steps < 1 || steps > 6) return false;
        int position = player.positions[piece];
        if (position >= FINISH) return false;
        if (position < 0) {
            if (steps != 5) return false;
            return canLand(state, player, 0);
        }
        int target = position + steps;
        if (target > FINISH) return false;
        for (int step = 1; step <= steps && position + step < TRACK_LENGTH; step++) {
            int cell = trackCell(player.color, position + step);
            if (blockadeCount(state, cell) >= 2) return false;
        }
        return canLand(state, player, target);
    }

    static boolean canLand(GameSnapshot state, PlayerSnapshot player, int progress) {
        if (progress >= TRACK_LENGTH) return true;
        int cell = trackCell(player.color, progress);
        int own = 0;
        for (PlayerSnapshot other : state.players) {
            for (int position : other.positions) {
                if (position >= 0 && position < TRACK_LENGTH && trackCell(other.color, position) == cell) {
                    if (other.id.equals(player.id)) own++;
                    if (blockadeCount(state, cell) >= 2) return false;
                }
            }
        }
        return own < 2;
    }

    static int blockadeCount(GameSnapshot state, int cell) {
        int count = 0;
        for (PlayerSnapshot player : state.players) {
            int onCell = 0;
            for (int position : player.positions) {
                if (position >= 0 && position < TRACK_LENGTH && trackCell(player.color, position) == cell) {
                    onCell++;
                }
            }
            if (onCell >= 2) count += onCell;
        }
        return count;
    }

    static List<Integer> legalMoves(GameSnapshot state, PlayerSnapshot player, int steps) {
        List<Integer> moves = new ArrayList<>();
        if (player == null) return moves;
        for (int piece = 0; piece < player.positions.length; piece++) {
            if (isLegalMove(state, player, piece, steps)) moves.add(piece);
        }
        return moves;
    }
}
