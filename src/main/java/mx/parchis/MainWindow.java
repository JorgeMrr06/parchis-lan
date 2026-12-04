package mx.parchis;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.imageio.ImageIO;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.InputStream;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.prefs.Preferences;

final class MainWindow extends JFrame {
    private static final String PROFILE = "profile";
    private static final String HOME = "home";
    private static final String CREATE = "create";
    private static final String JOIN = "join";
    private static final String WAITING = "waiting";
    private static final String GAME = "game";
    private static final String HISTORY = "history";
    private static final String SETTINGS = "settings";

    private final Database database;
    private final Preferences preferences = Preferences.userNodeForPackage(MainWindow.class);
    private final JPanel pageHost = new JPanel(new java.awt.CardLayout());
    private final JPanel gameSlot = new JPanel(new BorderLayout());
    private final JPanel root = new JPanel(new BorderLayout());
    private final Map<String, UITheme.NavButton> navigation = new HashMap<>();
    private final JLabel pageTitle = UITheme.label("PARCHÍS", 18, true, UITheme.TEXT);
    private final JLabel profileBadge = UITheme.label("Perfil sin registrar", 13, false, UITheme.MUTED);
    private final JLabel sidebarName = UITheme.label("Invitado", 13, true, Color.WHITE);
    private final JLabel sidebarStatus = UITheme.label("Registra tu perfil", 11, false, new Color(168, 193, 217));
    private final ProfileView profileView;
    private final HomeView homeView;
    private final CreateRoomView createView;
    private final JoinRoomView joinView;
    private final WaitingView waitingView;
    private final HistoryView historyView;
    private final SettingsView settingsView;
    private GameView gameView;
    private PlayerProfile profile;
    private RoomServer hostServer;
    private GameClient client;
    private GameSnapshot snapshot;
    private boolean hosting;
    private volatile boolean leavingSession;

    MainWindow(Database database) {
        super("PARCHÍS · Juego en red local");
        this.database = database;
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(1120, 740));
        setSize(1380, 860);
        setLocationRelativeTo(null);
        try (InputStream icon = MainWindow.class.getResourceAsStream("/parchis.png")) {
            if (icon != null) setIconImage(ImageIO.read(icon));
        } catch (IOException ignored) {
        }

        profile = loadSavedProfile();
        profileView = new ProfileView(this::saveProfile);
        homeView = new HomeView(() -> navigate(CREATE), () -> navigate(JOIN));
        createView = new CreateRoomView(this::createRoom);
        joinView = new JoinRoomView(this::joinRoom);
        waitingView = new WaitingView(
                () -> { if (client != null) client.ready(!isCurrentPlayerReady()); },
                () -> { if (client != null) client.startGame(); },
                this::leaveRoom);
        historyView = new HistoryView();
        settingsView = new SettingsView(database.location(), this::saveSettings);

        pageHost.setOpaque(false);
        pageHost.add(new ScreenShell("Crear tu perfil", "Elige el nombre y el color que te identificarán durante la partida.", profileView), PROFILE);
        pageHost.add(new ScreenShell("Inicio", "Crea una sala para tus amigos o entra a una partida existente.", homeView), HOME);
        pageHost.add(new ScreenShell("Crear sala", "Prepara una partida y comparte el código con quienes jugarán contigo.", createView), CREATE);
        pageHost.add(new ScreenShell("Unirse a sala", "Conecta con el equipo anfitrión usando la dirección y el código de sala.", joinView), JOIN);
        pageHost.add(new ScreenShell("Sala de espera", "Confirma que estás listo y espera a que el anfitrión inicie la partida.", waitingView), WAITING);
        gameSlot.setOpaque(false);
        pageHost.add(new ScreenShell("Partida", "Lanza el dado, elige una ficha y avanza hacia la meta.", gameSlot), GAME);
        pageHost.add(new ScreenShell("Historial", "Resultados recientes guardados en la base de datos local.", historyView), HISTORY);
        pageHost.add(new ScreenShell("Ajustes", "Configura el puerto de red y consulta dónde se guardan los datos.", settingsView), SETTINGS);

