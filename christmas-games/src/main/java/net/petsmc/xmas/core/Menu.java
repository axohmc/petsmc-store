package net.petsmc.xmas.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.petsmc.xmas.XmasGames;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The /xmas menu, a 5-row chest with one game a row (picker B): TNT Run, Spleef, Chimney Drop and Santa's Sneak on
 * rows 1-4, Close across row 5. Every slot of a row is that row's button.
 * <p>
 * <b>Drawn</b> (Java players while the pack PetsMC-XmasGames-&lt;version&gt;.zip, exactly as built, is in Nexo's
 * external_packs folder): the title draws the PetsMC window, the CHRISTMAS GAMES cat-ear tab, the lights, a full-width
 * bar per game in its colour with its name on the left and its live line on the right, and the red CLOSE bar (see
 * {@link MenuArt}). The slots hold invisible items that carry the tooltips. The title is sent again only when a live
 * line changes. <b>Plain</b> (Bedrock, or the pack not there): the same slots with the game's item in the middle of its
 * row, coloured glass round it, a barrier in the middle of the bottom row, the title "Christmas Games".
 * <p>
 * Every click and drag in the menu (top or bottom inventory) is cancelled, so no item can be taken. The tooltips
 * refresh every second.
 */
public final class Menu implements Listener {

    private static final int ROWS = 5;
    private static final int SIZE = ROWS * 9;
    private static final int GAME_ROWS = 4;
    private static final int CLOSE_ROW = 4;
    /** The game on each row; another registered game takes the row of one of these that isn't registered. */
    private static final List<String> ORDER = List.of("tntrun", "spleef", "dropper", "sneak");
    private static final Map<String, String> COLOURS = Map.of("tntrun", "red", "spleef", "blue", "dropper", "gold",
            "sneak", "green");
    private static final String DARK = "dark";
    private static final NamespacedKey BLANK = new NamespacedKey("xmasgames", "blank");

    private final XmasGames plugin;
    private BukkitTask refresher;
    private MenuArt art;
    private boolean retitleWorks;
    private File checkedPack;
    private long checkedModified = Long.MIN_VALUE;
    private long checkedLength = -1;
    private boolean packOk;

    public Menu(XmasGames plugin) {
        this.plugin = plugin;
    }

    /** The menu inventory holder (identifies our inventory). */
    public static final class Holder implements InventoryHolder {
        private Inventory inv;
        private boolean drawn;
        private String titleText = "";
        private final String[] rowGame = new String[GAME_ROWS];
        private boolean done;

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    public void start() {
        art = MenuArt.load(plugin);
        retitleWorks = art != null && TitleSender.available(plugin.getLogger());
        if (art != null) {
            plugin.getLogger().info("/xmas menu art " + art.version() + ": drawn for Java players while "
                    + art.packFile() + " is in " + packFolder().getPath() + (packReady() ? " (it is)." : " (it is not: plain chest)."));
        }
        refresher = Bukkit.getScheduler().runTaskTimer(plugin, this::refreshAll, 20L,
                Math.max(5, plugin.getConfig().getInt("menu.refresh-ticks", 20)));
    }

