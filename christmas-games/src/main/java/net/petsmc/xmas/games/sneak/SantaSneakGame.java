package net.petsmc.xmas.games.sneak;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.petsmc.xmas.build.Blueprint;
import net.petsmc.xmas.build.Palette;
import net.petsmc.xmas.core.BaseGame;
import net.petsmc.xmas.core.Fx;
import net.petsmc.xmas.core.GameBar;
import net.petsmc.xmas.core.Items;
import net.petsmc.xmas.core.LeaveReason;
import net.petsmc.xmas.core.Menu;
import net.petsmc.xmas.core.Msg;
import net.petsmc.xmas.core.Rewards;
import net.petsmc.xmas.core.Sfx;
import net.petsmc.xmas.core.Stats;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Villager;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/**
 * Santa's Sneak: a single-player stealth delivery game (Hypixel Santa Simulator style).
 * <p>The night village is built once and pasted {@code instances} times; each copy holds one
 * player at a time, the others wait in a line (not bound to the game: they keep playing normally
 * with their own things until a sleigh is free, then join for real). Santa starts at the sleigh on
 * the hill with a present per family, 3 lives and a time limit, drops down chimneys and leaves
 * each present on the glowing spot by the family's tree while kids (villagers moved by
 * {@link Watcher}) patrol the rooms. A kid that keeps Santa in sight for a moment (or bumps into
 * him) spots him: a life lost and back onto that roof. All six delivered = win (best time); no
 * lives or no time = lose.
 * <p>During a run the game keeps the stealth honest: no other inventories (ender chest, vaults,
 * GUIs), only whitelisted commands, no same-world teleports, no flight or speed changes.
 */
public final class SantaSneakGame extends BaseGame {

    /** Bump when the village blueprint changes (the instance count is folded into mapVersion()). */
    static final int MAP_VERSION = 4;
    private static final int MAX_INSTANCES = 8;
    /** Hotbar presents: worthless paper drawn as the family's shulker box (nothing to place, open or keep). */
    private static final String[] PRESENT_MODELS = {"red_shulker_box", "lime_shulker_box", "light_blue_shulker_box",
            "magenta_shulker_box", "yellow_shulker_box", "orange_shulker_box"};
    private static final String[] BOXES = {"red_concrete", "lime_concrete", "light_blue_concrete", "magenta_concrete",
            "yellow_concrete", "white_concrete"};
    private static final String[] BOWS = {"yellow_carpet", "white_carpet", "red_carpet", "red_carpet"};
    private static final String TAG_PRESENT = "sneak:present:", TAG_MAP = "sneak:map";
    private static final int[] WARN_AT = {60, 30, 10};
    private static final List<String> DEFAULT_COMMANDS = List.of("xmas", "christmas", "xmasgames", "msg", "tell",
            "w", "r", "reply", "me", "list", "help");
    private static final Pattern LEAVE_CMD = Pattern.compile("^/(?:[a-z0-9_.-]+:)?(?:xmas|christmas|xmasgames)\\s+leave\\b.*",
            Pattern.CASE_INSENSITIVE);

    private int instances;
    private Inst[] insts = new Inst[0];
    private final Map<UUID, Run> runs = new HashMap<>();
    /** Players waiting for a sleigh: NOT bound to the game (they keep their things and play normally). */
    private final Deque<UUID> queue = new ArrayDeque<>();
    private final Set<UUID> watcherIds = new HashSet<>();
    private final Map<UUID, Long> clickCooldown = new HashMap<>();
    private final Random random = new Random();
    private long tick;
    /** Marks this game's own plates/labels; a new value per map-ready, so older copies are removed. */
    private NamespacedKey plateKey;
    private String plateGen = "";
    /** True while this game teleports a running Santa itself. */
    private boolean internalTp;
    /** The waiting player being let in by {@link #pollQueue()}. */
    private UUID admitting;

    // settings
    private int lives, timeLimitS, graceTicks, finishDelay, noticeTicks;
    private double range, rangeSneak, cosHalf, bump, speedBase, dozeScale;
    private boolean hideOthers, sunriseSky;
    private final Set<String> allowedCommands = new HashSet<>();

    public SantaSneakGame() {
        super("sneak");
    }

    // ================================================================================ instances / runs

    private final class Inst {
        final int index, ox, oz;
        Run run;
        final UUID[] doors = new UUID[SneakVillage.HOUSES.size()];
        final UUID[] labels = new UUID[SneakVillage.HOUSES.size()];
        final Set<Long> tickets = new HashSet<>();

        Inst(int index) {
            this.index = index;
            int[] o = SneakVillage.origin(index);
            this.ox = o[0];
            this.oz = o[1];
        }

        Location at(double x, double y, double z, float yaw, float pitch) {
            return new Location(world, ox + x, y, oz + z, yaw, pitch);
        }

        Location start() {
            double[] s = SneakVillage.START;
            return at(s[0], s[1], s[2], (float) s[3], 5f);
        }
    }

    private final class Run {
        final Inst inst;
        final UUID uid;
        final GameBar bar = new GameBar(Component.empty(), BossBar.Color.GREEN);
        final boolean[] delivered = new boolean[SneakVillage.HOUSES.size()];
        final List<Watcher> watchers = new ArrayList<>();
        int lives, maxLives, done, warned, labelHouse = -2;
        long startMs, limitMs, graceUntil, hudHold;
        boolean ended, ready, won;

        Run(Inst inst, Player p) {
            this.inst = inst;
            this.uid = p.getUniqueId();
        }
    }

    // ================================================================================ lifecycle

    @Override
    protected int mapVersion() {
        if (instances <= 0) instances = Math.max(1, Math.min(MAX_INSTANCES, cfgInt("instances", 4)));
        return MAP_VERSION * 100 + instances;
    }

