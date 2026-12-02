package net.petsmc.xmas.core;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.List;

/**
 * Item helpers: the "Leave Game" hotbar item and quick named items with tags.
 * <p>Every item made by {@link #named} (kits, the Leave bed, menu icons) carries the game-item mark
 * ({@link #isGameItem}): game items never leave a game (they can't go into another inventory and the
 * stash restore drops them), while anything without the mark that reaches a player during a game
 * (a store delivery, a crate key) is kept and given back with their things.
 */
public final class Items {

    /** Hotbar slot of the Leave item (slot 9 = index 8). Do not put kit items there. */
    public static final int LEAVE_SLOT = 8;

    private static NamespacedKey leaveKey;
    private static NamespacedKey tagKey;
    private static NamespacedKey gameKey;

    private Items() {
    }

    static void init(Plugin p) {
        leaveKey = new NamespacedKey(p, "leave_item");
        tagKey = new NamespacedKey(p, "item_tag");
        gameKey = new NamespacedKey(p, "game_item");
    }

    /** True for an item this plugin made for a game (kit items, the Leave bed): it only exists inside a game. */
    public static boolean isGameItem(ItemStack it) {
        if (it == null || !it.hasItemMeta() || gameKey == null) return false;
        var pdc = it.getItemMeta().getPersistentDataContainer();
        return pdc.has(gameKey, PersistentDataType.BYTE) || pdc.has(leaveKey, PersistentDataType.BYTE);
    }

    /** The red-bed "Leave Game" item (name/lore from messages: items.leave.*). */
    public static ItemStack leaveItem() {
        ItemStack it = named(Material.RED_BED, Msg.item("items.leave.name"), Msg.lore("items.leave.lore"));
        ItemMeta m = it.getItemMeta();
        m.getPersistentDataContainer().set(leaveKey, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(m);
        return it;
    }

    /** True for the Leave item. */
    public static boolean isLeaveItem(ItemStack it) {
        if (it == null || it.getType() != Material.RED_BED || !it.hasItemMeta()) return false;
        return it.getItemMeta().getPersistentDataContainer().has(leaveKey, PersistentDataType.BYTE);
    }

    /** Puts the Leave item in hotbar slot 9. */
    public static void giveLeaveItem(Player p) {
        p.getInventory().setItem(LEAVE_SLOT, leaveItem());
    }

    /** An item with a non-italic name and lore, attributes/enchants hidden, marked as a game item. */
    public static ItemStack named(Material m, Component name, List<Component> lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return it;
        meta.displayName(Msg.noItalic(name));
        if (lore != null && !lore.isEmpty()) meta.lore(lore.stream().map(Msg::noItalic).toList());
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_UNBREAKABLE);
        if (gameKey != null) meta.getPersistentDataContainer().set(gameKey, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(meta);
        return it;
    }

    /** An item named from messages.yml keys (lore key may be null). */
    public static ItemStack named(Material m, String nameKey, String loreKey, String... kv) {
        return named(m, Msg.item(nameKey, kv), loreKey == null ? List.of() : Msg.lore(loreKey, kv));
    }

    /** Stores a string tag on an item (e.g. which house a present is for). Returns the item. */
    public static ItemStack tag(ItemStack it, String value) {
        ItemMeta m = it.getItemMeta();
        if (m == null) return it;
        m.getPersistentDataContainer().set(tagKey, PersistentDataType.STRING, value);
        it.setItemMeta(m);
        return it;
    }

    /** Reads the tag set by {@link #tag}, or null. */
    public static String tagOf(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(tagKey, PersistentDataType.STRING);
    }
}