    public void stop() {
        if (refresher != null) refresher.cancel();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof Holder) p.closeInventory();
        }
    }

    /** Opens the menu for a player, with the UI click sound. */
    public void open(Player p) {
        open(p, true);
    }

    /** Opens the menu for a player; {@code sound} false when the caller already played its own (the Santa NPC). */
    public void open(Player p, boolean sound) {
        Holder h = new Holder();
        h.drawn = drawsFor(p);
        Component title;
        if (h.drawn) {
            MenuArt.Title t = drawnTitle(p);
            h.titleText = t.toString();
            title = t.build();
        } else {
            title = Msg.component("menu.title");
        }
        Inventory inv = Bukkit.createInventory(h, SIZE, title);
        h.inv = inv;
        fill(p, h);
        p.openInventory(inv);
        if (sound) Sfx.click(p);
    }

    // ================================================================================ drawn or plain

    private boolean drawsFor(Player p) {
        if (art == null || !plugin.getConfig().getBoolean("menu.drawn.enabled", true)) return false;
        if (Bedrock.is(p)) return false;
        return packReady();
    }

    private File packFolder() {
        String folder = plugin.getConfig().getString("menu.drawn.pack-folder", "Nexo/pack/external_packs");
        File f = new File(folder);
        return f.isAbsolute() ? f : new File(plugin.getDataFolder().getParentFile(), folder);
    }

    /** True while the exact pack this jar was built with (file name and sha1) is in the pack folder. */
    private boolean packReady() {
        if (art == null) return false;
        File f = new File(packFolder(), art.packFile());
        if (!f.isFile()) {
            checkedPack = null;
            return packOk = false;
        }
        long modified = f.lastModified(), length = f.length();
        if (f.equals(checkedPack) && modified == checkedModified && length == checkedLength) return packOk;
        checkedPack = f;
        checkedModified = modified;
        checkedLength = length;
        try {
            String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(Files.readAllBytes(f.toPath())));
            packOk = sha.equals(art.packSha1());
            if (!packOk) {
                plugin.getLogger().warning(f.getName() + " is not the pack this jar was built with (sha1 " + sha
                        + ", expected " + art.packSha1() + "): /xmas stays a plain chest.");
            }
        } catch (Exception e) {
            packOk = false;
            plugin.getLogger().warning("Could not read " + f + ": " + e);
        }
        return packOk;
    }

    // ================================================================================ rows

    /** Which game id each game row shows (an id may be unregistered: its row shows Coming Soon). */
    private String[] rowIds() {
        String[] ids = ORDER.toArray(new String[0]);
        for (GameMode m : plugin.games().modes()) {
            if (ORDER.contains(m.id())) continue;
            for (int r = 0; r < GAME_ROWS; r++) {
                if (plugin.games().mode(ids[r]) == null) {
                    ids[r] = m.id();
                    break;
                }
            }
        }
        return ids;
    }

    private GameMode playable(String id) {
        GameMode m = id == null ? null : plugin.games().mode(id);
        return m != null && plugin.games().isEnabled(m) ? m : null;
    }

    private String colourOf(String id) {
        ConfigurationSection c = plugin.getConfig().getConfigurationSection("menu.drawn.colours");
        String colour = c == null ? null : c.getString(id);
        if (colour == null) colour = COLOURS.getOrDefault(id, "red");
        return colour.toLowerCase(Locale.ROOT);
    }

    // ================================================================================ items

    private void fill(Player p, Holder h) {
        Inventory inv = h.inv;
        String[] ids = rowIds();
        for (int r = 0; r < GAME_ROWS; r++) {
            GameMode m = playable(ids[r]);
            h.rowGame[r] = m == null ? null : m.id();
            ItemStack item = m == null ? comingSoon(ids[r]) : icon(m, p);
            if (h.drawn) {
                ItemStack b = blank(item);
                for (int c = 0; c < 9; c++) inv.setItem(r * 9 + c, b);
            } else {
                ItemStack glass = filler(m == null ? DARK : colourOf(m.id()));
                for (int c = 0; c < 9; c++) inv.setItem(r * 9 + c, c == 4 ? item : glass);
            }
        }
        ItemStack close = Items.named(Material.BARRIER, Msg.item("menu.close.name"), Msg.lore("menu.close.lore"));
        if (h.drawn) {
            ItemStack b = blank(close);
            for (int c = 0; c < 9; c++) inv.setItem(CLOSE_ROW * 9 + c, b);
        } else {
            ItemStack glass = filler(DARK);
            for (int c = 0; c < 9; c++) inv.setItem(CLOSE_ROW * 9 + c, c == 4 ? close : glass);
        }
    }

    private ItemStack icon(GameMode m, Player p) {
        try {
            ItemStack it = m.menuIcon(p);
            if (it != null) return it;
        } catch (Throwable t) {
            plugin.getLogger().warning("menuIcon of " + m.id() + " threw: " + t);
        }
        return Items.named(Material.SNOWBALL, Msg.item("menu.games." + m.id() + ".name"), List.of());
    }

    private ItemStack comingSoon(String id) {
        String key = "menu.games." + id + ".name";
        String game = id != null && Msg.has(key) ? Msg.plain(Msg.raw(key)) : Msg.plain(Msg.raw("menu.coming-soon.title"));
        return Items.named(Material.GRAY_DYE, Msg.item("menu.coming-soon.name", "game", Msg.escape(game)),
                Msg.lore("menu.coming-soon.lore"));
    }

    /** The item's tooltip on an invisible item (the drawn bar is the button). */
    private static ItemStack blank(ItemStack src) {
        ItemStack it = new ItemStack(Material.PAPER);
        ItemMeta from = src.getItemMeta();
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return it;
        if (from != null) {
            if (from.hasDisplayName()) meta.displayName(from.displayName());
            if (from.hasLore()) meta.lore(from.lore());
        }
        meta.setItemModel(BLANK);
        meta.addItemFlags(ItemFlag.values());
        it.setItemMeta(meta);
        return it;
    }

    private static ItemStack filler(String colour) {
        Material glass = switch (colour) {
            case "red" -> Material.RED_STAINED_GLASS_PANE;
            case "blue" -> Material.LIGHT_BLUE_STAINED_GLASS_PANE;
            case "gold" -> Material.YELLOW_STAINED_GLASS_PANE;
            case "green" -> Material.LIME_STAINED_GLASS_PANE;
            case "purple" -> Material.PURPLE_STAINED_GLASS_PANE;
            case "orange" -> Material.ORANGE_STAINED_GLASS_PANE;
            default -> Material.GRAY_STAINED_GLASS_PANE;
        };
        ItemStack it = Items.named(glass, Msg.item("menu.filler"), List.of());
        ItemMeta meta = it.getItemMeta();
        meta.setHideTooltip(true);
        it.setItemMeta(meta);
        return it;
    }

    // ================================================================================ the drawn title

    private MenuArt.Title drawnTitle(Player p) {
        MenuArt.Title t = art.title();
        t.piece("frame");
        t.piece("tab");
        if (plugin.getConfig().getBoolean("menu.drawn.lights", true)) t.piece("lights");
        String[] ids = rowIds();
        String[] colour = new String[GAME_ROWS];
        GameMode[] mode = new GameMode[GAME_ROWS];
        for (int r = 0; r < GAME_ROWS; r++) {
            mode[r] = playable(ids[r]);
            String c = mode[r] == null ? DARK : colourOf(ids[r]);
            if (!art.hasBar(r, c) || !art.hasStyle(c)) c = DARK;
            colour[r] = c;
            t.piece("bar." + r + "." + c);
        }
        t.piece("close");
        for (int r = 0; r < GAME_ROWS; r++) {
            String nameKey = "menu.games." + ids[r] + ".name";
            String name = ids[r] != null && Msg.has(nameKey) ? MenuArt.capitals(Msg.raw(nameKey)) : "";
            MenuLine line;
            if (mode[r] == null) {
                line = MenuLine.of("coming-soon");
            } else {
                try {
                    line = mode[r].menuLine(p);
                } catch (Throwable ex) {
                    plugin.getLogger().warning("menuLine of " + ids[r] + " threw: " + ex);
                    line = null;
                }
            }
            String value = line == null ? "" : card(line);
            if (name.isEmpty()) { // no name for this row: its line takes the name's place
                name = value;
                value = "";
                line = null;
            }
            int nameW = art.textWidth(name);
            t.text(r, colour[r], name, art.nameX());
            if (value.isEmpty()) continue;
            int ink = line.trophy() ? art.trophyInk(r, colour[r]) : 0;
            int lead = ink > 0 ? ink + art.trophyGap() : 0;
            int x = art.valueStart(nameW, lead + art.textWidth(value));
            if (x < 0) continue; // too long beside this name: the bar shows the name only
            if (ink > 0) t.trophy(r, colour[r], x);
            t.text(r, colour[r], value, x + lead);
        }
        return t;
    }

    /** A live line as the bars letter it: menu.card.&lt;key&gt; with its values, plain capitals. */
    private static String card(MenuLine line) {
        String key = "menu.card." + line.key();
        if (!Msg.has(key)) return "";
        Component c = Msg.component(key, line.args());
        return PlainTextComponentSerializer.plainText().serialize(c).toUpperCase(Locale.ROOT).trim();
    }

    // ================================================================================ refresh

    private void refreshAll() {
        boolean retitle = retitleWorks && plugin.getConfig().getBoolean("menu.drawn.retitle", true);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!(p.getOpenInventory().getTopInventory().getHolder(false) instanceof Holder h) || h.done) continue;
            fill(p, h);
            if (h.drawn && retitle) {
                MenuArt.Title t = drawnTitle(p);
                String text = t.toString();
                if (!text.equals(h.titleText) && TitleSender.send(p, t.build())) h.titleText = text;
            }
        }
    }

    // ================================================================================ clicks

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof Holder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        int slot = e.getRawSlot();
        if (slot < 0 || slot >= SIZE || h.done) return;
        int row = slot / 9;
        if (row == CLOSE_ROW) {
            h.done = true;
            Sfx.click(p);
            p.closeInventory();
            return;
        }
        String id = h.rowGame[row];
        if (id == null) return; // Coming Soon
        if (!p.hasPermission(XmasCommand.PERM_PLAY)) { // every way into the menu (/xmas, the Santa NPC) ends here
            h.done = true;
            p.closeInventory();
            Msg.send(p, "general.no-permission");
            Sfx.error(p);
            return;
        }
        h.done = true; // one join per menu, however fast the clicks come
        Sfx.click(p);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            p.closeInventory();
            plugin.games().join(p, id);
        });
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof Holder) e.setCancelled(true);
    }
}
