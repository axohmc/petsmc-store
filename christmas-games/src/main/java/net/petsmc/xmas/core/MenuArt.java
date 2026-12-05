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
 * The drawn {@code /xmas} picker's title art (Clean 3B, 5-row chest with 4 sunken inventory-slot game rows and a
 * bottom Candy Canes balance + red X footer): glyphs of the font {@code xmasgames:menu} from the pack
 * {@code PetsMC-XmasGames-<version>.zip}, placed as {@code ui/xmas-ui.properties} describes. Both come from
 * {@code ui/build_xmas_ui.py}, which builds every chrome piece from the PetsMC UI kit and packs crisp dynamic
 * bitmap font atlases so live Candy Cane payouts, player counts, countdowns, and the viewer's Candy Canes balance
 * render directly inside the chest title without any thick outlined subtext.
 */
public final class MenuArt {

    /** A placed static glyph: its code point, the GUI x of its left edge, and its advance. */
    record Piece(char cp, int x, int adv) {
    }

    /** A floating icon glyph placed at a caller-chosen x (Candy Cane or live status dot). */
    record Glyph(char cp, int adv) {
    }

    /** A bitmap font alphabet + foreground widths shared across row baselines. */
    static final class FontSpec {
        private final Map<Character, Integer> indexByChar;
        private final int[] widths;
        private final boolean shadowed;
        private final int spacePx;

        FontSpec(String alphabet, String widthsCsv, boolean shadowed, int spacePx) {
            String[] parts = widthsCsv.split(",");
            if (alphabet.isEmpty() || parts.length != alphabet.length()) {
                throw new IllegalStateException("alphabet/widths mismatch (" + alphabet.length() + " vs " + parts.length + ")");
            }
            this.indexByChar = new HashMap<>(alphabet.length() * 2);
            this.widths = new int[alphabet.length()];
            for (int i = 0; i < alphabet.length(); i++) {
                this.indexByChar.put(alphabet.charAt(i), i);
                this.widths[i] = Integer.parseInt(parts[i].trim());
            }
            this.shadowed = shadowed;
            this.spacePx = spacePx;
        }

        int indexOf(char c) {
            Integer idx = indexByChar.get(c);
            return idx == null ? -1 : idx;
        }

