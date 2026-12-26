package de.maxzwo.tpoddiscord;

import github.scarsz.discordsrv.DiscordSRV;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.*;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.nodes.*;

/** Only used on the SMP. Never reads a token into logs or moves it to the addon config. */
final class SmpDiscordConfig {
    record Setting(String yaml, Object value) {}
    static final Map<String,Setting> CONFIG = Map.of(
        "Channels", new Setting("{}", Map.of()),
        "DiscordConsoleChannelId", new Setting("\"000000000000000000\"", "000000000000000000"),
        "DiscordChatChannelDiscordToMinecraft", new Setting("false", false),
        "DiscordChatChannelMinecraftToDiscord", new Setting("false", false),
        "MinecraftDiscordAccountLinkedUsePM", new Setting("false", false),
        "MinecraftDiscordAccountLinkedRoleNameToAddUserTo", new Setting("\"\"", "")
    );
    static final Map<String,Setting> SYNC = Map.of(
        "GroupRoleSynchronizationGroupsAndRolesToSync", new Setting("{}", Map.of())
    );
    private static Yaml yaml() {
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        return new Yaml(new SafeConstructor(options));
    }
    private static Map<?,?> contents(String source) {
        Object data = yaml().load(source);
        if (!(data instanceof Map<?,?> map)) throw new IllegalStateException("DiscordSRV-Konfiguration ist keine YAML-Tabelle.");
        return map;
    }
    private static int position(String source, int codePointIndex) {
        return source.offsetByCodePoints(0, codePointIndex);
    }
    // A block mapping's end mark may include whitespace up to the next root key.
    // Stop at its final actual value instead, preserving unrelated comments/entries.
    private static int meaningfulEnd(Node n) {
        if (n instanceof MappingNode m && m.getFlowStyle() == org.yaml.snakeyaml.DumperOptions.FlowStyle.BLOCK
            && !m.getValue().isEmpty()) return meaningfulEnd(m.getValue().getLast().getValueNode());
        if (n instanceof SequenceNode s && s.getFlowStyle() == org.yaml.snakeyaml.DumperOptions.FlowStyle.BLOCK
            && !s.getValue().isEmpty()) return meaningfulEnd(s.getValue().getLast());
        return n.getEndMark().getIndex();
    }
    record Edit(int start, int end, String replacement) {}
    static String patch(String source, Map<String,Setting> settings) {
        Map<?,?> original = contents(source);
        Node n = yaml().compose(new StringReader(source));
        if (!(n instanceof MappingNode root)) throw new IllegalStateException("Ungültige DiscordSRV-Konfiguration.");
        List<Edit> edits = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (NodeTuple entry : root.getValue()) {
            if (!(entry.getKeyNode() instanceof ScalarNode key)) continue;
            String name = key.getValue();
            Setting setting = settings.get(name);
            if (setting == null) continue;
            if (!seen.add(name)) throw new IllegalStateException("Doppelter DiscordSRV-Schlüssel.");
            if (Objects.equals(original.get(name), setting.value())) continue;
            Node value = entry.getValueNode();
            int keyEnd = position(source, key.getEndMark().getIndex());
            int start = position(source, value.getStartMark().getIndex());
            int end = position(source, meaningfulEnd(value));
            if (keyEnd >= source.length() || source.charAt(keyEnd) != ':' || start < keyEnd + 1)
                throw new IllegalStateException("Unbekanntes Format eines DiscordSRV-Schlüssels.");
            // Preserve a trailing inline comment on normal scalars or flow maps.
            // Replace block values starting directly after the colon.
            edits.add(new Edit(keyEnd + 1, end, " " + setting.yaml()));
        }
        StringBuilder out = new StringBuilder(source);
        edits.sort(Comparator.comparingInt(Edit::start).reversed());
        for (Edit edit : edits) out.replace(edit.start(), edit.end(), edit.replacement());
        String newline = source.contains("\r\n") ? "\r\n" : "\n";
        for (String key : new TreeSet<>(settings.keySet())) if (!seen.contains(key)) {
            if (!out.isEmpty() && out.charAt(out.length()-1) != '\n') out.append(newline);
            out.append(key).append(": ").append(settings.get(key).yaml()).append(newline);
        }
        String result = out.toString();
        Map<Object,Object> expected = new HashMap<>(original);
        settings.forEach((key,setting)->expected.put(key,setting.value()));
        if (!expected.equals(contents(result))) throw new IllegalStateException("DiscordSRV-Konfiguration nicht eindeutig änderbar; keine Datei wurde überschrieben.");
        return result;
    }
    record Change(Path path, String before, String after) {}
    static Change plan(Path path, Map<String,Setting> settings) throws Exception {
        if (!Files.isRegularFile(path) || Files.isSymbolicLink(path))
            throw new IllegalStateException("DiscordSRV-Konfigurationsdatei fehlt oder ist verlinkt.");
        String before = Files.readString(path, StandardCharsets.UTF_8);
        return new Change(path, before, patch(before,settings));
    }
    private static void write(Path path, String text) throws Exception {
        Path tmp = Files.createTempFile(path.getParent(), ".tpod-discord-", ".tmp");
        try {
            // Temp file is created private; preserve the original file's access mode when possible.
            Files.writeString(tmp,text,StandardCharsets.UTF_8);
            try { Files.setPosixFilePermissions(tmp, Files.getPosixFilePermissions(path)); }
            catch (UnsupportedOperationException ignored) {}
            try { Files.move(tmp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException ex) { Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(tmp); }
    }
    private static void backup(Change change) throws Exception {
        Path p;
        try {
            p = Files.createTempFile(change.path().getParent(),change.path().getFileName()+".tpod-", ".bak",
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        } catch (UnsupportedOperationException ex) {
            p = Files.createTempFile(change.path().getParent(),change.path().getFileName()+".tpod-", ".bak");
        }
        Files.writeString(p,change.before(),StandardCharsets.UTF_8);
    }
    static boolean compatible() {
        var c=DiscordSRV.config();
        var ds=DiscordSRV.getPlugin();
        return c.getMap("Channels").isEmpty() && ds.getChannels().isEmpty()
            && "000000000000000000".equals(c.getString("DiscordConsoleChannelId"))
            && !c.getBoolean("DiscordChatChannelDiscordToMinecraft")
            && !c.getBoolean("DiscordChatChannelMinecraftToDiscord")
            && !c.getBoolean("MinecraftDiscordAccountLinkedUsePM")
            && c.getString("MinecraftDiscordAccountLinkedRoleNameToAddUserTo").isBlank()
            && ds.getGroupSynchronizables().isEmpty();
    }
    static void prepare(DiscordAddon addon) throws Exception {
        if (!addon.smp) return;
        var ds=DiscordSRV.getPlugin();
        var folder=ds.getDataFolder().toPath();
        List<Change> changes = new ArrayList<>();
        try {
            for (Change c : List.of(plan(folder.resolve("config.yml"),CONFIG),plan(folder.resolve("synchronization.yml"),SYNC)))
                if (!c.before().equals(c.after())) changes.add(c);
        } catch (Exception ex) {
            throw new IllegalStateException("DiscordSRV-Konfiguration konnte nicht sicher gelesen werden; keine Änderung vorgenommen. Dateiformat prüfen.");
        }
        List<Change> written = new ArrayList<>();
        try {
            for (Change c: changes) {
                if (!Files.readString(c.path()).equals(c.before())) throw new IllegalStateException("DiscordSRV-Datei wurde gleichzeitig verändert.");
                backup(c);
            }
            for (Change c: changes) { write(c.path(),c.after()); written.add(c); }
            // Same supported reload methods as DiscordSRV's own reload command; no bot restart/login.
            if (!changes.isEmpty() || !compatible()) {
                ds.reloadConfig();
                ds.reloadChannels();
            }
            if (!compatible()) throw new IllegalStateException("DiscordSRV-Konfiguration ist noch nicht aktiv.");
        } catch (Exception ex) {
            boolean restored=true;
            for (Change c:written) try { write(c.path(),c.before()); } catch(Exception failure) { restored=false; }
            try { ds.reloadConfig(); ds.reloadChannels(); } catch(Exception failure) { restored=false; }
            throw new IllegalStateException(restored
                ? "Automatische SMP-DiscordSRV-Konfiguration fehlgeschlagen; vorhandene Einstellungen bleiben erhalten."
                : "Automatische SMP-DiscordSRV-Konfiguration fehlgeschlagen; lokale .tpod-*.bak-Dateien prüfen.");
        }
        if (!changes.isEmpty()) addon.getLogger().info("SMP: DiscordSRV-Konfiguration automatisch angepasst. Bot-Token und übrige Einstellungen unverändert; lokale Sicherungen erstellt.");
    }
}