    @Override
    protected Blueprint blueprint() {
        Blueprint one = SneakVillage.village();
        for (String w : SneakVillage.checkPaths(one)) log().warning("Santa's Sneak map check: " + w);
        return SneakVillage.replicate(one, instances);
    }

    @Override
    protected long worldTime() {
        return cfgLong("time", 18000L);
    }

    @Override
    public String topStat() {
        return Stats.BEST_MS;
    }

    @Override
    public Location visitLocation() {
        return world == null ? null : new Location(world, 24.5, 102, 64.5, 160f, 24f);
    }

    @Override
    public boolean hasFinished(Player p) {
        Run r = runs.get(p.getUniqueId());
        return r != null && r.ended && isPlaying(p);
    }

    @Override
    protected void onEnable() {
        plateKey = new NamespacedKey(plugin, "sneak_plate");
        instances = Math.max(1, Math.min(MAX_INSTANCES, cfgInt("instances", 4)));
        insts = new Inst[instances];
        for (int i = 0; i < instances; i++) insts[i] = new Inst(i);
        loadSettings();
        every(1, this::tick);
    }

    @Override
    protected void onReload() {
        loadSettings();
    }

    private void loadSettings() {
        lives = Math.max(1, cfgInt("lives", 3));
        timeLimitS = Math.max(30, cfgInt("time-limit", 360));
        graceTicks = Math.max(0, cfgInt("grace-ticks", 40));
        finishDelay = Math.max(20, cfgInt("finish-delay-ticks", 100));
        hideOthers = cfgBool("hide-others", true);
        sunriseSky = cfgBool("sunrise-sky", true);
        range = cfgDouble("vision.range", 8.0);
        rangeSneak = cfgDouble("vision.range-sneaking", 4.0);
        cosHalf = Math.cos(Math.toRadians(Math.max(5, Math.min(89, cfgDouble("vision.angle", 40)))));
        bump = cfgDouble("vision.bump", 1.2);
        noticeTicks = Math.max(0, cfgInt("vision.notice-ticks", 10));
        speedBase = Math.max(0.01, cfgDouble("watcher-speed", 0.1));
        dozeScale = Math.max(0, cfgDouble("doze-chance-scale", 1.0));
        allowedCommands.clear();
        List<String> cmds = cfgStringList("allowed-commands");
        for (String c : cmds.isEmpty() ? DEFAULT_COMMANDS : cmds) {
            allowedCommands.add(c.toLowerCase(Locale.ROOT).replace("/", "").trim());
        }
    }

    @Override
    protected void onMapReady(boolean freshlyBuilt) {
        plateGen = UUID.randomUUID().toString();
        for (Inst in : insts) {
            java.util.Arrays.fill(in.doors, null);
            java.util.Arrays.fill(in.labels, null);
            loadChunks(in, null).whenComplete((v, e) -> runMain(() -> spawnDisplays(in)));
        }
    }

    @Override
    protected void beforeRebuild() {
        dropQueue();
    }

    @Override
    protected void onDisable() {
        for (Inst in : insts) releaseTickets(in);
        dropQueue();
        runs.clear();
        watcherIds.clear();
    }

    @Override
    public void stop(CommandSender s) {
        dropQueue();
        super.stop(s);
    }

    @Override
    protected List<Component> statusLines(Player viewer) {
        if (!isReady()) return super.statusLines(viewer);
        int busy = 0;
        for (Inst in : insts) if (in.run != null) busy++;
        return List.of(Msg.item(key("menu-status"), "free", String.valueOf(insts.length - busy),
                "total", String.valueOf(insts.length), "queued", String.valueOf(queue.size())));
    }

    // ================================================================================ join / leave / line

    @Override
    protected boolean onJoin(Player p) {
        UUID u = p.getUniqueId();
        if (queue.contains(u) && !u.equals(admitting)) {
            // clicking again while waiting only shows the place (giving it up is /xmas leave)
            Msg.send(p, key("queued"), "position", String.valueOf(positionOf(u)));
            Sfx.click(p);
            return false;
        }
        Inst free = u.equals(admitting) || queue.isEmpty() ? freeInst() : null;
        if (free == null) {
            // wait unbound: no keep-inventory, no world binding, no hiding; joined for real when a sleigh is free
            queue.add(u);
            Msg.send(p, key("queued"), "position", String.valueOf(queue.size()));
            Sfx.join(p);
            return false;
        }
        return startRun(p, free);
    }

    @Override
    protected void onLeave(Player p, LeaveReason reason) {
        UUID u = p.getUniqueId();
        queue.remove(u);
        clickCooldown.remove(u);
        Run r = runs.remove(u);
        if (r != null) {
            r.bar.hideAll();
            endRun(r);
        }
        p.resetPlayerTime();
        if (reason != LeaveReason.DISABLE && reason != LeaveReason.REBUILD && plugin.isEnabled()) later(10, this::pollQueue);
    }

    private Inst freeInst() {
        for (Inst in : insts) if (in.run == null) return in;
        return null;
    }

    /** Lets waiting players in, in order, while sleighs are free. */
    private void pollQueue() {
        if (!isReady()) return;
        for (UUID u : new ArrayList<>(queue)) {
            if (freeInst() == null) return;
            Player q = Bukkit.getPlayer(u);
            if (q == null || plugin.games().isInGame(q)) { // gone, or playing another game now
                queue.remove(u);
                continue;
            }
            if (q.isDead() || q.isInsideVehicle() || q.isSleeping()) continue; // keeps the place, next second
            queue.remove(u);
            Msg.send(q, key("queue-ready"));
            admitting = u;
            try {
                plugin.games().join(q, id());
            } finally {
                admitting = null;
            }
        }
    }

