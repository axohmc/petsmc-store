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
 * The drawn /xmas picker's title art (sample B, "one game a row"): glyphs of the font {@code xmasgames:menu} from the
 * pack PetsMC-XmasGames-&lt;version&gt;.zip, placed as {@code ui/xmas-ui.properties} says. Both come from
 * {@code ui/build_xmas_ui.py}, which draws every piece with the PetsMC UI kit, so the menu looks like the live
 * PetsMC menus. A chest title is one line of text starting at GUI x 8; every glyph already has its height in the
 * font, so drawing is only moving the pen along x (the space glyphs U+F800 + i = -2^i px, U+F820 + i = +2^i px) and
 * writing glyphs in the order they stack (frame, tab, lights, bars, words).
 */
public final class MenuArt {

    /** A placed glyph: its code point, the GUI x of its left edge (or a trophy's ink width), its advance. */
    record Piece(char cp, int x, int adv) {
    }

    private static final int PEN_START = 8;

    private final Key font;
    private final String version;
    private final String packFile;
    private final String packSha1;
    private final Map<String, Piece> pieces;
    private final char[] textBase;
    private final List<String> styles;
    private final int[] widths;
    private final int gap, space;
    private final char neg;
    private final int nameX, valueEnd, valueGap, trophyGap;

    private MenuArt(Properties p) {
        String[] f = p.getProperty("font").split(":", 2);
        font = Key.key(f[0], f[1]);
        version = p.getProperty("version", "?");
        packFile = p.getProperty("pack", "").trim();
        packSha1 = p.getProperty("pack.sha1", "").trim().toLowerCase(Locale.ROOT);
        if (packFile.isEmpty() || packSha1.isEmpty()) throw new IllegalStateException("no pack / pack.sha1");
        pieces = new HashMap<>();
        for (String k : p.stringPropertyNames()) {
            if (k.equals("frame") || k.equals("tab") || k.equals("lights") || k.equals("close")
                    || k.startsWith("bar.") || k.startsWith("trophy.")) {
                String[] v = p.getProperty(k).split(",");
                pieces.put(k, new Piece((char) Integer.parseInt(v[0].trim(), 16), Integer.parseInt(v[1].trim()),
                        Integer.parseInt(v[2].trim())));
            }
        }
        textBase = new char[4];
        for (int r = 0; r < textBase.length; r++) {
            textBase[r] = (char) Integer.parseInt(p.getProperty("text." + r).trim(), 16);
        }
        styles = List.of(p.getProperty("text.styles").split(","));
        String[] w = p.getProperty("text.widths").split(",");
        widths = new int[w.length];
        for (int i = 0; i < w.length; i++) widths[i] = Integer.parseInt(w[i].trim());
        gap = Integer.parseInt(p.getProperty("text.gap").trim());
        space = Integer.parseInt(p.getProperty("text.space").trim());
        neg = (char) Integer.parseInt(p.getProperty("text.neg").trim(), 16);
        nameX = Integer.parseInt(p.getProperty("layout.name.x").trim());
        valueEnd = Integer.parseInt(p.getProperty("layout.value.end").trim());
        valueGap = Integer.parseInt(p.getProperty("layout.value.gap").trim());
        trophyGap = Integer.parseInt(p.getProperty("layout.trophy.gap").trim());
        for (String must : List.of("frame", "tab", "lights", "close")) {
            if (!pieces.containsKey(must)) throw new IllegalStateException("no " + must + " in xmas-ui.properties");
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

    public boolean hasBar(int row, String colour) {
        return pieces.containsKey("bar." + row + "." + colour);
    }

    public boolean hasStyle(String colour) {
        return styles.contains("cap_" + colour);
    }

    /** Fill width of s in the bars' capitals (what the layout measures; the kit's lettering.width). */
    public int textWidth(String s) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            int cw = charWidth(Character.toUpperCase(s.charAt(i)));
            w += cw < 0 ? space : cw + gap;
        }
        return Math.max(0, w - gap);
    }

    /** A capital's fill width, or -1 when it is a space or the capitals have no such glyph (drawn as a space). */
    private int charWidth(char ch) {
        if (ch == ' ' || ch < 32 || ch > 126) return -1;
        int w = widths[ch - 32];
        return w <= 0 ? -1 : w;
    }

    /** The trophy's ink width (its glyph without the shadow column), for the layout. */
    public int trophyInk(int row, String colour) {
        Piece p = pieces.get("trophy." + row + "." + colour);
        return p == null ? 0 : p.x();
    }

    public int nameX() {
        return nameX;
    }

    /**
     * Where a live line of fill width {@code w} starts so that it ends at the layout's end, or -1 when it would come
     * closer than the layout's gap to the name ({@code nameW} wide): then the bar shows the name only.
     */
    public int valueStart(int nameW, int w) {
        int x = valueEnd - w + 1;
        return x - (nameX + nameW) >= valueGap ? x : -1;
    }

    public int trophyGap() {
        return trophyGap;
    }

    /** A title being drawn. */
    public Title title() {
        return new Title();
    }

    public final class Title {
        private final StringBuilder sb = new StringBuilder(256);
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

        /** A piece at its own place (frame, tab, lights, close, bar.&lt;row&gt;.&lt;colour&gt;); false if there is none. */
        public boolean piece(String name) {
            Piece p = pieces.get(name);
            if (p == null) return false;
            moveTo(p.x());
            sb.append(p.cp());
            pen += p.adv();
            return true;
        }

        /** The trophy of a row in a colour with its ink's left edge at GUI x. */
        public boolean trophy(int row, String colour, int x) {
            Piece p = pieces.get("trophy." + row + "." + colour);
            if (p == null) return false;
            moveTo(x);
            sb.append(p.cp());
            pen += p.adv();
            return true;
        }

        /**
         * s in the bars' capitals of a colour (cap_&lt;colour&gt;) on a game row, its first fill pixel at GUI x fillX
         * (each glyph's outline is 1 px left of its fill, so the pen starts 1 px earlier).
         */
        public void text(int row, String colour, String s, int fillX) {
            int si = styles.indexOf("cap_" + colour);
            if (si < 0 || row < 0 || row >= textBase.length || s.isEmpty()) return;
            moveTo(fillX - 1);
            for (int i = 0; i < s.length(); i++) {
                char ch = Character.toUpperCase(s.charAt(i));
                int cw = charWidth(ch);
                if (cw < 0) {
                    sb.append(' ');
                    pen += space;
                    continue;
                }
                sb.append((char) (textBase[row] + si * 96 + (ch - 32)));
                sb.append(neg);
                pen += cw + gap;
            }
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

    /** "TNT Run" or "&lt;#E23C3C&gt;TNT Run" as the bars draw it: plain words in capitals. */
    public static String capitals(String miniMessage) {
        return Msg.plain(miniMessage).toUpperCase(Locale.ROOT).trim();
    }
}
