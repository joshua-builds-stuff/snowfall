import java.awt.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.regex.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/** Desktop installer. Run from google-tv with JDK 17+ and Android platform-tools. */
public final class SnowfallInstaller {
    static final String ACTIVITY = "app.shuv.snowfall.tv/.MainActivity";
    static final Path APK = Path.of("app/build/outputs/apk/debug/app-debug.apk");
    record Device(String address, String label, String transport) {
        public String toString() { return label + "   ·   " + address; }
    }

    // Reject command options, ADB transport syntax and malformed addresses before invoking adb.
    static String endpoint(String input) {
        String s = input.strip();
        Matcher m = Pattern.compile("(\\[[0-9a-fA-F:]+]|[a-zA-Z0-9.-]{1,253})(?::([0-9]{1,5}))?").matcher(s);
        if (!m.matches()) throw new IllegalArgumentException("Enter a TV address, optionally followed by its port.");
        String host = m.group(1);
        if (host.startsWith("[")) {
            try {
                if (!host.contains(":") || !(InetAddress.getByName(host) instanceof Inet6Address))
                    throw new UnknownHostException();
            } catch (UnknownHostException e) {
                throw new IllegalArgumentException("Use a bracketed IPv6 address.");
            }
        } else if (host.matches("[0-9.]+")) {
            String[] parts = host.split("\\.", -1);
            if (parts.length != 4) throw new IllegalArgumentException("Enter all four parts of the IP address.");
            for (String part : parts) {
                if (!part.matches("0|[1-9][0-9]{0,2}") || Integer.parseInt(part) > 255)
                    throw new IllegalArgumentException("Invalid TV IP address.");
            }
        } else {
            for (String part : host.split("\\.", -1)) {
                if (!part.matches("[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?"))
                    throw new IllegalArgumentException("Invalid TV hostname.");
            }
        }
        int port = m.group(2) == null ? 5555 : Integer.parseInt(m.group(2));
        if (port < 1 || port > 65535) throw new IllegalArgumentException("Use a port between 1 and 65535.");
        return host + ":" + port;
    }

    static List<Device> parseDevices(String attached, String advertised) {
        Map<String, Device> devices = new LinkedHashMap<>();
        for (String line : attached.lines().toList()) {
            String[] parts = line.strip().split("\\s+");
            if (parts.length < 3 || !parts[1].equals("device")
                    || !parts[0].matches("[a-zA-Z0-9\\[][a-zA-Z0-9_.:\\[\\]-]{0,254}")) continue;
            String model = "Connected device", id = "";
            for (String part : parts) {
                if (part.matches("model:[a-zA-Z0-9._-]+")) model = part.substring(6).replace('_', ' ');
                if (part.matches("transport_id:[1-9][0-9]*")) id = part.substring(13);
            }
            if (!id.isEmpty()) devices.put(parts[0], new Device(parts[0], model, id));
        }
        for (String line : advertised.lines().toList()) {
            String[] parts = line.strip().split("\\s+");
            if (parts.length != 3 || !parts[1].matches("_adb(?:-tls-connect)?\\._tcp\\.?")
                    || !parts[2].matches("(?:[0-9.]+|\\[[0-9a-fA-F:]+]):[0-9]+")) continue;
            // Only show resolved connect endpoints. Never use pairing ports or run service names.
            try {
                String address = endpoint(parts[2]);
                devices.putIfAbsent(address, new Device(address, "Wireless debugging", ""));
            } catch (IllegalArgumentException ignored) { }
        }
        return List.copyOf(devices.values());
    }

    @FunctionalInterface
    interface Adb {
        String run(String... args) throws IOException, InterruptedException;
    }

