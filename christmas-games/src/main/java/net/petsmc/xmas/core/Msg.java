package net.petsmc.xmas.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.title.Title;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Every player-facing line, from messages.yml (MiniMessage). Keys are dotted paths, e.g.
 * {@code "tntrun.double-jump"}. Placeholders are passed as pairs:
 * {@code Msg.send(p, "arena.joined", "player", p.getName(), "count", "3")} fills {@code <player>}
 * and {@code <count>}. {@code <prefix>} and {@code <game>} style tags in values are parsed too.
 * A key whose value is a list is joined with new lines (or returned per line by {@link #components}).
 * <p>PetsMC Gem Shop palette: pink #FF4DA9, gold #FFCC24, green #4DDC1E, red #FF4444, blue #19B8FF,
 * purple #AD68F4, orange #FF9428, mint #22F5C8, white #FFFFFF, grey #AAAAAA, dark #555555.
 * Separator: » only. Numbers via {@link #num} ("1.2K"), times via {@link #time} ("1m 12s").
 */
public final class Msg {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static YamlConfiguration cfg = new YamlConfiguration();
    private static String prefix = "";
    private static Logger log = Logger.getLogger("XmasGames");
    private static final Set<String> WARNED = new HashSet<>();

    private Msg() {
    }

    /** Loads plugins/XmasGames/messages.yml (copied from the jar first time), jar values as defaults. */
    public static void load(JavaPlugin plugin) {
        log = plugin.getLogger();
        File f = new File(plugin.getDataFolder(), "messages.yml");
        if (!f.exists()) plugin.saveResource("messages.yml", false);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        try (InputStream in = plugin.getResource("messages.yml")) {
            if (in != null) {
                y.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
            }
        } catch (Exception e) {
            log.warning("Could not read default messages.yml: " + e);
        }
        cfg = y;
        prefix = y.getString("prefix", "");
        WARNED.clear();
    }

    /** True when the key exists (in the file or the jar defaults). */
    public static boolean has(String key) {
        return cfg.contains(key);
    }

    /** The raw MiniMessage string ("" if the key is blank; the key itself if missing). */
    public static String raw(String key) {
        if (cfg.isList(key)) return String.join("\n", cfg.getStringList(key));
        String s = cfg.getString(key);
        if (s == null) {
            if (WARNED.add(key)) log.warning("Missing message key: " + key);
            return key;
        }
        return s;
    }

    /** Raw lines of a key (a list key gives each entry, a string key one line). */
    public static List<String> rawLines(String key) {
        if (cfg.isList(key)) return cfg.getStringList(key);
        return List.of(raw(key));
    }

    // ---------------------------------------------------------------- components

    /** Parses any MiniMessage string with placeholder pairs. */
    public static Component parse(String mini, String... kv) {
        return MM.deserialize(mini, resolver(kv));
    }

    /** The message for a key as a component. */
    public static Component component(String key, String... kv) {
        return parse(raw(key), kv);
    }

    /** One component per line of the key (for lore). */
    public static List<Component> components(String key, String... kv) {
        List<Component> out = new ArrayList<>();
        for (String line : rawLines(key)) out.add(parse(line, kv));
        return out;
    }

    /** Like {@link #component} but not italic (for item names). */
    public static Component item(String key, String... kv) {
        return noItalic(component(key, kv));
    }

    /** Like {@link #components} but not italic (for item lore). */
    public static List<Component> lore(String key, String... kv) {
        List<Component> out = new ArrayList<>();
        for (Component c : components(key, kv)) out.add(noItalic(c));
        return out;
    }

    /** Escapes "<" so player-typed text shows literally inside a placeholder. */
    public static String escape(String text) {
        return text == null ? "" : MM.escapeTags(text);
    }

    /** A MiniMessage string as plain text (tags removed), e.g. for console logs. */
    public static String plain(String mini) {
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                .serialize(MM.deserialize(mini));
    }

    /** Removes italics unless the component sets them itself (item names and lore). */
    public static Component noItalic(Component c) {
        return c.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    private static TagResolver resolver(String... kv) {
        TagResolver.Builder b = TagResolver.builder();
        b.resolver(Placeholder.parsed("prefix", prefix));
        for (int i = 0; i + 1 < kv.length; i += 2) {
            String k = kv[i].toLowerCase(Locale.ROOT);
            b.resolver(Placeholder.parsed(k, kv[i + 1] == null ? "" : kv[i + 1]));
        }
        return b.build();
    }

    // ---------------------------------------------------------------- sending

    /** Sends prefix + message. Blank messages are not sent. */
    public static void send(CommandSender to, String key, String... kv) {
        if (to == null) return;
        String r = raw(key);
        if (r.isEmpty()) return;
        to.sendMessage(parse(prefix + r, kv));
    }

    /** Sends the message without the prefix (headers, list lines). */
    public static void sendRaw(CommandSender to, String key, String... kv) {
        if (to == null) return;
        String r = raw(key);
        if (r.isEmpty()) return;
        to.sendMessage(parse(r, kv));
    }

    /** send() to every player in the collection. */
    public static void broadcast(Collection<? extends Player> to, String key, String... kv) {
        String r = raw(key);
        if (r.isEmpty()) return;
        Component c = parse(prefix + r, kv);
        for (Player p : to) p.sendMessage(c);
    }

    /** Title + subtitle from two keys (either may be null), times in ticks. */
    public static void title(Player p, String titleKey, String subKey, int fadeIn, int stay, int fadeOut, String... kv) {
        if (p == null) return;
        Component t = titleKey == null ? Component.empty() : component(titleKey, kv);
        Component s = subKey == null ? Component.empty() : component(subKey, kv);
        p.showTitle(Title.title(t, s, Title.Times.times(ticks(fadeIn), ticks(stay), ticks(fadeOut))));
    }

    /** Title with default times (5 / 30 / 10 ticks). */
    public static void title(Player p, String titleKey, String subKey, String... kv) {
        title(p, titleKey, subKey, 5, 30, 10, kv);
    }

    /** Action bar line, routed through PetsCore's ActionBar coordinator at EXCLUSIVE priority. */
    public static void actionBar(Player p, String key, String... kv) {
        if (p == null) return;
        CoreActionBar.send(p, component(key, kv));
    }

    private static Duration ticks(int t) {
        return Duration.ofMillis(Math.max(0, t) * 50L);
    }

    // ---------------------------------------------------------------- formatting

    /** 1000 → "1,000", 2500 → "2,500". */
    public static String comma(long n) {
        return String.format(Locale.US, "%,d", n);
    }

    /** 950 → "950", 1234 → "1.2K", 1500000 → "1.5M". */
    public static String num(long n) {
        long a = Math.abs(n);
        if (a < 1000) return Long.toString(n);
        String[] units = {"K", "M", "B", "T"};
        double v = n;
        int u = -1;
        while (Math.abs(v) >= 1000 && u < units.length - 1) {
            v /= 1000.0;
            u++;
        }
        String s = String.format(Locale.ROOT, "%.1f", v);
        if (s.endsWith(".0")) s = s.substring(0, s.length() - 2);
        return s + units[u];
    }

    /** 72000 → "1m 12s", 45000 → "45s", 3720000 → "1h 2m". */
    public static String time(long ms) {
        long s = Math.max(0, ms) / 1000;
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        if (h > 0) return h + "h " + m + "m";
        if (m > 0) return m + "m " + sec + "s";
        return sec + "s";
    }

    /** 72340 → "1m 12.34s", 9870 → "9.87s" (personal bests). */
    public static String timeExact(long ms) {
        long t = Math.max(0, ms);
        long m = t / 60000;
        double sec = (t % 60000) / 1000.0;
        String s = String.format(Locale.ROOT, "%.2fs", sec);
        return m > 0 ? m + "m " + s : s;
    }

    /** "Snow Globe" style Title Case for ids like "snow_globe". */
    public static String titleCase(String s) {
        StringBuilder b = new StringBuilder();
        for (String w : s.replace('_', ' ').replace('-', ' ').split(" ")) {
            if (w.isEmpty()) continue;
            if (b.length() > 0) b.append(' ');
            b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1).toLowerCase(Locale.ROOT));
        }
        return b.toString();
    }
}
