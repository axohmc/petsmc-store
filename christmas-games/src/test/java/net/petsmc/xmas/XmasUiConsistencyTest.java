package net.petsmc.xmas;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.petsmc.xmas.core.ArenaGame;
import net.petsmc.xmas.core.GameBar;
import net.petsmc.xmas.core.Items;
import net.petsmc.xmas.core.LeaveReason;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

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
}
