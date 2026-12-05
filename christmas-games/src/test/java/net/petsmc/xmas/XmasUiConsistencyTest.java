package net.petsmc.xmas;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.petsmc.xmas.core.ArenaGame;
import net.petsmc.xmas.core.GameBar;
import net.petsmc.xmas.core.Items;
import net.petsmc.xmas.core.LeaveReason;
import net.petsmc.xmas.core.Menu;
import net.petsmc.xmas.core.MenuArt;
import net.petsmc.xmas.core.MenuRowInfo;
import net.petsmc.xmas.core.PickupsHook;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies Christmas Games UI consistency with PetsMC's STYLE_BIBLE.md:
 * unified Leave slot, PetsMC 3-2-1 countdown ramp, zero legacy hexes or snowflake clutter,
 * pink boss bar headers, clean tooltips without "»", and valid MiniMessage across messages.yml.
 */
class XmasUiConsistencyTest {

    private static final List<String> RETIRED_HEXES = List.of(
            "#e23c3c", "#3fbf5f", "#f2c14e", "#9ed8f5", "#7a8794"
    );

    private YamlConfiguration loadMessages() {
        InputStream in = getClass().getClassLoader().getResourceAsStream("messages.yml");
        assertNotNull(in, "messages.yml must be on the classpath");
        return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
    }

    @Test
    void leaveSlotMatchesPetsLevels() {
        // Slot 7 (Key 8), directly left of PetsHotbar's Backpack in Slot 8 (Key 9).
        assertEquals(7, Items.LEAVE_SLOT);
    }

    @Test
    void countdownRampMatchesStyleBible() {
        assertEquals("#FF4444", ArenaGame.countdownColour(3));
        assertEquals("#FF9428", ArenaGame.countdownColour(2));
        assertEquals("#FFCC24", ArenaGame.countdownColour(1));
        assertEquals("#FFFFFF", ArenaGame.countdownColour(4));
        assertEquals("#FFFFFF", ArenaGame.countdownColour(5));

        MiniMessage mm = MiniMessage.miniMessage();
        String plain3 = PlainTextComponentSerializer.plainText().serialize(mm.deserialize(ArenaGame.countdownTitle(3)));
        assertEquals("3", plain3);
        assertTrue(ArenaGame.countdownTitle(3).contains("#FF4444"));
        assertTrue(ArenaGame.countdownTitle(2).contains("#FF9428"));
        assertTrue(ArenaGame.countdownTitle(1).contains("#FFCC24"));
    }

    @Test
    void messagesUsePetsMcPaletteAndValidMiniMessage() {
        YamlConfiguration y = loadMessages();
        String prefix = y.getString("prefix", "");
        assertTrue(prefix.contains("#FF4DA9"), "Prefix must use PetsMC pink #FF4DA9");
        assertTrue(prefix.contains("CHRISTMAS GAMES"), "Prefix must use uppercase headline");
        assertTrue(prefix.contains("»"), "Prefix must use PetsMC » divider");

        MiniMessage mm = MiniMessage.miniMessage();
        for (String key : y.getKeys(true)) {
            if (y.isConfigurationSection(key)) continue;
            List<String> lines = y.isList(key) ? y.getStringList(key) : List.of(y.getString(key, ""));
            for (String line : lines) {
                String lower = line.toLowerCase(Locale.ROOT);
                for (String banned : RETIRED_HEXES) {
                    assertFalse(lower.contains(banned),
                            "Key '" + key + "' still contains retired off-brand hex " + banned + ": " + line);
                }
                assertFalse(line.contains("❄"), "Key '" + key + "' must not contain ❄ clutter: " + line);
                assertFalse(line.contains("⚡"), "Key '" + key + "' must not contain ⚡ clutter: " + line);
                assertDoesNotThrow(() -> mm.deserialize(line), "Invalid MiniMessage in key '" + key + "'");
            }
        }
    }