    static String adb(String... args) throws IOException, InterruptedException {
        String binary = File.separatorChar == '\\' ? "adb.exe" : "adb";
        for (String env : List.of("ANDROID_HOME", "ANDROID_SDK_ROOT")) {
            String sdk = System.getenv(env);
            if (sdk != null && !sdk.isBlank()) {
                Path path = Path.of(sdk, "platform-tools", binary);
                if (Files.isExecutable(path)) { binary = path.toString(); break; }
            }
        }
        List<String> command = new ArrayList<>();
        command.add(binary);
        Collections.addAll(command, args);
        Process process;
        try {
            process = new ProcessBuilder(command).redirectErrorStream(true).start();
        } catch (IOException e) {
            throw new IOException("Cannot run adb. Set ANDROID_HOME or add platform-tools to PATH.", e);
        }
        // Drain the pipe while waiting. A missing device must never block the UI.
        try {
            process.getOutputStream().close();
            FutureTask<String> output = new FutureTask<>(() -> {
                try (InputStream in = process.getInputStream()) {
                    return new String(in.readNBytes(131072), StandardCharsets.UTF_8).strip();
                }
            });
            Thread reader = new Thread(output, "adb-output");
            reader.setDaemon(true);
            reader.start();
            if (!process.waitFor(command.contains("install") ? 120 : 15, TimeUnit.SECONDS))
                throw new IOException("ADB timed out. Check the address and the TV’s authorization prompt.");
            String result = output.get(3, TimeUnit.SECONDS);
            if (process.exitValue() != 0) {
                if (result.isEmpty()) throw new IOException("ADB failed. Check the TV connection.");
                throw new IOException(result.length() <= 180 ? result : "…" + result.substring(result.length() - 179));
            }
            return result;
        } catch (ExecutionException | TimeoutException e) {
            throw new IOException("Could not read ADB output.", e);
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }

    static List<Device> discover(Adb adb) throws IOException, InterruptedException {
        String attached = adb.run("devices", "-l");
        String services;
        try {
            services = adb.run("mdns", "services");
        } catch (IOException e) {
            if (parseDevices(attached, "").isEmpty())
                throw new IOException("mDNS unavailable. Enter the TV address manually.", e);
            services = "";
        }
        return parseDevices(attached, services);
    }

    static Device check(Adb adb, String input, Device selected) throws IOException, InterruptedException {
        String address = input.strip();
        if (selected == null || !selected.address().equals(address)) {
            selected = null;
            for (Device d : parseDevices(adb.run("devices", "-l"), "")) {
                if (d.address().equals(address)) { selected = d; break; }
            }
        }
        boolean existing = selected != null && !selected.transport().isEmpty();
        if (!existing) {
            address = endpoint(address);
            String reply = adb.run("connect", address);
            if (!reply.lines().anyMatch(l -> l.startsWith("connected to ") || l.startsWith("already connected to ")))
                throw new IOException("Could not connect. Check the debugging port and pair the TV in ADB.");
        }
        for (Device tv : parseDevices(adb.run("devices", "-l"), "")) {
            if (!tv.address().equals(address) || (existing && !selected.transport().equals(tv.transport()))) continue;
            String features = adb.run("-t", tv.transport(), "shell", "pm", "list", "features");
            if (features.lines().noneMatch(l -> l.equals("feature:android.software.leanback")
                    || l.equals("feature:android.hardware.type.television")))
                throw new IOException("This device does not report Android TV support. Check the selected target.");
            return tv;
        }
        throw new IOException("TV unavailable. Approve debugging on the TV or pair it first, then try again.");
    }

    static void install(Adb adb, Device tv, boolean launch) throws IOException, InterruptedException {
        // A transport ID changes on reconnection. Don't follow an IP to a different device.
        if (!parseDevices(adb.run("devices", "-l"), "").contains(tv))
            throw new IOException("The connection changed. Check your TV again.");
        String reply = adb.run("-t", tv.transport(), "install", "-r", APK.toString());
        if (reply.lines().noneMatch(l -> l.strip().equals("Success")))
            throw new IOException("Installation failed. " + reply);
        if (launch) {
            String result = adb.run("-t", tv.transport(), "shell", "am", "start", "-W", "-n", ACTIVITY);
            if (result.lines().noneMatch(l -> l.strip().equals("Status: ok")))
                throw new IOException("Installed. Open Snowfall from the TV’s Apps menu.");
        }
    }

    static void requireApk() throws IOException, InterruptedException {
        // Incremental Gradle prevents reinstalling an old APK after a source update.
        Path wrapper = Path.of("gradle/wrapper/gradle-wrapper.jar");
        if (!Files.isRegularFile(wrapper))
            throw new IOException("Start the installer from the google-tv folder.");
        Path java = Path.of(System.getProperty("java.home"), "bin",
                File.separatorChar == '\\' ? "java.exe" : "java");
        int code = new ProcessBuilder(java.toString(), "-jar", wrapper.toString(),
                "--console=plain", "assembleDebug").inheritIO().start().waitFor();
        if (code != 0 || !Files.isRegularFile(APK))
            throw new IOException("Could not build the app. Check the Android SDK and terminal output.");
    }

    @SuppressWarnings("serial") // This installer never serializes Swing components.
    static final class Panel extends JPanel {
        private static final Color INK = new Color(0x123444);
        final JTextField address = new JTextField();
        final JButton discover = new JButton("Find TVs");
        final JComboBox<Device> choices = new JComboBox<>();
        final JButton check = new JButton("Check TV");
        final JButton install = new JButton("Install Snowfall");
        final JCheckBox launch = new JCheckBox("Open Snowfall after installation", true);
        final JTextArea status = new JTextArea(3, 42);
        private final Adb adb;
        private Device verified;

        Panel(Adb adb) {
            super(new BorderLayout());
            this.adb = adb;
            JPanel header = new JPanel(new BorderLayout()) {
                @Override protected void paintComponent(Graphics graphics) {
                    super.paintComponent(graphics);
                    Graphics2D g = (Graphics2D) graphics.create();
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g.setPaint(new GradientPaint(0, 0, INK, getWidth(), getHeight(), new Color(0x155d68)));
                    g.fillRect(0, 0, getWidth(), getHeight());
                    g.translate(getWidth() - 55, getHeight() / 2);
                    g.setColor(new Color(0xc9f4ed));
                    g.setStroke(new BasicStroke(2.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    for (int i = 0; i < 6; i++) {
                        g.drawLine(0, 0, 0, -24);
                        g.drawLine(0, -12, 7, -18);
                        g.drawLine(0, -12, -7, -18);
                        g.rotate(Math.PI / 3);
                    }
                    g.dispose();
                }
            };
            header.setBorder(new EmptyBorder(23, 26, 23, 26));
            JLabel title = new JLabel("Snowfall for TV");
            title.setForeground(Color.WHITE);
            title.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 25));
            JLabel tag = new JLabel("GOOGLE TV   /   ANDROID TV");
            tag.setForeground(new Color(0xa1dbd0));
            tag.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
            header.add(tag, BorderLayout.NORTH);
            header.add(title, BorderLayout.CENTER);
            add(header, BorderLayout.NORTH);

            JPanel form = new JPanel();
            form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
            form.setBorder(new EmptyBorder(22, 26, 18, 26));
            JLabel label = new JLabel("TV address");
            label.setLabelFor(address);
            label.setFont(label.getFont().deriveFont(Font.BOLD, 15f));
            JLabel hint = new JLabel("Enter a host or IP and the TV’s debugging port, for example tv.local:5555.");
            hint.setFont(hint.getFont().deriveFont(Font.PLAIN, 13f));
            address.setToolTipText("Use the connection port shown by Wireless debugging, not the pairing port.");
            address.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 15));
            address.setPreferredSize(new Dimension(310, 35));
            address.setMargin(new Insets(4, 8, 4, 8));
            JPanel row = new JPanel(new BorderLayout(8, 0));
            row.add(address, BorderLayout.CENTER);
            row.add(discover, BorderLayout.EAST);
            choices.setPrototypeDisplayValue(new Device("tv.local:5555", "Connected TV", ""));
            choices.getAccessibleContext().setAccessibleName("Discovered devices");
            choices.setVisible(false);
            choices.setRenderer(new DefaultListCellRenderer() {
                @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                                          boolean selected, boolean focus) {
                    return super.getListCellRendererComponent(list, value == null ? "Choose a device…" : value,
                            index, selected, focus);
                }
            });
            status.setFocusable(false);
            status.setEditable(false);
            status.setLineWrap(true);
            status.setWrapStyleWord(true);
            status.setOpaque(false);
            status.setFont(hint.getFont().deriveFont(Font.PLAIN, 13f));
            status.getAccessibleContext().setAccessibleName("Installation status");
            status.setText("Pair the TV with Android Debug Bridge first. Find TVs lists connected devices and nearby wireless debugging services.");
            JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
            actions.add(check);
            actions.add(Box.createHorizontalStrut(10));
            actions.add(install);
            install.setEnabled(false);
            for (JComponent component : List.of(label, row, hint, choices, launch, status, actions)) {
                component.setAlignmentX(LEFT_ALIGNMENT);
                form.add(component);
                if (component != actions) form.add(Box.createVerticalStrut(component == hint ? 12 : 8));
            }
            add(form, BorderLayout.CENTER);

