package net.petsmc.xmas.core;

import net.petsmc.xmas.XmasGames;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * One Christmas game mode. Most games extend {@link BaseGame} (solo games) or
 * {@link ArenaGame} (last-one-standing games) instead of implementing this directly.
 * <p>Note: {@code org.bukkit.GameMode} has the same simple name; write it fully qualified
 * in files that import this interface.
 */
public interface GameMode {

    /** "tntrun" | "spleef" | "dropper" | "sneak": config section, message prefix, stats key. */
    String id();

    /** Create/load the world, build the map if missing or outdated, register listeners. */
    void enable(XmasGames plugin);

    /** End everything, every player restored (plugin disable). */
    void disable();

    /** Join; false (after sending a message) when it can't. */
    boolean join(Player p);

    /** Remove from the game and restore the stash (QUIT: restore what is possible). */
    void leave(Player p, LeaveReason reason);

    /**
     * Immediately hides this game's boss bar from {@code p} before a world change completes
     * (prevents Bedrock/Geyser ghost boss bars after dimension switches, matching PetsLevels T-1528).
     */
    default void hideBar(Player p) {
    }

    /** True for anyone in this game, including lobby/queue and spectators. */
    boolean isPlaying(Player p);

    /**
     * True only while this player is actively competing in a live multiplayer match (e.g. an alive
     * contestant in a 2+ player TNT Run or Spleef round). False in lobbies, solo games, and while
     * spectating — players may open their Backpack whenever this is false.
     */
    default boolean isInActiveMultiplayerMatch(Player p) {
        return false;
    }

    /** Icon + lore for the /xmas menu (description, live status, your best). */
    ItemStack menuIcon(Player p);

    /** Live status snapshot for the PetsMC TAB sidebar while this player is in this game. */
    default SidebarInfo sidebarInfo(Player p) {
        return SidebarInfo.EMPTY;
    }

    /**
     * The short live line on this game's bar in the drawn /xmas menu ({@link MenuLine}: waiting, starting,
     * a best time...). Default: CLOSED while not ready, else SOLO.
     */
    default MenuLine menuLine(Player viewer) {
        return isReady() ? MenuLine.of("solo") : MenuLine.of("closed");
    }

    /**
     * Live payout, mode/context subtext, status dot colour, and live status rendered onto this game's
     * row in the Clean 3B {@code /xmas} menu.
     */
    default MenuRowInfo menuRowInfo(Player viewer) {
        return isReady()
                ? new MenuRowInfo("", "SOLO", "grey", "0 PLAYING")
                : new MenuRowInfo("", "SOLO", "red", "CLOSED");
    }

    /** Admin: start now (solo allowed). */
    void forceStart(org.bukkit.command.CommandSender s);

    /** Admin: end current game(s), restore everyone, reset map. */
    void stop(CommandSender s);

    /** Admin: rebuild the whole map from code (players removed first). */
    void rebuild(CommandSender s);

    /** Admin /xmas visit: a nice viewpoint over the map (null if none yet). */
    Location visitLocation();

    // ------------------------------------------------------------ optional (defaults)

    /** The game's world (null if it has none yet). */
    default World world() {
        return null;
    }

    /** False while the map is building (joins are refused). */
    default boolean isReady() {
        return true;
    }

    /**
     * True when this player's own (solo) run is over and they are only waiting out the short finish
     * delay before being sent home. A join (a "play again" link, the menu) then sends them home
     * first instead of refusing with "already in a game". Default false.
     */
    default boolean hasFinished(Player p) {
        return false;
    }

    /** Bukkit game mode players get when they enter (PlayerStash.prepare). */
    default org.bukkit.GameMode playerGameMode() {
        return org.bukkit.GameMode.ADVENTURE;
    }

    /** Stats field used by /xmas top and the menu: {@link Stats#WINS} or any {@code best-ms*} time field. */
    default String topStat() {
        return Stats.WINS;
    }

    /** Extra stat fields accepted by {@code /xmas top <game> <field>} (e.g. per-map {@code best-ms.<key>}). */
    default java.util.List<String> extraTopFields() {
        return java.util.List.of();
    }

    /** Optional display name (MiniMessage) for a {@code /xmas top} field; null uses the default lookup. */
    default String topFieldName(String field) {
        return null;
    }

    /**
     * Optional game-specific admin subcommand ({@code /xmas <id> <args[1]> ...}, gated by {@code xmas.admin}).
     * Return true if handled.
     */
    default boolean adminSubcommand(CommandSender s, String label, String[] args) {
        return false;
    }

    /** Tab completions for {@link #adminSubcommand}; {@code args} is the full command args array. */
    default java.util.List<String> adminTabComplete(CommandSender s, String[] args) {
        return java.util.List.of();
    }

    /** Config/messages were reloaded. */
    default void reload() {
    }

    /** Which damage is allowed in this game's world (default none). */
    default DamagePolicy damagePolicy() {
        return DamagePolicy.NONE;
    }

    /** Which blocks players may break/place in this game's world (default none). */
    default BuildPolicy buildPolicy() {
        return BuildPolicy.NONE;
    }

    /** May this player drop this item here? (default no) */
    default boolean allowDrop(Player p, ItemStack item) {
        return false;
    }

    /** May this player pick up this item entity here? (default no) */
    default boolean allowPickup(Player p, Item item) {
        return false;
    }

    /**
     * May this player use (right-click) this block, or step on it physically (pressure plates,
     * tripwire)? Default no: doors, trapdoors, buttons, chests etc. are all locked. Item use
     * (snowballs, the Leave item) is never blocked by this.
     */
    default boolean allowInteract(Player p, Block block) {
        return false;
    }
}
