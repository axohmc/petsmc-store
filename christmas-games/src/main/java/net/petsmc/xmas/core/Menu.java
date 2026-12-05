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
 * The /xmas menu (the Santa NPC opens it too), a 6-row chest of four picture cards in a 2x2 grid (picker A, owner Owen
 * 2026-12-04: "When you right-click Santa, it should be a 2x2 UI with the icons of the games"): TNT Run top left, Spleef
 * top right, Chimney Drop bottom left, Ice Skating bottom right. Each card is half the window and three rows tall (the
 * language screen's cards); column 4 lies under both cards of a row and does nothing; the red X is slot 8, in Spleef's
 * corner notch. Every other slot of a card is that card's button. See {@link #cardOf(int)}.
 * <p>
 * <b>Drawn</b> (Java players while the pack PetsMC-XmasGames-&lt;version&gt;.zip, exactly as built, is in Nexo's
 * external_packs folder): the title draws the PetsMC window, the CHRISTMAS GAMES cat-ear tab, the lights, the four cards
 * (a switched-off game's card is dark) and the X (see {@link MenuArt}). The slots hold invisible items that carry the
 * tooltips, which hold each game's live state. <b>Plain</b> (Bedrock, or the pack not there): the same slots, each card
 * coloured glass with the game's item in its middle (slots 11, 15, 38, 42), a barrier in slot 8, the title
 * "Christmas Games".
 * <p>
 * Every click and drag in the menu (top or bottom inventory) is cancelled, so no item can be taken. The tooltips
 * refresh every second; the title is sent again only when a game is switched on or off.
 */
public final class Menu implements Listener {

    static final int ROWS = 6;
    static final int SIZE = ROWS * 9;
    static final int CARDS = MenuArt.CARDS;
    static final int CLOSE_SLOT = 8;
    /** The slot that shows a card's item in the plain chest (the middle of its slots). */
    static final int[] ITEM_SLOT = {11, 15, 38, 42};
    /** The game of each card; another registered game takes the card of one of these that isn't registered. */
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
        private final String[] cardGame = new String[CARDS];
        private boolean done;

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    /**
     * The card a slot belongs to (0 TNT Run, 1 Spleef, 2 Chimney Drop, 3 Ice Skating), {@code -2} for the X (slot 8),
     * {@code -1} for column 4 (under both cards of a row) and anything outside the menu.
     */
    static int cardOf(int slot) {
        if (slot < 0 || slot >= SIZE) return -1;
        if (slot == CLOSE_SLOT) return -2;
        int col = slot % 9;
        if (col == 4) return -1;
        return (slot / 9 >= 3 ? 2 : 0) + (col > 4 ? 1 : 0);
    }

    public void start() {
        art = MenuArt.load(plugin);
        retitleWorks = art != null && TitleSender.available(plugin.getLogger());
        if (art != null) {
            plugin.getLogger().info("/xmas menu art " + art.version() + " (2x2 cards): drawn for Java players while "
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
        Inventory inv;
        if (h.drawn) {
            MenuArt.Title t = drawnTitle();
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
        String[] ids = cardIds();
        for (int i = 0; i < CARDS; i++) {
            if (!art.cardGame(i).equals(ids[i])) return false; // the art shows another game's picture there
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

    // ================================================================================ cards

    /** Which game id each card shows (an id may be unregistered: its card shows Coming Soon). */
    private String[] cardIds() {
        String[] ids = ORDER.toArray(new String[0]);
        for (GameMode m : plugin.games().modes()) {
            if (ORDER.contains(m.id())) continue;
            for (int i = 0; i < CARDS; i++) {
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
        String[] ids = cardIds();
        ItemStack[] item = new ItemStack[CARDS];
        ItemStack[] glass = new ItemStack[CARDS];
        for (int i = 0; i < CARDS; i++) {
            GameMode m = playable(ids[i]);
            h.cardGame[i] = m == null ? null : m.id();
            item[i] = m == null ? comingSoon(ids[i]) : icon(m, p);
            glass[i] = h.drawn
                    ? TipHook.restyle(blank(item[i]), p)
                    : cardPane(m == null ? DARK : colourOf(m.id()), item[i]);
        }
        ItemStack close = Items.named(Material.BARRIER, Msg.item("menu.close.name"), Msg.lore("menu.close.lore"));
        ItemStack closeSlot = h.drawn ? TipHook.restyle(blank(close), p) : close;
        ItemStack nothing = h.drawn ? null : filler(DARK);
        for (int s = 0; s < SIZE; s++) {
            int c = cardOf(s);
            if (c == -2) inv.setItem(s, closeSlot);
            else if (c < 0) inv.setItem(s, nothing);
            else if (h.drawn) inv.setItem(s, glass[c]);
            else inv.setItem(s, s == ITEM_SLOT[c] ? item[c] : glass[c]);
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

    /** The item's tooltip on an invisible item (the drawn card is the button). */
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

    private static ItemStack cardPane(String colour, ItemStack src) {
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

    private MenuArt.Title drawnTitle() {
        MenuArt.Title t = art.title();
        t.piece("frame");
        t.piece("tab");
        if (plugin.getConfig().getBoolean("menu.drawn.lights", true)) t.piece("lights");
        String[] ids = cardIds();
        for (int i = 0; i < CARDS; i++) t.card(i, playable(ids[i]) != null);
        t.piece("close"); // over Spleef's notch
        return t;
    }

    // ================================================================================ refresh

    private void refreshAll() {
        boolean retitle = retitleWorks && plugin.getConfig().getBoolean("menu.drawn.retitle", true);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!(p.getOpenInventory().getTopInventory().getHolder(false) instanceof Holder h) || h.done) continue;
            fill(p, h);
            if (h.drawn && retitle) {
                MenuArt.Title t = drawnTitle();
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
        int card = cardOf(slot);
        if (card == -2) {
            h.done = true;
            Sfx.click(p);
            p.closeInventory();
            return;
        }
        if (card < 0) return; // column 4: under both cards, does nothing
        String id = h.cardGame[card];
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