    @Test
    void tooltipsContainNoChevrons() {
        YamlConfiguration y = loadMessages();
        for (String key : y.getKeys(true)) {
            if (y.isConfigurationSection(key)) continue;
            boolean isTooltip = key.startsWith("items.")
                    || key.startsWith("menu.")
                    || key.contains(".item-")
                    || key.contains(".items.")
                    || key.endsWith(".shovel-name")
                    || key.endsWith(".shovel-lore")
                    || key.endsWith(".snowball-name")
                    || key.endsWith(".snowball-lore");
            if (!isTooltip) continue;
            List<String> lines = y.isList(key) ? y.getStringList(key) : List.of(y.getString(key, ""));
            for (String line : lines) {
                assertFalse(line.contains("»"), "Tooltip key '" + key + "' must not use »: " + line);
            }
        }
    }

    @Test
    void bossBarsUsePinkUppercaseHeadlineFormat() {
        YamlConfiguration y = loadMessages();
        List<String> barKeys = List.of(
                "arena.bar-waiting", "arena.bar-countdown", "arena.bar-starting",
                "arena.bar-running", "arena.bar-ending", "arena.bar-resetting",
                "dropper.bar-ready", "dropper.bar-running", "dropper.bar-finished",
                "skate.bar-ready", "skate.bar-running", "skate.bar-finished",
                "sneak.bar", "sneak.bar-over", "sneak.bar-won", "sneak.queue-bar"
        );
        for (String k : barKeys) {
            String v = y.getString(k);
            assertNotNull(v, "Missing boss bar key: " + k);
            assertTrue(v.startsWith("<#FF4DA9><bold>"), "Boss bar '" + k + "' must start with <#FF4DA9><bold>: " + v);
            assertTrue(v.contains("»"), "Boss bar '" + k + "' must use » divider like PetsLevels: " + v);
            assertFalse(v.contains("%"), "Boss bar '" + k + "' must not contain % (Bedrock doubles %): " + v);
            int firstBold = v.indexOf("<bold>");
            int secondBold = v.indexOf("<bold>", firstBold + 1);
            assertTrue(secondBold > firstBold, "Boss bar '" + k + "' must bold its stage/status segment like PetsLevels: " + v);
        }
        assertNotNull(y.getString("skate.action-finished"), "skate.action-finished must exist");
        assertNotNull(y.getString("dropper.action-finished"), "dropper.action-finished must exist");
    }

    @Test
    void gameBarAlwaysUsesHousePinkAndProgress() {
        GameBar bar = new GameBar(Component.text("TEST"), BossBar.Color.BLUE);
        assertEquals(BossBar.Color.PINK, bar.adventure().color(), "GameBar must always use PetsMC PINK");
        assertEquals(BossBar.Overlay.PROGRESS, bar.adventure().overlay(), "GameBar must always use PROGRESS overlay");
        bar.colour(BossBar.Color.RED);
        assertEquals(BossBar.Color.PINK, bar.adventure().color(), "GameBar.colour must preserve PetsMC PINK");
        bar.set(Component.text("NEXT"), 1.5f);
        assertEquals(1f, bar.adventure().progress(), 1e-6f);
        bar.set(Component.text("NEXT"), -0.5f);
        assertEquals(0f, bar.adventure().progress(), 1e-6f);
    }

    @Test
    void leaveReasonTeleportPolicyMatchesExitRules() {
        assertFalse(LeaveReason.SWITCH.teleportBack(), "Switching games must not bounce through pre-game location");
        assertFalse(LeaveReason.WORLD_CHANGE.teleportBack(), "External world-change teleports must not yank player back");
        assertFalse(LeaveReason.QUIT.teleportBack(), "Quit saves return location for rejoin instead of teleporting");
        assertTrue(LeaveReason.ITEM.teleportBack());
        assertTrue(LeaveReason.COMMAND.teleportBack());
        assertTrue(LeaveReason.FINISHED.teleportBack());
        assertTrue(LeaveReason.STOPPED.teleportBack());
        assertTrue(LeaveReason.REBUILD.teleportBack());
        assertTrue(LeaveReason.DISABLE.teleportBack());
        assertTrue(LeaveReason.DEATH.teleportBack());
    }

