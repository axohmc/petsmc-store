package net.petsmc.xmas.games.spleef;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.kyori.adventure.text.Component;
import net.petsmc.xmas.build.Blueprint;
import net.petsmc.xmas.core.ArenaGame;
import net.petsmc.xmas.core.ArenaState;
import net.petsmc.xmas.core.BuildPolicy;
import net.petsmc.xmas.core.Items;
import net.petsmc.xmas.core.LeaveReason;
import net.petsmc.xmas.core.Msg;
import net.petsmc.xmas.core.Sfx;
import net.petsmc.xmas.core.TipHook;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.ToolComponent;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Spleef "Snow Globe": dig the snow out from under everyone else with a Frost Shovel and knock
 * them off with the snowballs you dig up. Three snow floors inside a giant glass snow globe;
 * fall below the bottom floor and you're out; the last one standing wins. After
 * {@code meltdown-after} seconds the floors melt from the edge inwards so every round ends.
 * <p>Only the floor blocks (the positions in {@link SpleefMap#floorBlocks()}) can be broken, and
 * only by alive players after the grace period; they break instantly (the Frost Shovel carries a
 * tool rule, so the client breaks every floor material at once too) and drop nothing. A reset
 * pastes the floor blueprint back.
 * <p>Falls are judged here, every tick, rather than by the core's {@code deathY}: when the last
 * players all fall in the same tick, the one who is highest (then a coin toss) wins instead of
 * whoever joined last. A player who comes to rest on anything that is not a floor block (a glass
 * ledge, a lantern under the balcony) is out too, so nobody can hide from the shovels.
 */
public final class SpleefGame extends ArenaGame {

    /** Bump whenever the map code changes: the map is rebuilt on the next start. */
    static final int MAP_VERSION = 7;

    /** Nothing to land on beyond this horizontal radius below the balcony. */
    private static final double ARENA_R = SpleefMap.ARENA_R;
    private static final String SHOVEL_TAG = "spleef-shovel";
    /** Ticks a player may rest on a non-floor block before they are out. */
    private static final int PERCH_TICKS = 10;
    /** Seconds after the last ring has melted before anyone still standing is out (safety net). */
    private static final int AFTER_MELT_SECONDS = 10;

    private List<SpleefMap.FloorBlock> floorBlocks = List.of();
    /** Packed position -> original block, for every breakable floor block. */
    private final Long2ObjectOpenHashMap<SpleefMap.FloorBlock> floor = new Long2ObjectOpenHashMap<>();
    private final Set<Material> floorMaterials = EnumSet.noneOf(Material.class);
    private int maxRing;

    private int goTick = -1;          // ticks since GO (-1 before GO / outside a round)
    private int meltRing = -1;        // ring currently turning to ice (-1 = no meltdown yet)
    private int meltDoneTick = -1;    // tick the last ring melted (-1 = not yet)
    private boolean meltdown, warned;
    private final Map<UUID, Long> notYetMsg = new HashMap<>();
    /** Server tick until which the HUD refresh leaves a player's action bar alone. */
    private final Map<UUID, Integer> barHold = new HashMap<>();
    private final Map<UUID, Integer> perched = new HashMap<>();
    private record HitCredit(UUID attacker, long atMs) {}
    /** Last opponent who hit this player with a snowball or dug a block directly beneath them. */
    private final Map<UUID, HitCredit> lastHit = new HashMap<>();
    /** Kills scored per player in the current round (scales 50..100 Candy Canes per kill). */
    private final Map<UUID, Integer> roundKills = new HashMap<>();
    private TextDisplay sign;

    public SpleefGame() {
        super("spleef");
    }

    // =====================================================================================
    // Map
    // =====================================================================================

    @Override
    protected int mapVersion() {
        return MAP_VERSION;
    }

    @Override
    protected Blueprint blueprint() {
        return SpleefMap.full();
    }

    @Override
    protected void onEnable() {
        floorBlocks = SpleefMap.floorBlocks();
        floor.clear();
        floorMaterials.clear();
        floorMaterials.add(Material.SNOW_BLOCK);
        floorMaterials.add(Material.ICE); // meltdown ice
        maxRing = 0;
        for (SpleefMap.FloorBlock fb : floorBlocks) {
            floor.put(Blueprint.pack(fb.x(), fb.y(), fb.z()), fb);
            floorMaterials.add(fb.data().getMaterial());
            maxRing = Math.max(maxRing, fb.ring());
        }
        // falling snow inside the globe (snow can't fall through the glass)
        every(4, this::globeSnow);
        // falls / perches, judged every tick (see the class comment)
        every(1, this::judgePlayers);
        // the lobby sign is not saved with the chunk: put it back when the globe is loaded again
        every(40, this::ensureSign);
    }

    @Override
    protected void onMapReady(boolean freshlyBuilt) {
        sign = null;
        ensureSign();
    }

    private Component signText() {
        List<Component> lines = Msg.components(key("lobby-sign"));
        Component text = Component.empty();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) text = text.append(Component.newline());
            text = text.append(lines.get(i));
        }
        return text;
    }

    /** Spawns the lobby sign if it is missing (it is non-persistent, so a chunk unload drops it). */
    private void ensureSign() {
        if (world == null || !isReady()) return;
        if (sign != null && sign.isValid()) return;
        int cx = SpleefMap.CX >> 4, cz = (SpleefMap.CZ + 15) >> 4;
        if (!world.isChunkLoaded(cx, cz) || !world.getChunkAt(cx, cz).isEntitiesLoaded()) return;
        // over the hole in front of the lobby spawn (kept in chunk 0,0), low enough to sit in the spawn view
        Location at = new Location(world, SpleefMap.CX + 0.5, SpleefMap.BALCONY_Y + 1.0, SpleefMap.CZ + 15.0);
        sign = spawn(at, TextDisplay.class, t -> {
            t.text(signText());
            t.setBillboard(Display.Billboard.VERTICAL);
            t.setShadowed(true);
            t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            t.setLineWidth(400);
            t.setPersistent(false);
        });
    }

    @Override
    protected void onReload() {
        if (sign != null && sign.isValid()) sign.text(signText());
    }

    @Override
    public Location visitLocation() {
        return new Location(world, SpleefMap.CX + 0.5, 84, SpleefMap.CZ + 96.5, 180f, -4f);
    }

    // =====================================================================================
    // Arena hooks
    // =====================================================================================

    @Override
    protected Location lobbySpawn() {
        // a spread spot on the south side of the deck in front of the Arrival Gateway,
        // a step behind the glass railing looking down at all three floors
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double a = Math.PI / 2 + r.nextDouble(-0.08, 0.08), d = 27.4 + r.nextDouble(-0.4, 0.4);
        double x = SpleefMap.CX + 0.5 + Math.cos(a) * d, z = SpleefMap.CZ + 0.5 + Math.sin(a) * d;
        return new Location(world, x, SpleefMap.BALCONY_Y + 1, z, faceMiddle(x, z), 28f);
    }

    /** Lobby = the balcony deck (not the hole, not the floors under it). */
    @Override
    protected boolean inLobby(Location l) {
        if (world == null || l.getWorld() != world) return false;
        double dx = l.getX() - SpleefMap.CX - 0.5, dz = l.getZ() - SpleefMap.CZ - 0.5;
        double r2 = dx * dx + dz * dz;
        double outer = SpleefMap.R + 2.0;
        return l.getY() >= SpleefMap.BALCONY_Y - 0.5
                && r2 >= SpleefMap.BALCONY_INNER * SpleefMap.BALCONY_INNER && r2 <= outer * outer;
    }

    private static float faceMiddle(double x, double z) {
        double fx = SpleefMap.CX + 0.5 - x, fz = SpleefMap.CZ + 0.5 - z;
        return (float) Math.toDegrees(Math.atan2(-fx, fz));
    }

    @Override
    protected List<Location> spawnPoints() {
        // Verified solid spots on the top floor (FLOOR_Y[length - 1]), spread far apart
        int y = SpleefMap.FLOOR_Y[SpleefMap.FLOOR_Y.length - 1] + 1;
        List<Location> out = new ArrayList<>();
        for (double[] s : SpleefMap.topFloorSpawnSpots(maxPlayers())) {
            out.add(new Location(world, s[0], y, s[1], faceMiddle(s[0], s[1]), 10f));
        }
        return out;
    }

    @Override
    protected Location spectateSpot() {
        return new Location(world, SpleefMap.CX + 0.5, SpleefMap.FLOOR_Y[SpleefMap.FLOOR_Y.length - 1] + 9,
                SpleefMap.CZ + 22.5, 180f, 38f);
    }

    @Override
    protected boolean inBounds(Location l) {
        double dx = l.getX() - SpleefMap.CX - 0.5, dz = l.getZ() - SpleefMap.CZ - 0.5;
        return dx * dx + dz * dz <= ARENA_R * ARENA_R && l.getY() < SpleefMap.BALCONY_Y - 1;
    }

    @Override
    protected double deathY() {
        // only a backstop: judgePlayers() puts a player out as soon as the feet are below the
        // bottom floor (y 90), long before they reach this height
        return SpleefMap.FLOOR_Y[0] - 10;
    }

    @Override
    protected org.bukkit.GameMode roundGameMode() {
        return org.bukkit.GameMode.SURVIVAL;
    }

    @Override
    protected void prepareKit(Player p) {
        ItemStack shovel = Items.named(Material.DIAMOND_SHOVEL, key("shovel-name"), key("shovel-lore"));
        ItemMeta m = shovel.getItemMeta();
        m.setUnbreakable(true);
        m.addEnchant(Enchantment.EFFICIENCY, 5, true);
        // a tool rule for every floor material: the client then predicts an instant break on
        // the coloured / gold / sea-lantern cells too, not just on plain snow
        ToolComponent tool = m.getTool();
        tool.setDefaultMiningSpeed(1f);
        tool.setDamagePerBlock(0);
        tool.addRule(floorMaterials, 1000f, true);
        m.setTool(tool);
        shovel.setItemMeta(m);
        p.getInventory().setItem(0, TipHook.restyle(Items.tag(shovel, SHOVEL_TAG), p));
        p.getInventory().setHeldItemSlot(0);
        int start = Math.max(0, Math.min(cap(), cfgInt("start-snowballs", 0)));
        giveSnowballs(p, start);
    }

    private static boolean isShovel(ItemStack it) {
        return it != null && SHOVEL_TAG.equals(Items.tagOf(it));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onShovelInvClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || !isPlaying(p)) return;
        boolean hit = isShovel(e.getCurrentItem()) || isShovel(e.getCursor());
        if (e.getClick() == ClickType.NUMBER_KEY && e.getHotbarButton() >= 0) {
            hit |= isShovel(p.getInventory().getItem(e.getHotbarButton()));
        }
        if (e.getClick() == ClickType.SWAP_OFFHAND) hit |= isShovel(p.getInventory().getItemInOffHand());
        if (hit) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onShovelInvDrag(InventoryDragEvent e) {
        if (e.getWhoClicked() instanceof Player p && isPlaying(p) && isShovel(e.getOldCursor())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onShovelSwap(PlayerSwapHandItemsEvent e) {
        if (isPlaying(e.getPlayer()) && (isShovel(e.getMainHandItem()) || isShovel(e.getOffHandItem()))) {
            e.setCancelled(true);
        }
    }

    @Override
    protected String[] activeSidebarDetail(Player p) {
        return new String[]{"Snowballs", "&f" + snowballCount(p) + "&7/" + cap()};
    }

    @Override
    protected void onRoundStart(List<Player> players) {
        goTick = -1;
        meltdown = false;
        warned = false;
        meltRing = -1;
        meltDoneTick = -1;
        notYetMsg.clear();
        barHold.clear();
        perched.clear();
        lastHit.clear();
        roundKills.clear();
    }

    /** The how-to comes while waiting in the lobby (like TNT Run), not in the rush of the round start. */
    @Override
    protected void onLobbyJoin(Player p) {
        Msg.send(p, key("how-to"));
    }

    @Override
    protected void onGo() {
        goTick = 0;
        for (Player p : alivePlayers()) Msg.actionBar(p, key("grace-bar"), "seconds", String.valueOf(graceSeconds()));
    }

    /** Seconds -> ticks with a sane range (huge values would overflow the int maths). */
    private int seconds(String key, int def, int min) {
        return Math.min(Math.max(min, cfgInt(key, def)), 86_400) * 20;
    }

    @Override
    protected void onTick(int tick) {
        goTick = tick;
        int grace = graceSeconds() * 20;
        int after = seconds("meltdown-after", 180, 1);
        int warn = seconds("meltdown-warning", 10, 0);
        if (tick == grace && grace > 0) {
            for (Player p : participants()) {
                Msg.title(p, key("dig-title"), key("dig-subtitle"), 0, 20, 8);
                Sfx.play(p, Sound.BLOCK_NOTE_BLOCK_BELL, 0.9f, 1.9f);
            }
        }
        if (!meltdown && tick < after && after - tick <= 200 && (after - tick) % 20 == 0) {
            for (Player p : participants()) Sfx.play(p, Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.4f);
        }
        if (tick % 10 == 0) {
            int now = Bukkit.getCurrentTick();
            String alive = String.valueOf(alivePlayers().size());
            for (Player p : alivePlayers()) {
                Integer hold = barHold.get(p.getUniqueId());
                if (hold != null && hold > now) continue;
                String balls = String.valueOf(snowballCount(p)), capS = String.valueOf(cap());
                if (tick < grace) {
                    Msg.actionBar(p, key("grace-bar"), "seconds", String.valueOf((grace - tick + 19) / 20));
                } else if (meltdown) {
                    Msg.actionBar(p, key("melting-bar"), "snowballs", balls, "cap", capS, "alive", alive);
                } else if (after - tick <= 200) {
                    Msg.actionBar(p, key("bar-meltdown-soon"), "snowballs", balls, "cap", capS, "alive", alive,
                            "seconds", String.valueOf((after - tick + 19) / 20));
                } else {
                    Msg.actionBar(p, key("bar"), "snowballs", balls, "cap", capS, "alive", alive,
                            "meltdown", Msg.time((after - tick) * 50L));
                }
            }
        }
        // meltdown: warn, then one ring of every floor turns to ice and the ring before it melts away
        if (!warned && warn > 0 && tick >= after - warn && tick < after) {
            warned = true;
            broadcast(key("meltdown-soon"), "seconds", String.valueOf((after - tick + 19) / 20));
            for (Player p : participants()) Sfx.play(p, Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 0.7f);
        }
        if (tick >= after) {
            if (!meltdown) {
                meltdown = true;
                for (Player p : participants()) {
                    Msg.title(p, key("meltdown-title"), key("meltdown-subtitle"), 5, 40, 10);
                    Sfx.play(p, Sound.BLOCK_FIRE_EXTINGUISH, 0.8f, 0.8f);
                }
                broadcast(key("meltdown-start"));
            }
            int interval = Math.max(5, cfgInt("meltdown-interval-ticks", 40));
            if ((tick - after) % interval == 0) meltStep();
            if (meltRing > maxRing) {
                if (meltDoneTick < 0) meltDoneTick = tick;
                // safety net: every floor is gone, so anyone still up is standing on something
                // that is not a floor; end it
                if (tick - meltDoneTick >= AFTER_MELT_SECONDS * 20) knockOut(new ArrayList<>(alivePlayers()), true);
            }
        }
    }

    @Override
    protected void onRoundEnd() {
        goTick = -1;
        meltdown = false;
        notYetMsg.clear();
        barHold.clear();
        perched.clear();
        lastHit.clear();
        roundKills.clear();
        for (Entity e : world.getEntitiesByClass(Snowball.class)) e.remove();
    }

    @Override
    protected void onEliminated(Player p, String cause) {
        HitCredit hc = lastHit.remove(p.getUniqueId());
        if (hc != null && System.currentTimeMillis() - hc.atMs() <= 7000L) {
            Player killer = Bukkit.getPlayer(hc.attacker());
            if (killer != null && killer.isOnline() && !killer.equals(p)) {
                int kills = roundKills.merge(killer.getUniqueId(), 1, Integer::sum);
                awardKillCandyCanes(killer, p, kills);
            }
        }
    }

    /** Credits {@code breaker} for digging/breaking a floor block right under any nearby alive opponent. */
    private void creditFloorBreak(Player breaker, Block b) {
        if (breaker == null || b == null) return;
        double bx = b.getX() + 0.5, by = b.getY() + 1.0, bz = b.getZ() + 0.5;
        long now = System.currentTimeMillis();
        for (Player other : alivePlayers()) {
            if (other.equals(breaker) || other.getWorld() != world) continue;
            Location l = other.getLocation();
            double dx = l.getX() - bx, dz = l.getZ() - bz;
            if (dx * dx + dz * dz <= 2.2 * 2.2 && Math.abs(l.getY() - by) <= 1.6) {
                lastHit.put(other.getUniqueId(), new HitCredit(breaker.getUniqueId(), now));
            }
        }
    }

    @Override
    protected void onPlayerLeave(Player p, LeaveReason reason) {
        notYetMsg.remove(p.getUniqueId());
        barHold.remove(p.getUniqueId());
        perched.remove(p.getUniqueId());
        lastHit.remove(p.getUniqueId());
    }

    @Override
    protected void resetArena(Runnable done) {
        meltRing = -1;
        meltDoneTick = -1;
        meltdown = false;
        paste(SpleefMap.floors(floorBlocks)).whenComplete((v, err) -> {
            if (err != null) log().warning("spleef: floor reset failed: " + err);
            done.run();
        });
    }

    // =====================================================================================
    // Falls, perches and photo finishes
    // =====================================================================================

    /** Every tick while a round runs: out when below the bottom floor or resting on a non-floor block. */
    private void judgePlayers() {
        if (state() != ArenaState.RUNNING) {
            if (!perched.isEmpty()) perched.clear();
            return;
        }
        List<Player> out = new ArrayList<>();
        double bottom = SpleefMap.FLOOR_Y[0];
        for (Player p : alivePlayers()) {
            if (p.getWorld() != world) continue; // world changes are the core's
            if (p.getLocation().getY() < bottom) {
                out.add(p);
                continue;
            }
            if (onNonFloorBlock(p)) {
                int n = perched.merge(p.getUniqueId(), 1, Integer::sum);
                if (n >= PERCH_TICKS) out.add(p);
            } else {
                perched.remove(p.getUniqueId());
            }
        }
        if (!out.isEmpty()) knockOut(out, false);
    }

    /**
     * Knocks these players out, lowest first. When that is everyone still alive (2+), the highest
     * one (ties: a coin toss) is knocked out last and so wins: a photo finish is not decided by
     * the order people joined in.
     */
    private void knockOut(List<Player> out, boolean all) {
        if (out.isEmpty()) return;
        int aliveNow = alivePlayers().size();
        Collections.shuffle(out);
        out.sort(Comparator.comparingDouble(p -> p.getLocation().getY())); // stable: the shuffle breaks ties
        if (!all && aliveNow >= 2 && out.size() >= aliveNow && roundSize() >= 2) {
            Player winner = out.get(out.size() - 1);
            broadcast(key("photo-finish"), "player", winner.getName());
        }
        double bottom = SpleefMap.FLOOR_Y[0];
        for (Player p : out) {
            perched.remove(p.getUniqueId());
            // still above the bottom floor = resting on the rim, a lantern... (or up after the meltdown)
            eliminate(p, all || p.getLocation().getY() >= bottom ? "perch" : "fell");
            if (state() != ArenaState.RUNNING) break;
        }
    }

    /**
     * Is the player resting on a solid block that is not part of a floor (glass, a lantern, a
     * chain, a light bulb)? Standing on any floor block at all counts as fine.
     */
    private boolean onNonFloorBlock(Player p) {
        BoundingBox bb = p.getBoundingBox();
        double feet = bb.getMinY();
        int by = (int) Math.floor(feet - 0.02);
        double[] xs = {bb.getMinX() + 0.001, bb.getMaxX() - 0.001};
        double[] zs = {bb.getMinZ() + 0.001, bb.getMaxZ() - 0.001};
        boolean other = false;
        for (double x : xs)
            for (double z : zs) {
                Block b = world.getBlockAt((int) Math.floor(x), by, (int) Math.floor(z));
                if (b.isPassable()) continue;
                double top = b.getBoundingBox().getMaxY();
                if (Math.abs(top - feet) > 0.08) continue;
                if (floor.containsKey(Blueprint.pack(b.getX(), b.getY(), b.getZ()))) return false;
                other = true;
            }
        return other;
    }

    /** No in-world teleports for players in the round (a /tp or /tpa would save a falling player). */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        Player p = e.getPlayer();
        if (!isGo() || !isAlive(p) || e.getTo() == null) return;
        if (e.getTo().getWorld() != world || e.getFrom().getWorld() != world) return;
        PlayerTeleportEvent.TeleportCause c = e.getCause();
        if (c == PlayerTeleportEvent.TeleportCause.COMMAND || c == PlayerTeleportEvent.TeleportCause.PLUGIN) e.setCancelled(true);
    }

    // =====================================================================================
    // Rules
    // =====================================================================================

    private int graceSeconds() {
        return Math.min(Math.max(0, cfgInt("grace-seconds", 3)), 60);
    }

    /** Most snowballs a player may hold (at most 6 stacks, so the hotbar keeps room). */
    private int cap() {
        return Math.min(Math.max(0, cfgInt("snowball-cap", 16)), 96);
    }

    /** Digging (and snowball breaks) allowed now? */
    private boolean digOpen() {
        return isGo() && goTick >= graceSeconds() * 20;
    }

    /** A block that is (still) part of a floor. */
    boolean isFloor(Block b) {
        if (b.getWorld() != world || b.getType().isAir()) return false;
        return floor.containsKey(Blueprint.pack(b.getX(), b.getY(), b.getZ()));
    }

    @Override
    public BuildPolicy buildPolicy() {
        return BuildPolicy.of((p, b) -> digOpen() && isAlive(p) && isFloor(b), (p, b) -> false);
    }

    /** Melts one ring of every floor: the ice ring vanishes and the next ring turns to ice. */
    private void meltStep() {
        BlockData ice = Material.ICE.createBlockData();
        BlockData air = Material.AIR.createBlockData();
        BlockData snowParticle = Material.SNOW_BLOCK.createBlockData();
        int gone = meltRing, next = meltRing + 1;
        if (gone > maxRing) return;
        int n = 0;
        for (SpleefMap.FloorBlock fb : floorBlocks) {
            if (fb.ring() != gone && fb.ring() != next) continue;
            Block b = world.getBlockAt(fb.x(), fb.y(), fb.z());
            if (b.getType().isAir()) continue;
            if (fb.ring() == gone) {
                b.setBlockData(air, false);
                if ((n++ & 3) == 0) {
                    world.spawnParticle(Particle.BLOCK, fb.x() + 0.5, fb.y() + 0.5, fb.z() + 0.5, 6, 0.3, 0.3, 0.3, 0, snowParticle);
                    world.spawnParticle(Particle.CLOUD, fb.x() + 0.5, fb.y() + 0.8, fb.z() + 0.5, 1, 0.2, 0.1, 0.2, 0.01);
                }
            } else {
                b.setBlockData(ice, false);
            }
        }
        if (gone >= 0) for (Player p : participants()) Sfx.play(p, Sound.BLOCK_FIRE_EXTINGUISH, 0.35f, 1.6f);
        meltRing = next;
    }

    /** Shows an action bar line and keeps the HUD refresh off it for a moment. */
    private void holdBar(Player p, int ticks, String key, String... kv) {
        Msg.actionBar(p, key, kv);
        barHold.put(p.getUniqueId(), Bukkit.getCurrentTick() + ticks);
    }

    // ---- digging

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onDig(BlockDamageEvent e) {
        Player p = e.getPlayer();
        if (p.getWorld() != world || !isAlive(p) || !isFloor(e.getBlock())) return;
        if (!digOpen()) {
            e.setCancelled(true);
            long now = System.currentTimeMillis();
            Long last = notYetMsg.get(p.getUniqueId());
            if (last == null || now - last > 1500) {
                notYetMsg.put(p.getUniqueId(), now);
                holdBar(p, 30, key("not-yet"));
                Sfx.error(p);
            }
            return;
        }
        e.setInstaBreak(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDug(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (p.getWorld() != world || !isAlive(p)) return;
        e.setDropItems(false);
        e.setExpToDrop(0);
        if (!floor.containsKey(Blueprint.pack(e.getBlock().getX(), e.getBlock().getY(), e.getBlock().getZ()))) return;
        creditFloorBreak(p, e.getBlock());
        int per = Math.max(0, Math.min(cfgInt("snowballs-per-block", 1), 96));
        int room = cap() - snowballCount(p);
        int give = Math.min(per, Math.max(0, room));
        if (give > 0) {
            giveSnowballs(p, give);
            if (room == give) holdBar(p, 30, key("full"), "cap", String.valueOf(cap()));
        }
    }

    // ---- snowballs

    private ItemStack snowballs(int n) {
        ItemStack it = Items.named(Material.SNOWBALL, key("snowball-name"), key("snowball-lore"));
        it.setAmount(Math.max(1, Math.min(16, n)));
        return it;
    }

    /** Gives n snowballs in stacks of up to 16, keeping Leave (slot 7) and Backpack (slot 8) untouched. */
    private void giveSnowballs(Player p, int n) {
        var inv = p.getInventory();
        while (n > 0) {
            int k = Math.min(16, n);
            ItemStack sample = snowballs(1);
            int placed = 0;
            // First stack into existing snowball slots (1..6, then storage 9..35)
            for (int slot = 1; slot < 36 && k > 0; slot++) {
                if (slot == Items.LEAVE_SLOT || slot == 8) continue;
                ItemStack cur = inv.getItem(slot);
                if (cur != null && cur.getType() == Material.SNOWBALL && cur.getAmount() < 16) {
                    int add = Math.min(k, 16 - cur.getAmount());
                    cur.setAmount(cur.getAmount() + add);
                    k -= add;
                    placed += add;
                }
            }
            // Then place remaining in the first empty gameplay slot (1..6, then 9..35)
            for (int slot = 1; slot < 36 && k > 0; slot++) {
                if (slot == Items.LEAVE_SLOT || slot == 8) continue;
                ItemStack cur = inv.getItem(slot);
                if (cur == null || cur.getType().isAir()) {
                    ItemStack stack = sample.clone();
                    stack.setAmount(k);
                    inv.setItem(slot, stack);
                    placed += k;
                    k = 0;
                }
            }
            if (placed == 0) break;
            n -= placed;
        }
    }

    private static int snowballCount(Player p) {
        int n = 0;
        for (ItemStack it : p.getInventory().getContents()) if (it != null && it.getType() == Material.SNOWBALL) n += it.getAmount();
        return n;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onThrow(ProjectileLaunchEvent e) {
        if (!(e.getEntity() instanceof Snowball s) || s.getWorld() != world) return;
        if (!(s.getShooter() instanceof Player p) || !isPlaying(p)) return;
        if (!isAlive(p) || !isGo()) {
            e.setCancelled(true); // only players in the round throw (no lobby/spectator snowballs)
            return;
        }
        Sfx.at(s.getLocation(), Sound.ENTITY_SNOWBALL_THROW, 0.6f, 0.9f);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onSnowballHit(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof Snowball s) || s.getWorld() != world) return;
        if (e.getHitEntity() != null && !(e.getHitEntity() instanceof Player)) {
            e.setCancelled(true); // a pet or another plugin's entity: the snowball flies on to the floor
            return;
        }
        if (!(s.getShooter() instanceof Player shooter) || !isAlive(shooter) || !isGo()) return;
        if (e.getHitEntity() instanceof Player target) {
            if (target.equals(shooter) || !isAlive(target)) return;
            Vector dir = s.getVelocity().clone().setY(0);
            if (dir.lengthSquared() < 1.0e-4) dir = target.getLocation().toVector().subtract(shooter.getLocation().toVector()).setY(0);
            if (dir.lengthSquared() < 1.0e-4) dir = new Vector(0, 0, 1);
            double kb = cfgDouble("snowball-knockback", 0.9), lift = cfgDouble("snowball-lift", 0.35);
            Vector push = dir.normalize().multiply(kb).setY(lift);
            target.setVelocity(push);
            lastHit.put(target.getUniqueId(), new HitCredit(shooter.getUniqueId(), System.currentTimeMillis()));
            Location at = target.getLocation().add(0, 1.2, 0);
            world.spawnParticle(Particle.ITEM_SNOWBALL, at, 10, 0.25, 0.3, 0.25, 0.05);
            Sfx.at(at, Sound.BLOCK_POWDER_SNOW_HIT, 1f, 1.2f);
            Sfx.play(target, Sound.ENTITY_PLAYER_HURT_FREEZE, 0.6f, 1.2f);
            Sfx.play(shooter, Sound.ENTITY_ARROW_HIT_PLAYER, 0.5f, 1.4f);
            holdBar(target, 30, key("hit-by"), "player", shooter.getName());
            holdBar(shooter, 20, key("hit"), "player", target.getName());
            return;
        }
        Block b = e.getHitBlock();
        if (b == null || !cfgBool("snowballs-break-floor", true) || !digOpen() || !isFloor(b)) return;
        creditFloorBreak(shooter, b);
        BlockData was = b.getBlockData();
        b.setType(Material.AIR, false);
        Location c = b.getLocation().add(0.5, 0.5, 0.5);
        world.spawnParticle(Particle.BLOCK, c, 14, 0.3, 0.3, 0.3, 0, was);
        world.spawnParticle(Particle.ITEM_SNOWBALL, c, 6, 0.2, 0.2, 0.2, 0.05);
        Sfx.at(c, Sound.BLOCK_SNOW_BREAK, 1f, 0.9f);
    }

    // ---- no crafting snow blocks out of the snowballs

    @EventHandler(ignoreCancelled = true)
    public void onCraft(CraftItemEvent e) {
        if (e.getWhoClicked() instanceof Player p && isPlaying(p)) e.setCancelled(true);
    }

    @EventHandler
    public void onPrepareCraft(PrepareItemCraftEvent e) {
        if (e.getView().getPlayer() instanceof Player p && isPlaying(p)) e.getInventory().setResult(null);
    }

    // ---- snow-globe flurries

    private void globeSnow() {
        if (!cfgBool("globe-snow", true) || world == null || world.getPlayers().isEmpty()) return;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double maxR = SpleefMap.R - 3.0;
        for (int i = 0; i < 18; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = Math.sqrt(r.nextDouble()) * (maxR - 1.5);
            double y = SpleefMap.VILLAGE_Y + 2 + r.nextDouble() * (SpleefMap.BALCONY_Y + 12 - SpleefMap.VILLAGE_Y);
            double dx = Math.cos(a) * d, dz = Math.sin(a) * d, h = y - SpleefMap.CY;
            if (dx * dx + h * h + dz * dz > maxR * maxR) continue;
            world.spawnParticle(Particle.SNOWFLAKE, SpleefMap.CX + 0.5 + dx, y, SpleefMap.CZ + 0.5 + dz, 1, 0, 0, 0, 0);
        }
    }
}
