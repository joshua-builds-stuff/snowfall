import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import javax.swing.SwingUtilities;

/** Run with a headless JDK. No host adb, graphical display or network needed. */
public class SnowfallInstallerTest {
    static final String DEVICES = """
        List of devices attached
        emulator-5588 device product:sdk model:Living_Room device:tv transport_id:2
        192.0.2.8:5555 offline transport_id:4
        hidden unauthorized transport_id:7
        """;
    static final String SERVICES = """
        List of discovered mdns services
        adb-first _adb-tls-pairing._tcp 192.0.2.8:33122
        adb-first _adb-tls-connect._tcp 192.0.2.8:42567
        duplicate _adb-tls-connect._tcp. 192.0.2.8:42567
        adb-other _adb._tcp 192.0.2.9:5555
        other _http._tcp 192.0.2.10:8080
        bad _adb._tcp -s
        bad _adb._tcp 999.9.9.9:3
        """;
    static final String CONNECTED = "192.0.2.8:42567 device model:Test_TV transport_id:8\n";
    static final class Fake implements SnowfallInstaller.Adb {
        String devices = DEVICES;
        boolean authorized = true, tv = true, unavailable, failedInstall;
        final List<String> calls = new ArrayList<>();

        public String run(String... args) throws IOException {
            String cmd = String.join(" ", args);
            calls.add(cmd);
            if (cmd.equals("devices -l")) return devices;
            if (cmd.equals("mdns services")) {
                if (unavailable) throw new IOException("mdns disabled");
                return SERVICES;
            }
            if (cmd.equals("connect 192.0.2.8:42567")) {
                if (authorized) devices += CONNECTED;
                return "connected to 192.0.2.8:42567";
            }
            if (cmd.matches("-t [28] shell pm list features"))
                return tv ? "feature:android.software.leanback" : "feature:android.hardware.touchscreen";
            if (cmd.equals("-t 8 install -r " + SnowfallInstaller.APK)) return failedInstall ? "Failure" : "Success";
            if (cmd.equals("-t 8 shell am start -W -n " + SnowfallInstaller.ACTIVITY)) return "Status: ok";
            throw new AssertionError("Unexpected command " + cmd);
        }
    }

    static void require(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    static void fails(Callable<?> action) throws Exception {
        try { action.call(); }
        catch (IOException | IllegalArgumentException expected) { return; }
        throw new AssertionError("Expected refusal");
    }

    static void clickAndWait(javax.swing.JButton button) throws Exception {
        CountDownLatch ready = new CountDownLatch(1);
        SwingUtilities.invokeAndWait(() -> {
            require(button.isEnabled());
            button.addPropertyChangeListener("enabled", e -> {
                if (Boolean.TRUE.equals(e.getNewValue())) ready.countDown();
            });
            button.doClick();
        });
        require(ready.await(5, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> {});
    }

    public static void main(String[] args) throws Exception {
        require(SnowfallInstaller.endpoint(" den.local ").equals("den.local:5555"));
        require(SnowfallInstaller.endpoint("[2001:db8::1]:46789").equals("[2001:db8::1]:46789"));
        require(SnowfallInstaller.endpoint("192.0.2.9").equals("192.0.2.9:5555"));
        for (String bad : List.of("", "192.0.2.999", "192.0.2", "host:0", "host:65536", "host:abc",
                "host:-1", "foo:1234:99", "host/path", "a..b", "--help", "-s", "x;echo", "x\nq", "[::::]"))
            fails(() -> SnowfallInstaller.endpoint(bad));
        Fake fake = new Fake();
        var found = SnowfallInstaller.discover(fake);
        require(found.size() == 3);
        require(found.get(1).address().equals("192.0.2.8:42567"));
        require(fake.calls.equals(List.of("devices -l", "mdns services")));
        fake.unavailable = true;
        require(SnowfallInstaller.discover(fake).equals(found.subList(0, 1)));
        fake.unavailable = false;
        var direct = SnowfallInstaller.check(fake, "emulator-5588", found.get(0));
        require(direct.transport().equals("2"));
        require(SnowfallInstaller.check(fake, "emulator-5588", null).equals(direct));
        fake.authorized = false;
        fails(() -> SnowfallInstaller.check(fake, "192.0.2.8:42567", null));
        fake.authorized = true;
        fake.tv = false;
        fails(() -> SnowfallInstaller.check(fake, "192.0.2.8:42567", null));
        fake.tv = true;
        var checked = SnowfallInstaller.check(fake, found.get(1).address(), found.get(1));
        require(checked.transport().equals("8"));
        require(fake.calls.stream().noneMatch(c -> c.contains("install")));
        fake.devices = CONNECTED.replace("id:8", "id:9");
        fails(() -> { SnowfallInstaller.install(fake, checked, true); return null; });
        require(fake.calls.stream().noneMatch(c -> c.contains("install")));
        fake.devices = CONNECTED;
        fake.failedInstall = true;
        fails(() -> { SnowfallInstaller.install(fake, checked, true); return null; });
        fake.failedInstall = false;
        SnowfallInstaller.install(fake, checked, false);
        require(fake.calls.stream().noneMatch(c -> c.contains("am start")));
        SnowfallInstaller.install(fake, checked, true);
        require(fake.calls.get(fake.calls.size()-1).startsWith("-t 8 shell am start"));

        Fake gui = new Fake();
        var panel = new FutureTask<>(() -> new SnowfallInstaller.Panel(gui));
        SwingUtilities.invokeAndWait(panel);
        var view = panel.get();
        require(gui.calls.isEmpty());
        clickAndWait(view.discover);
        SwingUtilities.invokeAndWait(() -> {
            require(view.address.getText().isEmpty());
            require(!view.install.isEnabled());
            view.choices.setSelectedIndex(1);
            require(view.address.getText().equals("192.0.2.8:42567"));
        });
        clickAndWait(view.check);
        SwingUtilities.invokeAndWait(() -> {
            require(view.install.isEnabled());
            require(view.status.getText().contains("Test TV"));
            view.address.setText("new-tv.local");
            require(!view.install.isEnabled());
            require(gui.calls.stream().noneMatch(c -> c.contains("install")));
        });
        SwingUtilities.invokeAndWait(() -> require(view.choices.getSelectedIndex() == -1));
        System.out.println("PASS TV address, discovery, device selection, authorization, reconnect and install");
    }
}