    @Test
    void clean3bMenuArtLoadsAndRendersAllRows() throws Exception {
        InputStream in = getClass().getClassLoader().getResourceAsStream("ui/xmas-ui.properties");
        assertNotNull(in, "ui/xmas-ui.properties must be bundled in resources");
        Properties props = new Properties();
        try (InputStreamReader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            props.load(r);
        }
        MenuArt art = MenuArt.fromProperties(props);
        assertEquals("1.2.0", art.version());
        assertEquals("PetsMC-XmasGames-1.2.0.zip", art.packFile());
        assertEquals("tntrun", art.rowGame(0));
        assertEquals("spleef", art.rowGame(1));
        assertEquals("dropper", art.rowGame(2));
        assertEquals("skate", art.rowGame(3));

        MenuArt.Title t = art.title();
        assertTrue(t.piece("frame"));
        assertTrue(t.piece("tab"));
        assertTrue(t.piece("lights"));
        assertTrue(t.row(0, true));
        t.rowContent(0, new MenuRowInfo("500-1K", "PVP · 6/16", "gold", "STARTS 8S"));
        assertTrue(t.row(1, true));
        t.rowContent(1, new MenuRowInfo("500-1K", "PVP · 3/16", "green", "WAITING"));
        assertTrue(t.row(2, true));
        t.rowContent(2, new MenuRowInfo("7,500", "SOLO · 5 MAPS", "green", "2 PLAYING"));
        assertTrue(t.row(3, false));
        t.rowContent(3, MenuRowInfo.comingSoon());
        t.footerBalance(art.fitFooter(PickupsHook.formatBalance(3200), PickupsHook.formatCompactBalance(3200)));
        assertTrue(t.piece("close"));

        String raw = t.toString();
        assertFalse(raw.isEmpty());
        assertNotNull(t.build());

        // Huge balance falls back cleanly to compact form so it never collides with the red X close button
        String hugeFit = art.fitFooter(PickupsHook.formatBalance(999_999_999_999L), PickupsHook.formatCompactBalance(999_999_999_999L));
        assertEquals("1000B Candy Canes", hugeFit);
    }

    @Test
    void clean3bSlotMappingMatchesFiveRowChest() {
        assertEquals(5, Menu.ROWS);
        assertEquals(45, Menu.SIZE);
        assertEquals(44, Menu.CLOSE_SLOT);
        for (int s = 0; s < 36; s++) {
            assertEquals(s / 9, Menu.rowOf(s), "Slot " + s + " must map to game row " + (s / 9));
        }
        for (int s = 36; s <= 41; s++) {
            assertEquals(-3, Menu.rowOf(s), "Slot " + s + " must map to Candy Canes footer");
        }
        assertEquals(-1, Menu.rowOf(42));
        assertEquals(-1, Menu.rowOf(43));
        assertEquals(-2, Menu.rowOf(44));
        assertEquals(-1, Menu.rowOf(-1));
        assertEquals(-1, Menu.rowOf(45));
    }

    @Test
    void menuRowInfoAndPickupsFormatting() {
        assertEquals("500-1K", MenuRowInfo.formatRange(500, 1000));
        assertEquals("7,500", MenuRowInfo.formatPayout(7500));
        assertEquals("950", MenuRowInfo.formatPayout(950));
        assertEquals("120K", MenuRowInfo.formatPayout(120_000));
        assertEquals("", MenuRowInfo.formatPayout(0));
        assertEquals("3,200 Candy Canes", PickupsHook.formatBalance(3200));
        assertEquals("1 Candy Cane", PickupsHook.formatBalance(1));
        assertEquals("0 Candy Canes", PickupsHook.formatBalance(0));
    }
}
