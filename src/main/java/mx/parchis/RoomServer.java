package mx.parchis;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

final class RoomServer implements AutoCloseable {
    private final Object lock = new Object();
    private final Database database;
    private final ServerSocket serverSocket;
    private final ExecutorService workers = Executors.newCachedThreadPool(r -> {
        Thread thread = new Thread(r, "parchis-lan-client");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean closed = new AtomicBoolean();
    private final List<ClientHandler> clients = new ArrayList<>();
    private final GameSnapshot state = new GameSnapshot();
    private final Random random = new Random();
    private volatile String hostPlayerId = "";
    private String gameId;
    private String lastMovedPlayerId;
    private int lastMovedPiece = -1;

    RoomServer(Database database, String roomCode, int port, int maxPlayers) throws IOException {
        this.database = database;
        state.roomCode = roomCode.toUpperCase(Locale.ROOT);
        state.maxPlayers = Math.max(2, Math.min(4, maxPlayers));
        serverSocket = new ServerSocket(port);
        serverSocket.setReuseAddress(true);
    }

    int port() {
        return serverSocket.getLocalPort();
    }

    void start() {
        Thread acceptor = new Thread(this::acceptLoop, "parchis-lan-acceptor");
        acceptor.setDaemon(true);
        acceptor.start();
    }

    private void acceptLoop() {
        while (!closed.get()) {
            try {
                Socket socket = serverSocket.accept();
                socket.setTcpNoDelay(true);
                ClientHandler client = new ClientHandler(socket);
                synchronized (lock) {
                    clients.add(client);
                }
                workers.submit(client);
            } catch (IOException ex) {
                if (!closed.get()) close();
            }
        }
    }

    private void handleLine(ClientHandler client, String line) {
        String[] parts = line.split("\\|", -1);
        String command = parts.length == 0 ? "" : parts[0];
        synchronized (lock) {
            try {
                switch (command) {
                    case "JOIN" -> join(client, parts);
                    case "READY" -> setReady(client, parts);
                    case "START" -> startGame(client);
                    case "ROLL" -> roll(client);
                    case "MOVE" -> move(client, parts);
                    case "END" -> endTurn(client);
                    case "LEAVE" -> client.socket.close();
                    default -> error(client, "Acción desconocida.");
                }
                if (!"JOIN".equals(command) || client.playerId != null) broadcastLocked();
            } catch (RuntimeException | IOException ex) {
                error(client, ex.getMessage() == null ? "No se pudo procesar la acción." : ex.getMessage());
            }
        }
    }

    private void join(ClientHandler client, String[] parts) throws IOException {
        if (client.playerId != null) {
            error(client, "Ya estás dentro de esta sala.");
            return;
        }
        if (parts.length < 5) {
            error(client, "Datos de conexión incompletos.");
            return;
        }
        String suppliedCode = Wire.decode(parts[1]).toUpperCase(Locale.ROOT);
        String profileId = Wire.decode(parts[2]);
        String name = Wire.decode(parts[3]).trim();
        PlayerColor preferred = PlayerColor.parse(parts[4]);
        if (!state.roomCode.equals(suppliedCode)) {
            error(client, "El código de sala no coincide.");
            return;
        }
        if (profileId.isBlank() || name.isBlank() || name.length() > 24) {
            error(client, "El nombre debe tener entre 1 y 24 caracteres.");
            return;
        }
        PlayerSnapshot existing = state.player(profileId);
        if (existing != null) {
            if (existing.online) {
                error(client, "Ese perfil ya está conectado en la sala.");
                return;
            }
            if (!"PLAYING".equals(state.status)) {
                error(client, "El perfil ya pertenece a esta sala.");
                return;
            }
            existing.online = true;
            client.playerId = profileId;
            client.sendState(state.copyFor(client.playerId));
            state.message = name + " volvió a conectarse.";
            database.event(gameId, profileId, "RECONNECT", name + " volvió a conectarse.");
            return;
        }
        if (!"WAITING".equals(state.status)) {
            error(client, "La partida ya comenzó y la sala no acepta jugadores nuevos.");
            return;
        }
        if (state.players.size() >= state.maxPlayers) {
            error(client, "La sala ya está completa.");
            return;
        }
        if (clients.stream().anyMatch(other -> profileId.equals(other.playerId))) {
            error(client, "Ese perfil ya está conectado en la sala.");
            return;
        }
        PlayerColor assigned = chooseColor(preferred);
        database.saveNetworkProfile(profileId, name, assigned);
        PlayerSnapshot player = new PlayerSnapshot(profileId, name, assigned);
        state.players.add(player);
        client.playerId = profileId;
        if (hostPlayerId.isBlank()) hostPlayerId = profileId;
        state.message = name + " se unió a la sala.";
        database.event(gameId, profileId, "JOIN", name + " se unió a la sala.");
    }

    private PlayerColor chooseColor(PlayerColor preferred) {
        for (PlayerSnapshot player : state.players) if (player.color == preferred) {
            for (PlayerColor color : PlayerColor.values()) {
                if (state.players.stream().noneMatch(p -> p.color == color)) return color;
            }
        }
        return preferred;
    }

    private void setReady(ClientHandler client, String[] parts) {
        PlayerSnapshot player = requirePlayer(client);
        if (!"WAITING".equals(state.status)) {
            error(client, "La partida ya está en curso.");
            return;
        }
        boolean ready = parts.length > 1 && "true".equalsIgnoreCase(parts[1]);
        player.ready = ready;
        state.message = ready ? player.name + " confirmó que está listo." : player.name + " aún no está listo.";
        database.event(gameId, player.id, "READY", Boolean.toString(ready));
    }

    private void startGame(ClientHandler client) {
        PlayerSnapshot player = requirePlayer(client);
        if (!player.id.equals(hostPlayerId)) {
            error(client, "Solo quien creó la sala puede iniciar la partida.");
            return;
        }
        if (!"WAITING".equals(state.status)) {
            error(client, "La partida ya comenzó.");
            return;
        }
        if (state.players.size() < 2) {
            error(client, "Se necesitan al menos dos jugadores para iniciar.");
            return;
        }
        if (state.players.stream().anyMatch(p -> !p.online || !p.ready)) {
            error(client, "Todos los jugadores conectados deben confirmar que están listos.");
            return;
        }
        gameId = UUID.randomUUID().toString();
        database.startGame(gameId, state.roomCode, state.players);
        state.status = "PLAYING";
        state.currentPlayerId = state.players.get(0).id;
        state.hasRolled = false;
        state.diceValue = 0;
        state.message = "¡Comienza la partida! Es el turno de " + state.currentPlayer().name + ".";
        database.event(gameId, player.id, "START", "Partida iniciada.");
    }

    private void roll(ClientHandler client) {
        PlayerSnapshot player = requireTurn(client);
        if (state.hasRolled) {
            error(client, "Ya lanzaste el dado. Mueve una ficha o termina el turno.");
            return;
        }
        int result = random.nextInt(6) + 1;
        state.diceValue = result;
        if (result == 6) {
            state.consecutiveSixes++;
            if (state.consecutiveSixes >= 3) {
                PlayerSnapshot previous = state.player(lastMovedPlayerId);
                if (previous != null && lastMovedPiece >= 0 && previous.positions[lastMovedPiece] >= 0
                        && previous.positions[lastMovedPiece] < GameRules.TRACK_LENGTH) {
                    previous.positions[lastMovedPiece] = -1;
                    database.event(gameId, previous.id, "THREE_SIXES",
                            "Tres seises: una ficha volvió a casa.");
                }
                state.consecutiveSixes = 0;
                state.hasRolled = false;
                state.message = "Salieron tres seises seguidos. Una ficha volvió a casa y el turno pasa.";
                database.event(gameId, player.id, "ROLL", "6 (tercer seis consecutivo)");
                nextTurn(true);
                return;
            }
        } else {
            state.consecutiveSixes = 0;
            lastMovedPlayerId = null;
            lastMovedPiece = -1;
        }
        state.hasRolled = true;
        database.event(gameId, player.id, "ROLL", "Resultado: " + result);
        List<Integer> moves = GameRules.legalMoves(state, player.id);
        if (moves.isEmpty()) {
            state.message = "Salió " + result + " y no hay movimientos posibles. Termina el turno.";
        } else if (result == 5 && player.positions[0] == -1) {
            state.message = player.name + " lanzó " + result + ". Puedes sacar una ficha o avanzar.";
        } else {
            state.message = player.name + " lanzó " + result + ". Elige una ficha para mover.";
        }
    }

    private void move(ClientHandler client, String[] parts) {
        PlayerSnapshot player = requireTurn(client);
        if (parts.length < 2) {
            error(client, "Selecciona una ficha.");
            return;
        }
        int piece;
        try {
            piece = Integer.parseInt(parts[1]);
        } catch (NumberFormatException ex) {
            error(client, "La ficha seleccionada no es válida.");
            return;
        }
        if (!GameRules.legalMoves(state, player.id).contains(piece)) {
            error(client, "Esa ficha no puede moverse con este resultado.");
            return;
        }
        int start = player.positions[piece];
        int destination = start < 0 ? 0 : start + state.diceValue;
        player.positions[piece] = destination;
        String detail = player.name + " movió la ficha " + (piece + 1) + ".";
        if (destination < GameRules.TRACK_LENGTH) {
            String captured = captureAt(player, destination);
            if (captured != null) {
                detail = player.name + " capturó una ficha de " + captured + ".";
                applyCaptureBonus(player, piece);
            }
        }
        lastMovedPlayerId = player.id;
        lastMovedPiece = piece;
        PlayerSnapshot winner = player.arrived() == 4 ? player : null;
        if (winner != null) {
            state.status = "FINISHED";
            state.currentPlayerId = winner.id;
            state.hasRolled = false;
            state.message = "¡" + winner.name + " ganó la partida!";
            database.event(gameId, player.id, "WIN", state.message);
            database.finishGame(gameId, winner, state.message);
            return;
        }
        database.event(gameId, player.id, "MOVE", detail);
        if (state.diceValue == 6) {
            state.hasRolled = false;
            state.message = detail + " Salió 6: conserva el turno y lanza otra vez.";
        } else {
            state.message = detail;
            nextTurn(true);
        }
    }

    private String captureAt(PlayerSnapshot player, int progress) {
        if (progress >= GameRules.TRACK_LENGTH) return null;
        int cell = GameRules.trackCell(player.color, progress);
        if (GameRules.safeCell(cell)) return null;
        String capturedName = null;
        for (PlayerSnapshot rival : state.players) {
            if (rival.id.equals(player.id)) continue;
            for (int piece = 0; piece < rival.positions.length; piece++) {
                int rivalProgress = rival.positions[piece];
                if (rivalProgress >= 0 && rivalProgress < GameRules.TRACK_LENGTH
                        && GameRules.trackCell(rival.color, rivalProgress) == cell) {
                    rival.positions[piece] = -1;
                    capturedName = rival.name;
                    break;
                }
            }
            if (capturedName != null) break;
        }
        return capturedName;
    }

    private void applyCaptureBonus(PlayerSnapshot player, int piece) {
        int start = player.positions[piece];
        int destination = start + 20;
        if (destination > GameRules.FINISH) return;
        for (int progress = start + 1; progress < destination && progress < GameRules.TRACK_LENGTH; progress++) {
            if (GameRules.blockadeCount(state, GameRules.trackCell(player.color, progress)) >= 2) return;
        }
        if (!GameRules.canLand(state, player, destination)) return;
        player.positions[piece] = destination;
        if (destination < GameRules.TRACK_LENGTH) captureAt(player, destination);
    }

    private void endTurn(ClientHandler client) {
        PlayerSnapshot player = requireTurn(client);
        if (!state.hasRolled) {
            error(client, "Lanza el dado antes de terminar el turno.");
            return;
        }
        if (!GameRules.legalMoves(state, player.id).isEmpty()) {
            error(client, "Aún hay una ficha que puedes mover.");
            return;
        }
        state.message = player.name + " no tiene movimientos posibles. El turno termina.";
        nextTurn(true);
    }

    private void nextTurn(boolean resetDice) {
        state.hasRolled = false;
        state.consecutiveSixes = 0;
        if (resetDice) state.diceValue = 0;
        List<PlayerSnapshot> online = state.players.stream().filter(p -> p.online).toList();
        if (online.isEmpty()) {
            state.status = "FINISHED";
            state.currentPlayerId = "";
            state.message = "La sala se quedó sin jugadores.";
            database.finishGame(gameId, null, state.message);
            return;
        }
        if ("PLAYING".equals(state.status) && online.size() == 1) {
            PlayerSnapshot winner = online.get(0);
            state.status = "FINISHED";
            state.currentPlayerId = winner.id;
            state.message = winner.name + " gana porque los demás jugadores abandonaron.";
            database.finishGame(gameId, winner, state.message);
            return;
        }
        int currentIndex = -1;
        for (int i = 0; i < state.players.size(); i++) {
            if (state.players.get(i).id.equals(state.currentPlayerId)) currentIndex = i;
        }
        for (int offset = 1; offset <= state.players.size(); offset++) {
            PlayerSnapshot next = state.players.get(Math.floorMod(currentIndex + offset, state.players.size()));
            if (next.online) {
                state.currentPlayerId = next.id;
                if ("PLAYING".equals(state.status)) state.message += " Ahora juega " + next.name + ".";
                return;
            }
        }
    }

    private PlayerSnapshot requirePlayer(ClientHandler client) {
        PlayerSnapshot player = state.player(client.playerId);
        if (player == null || !player.online) throw new IllegalStateException("Primero debes unirte a la sala.");
        return player;
    }

    private PlayerSnapshot requireTurn(ClientHandler client) {
        PlayerSnapshot player = requirePlayer(client);
        if (!"PLAYING".equals(state.status)) throw new IllegalStateException("La partida todavía no ha comenzado.");
        if (!player.id.equals(state.currentPlayerId)) {
            throw new IllegalStateException("Espera tu turno. Ahora juega " + nameOf(state.currentPlayerId) + ".");
        }
        return player;
    }

    private String nameOf(String playerId) {
        PlayerSnapshot player = state.player(playerId);
        return player == null ? "otro jugador" : player.name;
    }

    private void broadcastLocked() {
        for (ClientHandler client : List.copyOf(clients)) {
            if (client.playerId != null) client.sendState(state.copyFor(client.playerId));
        }
    }

    private void error(ClientHandler client, String message) {
        client.send("ERROR|" + Wire.encode(message == null ? "Acción no válida." : message));
    }

    private void disconnected(ClientHandler client) {
        synchronized (lock) {
            clients.remove(client);
            PlayerSnapshot player = state.player(client.playerId);
            if (player == null) return;
            player.online = false;
            player.ready = false;
            for (int i = 0; i < player.positions.length; i++) player.positions[i] = -1;
            if ("WAITING".equals(state.status)) {
                state.players.remove(player);
                if (player.id.equals(hostPlayerId)) {
                    hostPlayerId = state.players.isEmpty() ? "" : state.players.get(0).id;
                }
                state.message = player.name + " salió de la sala.";
            } else if ("PLAYING".equals(state.status)) {
                state.message = player.name + " abandonó la partida; sus fichas se retiraron.";
                database.event(gameId, player.id, "LEAVE", state.message);
                if (player.id.equals(state.currentPlayerId)) nextTurn(true);
                else if (state.players.stream().filter(p -> p.online).count() == 1) nextTurn(true);
            }
            broadcastLocked();
        }
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) return;
        try {
            serverSocket.close();
        } catch (IOException ignored) {
        }
        synchronized (lock) {
            if ("PLAYING".equals(state.status)) {
                state.status = "FINISHED";
                state.message = "La sala se cerró antes de terminar la partida.";
                database.event(gameId, hostPlayerId, "ABANDON", state.message);
                database.finishGame(gameId, null, state.message);
            }
            for (ClientHandler client : List.copyOf(clients)) client.closeSocket();
            clients.clear();
        }
        workers.shutdownNow();
    }

    private final class ClientHandler implements Runnable {
        final Socket socket;
        PrintWriter writer;
        String playerId;

        ClientHandler(Socket socket) {
            this.socket = socket;
        }

        @Override
        public void run() {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                 PrintWriter out = new PrintWriter(
                         new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true)) {
                writer = out;
                String line;
                while (!closed.get() && (line = reader.readLine()) != null) handleLine(this, line);
            } catch (IOException ignored) {
            } finally {
                disconnected(this);
            }
        }

        synchronized void send(String message) {
            if (writer != null) {
                writer.println(message);
                if (writer.checkError()) closeSocket();
            }
        }

        void sendState(GameSnapshot snapshot) {
            send("STATE|" + snapshot.encode());
        }

        void closeSocket() {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }
}

final class GameClient implements AutoCloseable {
    interface Listener {
        void onState(GameSnapshot snapshot);
        void onError(String message);
        void onDisconnected();
    }

