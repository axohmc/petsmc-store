package net.petsmc.xmas.npc;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.petsmc.xmas.XmasGames;
import net.petsmc.xmas.core.Msg;
import net.petsmc.xmas.core.Sfx;
import net.petsmc.xmas.core.XmasCommand;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.metadata.MetadataValue;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.profile.PlayerTextures;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * The Santa NPC: a vanilla Mannequin (skin from a resource pack texture key, or a player name) with a
 * two-line TextDisplay over his head, placed with {@code /xmas npc set} and saved in its own file,
 * {@code plugins/XmasGames/npc.yml} (so config.yml is never written by the plugin). A right- or left-click opens
 * the Christmas Games picker ({@link #openPicker}).
 *
 * <p>The spot is kept as a world NAME plus coordinates and resolved each time, so Santa appears whenever his world
 * is loaded (also a world another plugin loads after this one enables, or one that is unloaded and loaded again).
 * Both entities are non-persistent and tagged ({@code xmasgames:santa-npc}): they are spawned on enable and again whenever
 * Santa's chunk loads its entities (or he is missing for any reason, checked every second), and any tagged entity
 * that is not the current Santa or label is removed, so there is only ever one. The same 1 s pass puts him back
 * on his spot if something moved him and clears potion effects and fire. His head follows the nearest visible
 * player within {@code npc.look-radius} blocks (every 5 ticks, only while someone is near).
 */
public final class SantaNpc implements Listener {

    private static final String BODY = "body", LABEL = "label";
    private static final long TICK_PERIOD = 5L;
    /** After a spawn that another plugin cancelled (spawn protection), wait this long before trying again. */
    private static final int BLOCKED_RETRY_TICKS = 20 * 30;

    /** Santa's saved spot: the world by name, so it never holds a stale World. */
    private record Spot(String world, double x, double y, double z, float yaw) {
        Location resolve() {
            World w = Bukkit.getWorld(world);
            return w == null ? null : new Location(w, x, y, z, yaw, 0f);
        }
    }

    private final XmasGames plugin;
    private final NamespacedKey key;
    private final File file;
    private final Map<UUID, Integer> lastClick = new HashMap<>();
    private final Map<UUID, Integer> clickTick = new HashMap<>();
    private Spot spot;
    private UUID bodyId, labelId;
    private BukkitTask task;
    private boolean looking;
    private int ticks;
    private int retryAt;
    private boolean warnedBlocked;

    public SantaNpc(XmasGames plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "santa-npc");
        this.file = new File(plugin.getDataFolder(), "npc.yml");
    }

    // ------------------------------------------------------------------ lifecycle

    /** Reads the saved spot, places Santa if his chunk is loaded and starts the look / watchdog task. */
    public void start() {
        spot = readSpot();
        ensure();
        if (task == null) task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, TICK_PERIOD, TICK_PERIOD);
    }

    /** Removes Santa (the spot stays saved) and stops the task. */
    public void stop() {
        if (task != null) task.cancel();
        task = null;
        despawn();
    }

    /** /xmas reload: the spot (npc.yml), skin and label text are read again and Santa is placed fresh. */
    public void reload() {
        despawn();
        spot = readSpot();
        retryAt = 0;
        warnedBlocked = false;
        ensure();
    }

    /** The saved spot (a copy), or null when no Santa is placed or his world is not loaded. */
    public Location location() {
        return spot == null ? null : spot.resolve();
    }

    /** The world name of the saved spot (also when that world is not loaded), or null when none is saved. */
    public String spotWorld() {
        return spot == null ? null : spot.world();
    }

    /**
     * /xmas npc set: Santa stands on the admin's block (centred, on the ground below it) and faces the way the
     * admin looks; the spot is saved to npc.yml. False (nothing changes) when there is no ground within a few
     * blocks under the admin's block.
     */
    public boolean set(Player admin) {
        Location l = admin.getLocation();
        World w = l.getWorld();
        double cx = l.getBlockX() + 0.5, cz = l.getBlockZ() + 0.5;
        // snap down to the top of what is under his block's centre, so he never floats (mid-jump, flying, slab edge)
        RayTraceResult hit = w.rayTraceBlocks(new Location(w, cx, l.getY() + 0.5, cz), new Vector(0, -1, 0), 6.5,
                FluidCollisionMode.NEVER, true);
        if (hit == null || hit.getHitBlock() == null) return false;
        double y = hit.getHitPosition().getY();
        float yaw = wrap(l.getYaw());
        despawn();
        spot = new Spot(w.getName(), cx, y, cz, yaw);
        retryAt = 0;
        warnedBlocked = false;
        writeSpot();
        ensure();
        return true;
    }

    /** /xmas npc remove: Santa goes and the saved spot is cleared. False when no spot was saved. */
    public boolean remove() {
        boolean had = spot != null;
        despawn();
        spot = null;
        writeSpot();
        return had;
    }

    /** True for Santa's body or label (the tag; works for leftovers too). */
    public boolean isSanta(Entity e) {
        return e != null && e.getPersistentDataContainer().has(key, PersistentDataType.STRING);
    }

    // ------------------------------------------------------------------ the saved spot (npc.yml)

    private Spot readSpot() {
        ConfigurationSection s = null;
        if (file.exists()) {
            s = YamlConfiguration.loadConfiguration(file).getConfigurationSection("location");
        } else {
            // spots saved by older builds lived in config.yml npc.location: move them over once
            s = plugin.getConfig().getConfigurationSection("npc.location");
            if (s != null && s.isString("world")) {
                Spot old = new Spot(s.getString("world"), s.getDouble("x"), s.getDouble("y"), s.getDouble("z"),
                        (float) s.getDouble("yaw"));
                spot = old;
                writeSpot();
                plugin.getLogger().info("Santa NPC: moved his spot from config.yml npc.location to npc.yml.");
            }
        }
        if (s == null || !s.isString("world")) return null;
        Spot read = new Spot(s.getString("world", ""), s.getDouble("x"), s.getDouble("y"), s.getDouble("z"),
                (float) s.getDouble("yaw"));
        if (Bukkit.getWorld(read.world()) == null) {
            plugin.getLogger().warning("Santa NPC: world " + read.world() + " is not loaded yet; he appears when it loads.");
        }
        return read;
    }

    private void writeSpot() {
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(java.util.List.of(
                "The Santa NPC's spot, written by /xmas npc set and cleared by /xmas npc remove.",
                "Edit it by hand only with /xmas reload afterwards. yaw = the way he faces."));
        if (spot != null) {
            y.set("location.world", spot.world());
            y.set("location.x", spot.x());
            y.set("location.y", spot.y());
            y.set("location.z", spot.z());
            y.set("location.yaw", (double) spot.yaw());
        }
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Santa NPC: could not save npc.yml: " + e);
        }
    }

    // ------------------------------------------------------------------ spawning

    /** Places Santa and his label when the spot's chunk has its entities loaded and either is missing. */
    private void ensure() {
        Location at = location();
        if (at == null) return;
        World w = at.getWorld();
        int cx = at.getBlockX() >> 4, cz = at.getBlockZ() >> 4;
        if (!w.isChunkLoaded(cx, cz)) return;
        Chunk chunk = w.getChunkAt(cx, cz);
        if (!chunk.isEntitiesLoaded()) return;
        Entity body = bodyId == null ? null : Bukkit.getEntity(bodyId);
        Entity label = labelId == null ? null : Bukkit.getEntity(labelId);
        boolean bodyMissing = body == null || !body.isValid(), labelMissing = label == null || !label.isValid();
        if ((bodyMissing || labelMissing) && Bukkit.getCurrentTick() < retryAt) return; // spawn was blocked: back off
        if (bodyMissing) {
            if (body != null) body.remove();
            Mannequin m = spawnBody(at);
            bodyId = m.isValid() ? m.getUniqueId() : null;
            looking = false;
            if (bodyId == null) {
                blocked(at);
                return;
            }
        } else {
            keepInPlace(body, at, 0);
        }
        if (labelMissing) {
            if (label != null) label.remove();
            TextDisplay t = spawnLabel(at);
            labelId = t.isValid() ? t.getUniqueId() : null;
            if (labelId == null) {
                blocked(at);
                return;
            }
        } else {
            keepInPlace(label, at, labelHeight());
        }
        if (warnedBlocked) {
            plugin.getLogger().info("Santa NPC: placed at last.");
            warnedBlocked = false;
        }
        sweep(chunk.getEntities());
    }

    /** Another plugin cancelled the spawn (or removed him at once): one clear warning, then try every 30 s. */
    private void blocked(Location at) {
        retryAt = Bukkit.getCurrentTick() + BLOCKED_RETRY_TICKS;
        if (warnedBlocked) return;
        warnedBlocked = true;
        plugin.getLogger().warning("Santa NPC: his spawn at " + at.getWorld().getName() + " " + at.getBlockX() + " "
                + at.getBlockY() + " " + at.getBlockZ() + " was cancelled by another plugin, most likely spawn"
                + " protection (WorldGuard mob-spawning deny with mobs.block-plugin-spawning). Trying again every 30 s.");
    }

    /** Puts a moved body or label back on the spot and undoes effects and fire on the body. */
    private void keepInPlace(Entity e, Location at, double up) {
        Location now = e.getLocation();
        if (!now.getWorld().equals(at.getWorld())
                || now.toVector().distanceSquared(new Vector(at.getX(), at.getY() + up, at.getZ())) > 0.01) {
            Location to = at.clone().add(0, up, 0);
            if (up != 0) to.setYaw(0f);
            e.teleport(to);
            if (up == 0) looking = false;
        }
        if (e instanceof Mannequin m) {
            if (!m.getActivePotionEffects().isEmpty()) m.clearActivePotionEffects();
            if (m.getFireTicks() > 0) m.setFireTicks(0);
        }
    }

    private double labelHeight() {
        return plugin.getConfig().getDouble("npc.label-height", 2.1);
    }

    /** Removes every tagged entity in the list that is not the current body or label. */
    private void sweep(Iterable<Entity> entities) {
        for (Entity e : entities) {
            if (isSanta(e) && !e.getUniqueId().equals(bodyId) && !e.getUniqueId().equals(labelId)) e.remove();
        }
    }

    private void sweep(Entity[] entities) {
        sweep(java.util.Arrays.asList(entities));
    }

    private Mannequin spawnBody(Location at) {
        ResolvableProfile profile = profile();
        return at.getWorld().spawn(at, Mannequin.class, m -> {
            m.getPersistentDataContainer().set(key, PersistentDataType.STRING, BODY);
            m.setPersistent(false);
            m.setRemoveWhenFarAway(false);
            m.setInvulnerable(true);
            m.setAI(false);
            m.setGravity(false);
            m.setCollidable(false);
            m.setSilent(true);
            m.setImmovable(true);
            m.setDescription(null);
            m.setCustomNameVisible(false);
            if (profile != null) m.setProfile(profile);
            m.setRotation(at.getYaw(), 0f);
            m.setBodyYaw(at.getYaw());
        });
    }

    /**
     * npc.skin.texture (a resource pack texture key, e.g. petsmc:entity/npc/santa) with npc.skin.model;
     * when the texture is blank, npc.skin.player-name (a player's skin); both blank = the default Mannequin.
     */
    private ResolvableProfile profile() {
        String texture = plugin.getConfig().getString("npc.skin.texture", "").trim();
        String model = plugin.getConfig().getString("npc.skin.model", "classic").trim().toLowerCase(Locale.ROOT);
        PlayerTextures.SkinModel skinModel = model.equals("slim") ? PlayerTextures.SkinModel.SLIM : PlayerTextures.SkinModel.CLASSIC;
        try {
            if (!texture.isEmpty()) {
                Key body = Key.key(texture);
                return ResolvableProfile.resolvableProfile().skinPatch(p -> {
                    p.body(body);
                    p.model(skinModel);
                }).build();
            }
            String name = plugin.getConfig().getString("npc.skin.player-name", "").trim();
            if (!name.isEmpty()) return ResolvableProfile.resolvableProfile().name(name).build();
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Santa NPC: bad npc.skin settings (" + e.getMessage() + "), using the default skin.");
        }
        return null;
    }

    private TextDisplay spawnLabel(Location at) {
        Location l = at.clone().add(0, labelHeight(), 0);
        l.setYaw(0f);
        // siblings under an empty root, so the title's style (bold) does not run on into the hint
        Component text = Component.textOfChildren(Msg.component("npc.title"), Component.newline(), Msg.component("npc.hint"));
        return at.getWorld().spawn(l, TextDisplay.class, t -> {
            t.getPersistentDataContainer().set(key, PersistentDataType.STRING, LABEL);
            t.setPersistent(false);
            t.text(text);
            t.setBillboard(Display.Billboard.CENTER);
            t.setShadowed(true);
            t.setBackgroundColor(Color.fromARGB(110, 20, 24, 32));
            t.setAlignment(TextDisplay.TextAlignment.CENTER);
            t.setViewRange(0.5f);
        });
    }

    private void despawn() {
        for (UUID id : new UUID[]{bodyId, labelId}) {
            Entity e = id == null ? null : Bukkit.getEntity(id);
            if (e != null) e.remove();
        }
        bodyId = null;
        labelId = null;
        Location at = location();
        if (at != null && at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) {
            sweep(at.getChunk().getEntities()); // leftovers in Santa's own chunk
        }
    }

    /** A chunk's entities loaded: leftovers go; Santa's own chunk gets him back next tick. */
    @EventHandler(priority = EventPriority.NORMAL)
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        sweep(e.getEntities());
        if (spot != null && e.getWorld().getName().equals(spot.world())
                && e.getChunk().getX() == ((int) Math.floor(spot.x()) >> 4)
                && e.getChunk().getZ() == ((int) Math.floor(spot.z()) >> 4)) {
            Bukkit.getScheduler().runTask(plugin, this::ensure);
        }
    }

    /** His world was loaded (after this plugin, or again): place him now instead of on the next watchdog pass. */
    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) {
        if (spot != null && e.getWorld().getName().equals(spot.world())) Bukkit.getScheduler().runTask(plugin, this::ensure);
    }

    /** His world is unloading: let go of his entities (they are not saved); he comes back when it loads. */
    @EventHandler
    public void onWorldUnload(WorldUnloadEvent e) {
        if (spot == null || !e.getWorld().getName().equals(spot.world())) return;
        for (UUID id : new UUID[]{bodyId, labelId}) {
            Entity en = id == null ? null : Bukkit.getEntity(id);
            if (en != null) en.remove();
        }
        bodyId = null;
        labelId = null;
    }

    /**
     * Spawn protection (WorldGuard's mob-spawning deny applies to plugin spawns by default, other spawn-control
     * plugins too) must not stop Santa: his own tagged spawns are let through. The tag is set before the event.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSpawn(EntitySpawnEvent e) {
        if (e.isCancelled() && isSanta(e.getEntity())) e.setCancelled(false);
    }

    /** No potion effects (splash Invisibility, Levitation, Glowing ...) except our own clearing. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPotion(EntityPotionEffectEvent e) {
        if (!isSanta(e.getEntity()) || e.getCause() == EntityPotionEffectEvent.Cause.PLUGIN) return;
        if (e.getAction() == EntityPotionEffectEvent.Action.ADDED || e.getAction() == EntityPotionEffectEvent.Action.CHANGED) {
            e.setCancelled(true);
        }
    }

    /** He never burns. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onCombust(EntityCombustEvent e) {
        if (isSanta(e.getEntity())) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ head turning + watchdog

    private void tick() {
        if (spot == null) return;
        if (++ticks % 4 == 0) ensure(); // once a second: back if killed, removed, moved or lost with his chunk
        Location at = location();
        if (at == null) return;
        Entity e = bodyId == null ? null : Bukkit.getEntity(bodyId);
        if (!(e instanceof Mannequin body) || !body.isValid()) return;
        double radius = Math.max(1, plugin.getConfig().getDouble("npc.look-radius", 8));
        Location eye = body.getEyeLocation();
        Player nearest = null;
        double best = radius * radius;
        for (Player p : body.getWorld().getNearbyPlayers(eye, radius)) {
            if (unseen(p)) continue;
            double d = p.getEyeLocation().distanceSquared(eye);
            if (d <= best) {
                best = d;
                nearest = p;
            }
        }
        if (nearest == null) {
            if (looking) {
                body.setRotation(at.getYaw(), 0f);
                body.setBodyYaw(at.getYaw());
                looking = false;
            }
            return;
        }
        Location target = nearest.getEyeLocation();
        double dx = target.getX() - eye.getX(), dy = target.getY() - eye.getY(), dz = target.getZ() - eye.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        body.setRotation(yaw, Math.max(-40f, Math.min(40f, pitch)));
        looking = true;
    }

    /**
     * Players Santa must not look at: spectators, invisible players and vanished staff (would give them away).
     * "vanished" metadata is what the common vanish plugins (SuperVanish, PremiumVanish, Essentials) set.
     */
    @SuppressWarnings("deprecation") // the metadata API is how vanish plugins publish it
    private static boolean unseen(Player p) {
        if (p.getGameMode() == org.bukkit.GameMode.SPECTATOR || p.isInvisible()
                || p.hasPotionEffect(PotionEffectType.INVISIBILITY)) return true;
        for (MetadataValue v : p.getMetadata("vanished")) {
            if (v.asBoolean()) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ clicks

    /**
     * Right-click (the AT event and the plain one share this handler in paper-api 26.2). Always cancelled so
     * nothing else acts on Santa; the main-hand event opens the picker, at most once per click cooldown.
     */
    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEntityEvent e) {
        if (!isSanta(e.getRightClicked())) return;
        e.setCancelled(true);
        clickTick.put(e.getPlayer().getUniqueId(), Bukkit.getCurrentTick());
        if (e.getHand() != EquipmentSlot.HAND) return;
        click(e.getPlayer());
    }

    /** Left-click (and a Bedrock tap): the hit never lands, it opens the picker like a right-click. */
    @EventHandler(priority = EventPriority.LOW)
    public void onAttack(PrePlayerAttackEntityEvent e) {
        if (!isSanta(e.getAttacked())) return;
        e.setCancelled(true);
        click(e.getPlayer());
    }

    /** No damage of any kind (creative players can hit invulnerable entities). */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageEvent e) {
        if (isSanta(e.getEntity())) e.setCancelled(true);
    }

    /** The use-item the client sends right after a click on Santa does nothing (no pearl, food or rod use). */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onUse(PlayerInteractEvent e) {
        Action a = e.getAction();
        if (a != Action.RIGHT_CLICK_AIR && a != Action.RIGHT_CLICK_BLOCK) return;
        Integer t = clickTick.get(e.getPlayer().getUniqueId());
        if (t == null || Bukkit.getCurrentTick() - t > 1) return;
        e.setUseItemInHand(Event.Result.DENY);
        e.setUseInteractedBlock(Event.Result.DENY);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        lastClick.remove(e.getPlayer().getUniqueId());
        clickTick.remove(e.getPlayer().getUniqueId());
    }

    private void click(Player p) {
        if (p.getGameMode() == org.bukkit.GameMode.SPECTATOR) return;
        int now = Bukkit.getCurrentTick();
        Integer last = lastClick.get(p.getUniqueId());
        int cooldown = Math.max(1, plugin.getConfig().getInt("npc.click-cooldown-ticks", 10));
        if (last != null && now - last >= 0 && now - last < cooldown) return;
        lastClick.put(p.getUniqueId(), now);
        if (!p.hasPermission(XmasCommand.PERM_PLAY)) { // the same gate as /xmas
            Msg.send(p, "general.no-permission");
            Sfx.error(p);
            return;
        }
        Sfx.santa(p);
        openPicker(p);
    }

    /**
     * What a click on Santa opens: the Christmas Games picker (without the menu's own click sound: the jingle
     * already played). The one place to swap in the drawn picker later. Players already in a game get the menu's
     * own "already in a game" answer when they pick.
     */
    private void openPicker(Player p) {
        plugin.menu().open(p, false);
    }

    private static float wrap(float yaw) {
        float y = yaw % 360f;
        if (y >= 180f) y -= 360f;
        if (y < -180f) y += 360f;
        return y;
    }
}
