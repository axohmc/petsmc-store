package net.petsmc.xmas.core;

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
 * The {@code /xmas} menu (opened by the Santa NPC too): Clean 3B 5-row chest with four full-width sunken
 * inventory-slot game rows (exact 1:1 with Minecraft chest rows {@code 0..3}) and a bottom footer row showing
 * the player's live Candy Canes balance on the left and the red {@code X} close button at slot {@code 44}.
 * <p>
 * <b>Drawn</b> (Java players while {@code PetsMC-XmasGames-<version>.zip}, matching both filename and SHA-1, is in
 * Nexo's {@code external_packs} folder): the title draws the {@code #C6C6C6} 5-row PetsMC window, the
 * {@code CHRISTMAS GAMES} cat-ear tab, Advent lights, the 4 sunken {@code #8B8B8B} row plates with live Candy Cane
 * payouts, mode/player context, live status dots, the player's Candy Canes balance, and the red {@code X}
 * (see {@link MenuArt}). Slots hold invisible items carrying the restyled PetsMC tooltips.
 * <p>
 * <b>Plain</b> (Bedrock, or when the pack is absent): the same 5-row chest with each row filled by its game's icon
 * in column 0 and coloured glass panes in columns {@code 1..8}, the player's Candy Canes balance at slot {@code 36},
 * and a {@link Material#BARRIER} Close button at slot {@code 44}.
 * <p>
 * Every click and drag in the menu (top or bottom inventory) is cancelled. Tooltips and live title text refresh
 * every second; the title packet is re-sent only when the player's rendered title string actually changes.
 */
public final class Menu implements Listener {

    public static final int ROWS = MenuArt.ROWS;
    public static final int SIZE = ROWS * 9;
    public static final int GAMES = MenuArt.GAMES;
    public static final int CLOSE_SLOT = 44;
    static final int BALANCE_START = 36;
    static final int BALANCE_END = 41;
    /** The slot that displays a game's item icon in the plain Bedrock chest (column 0 of each game row). */
    static final int[] ITEM_SLOT = {0, 9, 18, 27};
    /** Game row order; another registered game takes the row of one of these that isn't registered. */
    private static final List<String> ORDER = List.of("tntrun", "spleef", "dropper", "skate");
    private static final Map<String, String> COLOURS = Map.of("tntrun", "red", "spleef", "blue", "dropper", "gold",
            "skate", "green");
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
        private final String[] rowGame = new String[GAMES];
        private boolean done;

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    /**
     * Maps a chest slot to its role: {@code 0..3} for the four game rows (TNT Run, Spleef, Chimney Drop, Ice Skating),
     * {@code -2} for the red Close button (slot {@code 44}), {@code -3} for the bottom-left Candy Canes balance area
     * (slots {@code 36..41}), and {@code -1} for empty footer slots or anything outside the menu.
     */
    public static int rowOf(int slot) {
        if (slot < 0 || slot >= SIZE) return -1;
        if (slot == CLOSE_SLOT) return -2;
        if (slot >= BALANCE_START && slot <= BALANCE_END) return -3;
        int r = slot / 9;
        return r < GAMES ? r : -1;
    }

    public void start() {
        art = MenuArt.load(plugin);
        retitleWorks = art != null && TitleSender.available(plugin.getLogger());
        if (art != null) {
            plugin.getLogger().info("/xmas menu art " + art.version() + " (Clean 3B): drawn for Java players while "
                    + art.packFile() + " is in " + packFolder().getPath()
                    + (packReady() ? " (it is)." : " (it is not: plain chest)."));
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
        Inventory inv;
        if (h.drawn) {
            MenuArt.Title t = drawnTitle(p);
            h.titleText = t.toString();
            inv = Bukkit.createInventory(h, SIZE, t.build());
        } else {
            inv = Bukkit.createInventory(h, SIZE, Msg.component("menu.title"));
        }
        h.inv = inv;
        fill(p, h);
        p.openInventory(inv);
        if (sound) Sfx.open(p);
    }

    // ================================================================================ drawn or plain

    private boolean drawsFor(Player p) {
        if (art == null || !plugin.getConfig().getBoolean("menu.drawn.enabled", true)) return false;
        if (Bedrock.is(p)) return false;
        String[] ids = rowIds();
        for (int i = 0; i < GAMES; i++) {
            if (!art.rowGame(i).equals(ids[i])) return false; // the art shows another game's icon/title there
        }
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

    /** Which game id each row shows (an id may be unregistered: its row shows Coming Soon). */
    private String[] rowIds() {
        String[] ids = ORDER.toArray(new String[0]);
        for (GameMode m : plugin.games().modes()) {
            if (ORDER.contains(m.id())) continue;
            for (int i = 0; i < GAMES; i++) {
                if (plugin.games().mode(ids[i]) == null) {
                    ids[i] = m.id();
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
        ItemStack[] item = new ItemStack[GAMES];
        ItemStack[] pane = new ItemStack[GAMES];
        for (int i = 0; i < GAMES; i++) {
            GameMode m = playable(ids[i]);
            h.rowGame[i] = m == null ? null : m.id();
            item[i] = m == null ? comingSoon(ids[i]) : icon(m, p);
            pane[i] = h.drawn
                    ? TipHook.restyle(blank(item[i]), p)
                    : rowPane(m == null ? DARK : colourOf(m.id()), item[i]);
        }
        ItemStack close = Items.named(Material.BARRIER, Msg.item("menu.close.name"), Msg.lore("menu.close.lore"));
        ItemStack closeSlot = h.drawn ? TipHook.restyle(blank(close), p) : close;
        ItemStack nothing = h.drawn ? null : filler(DARK);

        long canes = PickupsHook.candyCanes(p);
        ItemStack balanceItem = null;
        ItemStack balanceDrawn = null;
        if (canes >= 0) {
            String formatted = Msg.comma(canes);
            balanceItem = Items.named(Material.SWEET_BERRIES,
                    Msg.item("menu.balance.name", "canes", formatted),
                    Msg.lore("menu.balance.lore", "canes", formatted));
            if (h.drawn) balanceDrawn = TipHook.restyle(blank(balanceItem), p);
        }

        for (int s = 0; s < SIZE; s++) {
            int r = rowOf(s);
            if (r == -2) {
                inv.setItem(s, closeSlot);
            } else if (r == -3) {
                if (canes < 0) inv.setItem(s, nothing);
                else if (h.drawn) inv.setItem(s, balanceDrawn);
                else inv.setItem(s, s == BALANCE_START ? balanceItem : nothing);
            } else if (r < 0) {
                inv.setItem(s, nothing);
            } else if (h.drawn) {
                inv.setItem(s, pane[r]);
            } else {
                inv.setItem(s, s == ITEM_SLOT[r] ? item[r] : pane[r]);
            }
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

    /** The item's tooltip on an invisible item (the drawn row is the button). */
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

    private static ItemStack rowPane(String colour, ItemStack src) {
        ItemStack it = new ItemStack(glassOf(colour));
        ItemMeta from = src.getItemMeta();
        ItemMeta meta = it.getItemMeta();
        if (meta != null && from != null) {
            if (from.hasDisplayName()) meta.displayName(from.displayName());
            if (from.hasLore()) meta.lore(from.lore());
            meta.addItemFlags(ItemFlag.values());
            it.setItemMeta(meta);
        }
        return it;
    }

    private static Material glassOf(String colour) {
        return switch (colour) {
            case "red" -> Material.RED_STAINED_GLASS_PANE;
            case "blue" -> Material.LIGHT_BLUE_STAINED_GLASS_PANE;
            case "gold" -> Material.YELLOW_STAINED_GLASS_PANE;
            case "green" -> Material.LIME_STAINED_GLASS_PANE;
            case "purple" -> Material.PURPLE_STAINED_GLASS_PANE;
            case "orange" -> Material.ORANGE_STAINED_GLASS_PANE;
            default -> Material.GRAY_STAINED_GLASS_PANE;
        };
    }

    private static ItemStack filler(String colour) {
        ItemStack it = Items.named(glassOf(colour), Msg.item("menu.filler"), List.of());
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
        for (int i = 0; i < GAMES; i++) {
            GameMode m = playable(ids[i]);
            if (m != null) {
                t.row(i, true);
                MenuRowInfo info;
                try {
                    info = m.menuRowInfo(p);
                } catch (Throwable ex) {
                    plugin.getLogger().warning("menuRowInfo of " + m.id() + " threw: " + ex);
                    info = null;
                }
                if (info != null) t.rowContent(i, info);
            } else {
                t.row(i, false);
                t.rowContent(i, MenuRowInfo.comingSoon());
            }
        }
        long canes = PickupsHook.candyCanes(p);
        if (canes >= 0) {
            t.footerBalance(art.fitFooter(PickupsHook.formatBalance(canes), PickupsHook.formatCompactBalance(canes)));
        }
        t.piece("close");
        return t;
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
        int row = rowOf(slot);
        if (row == -2) {
            h.done = true;
            Sfx.click(p);
            p.closeInventory();
            return;
        }
        if (row < 0) return; // footer balance / empty slots do nothing on click
        String id = h.rowGame[row];
        if (id == null) { // Coming Soon
            Sfx.locked(p);
            return;
        }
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