        root.setBackground(UITheme.BG);
        root.add(buildSidebar(), BorderLayout.WEST);
        JPanel main = new JPanel(new BorderLayout());
        main.setOpaque(false);
        main.add(buildHeader(), BorderLayout.NORTH);
        main.add(pageHost, BorderLayout.CENTER);
        root.add(main, BorderLayout.CENTER);
        setContentPane(root);

        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                if (client != null) client.close();
                if (hostServer != null) hostServer.close();
                dispose();
            }
        });
        profileView.setProfile(profile);
        refreshProfileBadge();
        navigate(profile == null ? PROFILE : HOME);
    }

    private JPanel buildSidebar() {
        JPanel sidebar = new JPanel();
        sidebar.setBackground(UITheme.NAVY);
        sidebar.setPreferredSize(new Dimension(236, 0));
        sidebar.setBorder(BorderFactory.createEmptyBorder(22, 18, 18, 18));
        sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));

        JPanel brand = new JPanel(new FlowLayout(FlowLayout.LEFT, 11, 0));
        brand.setOpaque(false);
        DiceBrand icon = new DiceBrand();
        brand.add(icon);
        JPanel brandText = new JPanel();
        brandText.setOpaque(false);
        brandText.setLayout(new BoxLayout(brandText, BoxLayout.Y_AXIS));
        JLabel name = UITheme.label("PARCHÍS", 18, true, Color.WHITE);
        JLabel version = UITheme.label("JUEGO LAN  ·  v1.0.1", 10, true, new Color(160, 183, 208));
        brandText.add(name);
        brandText.add(Box.createVerticalStrut(3));
        brandText.add(version);
        brand.add(brandText);
        brand.setAlignmentX(Component.LEFT_ALIGNMENT);
        sidebar.add(brand);
        sidebar.add(Box.createVerticalStrut(38));
        JLabel section = UITheme.label("MENÚ PRINCIPAL", 10, true, new Color(135, 160, 190));
        section.setBorder(BorderFactory.createEmptyBorder(0, 11, 9, 0));
        section.setAlignmentX(Component.LEFT_ALIGNMENT);
        sidebar.add(section);

        addNav(sidebar, HOME, "⌂   Inicio");
        addNav(sidebar, CREATE, "＋   Crear sala");
        addNav(sidebar, JOIN, "↗   Unirse a sala");
        sidebar.add(Box.createVerticalStrut(24));
        JLabel account = UITheme.label("MI CUENTA", 10, true, new Color(135, 160, 190));
        account.setBorder(BorderFactory.createEmptyBorder(0, 11, 9, 0));
        account.setAlignmentX(Component.LEFT_ALIGNMENT);
        sidebar.add(account);
        addNav(sidebar, PROFILE, "◉   Mi perfil");
        addNav(sidebar, HISTORY, "▤   Historial");
        addNav(sidebar, SETTINGS, "⚙   Ajustes");
        sidebar.add(Box.createVerticalGlue());

        JPanel profileTile = new JPanel(new BorderLayout(10, 0));
        profileTile.setBackground(UITheme.NAVY_LIGHT);
        profileTile.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        profileTile.setMaximumSize(new Dimension(210, 64));
        profileTile.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel avatar = UITheme.centered("P", 16, true, Color.WHITE);
        avatar.setOpaque(true);
        avatar.setBackground(UITheme.BLUE);
        avatar.setPreferredSize(new Dimension(38, 38));
        JPanel labels = new JPanel();
        labels.setOpaque(false);
        labels.setLayout(new BoxLayout(labels, BoxLayout.Y_AXIS));
        labels.add(sidebarName);
        labels.add(Box.createVerticalStrut(4));
        labels.add(sidebarStatus);
        profileTile.add(avatar, BorderLayout.WEST);
        profileTile.add(labels, BorderLayout.CENTER);
        sidebar.add(profileTile);
        return sidebar;
    }

    private void addNav(JPanel sidebar, String page, String text) {
        UITheme.NavButton button = new UITheme.NavButton(text);
        button.setAlignmentX(Component.LEFT_ALIGNMENT);
        button.addActionListener(e -> navigate(page));
        navigation.put(page, button);
        sidebar.add(button);
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(10, 0));
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(15, 28, 12, 28));
        header.setPreferredSize(new Dimension(0, 74));
        JPanel titles = new JPanel();
        titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        titles.add(pageTitle);
        JLabel tagline = UITheme.label("PARCHÍS MULTIJUGADOR EN RED LOCAL", 10, true, UITheme.MUTED);
        titles.add(Box.createVerticalStrut(3));
        titles.add(tagline);
        header.add(titles, BorderLayout.WEST);
        JPanel badge = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 5));
        badge.setOpaque(false);
        JLabel onlineDot = UITheme.centered("●", 12, true, UITheme.GREEN);
        badge.add(onlineDot);
        badge.add(profileBadge);
        header.add(badge, BorderLayout.EAST);
        return header;
    }

    private void navigate(String page) {
        if (profile == null && !PROFILE.equals(page)) page = PROFILE;
        if (PROFILE.equals(page)) {
            profileView.setProfile(profile);
            pageTitle.setText(profile == null ? "Crear tu perfil" : "Mi perfil");
        } else {
            pageTitle.setText(switch (page) {
                case HOME -> "PARCHÍS";
                case CREATE -> "Crear sala";
                case JOIN -> "Unirse a sala";
                case WAITING -> "Sala de espera";
                case GAME -> "Partida";
                case HISTORY -> "Historial";
                case SETTINGS -> "Ajustes";
                default -> "PARCHÍS";
            });
        }
        if (page.equals(HISTORY)) historyView.reload();
        if (page.equals(HOME)) homeView.refresh();
        if (page.equals(SETTINGS)) settingsView.refresh();
        for (Map.Entry<String, UITheme.NavButton> entry : navigation.entrySet()) {
            entry.getValue().setSelected(entry.getKey().equals(page));
        }
        ((java.awt.CardLayout) pageHost.getLayout()).show(pageHost, page);
    }

    private void saveProfile(String name, String email, PlayerColor color) {
        try {
            String id = profile == null ? UUID.randomUUID().toString() : profile.id;
            PlayerProfile updated = new PlayerProfile(id, name.trim(), email.trim(), color);
            database.saveProfile(updated);
            preferences.put("lastProfileId", id);
            profile = updated;
            profileView.setProfile(updated);
            refreshProfileBadge();
            navigate(HOME);
        } catch (RuntimeException ex) {
            showError(ex.getMessage());
        }
    }

    private PlayerProfile loadSavedProfile() {
        String id = preferences.get("lastProfileId", "");
        if (id.isBlank()) return null;
        try {
            return database.findProfile(id);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private void refreshProfileBadge() {
        profileBadge.setText(profile == null ? "Perfil sin registrar" : profile.name + " · " + profile.preferredColor.label);
        sidebarName.setText(profile == null ? "Invitado" : profile.name);
        sidebarStatus.setText(profile == null ? "Registra tu perfil" : "Listo para jugar");
    }

    private void createRoom(int capacity, int port) {
        if (profile == null) return;
        if (hostServer != null || client != null) {
            showError("Ya tienes una sala abierta. Sal de ella antes de crear otra.");
            return;
        }
        String code = roomCode();
        try {
            hostServer = new RoomServer(database, code, port, capacity);
            hostServer.start();
            hosting = true;
            String localAddress = lanAddress();
            waitingView.configure(code, localAddress, port, true);
            connectTo("127.0.0.1", port, code);
            waitingView.setConnecting(true);
            navigate(WAITING);
        } catch (Exception ex) {
            if (hostServer != null) hostServer.close();
            hostServer = null;
            hosting = false;
            showError("No se pudo abrir la sala en el puerto " + port + ".\n" + ex.getMessage()
                    + "\n\nCambia el puerto en Ajustes si otra aplicación ya lo está usando.");
        }
    }

    private void joinRoom(String host, int port, String code) {
        if (profile == null) return;
        if (hostServer != null || client != null) {
            showError("Ya tienes una sala abierta. Sal de ella antes de unirte a otra.");
            return;
        }
        hosting = false;
        waitingView.configure(code, host, port, false);
        waitingView.setConnecting(true);
        navigate(WAITING);
        connectTo(host, port, code);
    }

    private void connectTo(String host, int port, String code) {
        leavingSession = false;
        GameClient nextClient = new GameClient(new GameClient.Listener() {
            @Override public void onState(GameSnapshot incoming) {
                SwingUtilities.invokeLater(() -> updateSnapshot(incoming));
            }
            @Override public void onError(String message) {
                SwingUtilities.invokeLater(() -> {
                    if (snapshot == null || "WAITING".equals(snapshot.status)) {
                        waitingView.setConnecting(false);
                        showError(message);
                        leaveRoom();
                    } else {
                        showError(message);
                    }
                });
            }
            @Override public void onDisconnected() {
                SwingUtilities.invokeLater(() -> {
                    if (!leavingSession) {
                        showError("Se perdió la conexión con la sala.");
                        leaveRoom();
                    }
                });
            }
        });
        client = nextClient;
        new Thread(() -> {
            try {
                nextClient.connect(host, port, code, profile);
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    if (client == nextClient) {
                        showError("No se pudo conectar con " + host + ":" + port + ".\n"
                                + "Comprueba que la IP sea la del Wi-Fi o Ethernet del anfitrión, ambos equipos estén en la misma red y el firewall permita PARCHÍS en redes privadas.\n\n"
                                + ex.getMessage());
                        leaveRoom();
                    }
                });
            }
        }, "parchis-connect").start();
    }

    private void updateSnapshot(GameSnapshot incoming) {
        snapshot = incoming;
        waitingView.setSnapshot(incoming, hosting);
        if ("WAITING".equals(incoming.status)) {
            if (gameView == null) navigate(WAITING);
            return;
        }
        if (gameView == null) {
            gameView = new GameView(this::leaveRoom);
            gameSlot.removeAll();
            gameSlot.add(gameView, BorderLayout.CENTER);
            gameSlot.revalidate();
        }
        gameView.setSnapshot(incoming, client);
        navigate(GAME);
    }

    private void leaveRoom() {
        if (leavingSession) return;
        leavingSession = true;
        GameClient oldClient = client;
        RoomServer oldServer = hostServer;
        client = null;
        hostServer = null;
        snapshot = null;
        gameView = null;
        gameSlot.removeAll();
        gameSlot.revalidate();
        hosting = false;
        if (oldClient != null) oldClient.close();
        if (oldServer != null) oldServer.close();
        waitingView.reset();
        navigate(HOME);
    }

    private boolean isCurrentPlayerReady() {
        if (snapshot == null || profile == null) return false;
        PlayerSnapshot player = snapshot.player(snapshot.yourPlayerId);
        return player != null && player.ready;
    }

    private void saveSettings(int port) {
        preferences.putInt("port", port);
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message == null ? "Ocurrió un error." : message,
                "PARCHÍS", JOptionPane.ERROR_MESSAGE);
    }

    private static String roomCode() {
        String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder code = new StringBuilder();
        java.util.Random random = new java.util.Random();
        for (int i = 0; i < 4; i++) code.append(alphabet.charAt(random.nextInt(alphabet.length())));
        return code.toString();
    }

    private static String lanAddress() {
        // Let Windows choose the interface used by the active route. This avoids
        // advertising host-only addresses from VirtualBox/VMware adapters.
        try (DatagramSocket routeProbe = new DatagramSocket()) {
            InetAddress destination = InetAddress.getByAddress(new byte[] {8, 8, 8, 8});
            routeProbe.connect(new InetSocketAddress(destination, 53));
            InetAddress selected = routeProbe.getLocalAddress();
            if (isUsableLanAddress(selected)) {
                NetworkInterface selectedNetwork = NetworkInterface.getByInetAddress(selected);
                if (selectedNetwork == null || (!selectedNetwork.isVirtual()
                        && !isVirtualAdapter(selectedNetwork.getDisplayName()))) {
                    return selected.getHostAddress();
                }
            }
        } catch (Exception ignored) {
        }

        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            String fallback = null;
            while (interfaces.hasMoreElements()) {
                NetworkInterface network = interfaces.nextElement();
                String name = network.getDisplayName();
                if (!network.isUp() || network.isLoopback() || network.isVirtual() || isVirtualAdapter(name)) continue;
                Enumeration<InetAddress> addresses = network.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress address = addresses.nextElement();
                    if (!isUsableLanAddress(address)) continue;
                    if (fallback == null) fallback = address.getHostAddress();
                    String normalizedName = name == null ? "" : name.toLowerCase(java.util.Locale.ROOT);
                    if (normalizedName.contains("wi-fi") || normalizedName.contains("wifi")
                            || normalizedName.contains("wireless") || normalizedName.contains("ethernet")
                            || normalizedName.contains("wlan")) {
                        return address.getHostAddress();
                    }
                }
            }
            if (fallback != null) return fallback;
        } catch (Exception ignored) {
        }
        return "";
    }

    private static boolean isUsableLanAddress(InetAddress address) {
        return address instanceof Inet4Address && !address.isAnyLocalAddress()
                && !address.isLoopbackAddress() && !address.isLinkLocalAddress();
    }

    private static boolean isVirtualAdapter(String displayName) {
        if (displayName == null) return false;
        String name = displayName.toLowerCase(java.util.Locale.ROOT);
        return name.contains("virtualbox") || name.contains("vmware") || name.contains("hyper-v")
                || name.contains("host-only") || name.contains("docker") || name.contains("wsl")
                || name.contains("vethernet") || name.contains("loopback") || name.contains("vpn") || name.contains("tunnel")
                || name.contains("tap-windows");
    }

    private final class ScreenShell extends JPanel {
        ScreenShell(String title, String description, Component content) {
            setOpaque(false);
            setLayout(new BorderLayout(0, 18));
            setBorder(BorderFactory.createEmptyBorder(10, 28, 26, 28));
            JPanel intro = new JPanel();
            intro.setOpaque(false);
            intro.setLayout(new BoxLayout(intro, BoxLayout.Y_AXIS));
            JLabel heading = UITheme.label(title, 25, true, UITheme.TEXT);
            JLabel sub = UITheme.label(description, 13, false, UITheme.MUTED);
            intro.add(heading);
            intro.add(Box.createVerticalStrut(5));
            intro.add(sub);
            add(intro, BorderLayout.NORTH);
            add(content, BorderLayout.CENTER);
        }
    }

    private final class ProfileView extends JPanel {
        private final JTextField name = new JTextField();
        private final JTextField email = new JTextField();
        private final JLabel error = UITheme.label(" ", 12, false, new Color(205, 66, 73));
        private final Map<PlayerColor, UITheme.ColorChoice> choices = new HashMap<>();
        private final TriConsumer<String, String, PlayerColor> onSave;
        private PlayerColor selected = PlayerColor.AZUL;

        ProfileView(TriConsumer<String, String, PlayerColor> onSave) {
            this.onSave = onSave;
            setOpaque(false);
            setLayout(new GridBagLayout());
            JPanel card = UITheme.card();
            card.setLayout(new BorderLayout(0, 14));
            card.setPreferredSize(new Dimension(680, 510));
            JPanel cardTitle = new JPanel();
            cardTitle.setOpaque(false);
            cardTitle.setLayout(new BoxLayout(cardTitle, BoxLayout.Y_AXIS));
            cardTitle.add(UITheme.label("Registrar perfil", 21, true, UITheme.TEXT));
            cardTitle.add(Box.createVerticalStrut(5));
            cardTitle.add(UITheme.label("Tu nombre y color aparecerán en la sala y en el tablero.", 13, false, UITheme.MUTED));
            card.add(cardTitle, BorderLayout.NORTH);

            JPanel form = new JPanel(new GridBagLayout());
            form.setOpaque(false);
            UITheme.styleField(name);
            UITheme.styleField(email);
            addFormRow(form, 0, "Nombre de usuario", name);
            addFormRow(form, 1, "Correo (opcional)", email);
            JPanel colorRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
            colorRow.setOpaque(false);
            for (PlayerColor color : PlayerColor.values()) {
                UITheme.ColorChoice choice = new UITheme.ColorChoice(color);
                choice.addActionListener(e -> chooseColor(color));
                choices.put(color, choice);
                colorRow.add(choice);
            }
            addFormRow(form, 2, "Color de jugador", colorRow);
            error.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
            addFormRow(form, 3, "", error);
            card.add(form, BorderLayout.CENTER);

            JPanel bottom = new JPanel(new BorderLayout());
            bottom.setOpaque(false);
            JLabel privacy = UITheme.label("El correo es opcional y solo se guarda en esta computadora.", 11, false, UITheme.MUTED);
            UITheme.ActionButton save = UITheme.button("Registrar y continuar", true);
            save.setPreferredSize(new Dimension(225, 44));
            save.addActionListener(e -> submit());
            bottom.add(privacy, BorderLayout.CENTER);
            bottom.add(save, BorderLayout.EAST);
            card.add(bottom, BorderLayout.SOUTH);
            add(card);
            chooseColor(PlayerColor.AZUL);
        }

        private void addFormRow(JPanel form, int row, String labelText, Component field) {
            GridBagConstraints left = new GridBagConstraints();
            left.gridx = 0; left.gridy = row; left.anchor = GridBagConstraints.NORTHWEST;
            left.insets = new Insets(8, 0, 2, 18);
            JLabel label = UITheme.label(labelText, 12, true, UITheme.TEXT);
            label.setPreferredSize(new Dimension(130, 28));
            form.add(label, left);
            GridBagConstraints right = new GridBagConstraints();
            right.gridx = 1; right.gridy = row; right.weightx = 1; right.fill = GridBagConstraints.HORIZONTAL;
            right.anchor = GridBagConstraints.NORTHWEST;
            right.insets = new Insets(5, 0, 6, 0);
            form.add(field, right);
        }

        private void chooseColor(PlayerColor color) {
            selected = color;
            for (Map.Entry<PlayerColor, UITheme.ColorChoice> entry : choices.entrySet()) {
                entry.getValue().setChosen(entry.getKey() == color);
            }
        }

        private void submit() {
            String user = name.getText().trim();
            String mail = email.getText().trim();
            if (user.isBlank() || user.length() > 24) {
                error.setText("Escribe un nombre de 1 a 24 caracteres.");
                return;
            }
            if (!mail.isBlank() && !mail.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
                error.setText("Revisa el formato del correo.");
                return;
            }
            error.setText(" ");
            onSave.accept(user, mail, selected);
        }

        void setProfile(PlayerProfile profile) {
            if (profile == null) {
                name.setText("");
                email.setText("");
                chooseColor(PlayerColor.AZUL);
            } else {
                name.setText(profile.name);
                email.setText(profile.email);
                chooseColor(profile.preferredColor);
            }
        }
    }

    private final class HomeView extends JPanel {
        private final JLabel greeting = UITheme.label("¡Hola!", 23, true, UITheme.TEXT);
        private final JLabel colorChip = UITheme.centered("AZUL", 12, true, PlayerColor.AZUL.paint);

        HomeView(Runnable create, Runnable join) {
            setOpaque(false);
            setLayout(new BorderLayout(0, 18));
            JPanel welcome = UITheme.card();
            welcome.setLayout(new BorderLayout(10, 0));
            JPanel copy = new JPanel();
            copy.setOpaque(false);
            copy.setLayout(new BoxLayout(copy, BoxLayout.Y_AXIS));
            copy.add(greeting);
            copy.add(Box.createVerticalStrut(6));
            copy.add(UITheme.label("Prepara la sala y reúne a tus amigos en la misma red.", 13, false, UITheme.MUTED));
            welcome.add(copy, BorderLayout.CENTER);
            colorChip.setOpaque(true);
            colorChip.setBorder(BorderFactory.createEmptyBorder(8, 13, 8, 13));
            welcome.add(colorChip, BorderLayout.EAST);
            add(welcome, BorderLayout.NORTH);

            JPanel actions = new JPanel(new java.awt.GridLayout(1, 2, 18, 0));
            actions.setOpaque(false);
            actions.add(actionCard("Crear sala", "Abre una partida y comparte el código de acceso con los demás.", "Crear sala", true, create));
            actions.add(actionCard("Unirse a sala", "Conecta con la dirección IP y el código que te compartió el anfitrión.", "Introducir código", false, join));
            add(actions, BorderLayout.CENTER);
            JPanel note = UITheme.card();
            note.setLayout(new BorderLayout(14, 0));
            JLabel icon = UITheme.centered("LAN", 13, true, UITheme.BLUE);
            icon.setOpaque(true); icon.setBackground(new Color(230, 241, 255));
            icon.setPreferredSize(new Dimension(58, 40));
            note.add(icon, BorderLayout.WEST);
            note.add(UITheme.label("Hasta 4 jugadores  ·  Sincronización en tiempo real  ·  Perfil e historial guardados", 13, false, UITheme.TEXT),
                    BorderLayout.CENTER);
            add(note, BorderLayout.SOUTH);
            refresh();
        }

        void refresh() {
            greeting.setText("¡Hola, " + (profile == null ? "jugador" : profile.name) + "!");
            PlayerColor color = profile == null ? PlayerColor.AZUL : profile.preferredColor;
            colorChip.setText(color.label.toUpperCase());
            colorChip.setForeground(color.paint);
            colorChip.setBackground(color.tint);
        }

        private JPanel actionCard(String title, String text, String buttonText, boolean primary, Runnable action) {
            JPanel panel = UITheme.card();
            panel.setLayout(new BorderLayout(0, 14));
            JPanel copy = new JPanel();
            copy.setOpaque(false);
            copy.setLayout(new BoxLayout(copy, BoxLayout.Y_AXIS));
            JLabel badge = UITheme.centered(primary ? "+" : "↗", 19, true, primary ? UITheme.BLUE : UITheme.GREEN);
            badge.setOpaque(true);
            badge.setBackground(primary ? new Color(228, 240, 255) : new Color(224, 246, 235));
            badge.setPreferredSize(new Dimension(48, 48));
            badge.setMaximumSize(new Dimension(48, 48));
            badge.setAlignmentX(Component.LEFT_ALIGNMENT);
            copy.add(badge);
            copy.add(Box.createVerticalStrut(22));
            copy.add(UITheme.label(title, 20, true, UITheme.TEXT));
            copy.add(Box.createVerticalStrut(9));
            copy.add(UITheme.label("<html><div style='width:300px;color:#71829a'>" + text + "</div></html>", 13, false, UITheme.MUTED));
            panel.add(copy, BorderLayout.CENTER);
            UITheme.ActionButton button = UITheme.button(buttonText, primary);
            button.setPreferredSize(new Dimension(180, 44));
            button.addActionListener(e -> action.run());
            panel.add(button, BorderLayout.SOUTH);
            return panel;
        }
    }

    private final class CreateRoomView extends JPanel {
        private final JComboBox<Integer> capacity = new JComboBox<>(new Integer[]{2, 3, 4});
        private final JTextField port = new JTextField();
        private final java.util.function.BiConsumer<Integer, Integer> create;

        CreateRoomView(java.util.function.BiConsumer<Integer, Integer> create) {
            this.create = create;
            setOpaque(false);
            setLayout(new GridBagLayout());
            JPanel card = UITheme.card();
            card.setLayout(new BorderLayout(0, 18));
            card.setPreferredSize(new Dimension(720, 440));
            JPanel title = new JPanel();
            title.setOpaque(false);
            title.setLayout(new BoxLayout(title, BoxLayout.Y_AXIS));
            title.add(UITheme.label("Configurar sala", 20, true, UITheme.TEXT));
            title.add(Box.createVerticalStrut(5));
            title.add(UITheme.label("Elige cuántos jugadores podrán entrar. La sala permitirá hasta 4.", 13, false, UITheme.MUTED));
            card.add(title, BorderLayout.NORTH);
            JPanel form = new JPanel(new GridBagLayout());
            form.setOpaque(false);
            capacity.setFont(UITheme.MEDIUM);
            capacity.setBackground(Color.WHITE);
            capacity.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
            capacity.setPreferredSize(new Dimension(270, 42));
            UITheme.styleField(port);
            port.setText(Integer.toString(preferences.getInt("port", 5050)));
            fieldRow(form, 0, "Jugadores", capacity);
            fieldRow(form, 1, "Puerto LAN", port);
            JLabel hint = UITheme.label("El puerto debe estar libre en la computadora anfitriona.", 11, false, UITheme.MUTED);
            fieldRow(form, 2, "", hint);
            card.add(form, BorderLayout.CENTER);
            JPanel bottom = new JPanel(new BorderLayout());
            bottom.setOpaque(false);
            bottom.add(UITheme.label("Al crearla, esta computadora actuará como anfitrión.", 12, false, UITheme.MUTED), BorderLayout.CENTER);
            UITheme.ActionButton button = UITheme.button("Crear sala", true);
            button.addActionListener(e -> submit());
            bottom.add(button, BorderLayout.EAST);
            card.add(bottom, BorderLayout.SOUTH);
            add(card);
        }

        private void submit() {
            Integer count = (Integer) capacity.getSelectedItem();
            Integer portNumber = parsePort(port.getText());
            if (portNumber == null) {
                JOptionPane.showMessageDialog(MainWindow.this, "El puerto debe ser un número entre 1024 y 65535.",
                        "Puerto no válido", JOptionPane.WARNING_MESSAGE);
                return;
            }
            preferences.putInt("port", portNumber);
            create.accept(count == null ? 4 : count, portNumber);
        }
    }

    private final class JoinRoomView extends JPanel {
        private final JTextField host = new JTextField();
        private final JTextField port = new JTextField();
        private final JTextField code = new JTextField();
        private final TriConsumer<String, Integer, String> join;

        JoinRoomView(TriConsumer<String, Integer, String> join) {
            this.join = join;
            setOpaque(false);
            setLayout(new GridBagLayout());
            JPanel card = UITheme.card();
            card.setLayout(new BorderLayout(0, 16));
            card.setPreferredSize(new Dimension(720, 470));
            JPanel title = new JPanel();
            title.setOpaque(false);
            title.setLayout(new BoxLayout(title, BoxLayout.Y_AXIS));
            title.add(UITheme.label("Conectar con una sala", 20, true, UITheme.TEXT));
            title.add(Box.createVerticalStrut(5));
            title.add(UITheme.label("Escribe los datos que te compartió quien creó la sala.", 13, false, UITheme.MUTED));
            card.add(title, BorderLayout.NORTH);
            JPanel form = new JPanel(new GridBagLayout());
            form.setOpaque(false);
            for (JTextField field : List.of(host, port, code)) UITheme.styleField(field);
            host.setToolTipText("Ejemplo: 192.168.1.24 o 192.168.1.24:5050");
            host.setText("");
            port.setText(Integer.toString(preferences.getInt("port", 5050)));
            code.setToolTipText("Código de cuatro caracteres");
            fieldRow(form, 0, "IP o dirección del anfitrión", host);
            fieldRow(form, 1, "Puerto", port);
            fieldRow(form, 2, "Código de sala", code);
            JLabel help = UITheme.label("Los equipos deben estar conectados al mismo Wi-Fi o red Ethernet.", 11, false, UITheme.MUTED);
            fieldRow(form, 3, "", help);
            card.add(form, BorderLayout.CENTER);
            JPanel bottom = new JPanel(new BorderLayout());
            bottom.setOpaque(false);
            bottom.add(UITheme.label("Pega IP:puerto o escribe la IP y el puerto por separado.", 12, false, UITheme.MUTED), BorderLayout.CENTER);
            UITheme.ActionButton button = UITheme.button("Unirse a la sala", true);
            button.setPreferredSize(new Dimension(190, 44));
            button.addActionListener(e -> submit());
            bottom.add(button, BorderLayout.EAST);
            card.add(bottom, BorderLayout.SOUTH);
            add(card);
        }

        private void submit() {
            String address = host.getText().trim();
            String room = code.getText().trim().toUpperCase();
            Integer portNumber = parsePort(port.getText());
            int separator = address.lastIndexOf(':');
            if (separator > 0 && address.indexOf(':') == separator) {
                String embeddedPort = address.substring(separator + 1);
                if (embeddedPort.matches("\\d+")) {
                    Integer parsedEmbeddedPort = parsePort(embeddedPort);
                    if (parsedEmbeddedPort == null) {
                        JOptionPane.showMessageDialog(MainWindow.this,
                                "El puerto de la dirección debe estar entre 1024 y 65535.",
                                "Puerto no válido", JOptionPane.WARNING_MESSAGE);
                        return;
                    }
                    address = address.substring(0, separator).trim();
                    portNumber = parsedEmbeddedPort;
                }
            }
            if (address.contains(":")) {
                JOptionPane.showMessageDialog(MainWindow.this,
                        "Escribe solo la IP o una dirección IPv4:puerto, por ejemplo 192.168.1.24:5050.",
                        "Dirección no válida", JOptionPane.WARNING_MESSAGE);
                return;
            }
            if (address.isBlank() || room.length() != 4 || portNumber == null) {
                JOptionPane.showMessageDialog(MainWindow.this,
                        "Completa la dirección IP, un puerto válido y el código de cuatro caracteres.",
                        "Datos incompletos", JOptionPane.WARNING_MESSAGE);
                return;
            }
            join.accept(address, portNumber, room);
        }
    }

    private static void fieldRow(JPanel form, int row, String labelText, Component field) {
        GridBagConstraints left = new GridBagConstraints();
        left.gridx = 0; left.gridy = row; left.anchor = GridBagConstraints.NORTHWEST;
        left.insets = new Insets(8, 0, 2, 18);
        JLabel label = UITheme.label(labelText, 12, true, UITheme.TEXT);
        label.setPreferredSize(new Dimension(155, 28));
        form.add(label, left);
        GridBagConstraints right = new GridBagConstraints();
        right.gridx = 1; right.gridy = row; right.weightx = 1; right.fill = GridBagConstraints.HORIZONTAL;
        right.anchor = GridBagConstraints.NORTHWEST;
        right.insets = new Insets(5, 0, 6, 0);
        form.add(field, right);
    }

    private final class WaitingView extends JPanel {
        private final JLabel roomCode = UITheme.label("----", 23, true, UITheme.BLUE);
        private final JLabel address = UITheme.label("Conectando…", 13, true, UITheme.TEXT);
        private final JLabel count = UITheme.label("0 jugadores", 12, false, UITheme.MUTED);
        private final JLabel notice = UITheme.label(" ", 12, false, UITheme.MUTED);
        private final JPanel playerList = new JPanel();
        private final UITheme.ActionButton readyButton = UITheme.button("Confirmar estado", true);
        private final UITheme.ActionButton startButton = UITheme.button("Iniciar partida", true);
        private final Runnable readyAction;
        private final Runnable startAction;
        private final Runnable leaveAction;
        private boolean isHost;
        private boolean isReady;
        private int capacity = 4;

        WaitingView(Runnable readyAction, Runnable startAction, Runnable leaveAction) {
            this.readyAction = readyAction;
            this.startAction = startAction;
            this.leaveAction = leaveAction;
            setOpaque(false);
            setLayout(new BorderLayout(0, 16));

            JPanel summary = UITheme.card();
            summary.setLayout(new BorderLayout(12, 0));
            JPanel codeBox = new JPanel();
            codeBox.setOpaque(false);
            codeBox.setLayout(new BoxLayout(codeBox, BoxLayout.Y_AXIS));
            codeBox.add(UITheme.label("CÓDIGO DE SALA", 10, true, UITheme.MUTED));
            codeBox.add(Box.createVerticalStrut(5));
            codeBox.add(roomCode);
            summary.add(codeBox, BorderLayout.WEST);
            JPanel addressBox = new JPanel();
            addressBox.setOpaque(false);
            addressBox.setLayout(new BoxLayout(addressBox, BoxLayout.Y_AXIS));
            addressBox.add(UITheme.label("DIRECCIÓN PARA TUS AMIGOS", 10, true, UITheme.MUTED));
            addressBox.add(Box.createVerticalStrut(8));
            addressBox.add(address);
            summary.add(addressBox, BorderLayout.CENTER);
            UITheme.ActionButton copy = UITheme.button("Copiar dirección", false);
            copy.setPreferredSize(new Dimension(145, 40));
            copy.addActionListener(e -> copyToClipboard(address.getText()));
            summary.add(copy, BorderLayout.EAST);
            add(summary, BorderLayout.NORTH);

            JPanel listCard = UITheme.card();
            listCard.setLayout(new BorderLayout(0, 12));
            JPanel listTitle = new JPanel(new BorderLayout());
            listTitle.setOpaque(false);
            listTitle.add(UITheme.label("Jugadores conectados", 17, true, UITheme.TEXT), BorderLayout.WEST);
            listTitle.add(count, BorderLayout.EAST);
            listCard.add(listTitle, BorderLayout.NORTH);
            playerList.setOpaque(false);
            playerList.setLayout(new BoxLayout(playerList, BoxLayout.Y_AXIS));
            JScrollPane scroll = new JScrollPane(playerList);
            scroll.setBorder(BorderFactory.createEmptyBorder());
            scroll.getViewport().setOpaque(false);
            scroll.setOpaque(false);
            listCard.add(scroll, BorderLayout.CENTER);
            add(listCard, BorderLayout.CENTER);

            JPanel bottom = new JPanel(new BorderLayout(12, 0));
            bottom.setOpaque(false);
            notice.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 0));
            bottom.add(notice, BorderLayout.CENTER);
            JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 9, 0));
            actions.setOpaque(false);
            UITheme.ActionButton leave = UITheme.button("Salir de sala", false);
            leave.addActionListener(e -> leaveAction.run());
            readyButton.addActionListener(e -> readyAction.run());
            startButton.addActionListener(e -> startAction.run());
            actions.add(leave);
            actions.add(readyButton);
            actions.add(startButton);
            bottom.add(actions, BorderLayout.EAST);
            add(bottom, BorderLayout.SOUTH);
        }

        void configure(String code, String ip, int port, boolean host) {
            roomCode.setText(code);
            address.setText(ip == null || ip.isBlank() ? "IP LAN no detectada" : ip + ":" + port);
            isHost = host;
            notice.setText(host
                    ? (ip == null || ip.isBlank()
                        ? "Conecta el equipo anfitrión a la red Wi-Fi o Ethernet y vuelve a crear la sala."
                        : "Comparte la dirección y el código con tu equipo.")
                    : "Conectando con el anfitrión…");
            updateButtons();
        }

        void setConnecting(boolean connecting) {
            if (connecting) {
                count.setText("Conectando…");
                notice.setText("Estableciendo conexión con la sala.");
            }
        }

        void setNotice(String message) { notice.setText(message); }

        void setSnapshot(GameSnapshot state, boolean host) {
            isHost = host;
            capacity = state.maxPlayers;
            roomCode.setText(state.roomCode);
            count.setText(state.players.size() + " / " + state.maxPlayers + " jugadores");
            notice.setText(state.message);
            PlayerSnapshot me = state.player(state.yourPlayerId);
            isReady = me != null && me.ready;
            playerList.removeAll();
            for (PlayerSnapshot player : state.players) playerList.add(playerRow(player, player.id.equals(state.currentPlayerId)));
            for (int i = state.players.size(); i < state.maxPlayers; i++) playerList.add(emptySeat(i + 1));
            playerList.revalidate();
            playerList.repaint();
            updateButtons();
        }

        private JPanel playerRow(PlayerSnapshot player, boolean active) {
            JPanel row = new JPanel(new BorderLayout(12, 0));
            row.setOpaque(true);
            row.setBackground(active ? new Color(239, 246, 255) : Color.WHITE);
            row.setBorder(BorderFactory.createCompoundBorder(new UITheme.RoundedBorder(UITheme.LINE, 11),
                    BorderFactory.createEmptyBorder(10, 12, 10, 12)));
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 64));
            JPanel id = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
            id.setOpaque(false);
            JLabel dot = UITheme.centered("●", 15, true, player.color.paint);
            JLabel name = UITheme.label(player.name, 14, true, UITheme.TEXT);
            id.add(dot);
            id.add(name);
            row.add(id, BorderLayout.WEST);
            String status = player.ready ? "Listo" : "Esperando";
            if (!player.online) status = "Desconectado";
            JLabel stateLabel = UITheme.label(status, 12, true, player.ready ? UITheme.GREEN : UITheme.MUTED);
            row.add(stateLabel, BorderLayout.EAST);
            return row;
        }

        private JPanel emptySeat(int index) {
            JPanel row = new JPanel(new BorderLayout());
            row.setOpaque(false);
            row.setBorder(BorderFactory.createCompoundBorder(new UITheme.RoundedBorder(UITheme.LINE, 11),
                    BorderFactory.createEmptyBorder(10, 14, 10, 14)));
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 64));
            row.add(UITheme.label("＋   Espacio disponible", 13, false, UITheme.MUTED), BorderLayout.WEST);
            row.add(UITheme.label("Jugador " + index, 11, false, new Color(157, 172, 190)), BorderLayout.EAST);
            return row;
        }

        private void updateButtons() {
            readyButton.setText(isReady ? "Cancelar confirmación" : "Confirmar estado");
            startButton.setVisible(isHost);
            boolean enough = snapshot != null && snapshot.players.size() >= 2
                    && snapshot.players.stream().allMatch(p -> p.online && p.ready);
            startButton.setEnabled(isHost && enough);
        }

        void reset() {
            snapshot = null;
            count.setText("0 jugadores");
            notice.setText(" ");
            playerList.removeAll();
            readyButton.setEnabled(true);
            startButton.setEnabled(false);
        }
    }

    private final class HistoryView extends JPanel {
        private final JPanel rows = new JPanel();
        private final JLabel statistics = UITheme.label("Jugadas: 0  ·  Victorias: 0", 12, false, UITheme.MUTED);

        HistoryView() {
            setOpaque(false);
            setLayout(new BorderLayout());
            JPanel card = UITheme.card();
            card.setLayout(new BorderLayout(0, 14));
            JPanel heading = new JPanel(new GridLayout(0, 1, 0, 4));
            heading.setOpaque(false);
            heading.add(UITheme.label("Partidas recientes", 17, true, UITheme.TEXT));
            heading.add(statistics);
            card.add(heading, BorderLayout.NORTH);
            rows.setOpaque(false);
            rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS));
            JScrollPane scroll = new JScrollPane(rows);
            scroll.setBorder(BorderFactory.createEmptyBorder());
            scroll.getViewport().setOpaque(false);
            scroll.setOpaque(false);
            card.add(scroll, BorderLayout.CENTER);
            add(card, BorderLayout.CENTER);
        }

        void reload() {
            rows.removeAll();
            if (profile != null) {
                long[] totals = database.playerStatistics(profile.id);
                statistics.setText("Partidas terminadas: " + totals[0] + "  ·  Victorias: " + totals[1]);
            }
            List<String[]> games = database.recentGames(20);
            if (games.isEmpty()) {
                rows.add(UITheme.label("Todavía no hay partidas guardadas.", 13, false, UITheme.MUTED));
            } else {
                for (String[] game : games) {
                    JPanel row = new JPanel(new BorderLayout(12, 0));
                    row.setOpaque(false);
                    row.setBorder(BorderFactory.createCompoundBorder(new UITheme.RoundedBorder(UITheme.LINE, 10),
                            BorderFactory.createEmptyBorder(12, 14, 12, 14)));
                    row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 66));
                    row.add(UITheme.label("Sala " + game[0], 13, true, UITheme.TEXT), BorderLayout.WEST);
                    row.add(UITheme.label(game[1], 13, true, "FINISHED".equals(game[3]) ? UITheme.GREEN : UITheme.MUTED),
                            BorderLayout.CENTER);
                    row.add(UITheme.label(game[2], 11, false, UITheme.MUTED), BorderLayout.EAST);
                    rows.add(row);
                    rows.add(Box.createVerticalStrut(8));
                }
            }
            rows.revalidate();
            rows.repaint();
        }
    }

    private final class SettingsView extends JPanel {
        private final JTextField port = new JTextField();
        private final JLabel databasePath;
        private final java.util.function.IntConsumer save;

        SettingsView(String path, java.util.function.IntConsumer save) {
            this.save = save;
            this.databasePath = UITheme.label(path, 12, false, UITheme.MUTED);
            setOpaque(false);
            setLayout(new GridBagLayout());
            JPanel card = UITheme.card();
            card.setLayout(new BorderLayout(0, 16));
            card.setPreferredSize(new Dimension(720, 430));
            card.add(UITheme.label("Conexión y datos", 19, true, UITheme.TEXT), BorderLayout.NORTH);
            JPanel form = new JPanel(new GridBagLayout());
            form.setOpaque(false);
            UITheme.styleField(port);
            fieldRow(form, 0, "Puerto de sala", port);
            fieldRow(form, 1, "Base de datos", databasePath);
            JLabel note = UITheme.label("<html>En la computadora anfitriona, permite PARCHÍS en el firewall para redes privadas.<br>"
                    + "Todos los equipos deben estar conectados al mismo router o red local.</html>", 12, false, UITheme.MUTED);
            fieldRow(form, 2, "Red local", note);
            card.add(form, BorderLayout.CENTER);
            UITheme.ActionButton saveButton = UITheme.button("Guardar ajustes", true);
            saveButton.addActionListener(e -> {
                Integer value = parsePort(port.getText());
                if (value == null) {
                    JOptionPane.showMessageDialog(MainWindow.this, "Usa un puerto entre 1024 y 65535.",
                            "Puerto no válido", JOptionPane.WARNING_MESSAGE);
                } else {
                    save.accept(value);
                    JOptionPane.showMessageDialog(MainWindow.this, "Ajustes guardados.", "PARCHÍS",
                            JOptionPane.INFORMATION_MESSAGE);
                }
            });
            card.add(saveButton, BorderLayout.SOUTH);
            add(card);
        }

        void refresh() {
            port.setText(Integer.toString(preferences.getInt("port", 5050)));
            databasePath.setText(database.location());
        }
    }

    private static Integer parsePort(String value) {
        try {
            int port = Integer.parseInt(value.trim());
            return port >= 1024 && port <= 65535 ? port : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static void copyToClipboard(String text) {
        try {
            java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new java.awt.datatransfer.StringSelection(text), null);
        } catch (Exception ignored) {
        }
    }

    private static final class DiceBrand extends JPanel {
        DiceBrand() {
            setOpaque(false);
            setPreferredSize(new Dimension(46, 46));
        }

        @Override protected void paintComponent(java.awt.Graphics graphics) {
            java.awt.Graphics2D g = (java.awt.Graphics2D) graphics.create();
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(UITheme.BLUE);
            g.fillRoundRect(0, 0, 44, 44, 14, 14);
            g.setColor(Color.WHITE);
            int[][] dots = {{13, 13}, {30, 13}, {21, 21}, {13, 30}, {30, 30}};
            for (int[] dot : dots) g.fillOval(dot[0] - 3, dot[1] - 3, 6, 6);
            g.dispose();
        }
    }
}

@FunctionalInterface
interface TriConsumer<A, B, C> {
    void accept(A a, B b, C c);
}