    /** 1-based place in the line (0 if not in it). */
    private int positionOf(UUID u) {
        int pos = 1;
        for (UUID q : queue) {
            if (q.equals(u)) return pos;
            pos++;
        }
        return 0;
    }

    /**
     * Once a second: players who joined another game meanwhile leave the line (and are told), free
     * sleighs take the next in line, and everyone still waiting sees their place.
     */
    private void tickQueue() {
        for (Iterator<UUID> it = queue.iterator(); it.hasNext(); ) {
            UUID u = it.next();
            Player q = Bukkit.getPlayer(u);
            if (q == null) {
                it.remove();
            } else if (plugin.games().isInGame(q)) {
                it.remove();
                Msg.send(q, key("queue-dropped"));
            }
        }
        if (queue.isEmpty()) return;
        if (freeInst() != null) pollQueue();
        int pos = 1;
        for (UUID u : queue) {
            Player q = Bukkit.getPlayer(u);
            if (q != null && !plugin.games().isVisiting(q)) {
                Msg.actionBar(q, key("queue-bar"), "position", String.valueOf(pos));
            }
            pos++;
        }
    }

    private void dropQueue() {
        for (UUID u : queue) {
            Player q = Bukkit.getPlayer(u);
            if (q != null) Msg.send(q, key("queue-cancelled"));
        }
        queue.clear();
    }

    private boolean startRun(Player p, Inst in) {
        boolean ok;
        internalTp = true;
        try {
            ok = prepare(p, in.start());
        } finally {
            internalTp = false;
        }
        if (!ok) return false;
        if (p.getWorld() != world) {
            // the teleport was refused (another plugin, a vehicle...): BaseGame.join restores the stash
            log().warning("Santa's Sneak: could not move " + p.getName() + " to the sleigh, join refused");
            Msg.send(p, key("start-failed"));
            return false;
        }
        Run r = new Run(in, p);
        in.run = r;
        runs.put(r.uid, r);
        r.lives = lives;
        r.maxLives = lives;
        r.limitMs = timeLimitS * 1000L;
        while (r.warned < WARN_AT.length && WARN_AT[r.warned] * 1000L >= r.limitMs) r.warned++;
        r.startMs = System.currentTimeMillis();
        r.graceUntil = tick + graceTicks;
        r.hudHold = tick + 60;
        giveKit(p);
        giveLeaveItem(p);
        if (hideOthers) isolateRun(r, p);
        r.bar.show(p);
        updateBar(r);
        int total = SneakVillage.HOUSES.size();
        Msg.title(p, key("start-title"), key("start-subtitle"), 10, 70, 20, "total", String.valueOf(total));
        Msg.send(p, key("start-chat"), "lives", String.valueOf(lives), "time", Msg.time(r.limitMs),
                "total", String.valueOf(total));
        long best = stats().best(p.getUniqueId(), id());
        if (best >= 0) Msg.send(p, key("your-best"), "best", Msg.timeExact(best));
        Sfx.join(p);
        Sfx.jingle(p);
        stats().addPlay(p, id());
        loadChunks(in, r).whenComplete((v, e) -> runMain(() -> {
            if (e != null) log().warning("Santa's Sneak chunk load: " + e);
            if (in.run != r || r.ended) return;
            resetHouses(in);
            spawnWatchers(r);
            r.labelHouse = -2;
            r.ready = true;
        }));
        return true;
    }

    /** Hides the Santas of the other runs from this one and the other way round (only players with a run). */
    private void isolateRun(Run r, Player p) {
        for (Run o : runs.values()) {
            if (o == r) continue;
            Player q = Bukkit.getPlayer(o.uid);
            if (q == null || q.equals(p)) continue;
            q.hidePlayer(plugin, p);
            p.hidePlayer(plugin, q);
        }
    }

    private static ItemStack modelled(ItemStack it, String model) {
        ItemMeta m = it.getItemMeta();
        if (m != null) {
            m.setItemModel(NamespacedKey.minecraft(model));
            it.setItemMeta(m);
        }
        return it;
    }

    private void giveKit(Player p) {
        List<String> fams = families();
        int total = SneakVillage.HOUSES.size();
        for (int i = 0; i < total; i++) {
            ItemStack it = Items.named(Material.PAPER,
                    Msg.item(key("items.present-name"), "family", fams.get(i), "num", String.valueOf(i + 1)),
                    Msg.lore(key("items.present-lore"), "family", fams.get(i), "num", String.valueOf(i + 1),
                            "total", String.valueOf(total)));
            p.getInventory().setItem(i, Items.tag(modelled(it, PRESENT_MODELS[i % PRESENT_MODELS.length]), TAG_PRESENT + i));
        }
        ItemStack map = Items.named(Material.PAPER, Msg.item(key("items.map-name")), Msg.lore(key("items.map-lore")));
        p.getInventory().setItem(7, Items.tag(modelled(map, "map"), TAG_MAP));
        p.getInventory().setHeldItemSlot(7);
    }

    /** Ends a run: watchers gone, houses back to undelivered, chunk tickets released, slot freed. */
    private void endRun(Run r) {
        r.ended = true;
        for (Watcher w : r.watchers) {
            if (w.entity != null) {
                watcherIds.remove(w.entity.getUniqueId());
                despawn(w.entity);
            }
        }
        r.watchers.clear();
        try {
            resetHouses(r.inst);
        } catch (Throwable t) {
            log().warning("Santa's Sneak reset of instance " + r.inst.index + " failed: " + t);
        }
        releaseTickets(r.inst);
        if (r.inst.run == r) r.inst.run = null;
    }

    /** Teleports a running Santa (allowed past this game's own same-world teleport block). */
    private void tp(Player p, Location l) {
        internalTp = true;
        try {
            p.teleport(l);
        } finally {
            internalTp = false;
        }
    }