    private final Listener listener;
    private final AtomicBoolean closed = new AtomicBoolean();
    private Socket socket;
    private PrintWriter writer;
    private Thread readerThread;

    GameClient(Listener listener) {
        this.listener = listener;
    }

    void connect(String host, int port, String roomCode, PlayerProfile profile) throws IOException {
        if (closed.get()) throw new IOException("La conexión fue cancelada.");
        Socket next = new Socket();
        try {
            next.connect(new java.net.InetSocketAddress(host, port), 7000);
        } catch (IOException ex) {
            try {
                next.close();
            } catch (IOException ignored) {
            }
            throw ex;
        }
        next.setTcpNoDelay(true);
        socket = next;
        if (closed.get()) {
            closeSocket();
            return;
        }
        writer = new PrintWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        if (closed.get()) {
            closeSocket();
            return;
        }
        send("JOIN|" + Wire.encode(roomCode) + "|" + Wire.encode(profile.id) + "|"
                + Wire.encode(profile.name) + "|" + profile.preferredColor.name());
        readerThread = new Thread(() -> listen(reader), "parchis-lan-reader");
        readerThread.setDaemon(true);
        readerThread.start();
    }

    void ready(boolean ready) { send("READY|" + ready); }
    void startGame() { send("START"); }
    void roll() { send("ROLL"); }
    void move(int piece) { send("MOVE|" + piece); }
    void endTurn() { send("END"); }

