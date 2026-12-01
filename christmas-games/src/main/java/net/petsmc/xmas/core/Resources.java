package net.petsmc.xmas.core;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Keeps plugins/XmasGames/config.yml and messages.yml in step with the jar while nobody has edited
 * them: if the file on disk is exactly the copy an earlier jar wrote, a newer jar version replaces
 * it. A file an admin changed is never touched (new keys still work: the jar copy is the default).
 */
public final class Resources {

    private Resources() {
    }

    /** Copies {@code name} from the jar when missing, or when the disk copy is an unedited older jar copy. */
    public static void sync(JavaPlugin plugin, String name) {
        File out = new File(plugin.getDataFolder(), name);
        File mark = new File(plugin.getDataFolder(), "." + name + ".jar-sha");
        try (InputStream in = plugin.getResource(name)) {
            if (in == null) return;
            byte[] jar = in.readAllBytes();
            String jarSha = sha(jar);
            if (!out.exists()) {
                write(out, jar);
                Files.writeString(mark.toPath(), jarSha, StandardCharsets.UTF_8);
                return;
            }
            String diskSha = sha(Files.readAllBytes(out.toPath()));
            if (diskSha.equals(jarSha)) {
                if (!mark.exists()) Files.writeString(mark.toPath(), jarSha, StandardCharsets.UTF_8);
                return;
            }
            String last = mark.exists() ? Files.readString(mark.toPath(), StandardCharsets.UTF_8).trim() : "";
            if (diskSha.equals(last)) {
                write(out, jar);
                Files.writeString(mark.toPath(), jarSha, StandardCharsets.UTF_8);
                plugin.getLogger().info("Updated " + name + " to the jar's newer version (it was never edited).");
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Could not sync " + name + ": " + e);
        }
    }

    private static void write(File f, byte[] data) throws Exception {
        File dir = f.getParentFile();
        if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("cannot create " + dir);
        Files.write(f.toPath(), data);
    }

    private static String sha(byte[] data) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    }
}
