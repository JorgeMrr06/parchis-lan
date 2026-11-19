package mx.parchis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

final class Database {
    private final Path file;
    private final String jdbcUrl;

    Database() throws Exception {
        String configuredDirectory = System.getProperty("parchis.dataDir");
        String localAppData = System.getenv("LOCALAPPDATA");
        Path directory;
        if (configuredDirectory != null && !configuredDirectory.isBlank()) {
            directory = Paths.get(configuredDirectory).toAbsolutePath();
        } else if (localAppData != null && !localAppData.isBlank()) {
            directory = Paths.get(localAppData, "Parchis");
        } else {
            directory = Paths.get(System.getProperty("user.home"), ".parchis");
        }
        Files.createDirectories(directory);
        file = directory.resolve("parchis.db");
        jdbcUrl = "jdbc:sqlite:" + file;
        Class.forName("org.sqlite.JDBC");
        try (Connection connection = open(); Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA journal_mode=WAL");
            statement.execute("CREATE TABLE IF NOT EXISTS profiles ("
                    + "id TEXT PRIMARY KEY, display_name TEXT NOT NULL, email TEXT NOT NULL DEFAULT '', "
                    + "preferred_color TEXT NOT NULL, created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP, "
                    + "last_seen TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)");
            statement.execute("CREATE TABLE IF NOT EXISTS games ("
                    + "id TEXT PRIMARY KEY, room_code TEXT NOT NULL, status TEXT NOT NULL DEFAULT 'PLAYING', "
                    + "winner_id TEXT, winner_name TEXT, started_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP, "
                    + "finished_at TEXT, final_message TEXT)");
            statement.execute("CREATE TABLE IF NOT EXISTS game_players ("
                    + "game_id TEXT NOT NULL REFERENCES games(id) ON DELETE CASCADE, "
                    + "player_id TEXT NOT NULL REFERENCES profiles(id), nickname TEXT NOT NULL, "
                    + "color TEXT NOT NULL, finished_pieces INTEGER NOT NULL DEFAULT 0, "
                    + "PRIMARY KEY (game_id, player_id))");
            statement.execute("CREATE TABLE IF NOT EXISTS game_events ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT, game_id TEXT NOT NULL REFERENCES games(id) ON DELETE CASCADE, "
                    + "player_id TEXT, event_type TEXT NOT NULL, detail TEXT NOT NULL, "
                    + "created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        }
    }

    synchronized void saveProfile(PlayerProfile profile) {
        try (Connection connection = open();
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT INTO profiles(id,display_name,email,preferred_color) VALUES(?,?,?,?) "
                             + "ON CONFLICT(id) DO UPDATE SET display_name=excluded.display_name, "
                             + "email=excluded.email, preferred_color=excluded.preferred_color, "
                             + "last_seen=CURRENT_TIMESTAMP")) {
            statement.setString(1, profile.id);
            statement.setString(2, profile.name);
            statement.setString(3, profile.email);
            statement.setString(4, profile.preferredColor.name());
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw failure("No se pudo guardar el perfil.", ex);
        }
    }

    synchronized void saveNetworkProfile(String id, String name, PlayerColor color) {
        saveProfile(new PlayerProfile(id, name, "", color));
    }

    synchronized PlayerProfile findProfile(String id) {
        try (Connection connection = open();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT id,display_name,email,preferred_color FROM profiles WHERE id=?")) {
            statement.setString(1, id);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) return null;
                return new PlayerProfile(rows.getString(1), rows.getString(2),
                        rows.getString(3), PlayerColor.parse(rows.getString(4)));
            }
        } catch (SQLException ex) {
            throw failure("No se pudo leer el perfil.", ex);
        }
    }

    synchronized void startGame(String gameId, String roomCode, List<PlayerSnapshot> players) {
        try (Connection connection = open()) {
            connection.setAutoCommit(false);
            try (PreparedStatement game = connection.prepareStatement(
                    "INSERT INTO games(id,room_code,status) VALUES(?,?,'PLAYING')");
                 PreparedStatement member = connection.prepareStatement(
                         "INSERT INTO game_players(game_id,player_id,nickname,color) VALUES(?,?,?,?)")) {
                game.setString(1, gameId);
                game.setString(2, roomCode);
                game.executeUpdate();
                for (PlayerSnapshot player : players) {
                    member.setString(1, gameId);
                    member.setString(2, player.id);
                    member.setString(3, player.name);
                    member.setString(4, player.color.name());
                    member.addBatch();
                }
                member.executeBatch();
                connection.commit();
            } catch (SQLException ex) {
                connection.rollback();
                throw ex;
            }
        } catch (SQLException ex) {
            throw failure("No se pudo registrar la partida.", ex);
        }
    }

    synchronized void event(String gameId, String playerId, String type, String detail) {
        if (gameId == null || gameId.isBlank()) return;
        try (Connection connection = open();
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT INTO game_events(game_id,player_id,event_type,detail) VALUES(?,?,?,?)")) {
            statement.setString(1, gameId);
            statement.setString(2, playerId);
            statement.setString(3, type);
            statement.setString(4, detail == null ? "" : detail);
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw failure("No se pudo guardar el evento de la partida.", ex);
        }
    }

    synchronized void finishGame(String gameId, PlayerSnapshot winner, String message) {
        if (gameId == null || gameId.isBlank()) return;
        try (Connection connection = open()) {
            connection.setAutoCommit(false);
            try (PreparedStatement game = connection.prepareStatement(
                    "UPDATE games SET status='FINISHED', winner_id=?, winner_name=?, "
                            + "finished_at=CURRENT_TIMESTAMP, final_message=? WHERE id=?");
                 PreparedStatement pieces = connection.prepareStatement(
                         "UPDATE game_players SET finished_pieces=? WHERE game_id=? AND player_id=?")) {
                game.setString(1, winner == null ? null : winner.id);
                game.setString(2, winner == null ? "Sin ganador" : winner.name);
                game.setString(3, message);
                game.setString(4, gameId);
                game.executeUpdate();
                if (winner != null) {
                    pieces.setInt(1, winner.arrived());
                    pieces.setString(2, gameId);
                    pieces.setString(3, winner.id);
                    pieces.executeUpdate();
                }
                connection.commit();
            } catch (SQLException ex) {
                connection.rollback();
                throw ex;
            }
        } catch (SQLException ex) {
            throw failure("No se pudo guardar el resultado.", ex);
        }
    }

    synchronized List<String[]> recentGames(int limit) {
        List<String[]> games = new ArrayList<>();
        try (Connection connection = open();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT room_code, COALESCE(winner_name,'En curso'), "
                             + "COALESCE(finished_at,started_at), status FROM games "
                             + "ORDER BY started_at DESC LIMIT ?")) {
            statement.setInt(1, Math.max(1, Math.min(limit, 30)));
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) games.add(new String[]{
                        rows.getString(1), rows.getString(2), rows.getString(3), rows.getString(4)});
            }
        } catch (SQLException ex) {
            throw failure("No se pudo leer el historial.", ex);
        }
        return games;
    }

    Path file() {
        return file;
    }

    private Connection open() throws SQLException {
        Connection connection = DriverManager.getConnection(jdbcUrl);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys=ON");
            statement.execute("PRAGMA busy_timeout=5000");
        }
        return connection;
    }

    private IllegalStateException failure(String message, SQLException cause) {
        return new IllegalStateException(message + " " + cause.getMessage(), cause);
    }
}