    private synchronized void send(String message) {
        if (writer != null && !closed.get()) {
            writer.println(message);
            if (writer.checkError()) listener.onError("Se perdió la conexión con la sala.");
        }
    }

    private void listen(BufferedReader reader) {
        try (reader) {
            String line;
            while (!closed.get() && (line = reader.readLine()) != null) {
                int separator = line.indexOf('|');
                String kind = separator < 0 ? line : line.substring(0, separator);
                String payload = separator < 0 ? "" : line.substring(separator + 1);
                if ("STATE".equals(kind)) {
                    try {
                        listener.onState(GameSnapshot.decode(payload));
                    } catch (IOException | IllegalArgumentException ex) {
                        listener.onError("Se recibió un estado de partida no válido.");
                    }
                } else if ("ERROR".equals(kind)) {
                    listener.onError(Wire.decode(payload));
                }
            }
        } catch (IOException ignored) {
        } finally {
            if (closed.compareAndSet(false, true)) {
                closeSocket();
                listener.onDisconnected();
            }
        }
    }

    @Override
    public void close() {
        if (closed.get()) return;
        send("LEAVE");
        if (!closed.compareAndSet(false, true)) return;
        closeSocket();
    }

    private void closeSocket() {
        try {
            if (socket != null) socket.close();
        } catch (IOException ignored) {
        }
    }
}

final class Wire {
    private Wire() {}

    static String encode(String value) {
        return java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    static String decode(String value) {
        try {
            return new String(java.util.Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            return "Mensaje de red no válido.";
        }
    }
}