            address.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
                public void insertUpdate(javax.swing.event.DocumentEvent e) { addressChanged(); }
                public void removeUpdate(javax.swing.event.DocumentEvent e) { addressChanged(); }
                public void changedUpdate(javax.swing.event.DocumentEvent e) { addressChanged(); }
                private void addressChanged() {
                    invalidateTarget();
                    // setText on a selection replaces the old text in two events.
                    SwingUtilities.invokeLater(() -> {
                        if (choices.getSelectedItem() instanceof Device d && !address.getText().equals(d.address()))
                            choices.setSelectedIndex(-1);
                    });
                }
            });
            address.addActionListener(e -> check.doClick());
            choices.addActionListener(e -> {
                if (choices.getSelectedItem() instanceof Device tv) address.setText(tv.address());
            });
            discover.addActionListener(e -> {
                invalidateTarget();
                choices.removeAllItems();
                choices.setVisible(false);
                run("Looking for devices…", () -> discover(adb), found -> {
                    choices.setModel(new DefaultComboBoxModel<>(found.toArray(Device[]::new)));
                    choices.setSelectedIndex(-1);
                    choices.setVisible(!found.isEmpty());
                    resizeWindow();
                    status.setText(found.isEmpty()
                        ? "No devices found. Enter the TV address manually or try Find TVs again."
                        : "Choose a device from the list, then check the TV. Other Android devices may also appear.");
                });
            });
            check.addActionListener(e -> {
                invalidateTarget();
                String input = address.getText();
                Device selected = (Device) choices.getSelectedItem();
                run("Checking the TV…", () -> check(adb, input, selected), tv -> {
                    verified = tv;
                    status.setText("Ready to install on " + tv + ". Confirm the model and address before continuing.");
                });
            });
            install.addActionListener(e -> {
                Device tv = verified;
                if (tv == null) return;
                boolean open = launch.isSelected();
                invalidateTarget();
                run("Preparing the app and installing on " + tv + "…", () -> {
                    requireApk();
                    install(adb, tv, open);
                    return tv;
                }, done -> status.setText("Snowfall installed on " + done + ". Screensaver settings are unchanged."));
            });
        }

        private void resizeWindow() {
            Window window = SwingUtilities.getWindowAncestor(this);
            if (window != null) window.pack();
        }

        private void invalidateTarget() {
            if (verified != null) status.setText("Check the TV before installing.");
            verified = null;
            install.setEnabled(false);
        }

        private <T> void run(String message, Callable<T> task, Consumer<T> success) {
            status.setText(message);
            setBusy(true);
            new SwingWorker<T, Void>() {
                protected T doInBackground() throws Exception { return task.call(); }
                protected void done() {
                    try {
                        success.accept(get());
                    } catch (ExecutionException e) {
                        String error = Objects.toString(e.getCause().getMessage(), "Check the TV connection.");
                        status.setText(error.replaceAll("\\s+", " ").strip());
                        status.setCaretPosition(0);
                        resizeWindow();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        status.setText("Operation interrupted.");
                    } finally {
                        setBusy(false);
                    }
                }
            }.execute();
        }

        private void setBusy(boolean busy) {
            for (JComponent item : List.of(address, discover, choices, check, launch)) item.setEnabled(!busy);
            install.setEnabled(!busy && verified != null);
            setCursor(Cursor.getPredefinedCursor(busy ? Cursor.WAIT_CURSOR : Cursor.DEFAULT_CURSOR));
        }
    }

    public static void main(String[] args) {
        try {
            if (args.length == 0) {
                if (GraphicsEnvironment.isHeadless())
                    throw new IOException("No display. Use --list or pass a TV address on the command line.");
                SwingUtilities.invokeLater(() -> {
                    try {
                        UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
                    } catch (ReflectiveOperationException | UnsupportedLookAndFeelException ignored) { }
                    JFrame frame = new JFrame("Snowfall for TV");
                    frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
                    Panel panel = new Panel(SnowfallInstaller::adb);
                    panel.address.setText(System.getenv().getOrDefault("TV_HOST", ""));
                    frame.setContentPane(panel);
                    frame.pack();
                    frame.setMinimumSize(frame.getSize());
                    frame.setLocationRelativeTo(null);
                    frame.setVisible(true);
                    panel.address.requestFocusInWindow();
                });
            } else if (args.length == 1 && args[0].equals("--list")) {
                List<Device> found = discover(SnowfallInstaller::adb);
                if (found.isEmpty()) System.out.println("No devices found. Enter the TV address manually.");
                found.forEach(System.out::println);
            } else if (args.length == 1 && !args[0].startsWith("-")) {
                Device tv = check(SnowfallInstaller::adb, args[0], null);
                System.out.println("Installing Snowfall on " + tv);
                requireApk();
                install(SnowfallInstaller::adb, tv, !"0".equals(System.getenv("LAUNCH_NOW")));
                System.out.println("Installation complete. Screensaver settings are unchanged.");
            } else {
                System.out.println("Usage: install-tv.sh [--list | HOST[:PORT] | CONNECTED_SERIAL]");
                if (args.length != 1 || !args[0].equals("--help")) System.exit(2);
            }
        } catch (Exception e) {
            System.err.println(e.getMessage());
            System.exit(1);
        }
    }
}