    // ================================================================================ chunks + entities

    /** Loads the instance's village chunks async; with a run, each gets a plugin ticket while that run lasts. */
    private CompletableFuture<Void> loadChunks(Inst in, Run forRun) {
        List<CompletableFuture<Chunk>> fs = new ArrayList<>();
        int x0 = (in.ox - 20) >> 4, x1 = (in.ox + 20) >> 4, z0 = (in.oz - 52) >> 4, z1 = (in.oz + 25) >> 4;
        for (int cx = x0; cx <= x1; cx++)
            for (int cz = z0; cz <= z1; cz++) {
                int fx = cx, fz = cz;
                fs.add(world.getChunkAtAsync(cx, cz).thenApply(ch -> {
                    if (forRun != null) runMain(() -> {
                        if (in.run == forRun && !forRun.ended && world.addPluginChunkTicket(fx, fz, plugin)) in.tickets.add(((long) fx << 32) ^ (fz & 0xFFFFFFFFL));
                    });
                    return ch;
                }));
            }
        return CompletableFuture.allOf(fs.toArray(new CompletableFuture[0]));
    }

    private void releaseTickets(Inst in) {
        if (world == null) return;
        for (long k : in.tickets) world.removePluginChunkTicket((int) (k >> 32), (int) k, plugin);
        in.tickets.clear();
    }

    private boolean isOldPlate(Entity e) {
        if (!(e instanceof TextDisplay)) return false;
        String g = e.getPersistentDataContainer().get(plateKey, PersistentDataType.STRING);
        return g != null && !g.equals(plateGen);
    }

    /** Plates/labels of an earlier map-ready (a /xmas rebuild leaves the ones in unloaded chunks) go when they load. */
    @EventHandler
    public void onPlatesLoad(EntitiesLoadEvent e) {
        if (world == null || plateKey == null || !e.getWorld().equals(world)) return;
        for (Entity ent : e.getEntities()) if (isOldPlate(ent)) ent.remove();
    }

