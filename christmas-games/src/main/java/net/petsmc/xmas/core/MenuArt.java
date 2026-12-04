package net.petsmc.xmas.core;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * The drawn /xmas picker's title art (sample A, "four picture cards" in a 2x2 grid): glyphs of the font
 * {@code xmasgames:menu} from the pack PetsMC-XmasGames-&lt;version&gt;.zip, placed as {@code ui/xmas-ui.properties} says.
 * Both come from {@code ui/build_xmas_ui.py}, which draws every piece with the PetsMC UI kit, so the menu looks like the
 * live PetsMC menus. A chest title is one line of text starting at GUI x 8; every glyph already has its height in the
 * font, so drawing is only moving the pen along x (the space glyphs U+F800 + i = -2^i px, U+F820 + i = +2^i px) and
 * writing glyphs in the order they stack (frame, tab, lights, cards, the X).
 */
public final class MenuArt {

    /** A placed glyph: its code point, the GUI x of its left edge, its advance. */
    record Piece(char cp, int x, int adv) {
    }

    /** The cards, in menu order. */
    public static final int CARDS = 4;
    private static final int PEN_START = 8;

    private final Key font;
    private final String version;
    private final String packFile;
    private final String packSha1;
    private final Map<String, Piece> pieces;
    private final String[] cardGame = new String[CARDS];

    MenuArt(Properties p) {
        String[] f = p.getProperty("font").split(":", 2);
        font = Key.key(f[0], f[1]);
        version = p.getProperty("version", "?");
        packFile = p.getProperty("pack", "").trim();
        packSha1 = p.getProperty("pack.sha1", "").trim().toLowerCase(Locale.ROOT);
        if (packFile.isEmpty() || packSha1.isEmpty()) throw new IllegalStateException("no pack / pack.sha1");
        if (!"cards".equals(p.getProperty("layout", "").trim())) throw new IllegalStateException("not the cards layout");
        pieces = new HashMap<>();
        for (String k : p.stringPropertyNames()) {
            if (k.equals("frame") || k.equals("tab") || k.equals("lights") || k.equals("close")
                    || (k.startsWith("card.") && (k.endsWith(".on") || k.endsWith(".off")))) {
                String[] v = p.getProperty(k).split(",");
                pieces.put(k, new Piece((char) Integer.parseInt(v[0].trim(), 16), Integer.parseInt(v[1].trim()),
                        Integer.parseInt(v[2].trim())));
            }
        }
        for (String must : List.of("frame", "tab", "lights", "close")) {
            if (!pieces.containsKey(must)) throw new IllegalStateException("no " + must + " in xmas-ui.properties");
        }
        for (int i = 0; i < CARDS; i++) {
            cardGame[i] = p.getProperty("card." + i + ".game", "").trim();
            if (cardGame[i].isEmpty() || !pieces.containsKey("card." + i + ".on") || !pieces.containsKey("card." + i + ".off")) {
                throw new IllegalStateException("card " + i + " is incomplete in xmas-ui.properties");
            }
        }
    }

    /** The art table from the jar, or null (logged) when it is missing or broken: the menu stays the plain chest. */
    public static MenuArt load(JavaPlugin plugin) {
        try (InputStream in = plugin.getResource("ui/xmas-ui.properties")) {
            if (in == null) {
                plugin.getLogger().warning("ui/xmas-ui.properties is missing from the jar: /xmas stays a plain chest.");
                return null;
            }
            Properties p = new Properties();
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return new MenuArt(p);
        } catch (Exception e) {
            plugin.getLogger().warning("ui/xmas-ui.properties could not be read (" + e + "): /xmas stays a plain chest.");
            return null;
        }
    }

    public String version() {
        return version;
    }

    /** The pack zip this table was built with (its file name in Nexo's external_packs folder) and its sha1. */
    public String packFile() {
        return packFile;
    }

    public String packSha1() {
        return packSha1;
    }

    /** The game whose picture and name card {@code i} carries. */
    public String cardGame(int i) {
        return cardGame[i];
    }

    /** A title being drawn. */
    public Title title() {
        return new Title();
    }

    public final class Title {
        private final StringBuilder sb = new StringBuilder(64);
        private int pen = PEN_START;

        private Title() {
        }

        /** Moves the pen to GUI x (the space glyphs, largest steps first). */
        public Title moveTo(int x) {
            int d = x - pen;
            for (int i = 9; i >= 0 && d != 0; i--) {
                int step = 1 << i;
                while (d >= step) {
                    sb.append((char) (0xF820 + i));
                    d -= step;
                }
                while (-d >= step) {
                    sb.append((char) (0xF800 + i));
                    d += step;
                }
            }
            pen = x;
            return this;
        }

        /** A piece at its own place (frame, tab, lights, close, card.&lt;i&gt;.on|off); false if there is none. */
        public boolean piece(String name) {
            Piece p = pieces.get(name);
            if (p == null) return false;
            moveTo(p.x());
            sb.append(p.cp());
            pen += p.adv();
            return true;
        }

        /** Card {@code i} in its game's colour ({@code on}) or dark (the game is switched off). */
        public boolean card(int i, boolean on) {
            return piece("card." + i + (on ? ".on" : ".off"));
        }

        /** The finished title: one run in the art's font, white so the glyphs keep their own colours. */
        public Component build() {
            return Component.text(sb.toString()).font(font).color(NamedTextColor.WHITE);
        }

        @Override
        public String toString() {
            return sb.toString();
        }
    }
}
