package net.petsmc.xmas.core;

import net.petsmc.xmas.XmasGames;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The /xmas menu: a 27-slot chest with the four game icons in slots 10, 12, 14 and 16 (description,
 * live status, your best), Close in slot 22, a click joins. Every click and drag in the menu (top
 * or bottom inventory) is cancelled, so no item can be taken. Icons refresh every second.
 */
public final class Menu implements Listener {

    /** Fixed menu slots per game id; other ids take the remaining free middle-row slots. */
    private static final Map<String, Integer> SLOTS = Map.of("tntrun", 10, "spleef", 12, "dropper", 14, "sneak", 16);
    private static final int[] SPARE = {11, 13, 15, 9, 17};
    private static final int CLOSE = 22;

    private final XmasGames plugin;
    private BukkitTask refresher;

    public Menu(XmasGames plugin) {
        this.plugin = plugin;
    }

    /** The menu inventory holder (identifies our inventory). */
    public static final class Holder implements InventoryHolder {
        private Inventory inv;
        private final Map<Integer, String> slotGame = new HashMap<>();

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    public void start() {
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
        Inventory inv = Bukkit.createInventory(h, 27, Msg.component("menu.title"));
        h.inv = inv;
        fill(p, h);
        p.openInventory(inv);
        if (sound) Sfx.click(p);
    }

    private void fill(Player p, Holder h) {
        Inventory inv = h.inv;
        ItemStack red = filler(Material.RED_STAINED_GLASS_PANE), green = filler(Material.GREEN_STAINED_GLASS_PANE);
        ItemStack white = filler(Material.WHITE_STAINED_GLASS_PANE);
        for (int i = 0; i < 27; i++) {
            int row = i / 9;
            inv.setItem(i, row == 1 ? white : (i % 2 == 0 ? red : green));
        }
        h.slotGame.clear();
        int spare = 0;
        for (GameMode m : plugin.games().modes()) {
            if (!plugin.games().isEnabled(m)) continue; // switched off or failed: its slot shows Coming Soon
            Integer slot = SLOTS.get(m.id());
            if (slot == null) {
                if (spare >= SPARE.length) continue;
                slot = SPARE[spare++];
            }
            h.slotGame.put(slot, m.id());
            inv.setItem(slot, icon(m, p));
        }
        for (Map.Entry<String, Integer> e : SLOTS.entrySet()) {
            if (!h.slotGame.containsKey(e.getValue())) {
                inv.setItem(e.getValue(), Items.named(Material.GRAY_DYE, Msg.item("menu.coming-soon.name"),
                        Msg.lore("menu.coming-soon.lore")));
            }
        }
        inv.setItem(CLOSE, Items.named(Material.BARRIER, Msg.item("menu.close.name"), Msg.lore("menu.close.lore")));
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

    private static ItemStack filler(Material m) {
        ItemStack it = Items.named(m, Msg.item("menu.filler"), List.of());
        var meta = it.getItemMeta();
        meta.setHideTooltip(true);
        it.setItemMeta(meta);
        return it;
    }

    private void refreshAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof Holder h) {
                for (Map.Entry<Integer, String> e : h.slotGame.entrySet()) {
                    GameMode m = plugin.games().mode(e.getValue());
                    if (m != null) h.inv.setItem(e.getKey(), icon(m, p));
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof Holder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        int slot = e.getRawSlot();
        if (slot == CLOSE) {
            Sfx.click(p);
            p.closeInventory();
            return;
        }
        String id = h.slotGame.get(slot);
        if (id == null) return;
        if (!p.hasPermission(XmasCommand.PERM_PLAY)) { // every way into the menu (/xmas, the Santa NPC) ends here
            p.closeInventory();
            Msg.send(p, "general.no-permission");
            Sfx.error(p);
            return;
        }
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