    private TextDisplay plate(Location l, Component text, Display.Billboard billboard, int lineWidth, float scale, float viewRange) {
        for (TextDisplay old : world.getNearbyEntitiesByType(TextDisplay.class, l, 1.0)) if (isOldPlate(old)) old.remove();
        return spawn(l, TextDisplay.class, t -> {
            t.getPersistentDataContainer().set(plateKey, PersistentDataType.STRING, plateGen);
            t.text(text);
            t.setBillboard(billboard);
            t.setAlignment(TextDisplay.TextAlignment.CENTER);
            t.setBackgroundColor(Color.fromARGB(150, 20, 16, 28));
            t.setShadowed(true);
            t.setLineWidth(lineWidth);
            t.setViewRange(viewRange);
            if (billboard == Display.Billboard.FIXED) t.setRotation(l.getYaw(), 0f);
            if (scale != 1f) t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                    new Vector3f(scale, scale, scale), new AxisAngle4f()));
        });
    }

    private void spawnDisplays(Inst in) {
        if (world == null || !isReady()) return;
        List<String> fams = families();
        for (SneakHouse h : SneakVillage.HOUSES) {
            String num = String.valueOf(h.index + 1), fam = fams.get(h.index);
            double[] d = h.doorDisplay();
            in.doors[h.index] = plate(in.at(d[0], d[1], d[2], (float) d[3], 0f),
                    Msg.component(key("door"), "family", fam, "num", num), Display.Billboard.FIXED, 200, 1.35f, 1f).getUniqueId();
            // over the chimney, so the house can be told from the roofs and bridges (colour = hotbar present)
            double[] c = h.chimneyTop();
            in.labels[h.index] = plate(in.at(c[0], c[1] + 2.0, c[2], 0f, 0f),
                    Msg.component(key("chimney-label"), "family", fam, "num", num), Display.Billboard.VERTICAL, 200, 1.8f, 0.75f).getUniqueId();
        }
        int top = SneakVillage.G + SneakVillage.PLATEAU;
        plate(in.at(-2.5, top + 2.6, -41.0, 0f, 0f), Msg.component(key("sign")), Display.Billboard.VERTICAL, 220, 1f, 1f);
        Component bridge = Msg.component(key("bridge-sign"));
        for (double bx : new double[]{-10.5, 11.5}) {
            plate(in.at(bx, top + 2.9, -40.5, 0f, 0f), bridge, Display.Billboard.VERTICAL, 200, 1.2f, 1f);
        }
        if (in.run != null) for (int i = 0; i < in.doors.length; i++) setDoorText(in, i, in.run.delivered[i]);
    }

    private void setDoorText(Inst in, int house, boolean delivered) {
        String fam = families().get(house), num = String.valueOf(house + 1);
        UUID u = in.doors[house];
        if (u != null && Bukkit.getEntity(u) instanceof TextDisplay td) {
            td.text(Msg.component(key(delivered ? "door-done" : "door"), "family", fam, "num", num));
        }
        u = in.labels[house];
        if (u != null && Bukkit.getEntity(u) instanceof TextDisplay td) {
            td.text(Msg.component(key(delivered ? "chimney-label-done" : "chimney-label"), "family", fam, "num", num));
        }
    }

    private void spawnWatchers(Run r) {
        Inst in = r.inst;
        int n = 0;
        for (SneakHouse h : SneakVillage.HOUSES)
            for (SneakHouse.WatcherSpec s : h.watchers) {
                double[][] path = h.path(s);
                for (double[] q : path) {
                    q[0] += in.ox;
                    q[1] += in.oz;
                }
                String raw = Msg.raw(key("watchers." + s.nameKey()));
                Component name = Msg.component(key("watcher-name"), "name", raw);
                Component dozing = Msg.component(key("dozing-name"), "name", raw);
                Component noticing = Msg.component(key("watcher-noticing"), "name", raw);
                Watcher w = new Watcher(h.index, s, path, SneakHouse.FLOOR + 1, speedBase, dozeScale,
                        random.nextLong(), name, dozing, noticing);
                Villager v = spawn(w.location(world), Villager.class, e -> {
                    e.setAI(false);
                    e.setSilent(true);
                    e.setInvulnerable(true);
                    e.setCollidable(false);
                    e.setGravity(false);
                    e.setPersistent(false);
                    e.setRemoveWhenFarAway(false);
                    e.setVillagerType(Villager.Type.SNOW);
                    e.setProfession(Villager.Profession.NONE);
                    if (s.kid()) {
                        e.setBaby();
                        e.setAgeLock(true);
                    } else {
                        e.setAdult();
                    }
                    e.customName(name);
                    e.setCustomNameVisible(true);
                });
                w.entity = v;
                watcherIds.add(v.getUniqueId());
                r.watchers.add(w);
                n++;
            }
        if (n == 0) log().warning("Santa's Sneak: no watchers spawned");
    }

    // ================================================================================ houses state

    private void setBlock(Inst in, int x, int y, int z, BlockData d) {
        world.getBlockAt(in.ox + x, y, in.oz + z).setBlockData(d, false);
    }

    private void setDelivered(Inst in, int i, boolean on) {
        SneakHouse h = SneakVillage.HOUSES.get(i);
        BlockData off = Palette.of("gray_stained_glass");
        List<BlockData> lights = Palette.LIGHTS;
        for (int[] q : h.roofLights()) setBlock(in, q[0], q[1], q[2], on ? lights.get(q[3] % lights.size()) : off);
        for (int[] q : h.presents()) {
            setBlock(in, q[0], q[1], q[2], on ? Palette.of(BOXES[q[3] % BOXES.length]) : Palette.AIR);
            setBlock(in, q[0], q[1] + 1, q[2], on && q[4] >= 0 ? Palette.of(BOWS[q[4] % BOWS.length]) : Palette.AIR);
        }
        setDoorText(in, i, on);
    }

    private void resetHouses(Inst in) {
        if (world == null) return;
        for (int i = 0; i < SneakVillage.HOUSES.size(); i++) setDelivered(in, i, false);
    }

    // ================================================================================ tick

    private void tick() {
        tick++;
        if (!runs.isEmpty()) {
            for (Run r : new ArrayList<>(runs.values())) {
                Player p = Bukkit.getPlayer(r.uid);
                if (p == null) continue;
                try {
                    tickRun(r, p);
                } catch (Throwable t) {
                    log().severe("Santa's Sneak tick failed for " + p.getName() + ": " + t);
                    t.printStackTrace();
                }
            }
        }
        if (tick % 20 == 0 && !queue.isEmpty()) tickQueue();
    }

    private void tickRun(Run r, Player p) {
        if (r.ready) for (Watcher w : r.watchers) w.tick(world, tick);
        if (r.ended) return;
        if (p.getWorld() != world) { // never left in a run outside the village (the core normally does this)
            plugin.games().leave(p, LeaveReason.WORLD_CHANGE);
            return;
        }
        long left = timeLeft(r);
        if (left <= 0) {
            lose(r, p, "time");
            return;
        }
        for (int i = r.warned; i < WARN_AT.length; i++) {
            if (left <= WARN_AT[i] * 1000L) {
                r.warned = i + 1;
                Msg.send(p, key("time-warning"), "time", Msg.time(WARN_AT[i] * 1000L));
                Sfx.countdown(p, 3);
            }
        }
        // no flying or speed changes (commands are blocked; this catches anything else)
        org.bukkit.GameMode gm = p.getGameMode();
        if (gm != org.bukkit.GameMode.CREATIVE && gm != org.bukkit.GameMode.SPECTATOR) {
            if (p.getAllowFlight() || p.isFlying()) {
                p.setFlying(false);
                p.setAllowFlight(false);
            }
            if (p.getWalkSpeed() != 0.2f) p.setWalkSpeed(0.2f);
        }
        Location l = p.getLocation();
        double lx = l.getX() - r.inst.ox, lz = l.getZ() - r.inst.oz;
        if (lx < -SneakVillage.IX - 1.5 || lx > SneakVillage.IX + 1.5 || lz < SneakVillage.IZ0 - 1.5
                || lz > SneakVillage.IZ1 + 1.5 || l.getY() < SneakVillage.G - 6) {
            tp(p, r.inst.start());
            p.setFallDistance(0f);
            Msg.send(p, key("out-of-bounds"));
            Sfx.error(p);
            return;
        }
        int house = houseAt(lx, l.getY(), lz);
        // vision: only the watchers of an undelivered house Santa is in; seeing fills a short notice meter
        boolean canSee = r.ready && house >= 0 && !r.delivered[house] && tick >= r.graceUntil;
        for (Watcher w : r.watchers) {
            int v = canSee && w.house == house ? w.look(p, range, rangeSneak, cosHalf, bump, rangeSneak) : Watcher.NONE;
            if (v == Watcher.BUMP) {
                spotted(r, p, w);
                return;
            }
            if (v != Watcher.NONE) {
                boolean first = w.alert <= 0;
                w.alert += noticeTicks <= 0 ? 1.0 : (v == Watcher.NEAR ? 2.0 : 1.0) / noticeTicks;
                if (w.alert >= 1.0) {
                    spotted(r, p, w);
                    return; // moved to the roof (or lost): nothing else this tick
                }
                if (first) noticed(r, p, w);
            } else if (w.alert > 0) {
                w.alert = Math.max(0, w.alert - 0.05);
            }
            w.refreshName();
        }
        if (r.ended || r.inst.run != r) return;
        if (house >= 0 && !r.delivered[house] && tick >= r.graceUntil) {
            int[] sp = SneakVillage.HOUSES.get(house).spot();
            if ((int) Math.floor(lx) == sp[0] && (int) Math.floor(lz) == sp[2] && l.getY() >= sp[1] + 0.9
                    && l.getY() < sp[1] + 1.6) {
                deliver(r, p, house);
                if (r.ended) return;
            }
        }
        if (tick % 10 == 0) {
            if (tick >= r.hudHold) hud(r, p, house, left);
            particles(r, p);
            nameTags(r, house, lx, l.getY(), lz);
        }
        if (tick % 10 == 5) updateBar(r);
        if (sunriseSky && tick % 20 == 0) sky(r, p);
    }

    private long timeLeft(Run r) {
        return r.limitMs - (System.currentTimeMillis() - r.startMs);
    }

    /** The house whose outer footprint holds this village-local point, or -1. */
    private int houseAt(double lx, double y, double lz) {
        if (y < SneakHouse.FLOOR - 1 || y > SneakHouse.CHIMNEY + 2) return -1;
        int bx = (int) Math.floor(lx), bz = (int) Math.floor(lz);
        for (SneakHouse h : SneakVillage.HOUSES) {
            int[] b = h.bounds();
            if (bx >= b[0] && bx <= b[1] && bz >= b[2] && bz <= b[3]) return h.index;
        }
        return -1;
    }

    /** Name tags show through walls: only the house Santa is in (or whose chimney he is near) shows them. */
    private void nameTags(Run r, int house, double lx, double y, double lz) {
        int show = house;
        if (show < 0 && y > SneakHouse.TOP - 2) {
            double bestD = 10;
            for (SneakHouse h : SneakVillage.HOUSES) {
                double[] c = h.chimneyTop();
                double d = Math.hypot(c[0] - lx, c[2] - lz);
                if (d < bestD) {
                    bestD = d;
                    show = h.index;
                }
            }
        }
        if (show == r.labelHouse) return;
        r.labelHouse = show;
        for (Watcher w : r.watchers) {
            if (w.entity != null && w.entity.isValid()) w.entity.setCustomNameVisible(w.house == show);
        }
    }

    /** The player's own sky brightens towards sunrise as the time runs out. */
    private void sky(Run r, Player p) {
        long start = worldTime() % 24000L;
        if (start < 13000 || start >= 22000) return; // only for a night village
        double frac = Math.max(0, Math.min(1, (System.currentTimeMillis() - r.startMs) / (double) r.limitMs));
        p.setPlayerTime(start + (long) ((23000 - start) * frac), false);
    }

    private void hud(Run r, Player p, int house, long left) {
        String hearts = hearts(r);
        String time = Msg.time(left);
        if (house >= 0) {
            String fam = families().get(house);
            if (r.delivered[house]) {
                Msg.actionBar(p, key("hud-house-done"), "lives", hearts, "family", fam, "time", time);
            } else {
                int n = 0;
                for (Watcher w : r.watchers) if (w.house == house && w.awake()) n++;
                Msg.actionBar(p, key("hud-house"), "lives", hearts, "family", fam, "watchers", String.valueOf(n), "time", time);
            }
        } else {
            Msg.actionBar(p, key("hud"), "lives", hearts, "left", String.valueOf(SneakVillage.HOUSES.size() - r.done), "time", time);
        }
    }

    private String hearts(Run r) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < r.maxLives; i++) sb.append(Msg.raw(key(i < r.lives ? "heart-full" : "heart-lost")));
        return sb.toString();
    }

    private void updateBar(Run r) {
        long left = r.ended ? 0 : Math.max(0, timeLeft(r));
        float prog = Math.max(0f, Math.min(1f, (float) left / Math.max(1f, r.limitMs)));
        if (r.ended) {
            r.bar.set(Msg.component(key(r.won ? "bar-won" : "bar-over")), r.done / (float) SneakVillage.HOUSES.size());
            r.bar.colour(BossBar.Color.YELLOW);
            return;
        }
        r.bar.set(Msg.component(key("bar"), "done", String.valueOf(r.done), "total",
                String.valueOf(SneakVillage.HOUSES.size()), "time", Msg.time(left)), prog);
        r.bar.colour(prog > 0.5f ? BossBar.Color.GREEN : prog > 0.2f ? BossBar.Color.YELLOW : BossBar.Color.RED);
    }

    private void particles(Run r, Player p) {
        Inst in = r.inst;
        for (SneakHouse h : SneakVillage.HOUSES) {
            if (r.delivered[h.index]) continue;
            double[] c = h.chimneyTop();
            p.spawnParticle(Particle.END_ROD, in.ox + c[0], c[1] + 0.4, in.oz + c[2], 2, 0.15, 0.35, 0.15, 0.01);
            int[] s = h.spot();
            p.spawnParticle(Particle.END_ROD, in.ox + s[0] + 0.5, s[1] + 1.3, in.oz + s[2] + 0.5, 2, 0.2, 0.2, 0.2, 0.01);
        }
    }

    // ================================================================================ moments

    /** A watcher just started to notice Santa: "?" over its head (refreshName), a "Hm?" and its line. */
    private void noticed(Run r, Player p, Watcher w) {
        Sfx.play(p, Sound.ENTITY_VILLAGER_AMBIENT, 0.8f, w.spec.kid() ? 1.6f : 1.0f);
        Msg.actionBar(p, key("hud-noticed"), "watcher", Msg.raw(key("watchers." + w.spec.nameKey())));
        r.hudHold = tick + 20;
    }

    private void spotted(Run r, Player p, Watcher w) {
        r.lives--;
        r.graceUntil = tick + graceTicks;
        r.hudHold = tick + 60;
        for (Watcher o : r.watchers) {
            o.alert = 0;
            o.refreshName();
        }
        String who = Msg.raw(key("watchers." + w.spec.nameKey()));
        List<String> lines = Msg.rawLines(key(w.spec.kid() ? "lines.kid" : "lines.parent"));
        String line = lines.isEmpty() ? "" : lines.get(random.nextInt(lines.size()));
        Msg.title(p, key("spotted-title"), key("spotted-subtitle"), 2, 35, 10, "watcher", who,
                "lives", String.valueOf(r.lives));
        Msg.actionBar(p, key("spotted-line"), "watcher", who, "line", line);
        Sfx.spotted(p);
        if (r.lives <= 0) {
            lose(r, p, "caught");
            return;
        }
        double[] rs = SneakVillage.HOUSES.get(w.house).roofSpot();
        tp(p, r.inst.at(rs[0], rs[1], rs[2], (float) rs[3], 25f));
        p.setVelocity(new Vector(0, 0, 0));
        p.setFallDistance(0f);
        Msg.send(p, key("spotted-chat"), "watcher", who, "lives", String.valueOf(r.lives));
    }

    private void deliver(Run r, Player p, int i) {
        r.delivered[i] = true;
        r.done++;
        setDelivered(r.inst, i, true);
        for (Watcher w : r.watchers) if (w.house == i) w.sleepForGood();
        removePresent(p, i);
        String fam = families().get(i);
        int left = SneakVillage.HOUSES.size() - r.done;
        double[] c = SneakVillage.HOUSES.get(i).chimneyTop();
        Fx.firework(r.inst.at(c[0], c[1] + 1, c[2], 0, 0), FireworkEffect.builder().with(FireworkEffect.Type.BURST)
                .withColor(Fx.COLOURS.get(i % Fx.COLOURS.size())).withFade(Color.WHITE).build(), 0);
        // the action bar shows the house's check line at once (also on the last house, where the run ends
        // before the next HUD tick and the old "1 awake" line would otherwise linger)
        r.hudHold = tick;
        hud(r, p, i, timeLeft(r));
        if (left == 0) {
            win(r, p); // the win lines say it all (no "0 houses left")
            return;
        }
        Msg.send(p, key("delivered-chat"), "family", fam, "left", String.valueOf(left));
        Msg.title(p, key("delivered-title"), key("delivered-subtitle"), 4, 40, 12, "family", fam, "left", String.valueOf(left));
        Sfx.success(p);
        updateBar(r);
    }

    private void removePresent(Player p, int i) {
        ItemStack[] inv = p.getInventory().getContents();
        for (int s = 0; s < inv.length; s++) {
            if ((TAG_PRESENT + i).equals(Items.tagOf(inv[s]))) p.getInventory().setItem(s, null);
        }
    }

    private void win(Run r, Player p) {
        r.ended = true;
        long ms = System.currentTimeMillis() - r.startMs;
        boolean pb = recordBest(p, ms);
        stats().addWin(p, id());
        Msg.title(p, key("win-title"), key("win-subtitle"), 5, 80, 20, "time", Msg.timeExact(ms));
        Msg.send(p, key("win-chat"), "time", Msg.timeExact(ms));
        if (pb) Msg.send(p, key("new-best"), "time", Msg.timeExact(ms));
        else Msg.send(p, key("your-best"), "best", Msg.timeExact(stats().best(p.getUniqueId(), id())));
        Sfx.win(p);
        Rewards.give(id(), Rewards.COMPLETE, p);
        logEnd(r, p, "won in " + Msg.timeExact(ms) + (pb ? ", new best" : ""));
        r.won = true;
        updateBar(r);
        // back up to the sleigh to watch the fireworks over the village (not in the living room)
        later(25, () -> {
            Player q = Bukkit.getPlayer(r.uid);
            if (q == null || runs.get(r.uid) != r) return;
            tp(q, r.inst.at(0.5, SneakVillage.G + SneakVillage.PLATEAU + 1, -46.5, 0f, 8f));
            q.setFallDistance(0f);
            double[] c = SneakVillage.CENTRE;
            Fx.celebrate(r.inst.at(c[0], c[1] + 16, c[2] - 6, 0, 0), 18, 14);
            Fx.celebrate(r.inst.at(0.5, SneakVillage.G + 18, SneakVillage.SQ_Z + 0.5, 0, 0), 8, 6);
        });
        finishLater(r);
    }

    private void lose(Run r, Player p, String cause) {
        r.ended = true;
        String total = String.valueOf(SneakVillage.HOUSES.size());
        Msg.title(p, key("lose-" + cause + "-title"), key("lose-" + cause + "-subtitle"), 5, 70, 20,
                "done", String.valueOf(r.done), "total", total);
        Msg.send(p, key("lose-chat"), "done", String.valueOf(r.done), "total", total);
        Sfx.eliminated(p);
        logEnd(r, p, "lost (" + cause + ")");
        updateBar(r);
        finishLater(r);
    }

    private void logEnd(Run r, Player p, String how) {
        log().info("Santa's Sneak: " + p.getName() + " " + how + " (" + r.done + "/" + SneakVillage.HOUSES.size()
                + " delivered, " + r.lives + " lives, " + Msg.time(System.currentTimeMillis() - r.startMs)
                + ", village " + (r.inst.index + 1) + ")");
    }

    private void finishLater(Run r) {
        later(finishDelay, () -> {
            Player p = Bukkit.getPlayer(r.uid);
            if (p != null && runs.get(r.uid) == r) plugin.games().leave(p, LeaveReason.FINISHED);
        });
    }

    // ================================================================================ items + events

    private List<String> families() {
        List<String> l = new ArrayList<>(Msg.rawLines(key("families")));
        while (l.size() < SneakVillage.HOUSES.size()) l.add("House " + (l.size() + 1));
        return l;
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onUse(PlayerInteractEvent e) {
        if (e.getAction() == Action.PHYSICAL) return;
        Player p = e.getPlayer();
        Run r = runs.get(p.getUniqueId());
        if (r == null) return;
        String tag = Items.tagOf(e.getItem());
        if (tag == null || !tag.startsWith("sneak:")) return;
        e.setCancelled(true);
        e.setUseItemInHand(Event.Result.DENY);
        e.setUseInteractedBlock(Event.Result.DENY);
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Long last = clickCooldown.get(p.getUniqueId());
        if (last != null && tick - last < 10) return;
        clickCooldown.put(p.getUniqueId(), tick);
        Sfx.click(p);
        if (tag.equals(TAG_MAP)) {
            Msg.sendRaw(p, key("map-header"), "left", String.valueOf(SneakVillage.HOUSES.size() - r.done));
            for (SneakHouse h : SneakVillage.HOUSES) mapLine(p, r, h);
        } else if (tag.startsWith(TAG_PRESENT)) {
            try {
                mapLine(p, r, SneakVillage.HOUSES.get(Integer.parseInt(tag.substring(TAG_PRESENT.length()))));
            } catch (RuntimeException ignored) {
                // a stale or edited item: nothing to show
            }
        }
    }

    private void mapLine(Player p, Run r, SneakHouse h) {
        String fam = families().get(h.index), num = String.valueOf(h.index + 1);
        if (r.delivered[h.index]) {
            Msg.sendRaw(p, key("map-done"), "num", num, "family", fam);
            return;
        }
        double[] c = h.chimneyTop();
        double dx = r.inst.ox + c[0] - p.getLocation().getX(), dz = r.inst.oz + c[2] - p.getLocation().getZ();
        int dist = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
        // 0 = north (-z), clockwise
        double ang = Math.toDegrees(Math.atan2(dx, -dz));
        int idx = (int) Math.floorMod(Math.round(ang / 45.0), 8L);
        List<String> dirs = Msg.rawLines(key("directions"));
        String dir = dirs.size() == 8 ? dirs.get(idx) : "";
        int n = 0;
        for (Watcher w : r.watchers) if (w.house == h.index) n++;
        Msg.sendRaw(p, key("map-todo"), "num", num, "family", fam, "dist", String.valueOf(dist), "dir", dir,
                "watchers", String.valueOf(n));
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onTouchWatcher(PlayerInteractEntityEvent e) {
        if (watcherIds.contains(e.getRightClicked().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onTouchWatcherAt(PlayerInteractAtEntityEvent e) {
        if (watcherIds.contains(e.getRightClicked().getUniqueId())) e.setCancelled(true);
    }

    // ---- keeping a run honest

    /** No other inventories during a run (ender chest, vaults, shops...): nothing can go in or out. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent e) {
        if (!(e.getPlayer() instanceof Player p) || !runs.containsKey(p.getUniqueId())) return;
        InventoryType t = e.getInventory().getType();
        if (t == InventoryType.CRAFTING || t == InventoryType.PLAYER) return;
        if (e.getInventory().getHolder(false) instanceof Menu.Holder) return; // the /xmas menu is harmless
        e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onClickOut(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || !runs.containsKey(p.getUniqueId())) return;
        InventoryType top = e.getView().getTopInventory().getType();
        if (top == InventoryType.CRAFTING || top == InventoryType.PLAYER) return;
        String a = Items.tagOf(e.getCurrentItem()), b = Items.tagOf(e.getCursor());
        if ((a != null && a.startsWith("sneak:")) || (b != null && b.startsWith("sneak:"))) e.setCancelled(true);
    }

    /** Only chat and /xmas (config sneak.allowed-commands) during a run; admins are not limited. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        UUID u = p.getUniqueId();
        String msg = e.getMessage();
        if (queue.contains(u) && !runs.containsKey(u) && LEAVE_CMD.matcher(msg).matches()) {
            // waiting players are not in the game: "/xmas leave" gives up their place in line
            queue.remove(u);
            Msg.send(p, key("queue-left"));
            // in another game (or on a visit) as well: let the command leave that too
            if (plugin.games().isInGame(p) || plugin.games().isVisiting(p)) return;
            e.setCancelled(true);
            Sfx.click(p);
            return;
        }
        if (!runs.containsKey(u) || p.hasPermission("xmas.admin")) return;
        String label = msg.length() > 1 ? msg.substring(1).trim() : "";
        int sp = label.indexOf(' ');
        if (sp >= 0) label = label.substring(0, sp);
        int colon = label.indexOf(':');
        if (colon >= 0) label = label.substring(colon + 1);
        label = label.toLowerCase(Locale.ROOT);
        if (allowedCommands.contains(label)) return;
        e.setCancelled(true);
        Msg.send(p, key("command-blocked"));
        Sfx.error(p);
    }

    /** No shortcuts inside the village (/home, /tpa, /back...): only this game moves a running Santa. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (internalTp || e.getTo() == null) return;
        Player p = e.getPlayer();
        if (!runs.containsKey(p.getUniqueId()) || p.hasPermission("xmas.admin")) return;
        if (e.getFrom().getWorld() != world || e.getTo().getWorld() != world) return; // leaving = WORLD_CHANGE leave
        e.setCancelled(true);
        Msg.send(p, key("teleport-blocked"));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuitWaiting(PlayerQuitEvent e) {
        queue.remove(e.getPlayer().getUniqueId());
    }
}
