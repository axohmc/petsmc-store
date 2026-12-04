package net.petsmc.xmas.core;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.logging.Logger;

/**
 * Changes the title of a player's open /xmas menu without reopening it on the server, so a live line on a bar (a
 * countdown, a waiting count) can change while the menu stays open: sends the open-screen packet again for the same
 * container with the new title, then the contents (the client starts the re-sent screen empty). Bukkit only offers a
 * legacy-text setTitle, which can't carry the art's font. Mojang-mapped names by reflection (Paper runs mojmap), as
 * the PetsMC plugins' TitleSender does; when anything is missing the title stays as it was opened.
 */
final class TitleSender {

    private static boolean ready;
    private static boolean failed;
    private static Method getHandle;
    private static Field containerMenu;
    private static Field containerId;
    private static Method getType;
    private static Field connection;
    private static Method send;
    private static Constructor<?> packet;
    private static Method asVanilla;

    private TitleSender() {
    }

    static boolean available(Logger log) {
        if (ready || failed) return ready;
        try {
            Class<?> craftPlayer = Class.forName(Bukkit.getServer().getClass().getPackageName() + ".entity.CraftPlayer");
            getHandle = craftPlayer.getMethod("getHandle");
            Class<?> serverPlayer = getHandle.getReturnType();
            containerMenu = field(serverPlayer, "containerMenu");
            Class<?> menuClass = Class.forName("net.minecraft.world.inventory.AbstractContainerMenu");
            containerId = field(menuClass, "containerId");
            getType = menuClass.getMethod("getType");
            connection = field(serverPlayer, "connection");
            send = connection.getType().getMethod("send", Class.forName("net.minecraft.network.protocol.Packet"));
            packet = Class.forName("net.minecraft.network.protocol.game.ClientboundOpenScreenPacket").getConstructor(
                    int.class, Class.forName("net.minecraft.world.inventory.MenuType"),
                    Class.forName("net.minecraft.network.chat.Component"));
            asVanilla = Class.forName("io.papermc.paper.adventure.PaperAdventure").getMethod("asVanilla", Component.class);
            ready = true;
        } catch (Throwable ex) {
            failed = true;
            log.warning("The /xmas menu keeps the title it opened with (menu titles can't be updated on this server: "
                    + ex + ").");
        }
        return ready;
    }

    /** True when the title was sent. */
    static boolean send(Player player, Component title) {
        if (!ready) return false;
        try {
            Object handle = getHandle.invoke(player);
            Object menu = containerMenu.get(handle);
            Object open = packet.newInstance(containerId.getInt(menu), getType.invoke(menu), asVanilla.invoke(null, title));
            send.invoke(connection.get(handle), open);
            player.updateInventory();
            return true;
        } catch (Throwable ex) {
            ready = false;
            failed = true;
            Bukkit.getLogger().warning("[XmasGames] /xmas title updates stopped: " + ex);
            return false;
        }
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                // look in the superclass
            }
        }
        throw new NoSuchFieldException(type.getName() + "." + name);
    }
}