        /** Rendered pixel width (matches {@code build_xmas_ui.py} exact Minecraft FontRenderer simulation). */
        int measure(String s) {
            if (s == null || s.isEmpty()) return 0;
            int w = 0;
            boolean lastWasGlyph = false;
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == ' ') {
                    w += spacePx;
                    lastWasGlyph = false;
                    continue;
                }
                int idx = indexOf(c);
                if (idx < 0) {
                    w += spacePx;
                    lastWasGlyph = false;
                    continue;
                }
                w += widths[idx] + 1;
                lastWasGlyph = true;
            }
            return lastWasGlyph ? Math.max(0, w - 1) : w;
        }

        /** Truncates {@code s} cleanly so {@link #measure(String)} never exceeds {@code maxPx}. */
        String truncate(String s, int maxPx) {
            if (s == null || s.isEmpty() || maxPx <= 0) return "";
            if (measure(s) <= maxPx) return s;
            int len = s.length();
            while (len > 0 && measure(s.substring(0, len).trim()) > maxPx) {
                len--;
            }
            return s.substring(0, len).trim();
        }
    }

    /** Clean 3B chest dimensions: 4 game rows + 1 footer row = 5 rows (45 slots). */
    public static final int ROWS = 5;
    public static final int GAMES = 4;

    private static final int PEN_START = 8;
    private static final int RIGHT_EDGE = 164;
    private static final int LEFT_SUB_X = 34;
    private static final int FOOTER_CANE_X = 10;
    private static final int FOOTER_TEXT_X = 20;
    private static final int FOOTER_MAX_WIDTH = 127;
    private static final List<String> DOT_COLOURS = List.of("green", "gold", "red", "blue", "grey");

    private final Key font;
    private final String version;
    private final String packFile;
    private final String packSha1;
    private final Map<String, Piece> pieces;
    private final String[] rowGame = new String[GAMES];
    private final Glyph[] rowCanes = new Glyph[GAMES];
    private final Glyph footerCane;
    private final Map<String, Glyph>[] rowDots;
    private final char[] fontTopBase = new char[GAMES];
    private final char[] fontBotWhiteBase = new char[GAMES];
    private final char[] fontBotSilverBase = new char[GAMES];
    private final char fontFooterBase;
    private final FontSpec mcShadowFont;
    private final FontSpec mcFooterFont;
    private final FontSpec s5ShadowFont;

    @SuppressWarnings("unchecked")
    MenuArt(Properties p) {
        String[] f = require(p, "font").split(":", 2);
        font = Key.key(f[0], f[1]);
        version = p.getProperty("version", "?");
        packFile = p.getProperty("pack", "").trim();
        packSha1 = p.getProperty("pack.sha1", "").trim().toLowerCase(Locale.ROOT);
        if (packFile.isEmpty() || packSha1.isEmpty()) throw new IllegalStateException("no pack / pack.sha1");
        if (!"list3b".equals(p.getProperty("layout", "").trim())) {
            throw new IllegalStateException("expected layout=list3b");
        }
        int propRows = Integer.parseInt(p.getProperty("rows", "0").trim());
        if (propRows != ROWS) throw new IllegalStateException("expected rows=" + ROWS + ", got " + propRows);

        pieces = new HashMap<>();
        for (String key : List.of("frame", "tab", "lights", "close")) {
            pieces.put(key, parsePiece(key, require(p, key)));
        }
        rowDots = new Map[GAMES];
        for (int r = 0; r < GAMES; r++) {
            pieces.put("row." + r + ".on", parsePiece("row." + r + ".on", require(p, "row." + r + ".on")));
            pieces.put("row." + r + ".off", parsePiece("row." + r + ".off", require(p, "row." + r + ".off")));
            rowGame[r] = require(p, "row." + r + ".game");
            rowCanes[r] = parseGlyph("cane." + r, require(p, "cane." + r));
            rowDots[r] = new HashMap<>();
            for (String col : DOT_COLOURS) {
                rowDots[r].put(col, parseGlyph("dot." + r + "." + col, require(p, "dot." + r + "." + col)));
            }
            fontTopBase[r] = parseHexChar("font.top." + r, require(p, "font.top." + r));
            fontBotWhiteBase[r] = parseHexChar("font.bot_white." + r, require(p, "font.bot_white." + r));
            fontBotSilverBase[r] = parseHexChar("font.bot_silver." + r, require(p, "font.bot_silver." + r));
        }
        footerCane = parseGlyph("cane.footer", require(p, "cane.footer"));
        fontFooterBase = parseHexChar("font.footer", require(p, "font.footer"));

        String alphaMc = require(p, "alphabet.mc");
        String widthsMc = require(p, "widths.mc");
        String alphaS5 = require(p, "alphabet.s5");
        String widthsS5 = require(p, "widths.s5");
        mcShadowFont = new FontSpec(alphaMc, widthsMc, true, 3);
        mcFooterFont = new FontSpec(alphaMc, widthsMc, false, 3);
        s5ShadowFont = new FontSpec(alphaS5, widthsS5, true, 2);
    }

    private static String require(Properties p, String key) {
        String v = p.getProperty(key);
        if (v == null || v.trim().isEmpty()) throw new IllegalStateException("missing " + key + " in xmas-ui.properties");
        return v.trim();
    }

    private static Piece parsePiece(String key, String raw) {
        String[] v = raw.split(",");
        if (v.length < 3) throw new IllegalStateException("bad piece " + key + ": " + raw);
        return new Piece(parseHexChar(key, v[0]), Integer.parseInt(v[1].trim()), Integer.parseInt(v[2].trim()));
    }

    private static Glyph parseGlyph(String key, String raw) {
        String[] v = raw.split(",");
        if (v.length < 2) throw new IllegalStateException("bad glyph " + key + ": " + raw);
        return new Glyph(parseHexChar(key, v[0]), Integer.parseInt(v[1].trim()));
    }

    private static char parseHexChar(String key, String hex) {
        try {
            return (char) Integer.parseInt(hex.trim(), 16);
        } catch (NumberFormatException e) {
            throw new IllegalStateException("bad hex code point for " + key + ": " + hex, e);
        }
    }

    /** The art table from the jar, or null (logged) when missing or invalid: {@code /xmas} falls back to plain chest. */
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

    /** Loads from a Properties object (used by unit tests). */
    public static MenuArt fromProperties(Properties p) {
        return new MenuArt(p);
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

    /** The game id whose icon and display title row {@code i} carries. */
    public String rowGame(int i) {
        return rowGame[i];
    }

    /** Picks {@code full} if it fits cleanly left of the Close button, otherwise {@code compact}. */
    public String fitFooter(String full, String compact) {
        if (full != null && mcFooterFont.measure(full) <= FOOTER_MAX_WIDTH) return full;
        if (compact != null && mcFooterFont.measure(compact) <= FOOTER_MAX_WIDTH) return compact;
        return mcFooterFont.truncate(compact == null ? full : compact, FOOTER_MAX_WIDTH);
    }

    /** Starts building a drawn menu title. */
    public Title title() {
        return new Title();
    }

    public final class Title {
        private final StringBuilder sb = new StringBuilder(256);
        private int pen = PEN_START;

        private Title() {
        }

        /** Moves the pen to GUI x using the power-of-two space glyphs (largest steps first). */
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

        private void emitGlyph(Glyph g) {
            sb.append(g.cp());
            pen += g.adv();
        }

        private void drawText(int x, String text, char baseCp, FontSpec spec) {
            if (text == null || text.isEmpty()) return;
            moveTo(x);
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (c == ' ') {
                    moveTo(pen + spec.spacePx);
                    continue;
                }
                int idx = spec.indexOf(c);
                if (idx < 0) {
                    moveTo(pen + spec.spacePx);
                    continue;
                }
                sb.append((char) (baseCp + idx));
                if (spec.shadowed) {
                    // Shadowed bitmap cell has opaque width (gw + 1), so Minecraft advances (gw + 2);
                    // rewind 1px with U+F800 so the 1px shadow sits inside the 1px inter-character gap.
                    pen += spec.widths[idx] + 2;
                    sb.append((char) 0xF800);
                    pen -= 1;
                } else {
                    pen += spec.widths[idx] + 1;
                }
            }
        }

        /** Draws a static piece at its configured GUI x (frame, tab, lights, close, row.<i>.on|off). */
        public boolean piece(String name) {
            Piece p = pieces.get(name);
            if (p == null) return false;
            moveTo(p.x());
            sb.append(p.cp());
            pen += p.adv();
            return true;
        }

        /** Draws row {@code r}'s sunken inventory-slot plate ({@code on} = live, {@code off} = disabled/dimmed). */
        public boolean row(int r, boolean on) {
            if (r < 0 || r >= GAMES) return false;
            return piece("row." + r + (on ? ".on" : ".off"));
        }

        /** Draws row {@code r}'s dynamic Candy Cane payout, left context subtext, live status dot, and live status. */
        public Title rowContent(int r, MenuRowInfo info) {
            if (r < 0 || r >= GAMES || info == null) return this;
            String payout = info.payout() == null ? "" : info.payout().trim();
            if (!payout.isEmpty()) {
                int rw = mcShadowFont.measure(payout);
                int rx = RIGHT_EDGE - rw;
                moveTo(rx - 8);
                emitGlyph(rowCanes[r]);
                drawText(rx, payout, fontTopBase[r], mcShadowFont);
            }

            String status = info.status() == null ? "" : info.status().trim().toUpperCase(Locale.ROOT);
            int leftLimitX = RIGHT_EDGE;
            if (!status.isEmpty()) {
                int lw = s5ShadowFont.measure(status);
                int lx = RIGHT_EDGE - lw;
                Glyph dot = info.dotColour() == null ? null : rowDots[r].get(info.dotColour().toLowerCase(Locale.ROOT));
                if (dot != null) {
                    moveTo(lx - 5);
                    emitGlyph(dot);
                    leftLimitX = lx - 5 - 4;
                } else {
                    leftLimitX = lx - 4;
                }
                drawText(lx, status, fontBotWhiteBase[r], s5ShadowFont);
            }

            String leftSub = info.leftSub() == null ? "" : info.leftSub().trim().toUpperCase(Locale.ROOT);
            if (!leftSub.isEmpty()) {
                int maxLeftW = leftLimitX - LEFT_SUB_X;
                String fit = s5ShadowFont.truncate(leftSub, maxLeftW);
                if (!fit.isEmpty()) {
                    drawText(LEFT_SUB_X, fit, fontBotSilverBase[r], s5ShadowFont);
                }
            }
            return this;
        }

        /** Draws the bottom-left Candy Cane icon and viewer's live Candy Canes balance in normal {@code #404040} text. */
        public Title footerBalance(String text) {
            if (text == null || text.isBlank()) return this;
            String fit = mcFooterFont.truncate(text.trim(), FOOTER_MAX_WIDTH);
            if (fit.isEmpty()) return this;
            moveTo(FOOTER_CANE_X);
            emitGlyph(footerCane);
            drawText(FOOTER_TEXT_X, fit, fontFooterBase, mcFooterFont);
            return this;
        }

        /** The finished title: one run in {@code xmasgames:menu}, white so every bitmap keeps its true colours. */
        public Component build() {
            return Component.text(sb.toString()).font(font).color(NamedTextColor.WHITE);
        }

        @Override
        public String toString() {
            return sb.toString();
        }
    }
}
