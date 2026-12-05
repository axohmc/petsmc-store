package net.petsmc.xmas.games.dropper;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.petsmc.xmas.build.Blueprint;
import net.petsmc.xmas.core.BaseGame;
import net.petsmc.xmas.core.Fx;
import net.petsmc.xmas.core.GameBar;
import net.petsmc.xmas.core.Items;
import net.petsmc.xmas.core.LeaveReason;
import net.petsmc.xmas.core.MenuRowInfo;
import net.petsmc.xmas.core.Msg;
import net.petsmc.xmas.core.Rewards;
import net.petsmc.xmas.core.Sfx;
import net.petsmc.xmas.core.SidebarInfo;
import net.petsmc.xmas.core.Stats;
import net.petsmc.xmas.core.TipHook;
import net.petsmc.xmas.games.dropper.DropperLevels.Level;
import net.petsmc.xmas.games.dropper.DropperLevels.Stage;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Chimney Drop: single-player multi-stage dropper across 10 original Christmas maps (4 easy, 4 medium,
 * 2 hard; 31 stages total).
 * <ul>
 *   <li>Each ranked run picks 5 of the 10 maps at random (2 easy, 2 medium, 1 hard) in order, playing
 *       all stages of each map with per-stage checkpoints.</li>
 *   <li>Splatting sends the player back to the current stage's board (not the map start), clearing
 *       velocity and fall distance and counting the fail.</li>
 *   <li>Per-map best times ({@code best-ms.<mapKey>}) and 5-map run best times ({@code best-ms-v5}) are
 *       tracked independently from legacy {@code best-ms}.</li>
 *   <li>Night-sky stages (Northern Lights Abyss) set per-player midnight time and always reset it on
 *       stage exit, leave, finish or rejoin.</li>
 *   <li>Admins ({@code xmas.admin}) can jump directly to any stage via {@code /xmas dropper goto <map> <stage>}
 *       (marks the run unranked).</li>
 * </ul>
 */
public final class ChimneyDropGame extends BaseGame {

    /** Bump whenever the map code changes: the map rebuilds on next boot. */
    static final int MAP_VERSION = 9;
    /** Versioned run-time leaderboard field (leaves legacy pre-v5 best-ms untouched). */
    static final String BEST_MS_V5 = "best-ms-v5";
    /** Number of maps played per standard run (2 easy, 2 medium, 1 hard). */
    static final int RUN_MAPS = 5;

    private static final String TAG_CHECKPOINT = "dropper-cp";
    private static final String TAG_RESTART = "dropper-restart";

    private enum Phase { LEDGE, FALLING, LANDED, FINISHED }

    /** One player's active run. */
    private static final class Run {
        List<Level> sequence;
        int mapPos;
        int stagePos;
        int fails;
        boolean unranked;
        long startMs = -1;
        long endMs = -1;
        long mapStartMs = -1;
        long stageDropMs = -1;
        Phase phase = Phase.LEDGE;
        int phaseTick;
        int cooldown;
        BukkitTask pending;
        GameBar bar;

        Level currentLevel() {
            return sequence.get(Math.max(0, Math.min(sequence.size() - 1, mapPos)));
        }

        Stage currentStage() {
            return currentLevel().stage(stagePos);
        }

        int totalStages() {
            int sum = 0;
            for (Level lv : sequence) sum += lv.stageCount();
            return sum;
        }

        int completedStages() {
            int sum = stagePos;
            for (int i = 0; i < mapPos && i < sequence.size(); i++) sum += sequence.get(i).stageCount();
            return sum;
        }
    }

    private static final PotionEffectType[] BANNED_EFFECTS = {PotionEffectType.SLOW_FALLING,
            PotionEffectType.LEVITATION, PotionEffectType.JUMP_BOOST, PotionEffectType.SPEED,
            PotionEffectType.DOLPHINS_GRACE};

    private final Map<UUID, Run> runs = new HashMap<>();
    /** Floating stage signs: entity UUID -> Stage. */
    private final Map<UUID, Stage> signs = new HashMap<>();
    private final Random random = new Random();
    private int ticks;
    private int tickErrors;

    public ChimneyDropGame() {
        super("dropper");
    }

    // =====================================================================================
    // Map
    // =====================================================================================

    @Override
    protected int mapVersion() {
        return MAP_VERSION;
    }

    /**
     * Runs async: builds all 10 maps + composed valley/mountains, checks every stage's fairness,
     * writes dropper-fairness.txt, logs per-map block counts, and throws if ANY stage fails
     * (safe because BaseGame computes blueprint() before clearing the existing map).
     */
    @Override
    protected Blueprint blueprint() {
        List<DropperFairness.Result> results = new ArrayList<>();
        Map<String, Integer> counts = new LinkedHashMap<>();
        Blueprint bp = DropperMap.build(results, counts);

        StringBuilder report = new StringBuilder("Chimney Drop fairness report (map v" + MAP_VERSION
                + ", " + DropperLevels.count() + " maps, " + results.size() + " stages)\n\n");
        int failed = 0;
        for (DropperFairness.Result r : results) {
            if (r.pass()) log().info("Chimney Drop fairness " + r.summary());
            else {
                log().severe("Chimney Drop fairness " + r.summary());
                failed++;
            }
            report.append(r.detail()).append('\n');
        }
        StringBuilder countLine = new StringBuilder("Chimney Drop blocks (" + bp.count() + " total):");
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            countLine.append(' ').append(e.getKey()).append('=').append(e.getValue());
        }
        log().info(countLine.toString());
        report.append(countLine).append('\n');

        try {
            File f = new File(plugin.getDataFolder(), "dropper-fairness.txt");
            Files.writeString(f.toPath(), report.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            log().warning("Could not write dropper-fairness.txt: " + e);
        }

        if (failed > 0) {
            throw new IllegalStateException("Chimney Drop fairness check FAILED on " + failed + " stage(s); see dropper-fairness.txt");
        }
        log().info("Chimney Drop fairness: ALL " + results.size() + " stages PASS (" + bp.count() + " blocks)");
        return bp;
    }

    @Override
    public Location visitLocation() {
        return DropperLevels.visitLocation(world);
    }

    @Override
    public String topStat() {
        return BEST_MS_V5;
    }

    @Override
    public List<String> extraTopFields() {
        List<String> out = new ArrayList<>();
        for (Level lv : DropperLevels.LEVELS) out.add(mapBestField(lv));
        return out;
    }

    @Override
    public String topFieldName(String field) {
        if (BEST_MS_V5.equals(field)) return Msg.has("top.fields.best-ms") ? Msg.raw("top.fields.best-ms") : "Best Times";
        if (Stats.BEST_MS.equals(field)) return "Legacy Best Times";
        if (field != null && field.startsWith(Stats.BEST_MS + ".")) {
            String key = field.substring((Stats.BEST_MS + ".").length());
            Level lv = DropperLevels.byKey(key);
            if (lv != null) return levelName(lv) + " Best";
        }
        return null;
    }

    static String mapBestField(Level lv) {
        return Stats.BEST_MS + "." + lv.key;
    }

    @Override
    public boolean hasFinished(Player p) {
        Run r = runs.get(p.getUniqueId());
        return r != null && r.phase == Phase.FINISHED && isPlaying(p);
    }

    @Override
    protected Material iconMaterial() {
        Material m = Material.matchMaterial(cfgString("icon", "WATER_BUCKET"));
        return m == null ? Material.WATER_BUCKET : m;
    }

    @Override
    protected void onEnable() {
        every(1, this::tick);
    }

    @Override
    protected void onMapReady(boolean freshlyBuilt) {
        signs.clear();
        for (Level lv : DropperLevels.LEVELS) {
            for (Stage st : lv.stages) {
                Component text = signText(lv, st);
                TextDisplay sign = spawn(st.signAt(world), TextDisplay.class, td -> {
                    td.text(text);
                    td.setBillboard(Display.Billboard.VERTICAL);
                    td.setShadowed(true);
                    td.setAlignment(TextDisplay.TextAlignment.CENTER);
                    td.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                    td.setLineWidth(250);
                    td.setViewRange(1.5f);
                });
                signs.put(sign.getUniqueId(), st);
            }
        }
    }

    @Override
    protected void onReload() {
        for (Map.Entry<UUID, Stage> s : signs.entrySet()) {
            if (Bukkit.getEntity(s.getKey()) instanceof TextDisplay td) {
                Stage st = s.getValue();
                td.text(signText(DropperLevels.get(st.levelIndex), st));
            }
        }
    }

    @EventHandler
    public void onSignsLoad(EntitiesLoadEvent e) {
        if (world == null || signs.isEmpty() || !e.getWorld().equals(world)) return;
        for (Entity ent : e.getEntities()) {
            Stage st = signs.get(ent.getUniqueId());
            if (st != null && ent instanceof TextDisplay td) {
                td.text(signText(DropperLevels.get(st.levelIndex), st));
            }
        }
    }

    @EventHandler
    public void onPlayerJoinResetSky(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Run r = runs.get(p.getUniqueId());
        if (r == null || !r.currentStage().nightSky) p.resetPlayerTime();
    }

    private static Component signText(Level lv, Stage st) {
        return Msg.component("dropper.sign",
                "level", String.valueOf(lv.index + 1),
                "levels", String.valueOf(DropperLevels.count()),
                "stage", String.valueOf(st.stageIndex + 1),
                "stages", String.valueOf(lv.stageCount()),
                "name", levelName(lv),
                "difficulty", Msg.raw("dropper.difficulty." + lv.difficulty));
    }

    // =====================================================================================
    // Admin subcommand: /xmas dropper goto <map> <stage>
    // =====================================================================================

    @Override
    public boolean adminSubcommand(CommandSender s, String label, String[] args) {
        if (args.length < 2 || !args[1].equalsIgnoreCase("goto")) return false;
        if (!(s instanceof Player p)) {
            Msg.send(s, "general.players-only");
            return true;
        }
        if (args.length < 4) {
            Msg.send(p, "command.usage", "usage", Msg.escape("/" + label + " dropper goto <map> <stage>"));
            return true;
        }
        Level lv = DropperLevels.byKeyOrNumber(args[2]);
        if (lv == null) {
            Msg.send(p, "dropper.goto-unknown-map", "map", Msg.escape(args[2]));
            return true;
        }
        int stageNum;
        try {
            stageNum = Integer.parseInt(args[3]);
        } catch (NumberFormatException ex) {
            Msg.send(p, "dropper.goto-bad-stage", "stages", String.valueOf(lv.stageCount()));
            return true;
        }
        if (stageNum < 1 || stageNum > lv.stageCount()) {
            Msg.send(p, "dropper.goto-bad-stage", "stages", String.valueOf(lv.stageCount()));
            return true;
        }
        if (!isPlaying(p)) {
            if (!plugin.games().join(p, id())) return true;
        }
        Run r = runs.get(p.getUniqueId());
        if (r == null) return true;
        if (r.pending != null) {
            r.pending.cancel();
            r.pending = null;
        }
        r.unranked = true;
        List<Level> seq = new ArrayList<>();
        for (int i = lv.index; i < DropperLevels.count(); i++) seq.add(DropperLevels.get(i));
        r.sequence = seq;
        r.mapPos = 0;
        r.stagePos = stageNum - 1;
        r.phase = Phase.LEDGE;
        r.cooldown = 5;
        r.stageDropMs = -1;
        r.mapStartMs = -1;
        r.endMs = -1;
        Stage st = r.currentStage();
        toBoard(p, st);
        Msg.send(p, "dropper.goto-ok", "name", levelName(lv),
                "stage", String.valueOf(stageNum), "stages", String.valueOf(lv.stageCount()));
        return true;
    }

    @Override
    public List<String> adminTabComplete(CommandSender s, String[] args) {
        if (args.length == 2) return List.of("goto");
        if (args.length == 3 && args[1].equalsIgnoreCase("goto")) {
            List<String> out = new ArrayList<>();
            for (Level lv : DropperLevels.LEVELS) out.add(lv.key);
            return out;
        }
        if (args.length == 4 && args[1].equalsIgnoreCase("goto")) {
            Level lv = DropperLevels.byKeyOrNumber(args[2]);
            if (lv == null) return List.of("1", "2", "3");
            List<String> out = new ArrayList<>();
            for (int i = 1; i <= lv.stageCount(); i++) out.add(String.valueOf(i));
            return out;
        }
        return List.of();
    }

    // =====================================================================================
    // Join / leave
    // =====================================================================================

    /** Picks 5 maps for a run: 2 easy, 2 medium, 1 hard (shuffled within each difficulty tier). */
    private List<Level> pickRunSequence() {
        List<Level> easy = new ArrayList<>(DropperLevels.byDifficulty(DropperLevels.EASY));
        List<Level> med = new ArrayList<>(DropperLevels.byDifficulty(DropperLevels.MEDIUM));
        List<Level> hard = new ArrayList<>(DropperLevels.byDifficulty(DropperLevels.HARD));
        Collections.shuffle(easy, random);
        Collections.shuffle(med, random);
        Collections.shuffle(hard, random);
        List<Level> seq = new ArrayList<>(RUN_MAPS);
        for (int i = 0; i < Math.min(2, easy.size()); i++) seq.add(easy.get(i));
        for (int i = 0; i < Math.min(2, med.size()); i++) seq.add(med.get(i));
        for (int i = 0; i < Math.min(1, hard.size()); i++) seq.add(hard.get(i));
        return seq;
    }

    @Override
    protected boolean onJoin(Player p) {
        List<Level> seq = pickRunSequence();
        Level first = seq.get(0);
        Stage firstStage = first.firstStage();
        if (!prepare(p, firstStage.boardSpawn(world))) return false;
        p.setVelocity(new Vector());
        p.setFallDistance(0f);
        syncSky(p, firstStage);

        Run r = new Run();
        r.sequence = seq;
        r.mapPos = 0;
        r.stagePos = 0;
        r.cooldown = 5;
        r.bar = new GameBar(Msg.component("dropper.bar-ready",
                "map_upper", levelName(first).toUpperCase(Locale.ROOT),
                "level", "1",
                "levels", String.valueOf(seq.size())), BossBar.Color.PINK);
        r.bar.progress(0f);
        try {
            runs.put(p.getUniqueId(), r);
            r.bar.show(p);
            if (cfgBool("hide-others", true)) isolate(p);
            giveKit(p);
            stats().addPlay(p, id());
            Msg.title(p, "dropper.welcome-title", "dropper.welcome-subtitle", 10, 50, 15,
                    "level", "1", "levels", String.valueOf(seq.size()),
                    "stage", "1", "stages", String.valueOf(first.stageCount()),
                    "name", levelName(first));
            Msg.send(p, "dropper.welcome", "levels", String.valueOf(seq.size()));
            long best = bestTime(p.getUniqueId());
            if (best >= 0) Msg.send(p, "dropper.your-best", "best", Msg.timeExact(best));
            Sfx.join(p);
        } catch (RuntimeException ex) {
            runs.remove(p.getUniqueId());
            r.bar.hideAll();
            p.resetPlayerTime();
            showAll(p);
            throw ex;
        }
        return true;
    }

    @Override
    public void hideBar(Player p) {
        Run r = runs.get(p.getUniqueId());
        if (r != null && r.bar != null) r.bar.hide(p);
    }

    @Override
    protected void onLeave(Player p, LeaveReason reason) {
        Run r = runs.remove(p.getUniqueId());
        p.resetPlayerTime();
        if (r == null) return;
        if (r.pending != null) r.pending.cancel();
        r.bar.hideAll();
        p.setVelocity(new Vector());
        p.setFallDistance(0f);
    }

    @Override
    protected void onDisable() {
        for (Map.Entry<UUID, Run> e : runs.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null) p.resetPlayerTime();
            if (e.getValue().pending != null) e.getValue().pending.cancel();
            e.getValue().bar.hideAll();
        }
        runs.clear();
        signs.clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void onToggleFlight(PlayerToggleFlightEvent e) {
        if (e.isFlying() && isPlaying(e.getPlayer())) e.setCancelled(true);
    }

    private void giveKit(Player p) {
        // Unified minigame hotbar: 0 Checkpoint, 1 Restart, 7 Leave Game, 8 Backpack.
        ItemStack cpItem = TipHook.restyle(Items.tag(Items.checkpointButton("dropper.item-cp-name", "dropper.item-cp-lore"), TAG_CHECKPOINT), p);
        ItemStack rsItem = TipHook.restyle(Items.tag(Items.resetButton("dropper.item-restart-name", "dropper.item-restart-lore"), TAG_RESTART), p);
        p.getInventory().setItem(0, cpItem);
        p.getInventory().setItem(1, rsItem);
        Items.giveLeaveItem(p);
        p.getInventory().setHeldItemSlot(0);
    }

    private static boolean isDropperButton(ItemStack it) {
        String tag = Items.tagOf(it);
        return TAG_CHECKPOINT.equals(tag) || TAG_RESTART.equals(tag);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onItemUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (!isDropperButton(e.getItem())) return;
        e.setCancelled(true);
        e.setUseItemInHand(Event.Result.DENY);
        e.setUseInteractedBlock(Event.Result.DENY);
        Player p = e.getPlayer();
        Run r = runs.get(p.getUniqueId());
        if (r == null || r.phase == Phase.FINISHED || p.getWorld() != world) return;
        String tag = Items.tagOf(e.getItem());
        if (TAG_CHECKPOINT.equals(tag)) {
            if (r.pending != null) { r.pending.cancel(); r.pending = null; }
            r.phase = Phase.LEDGE;
            r.cooldown = 5;
            r.stageDropMs = -1;
            toBoard(p, r.currentStage());
            Sfx.play(p, Sound.ENTITY_ENDERMAN_TELEPORT, 0.5f, 1.5f);
            Msg.actionBar(p, "dropper.reset-cp");
        } else if (TAG_RESTART.equals(tag)) {
            if (r.pending != null) { r.pending.cancel(); r.pending = null; }
            r.sequence = pickRunSequence();
            r.mapPos = 0;
            r.stagePos = 0;
            r.fails = 0;
            r.unranked = false;
            r.startMs = -1;
            r.endMs = -1;
            r.mapStartMs = -1;
            r.stageDropMs = -1;
            r.phase = Phase.LEDGE;
            r.cooldown = 5;
            r.bar.colour(BossBar.Color.PINK);
            toBoard(p, r.currentStage());
            updateBar(r);
            Sfx.play(p, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, 1.2f);
            Msg.actionBar(p, "dropper.restarted");
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInvClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || !runs.containsKey(p.getUniqueId())) return;
        boolean hit = isDropperButton(e.getCurrentItem()) || isDropperButton(e.getCursor());
        if (e.getClick() == ClickType.NUMBER_KEY && e.getHotbarButton() >= 0) {
            hit |= isDropperButton(p.getInventory().getItem(e.getHotbarButton()));
        }
        if (e.getClick() == ClickType.SWAP_OFFHAND) hit |= isDropperButton(p.getInventory().getItemInOffHand());
        if (hit) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInvDrag(InventoryDragEvent e) {
        if (e.getWhoClicked() instanceof Player p && runs.containsKey(p.getUniqueId()) && isDropperButton(e.getOldCursor())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrop(PlayerDropItemEvent e) {
        if (runs.containsKey(e.getPlayer().getUniqueId()) && isDropperButton(e.getItemDrop().getItemStack())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onSwapHands(PlayerSwapHandItemsEvent e) {
        if (runs.containsKey(e.getPlayer().getUniqueId())
                && (isDropperButton(e.getMainHandItem()) || isDropperButton(e.getOffHandItem()))) {
            e.setCancelled(true);
        }
    }

    // =====================================================================================
    // Tick loop
    // =====================================================================================

    private void tick() {
        ticks++;
        if (runs.isEmpty()) return;
        for (Player p : players()) {
            if (isLeaving(p)) continue;
            Run r = runs.get(p.getUniqueId());
            if (r == null || !p.isOnline() || p.getWorld() != world) continue;
            try {
                tickPlayer(p, r);
            } catch (Throwable t) {
                if (tickErrors++ < 20) log().log(java.util.logging.Level.SEVERE, "dropper tick for " + p.getName(), t);
            }
        }
    }

    @SuppressWarnings("deprecation")
    private void tickPlayer(Player p, Run r) {
        Level lv = r.currentLevel();
        Stage st = r.currentStage();
        Location l = p.getLocation();
        double x = l.getX(), y = l.getY(), z = l.getZ();
        boolean tampered = untamper(p);

        if (r.phase == Phase.LANDED && ticks - r.phaseTick > nextLevelDelay() + 40) {
            log().warning("Chimney Drop: next-step for " + p.getName() + " was lost, advancing now");
            if (r.pending != null) r.pending.cancel();
            advanceAfterLanding(p, r);
            return;
        }
        if (r.phase == Phase.FINISHED && ticks - r.phaseTick > finishDelay() + 40) {
            log().warning("Chimney Drop: going-home step for " + p.getName() + " was lost, sending home now");
            if (r.pending != null) r.pending.cancel();
            plugin.games().leave(p, LeaveReason.FINISHED);
            return;
        }

        if (r.phase == Phase.LEDGE || r.phase == Phase.FALLING) {
            boolean onLedge = st.onLedge(x, y, z);
            if (r.cooldown > 0) {
                r.cooldown--;
                if (!onLedge) toBoard(p, st);
            } else {
                if (!st.inBounds(x, y, z) || (tampered && st.dropped(y) && !onLedge)) {
                    splat(p, r, lv, st, tampered ? "tampered" : "out of bounds");
                    return;
                }
                if (p.isInWater() && st.inPoolZone(x, y, z)) {
                    landed(p, r, lv, st);
                    return;
                }
                if (!onLedge && (p.isOnGround() || (st.dropped(y) && restingOnBlock(p)))) {
                    splat(p, r, lv, st, p.isOnGround() ? "on ground (client)" : "resting on a block (server)");
                    return;
                }
                if (st.dropped(y)) {
                    if (r.phase == Phase.LEDGE) {
                        r.phase = Phase.FALLING;
                        long now = System.currentTimeMillis();
                        r.stageDropMs = now;
                        if (r.mapStartMs < 0) r.mapStartMs = now;
                        if (r.startMs < 0) {
                            r.startMs = now;
                            Sfx.play(p, Sound.BLOCK_NOTE_BLOCK_BELL, 0.7f, 1.6f);
                        }
                    }
                    if (cfgBool("particles", true) && ticks % 3 == 0) fallParticles(p, lv, l);
                } else if (onLedge && p.isOnGround()) {
                    r.phase = Phase.LEDGE;
                }
            }
        }
        if (ticks % 2 == 0) updateBar(r);
        if (ticks % 10 == 0 && r.phase != Phase.FINISHED) {
            Msg.actionBar(p, "dropper.action-bar",
                    "level", String.valueOf(r.mapPos + 1),
                    "levels", String.valueOf(r.sequence.size()),
                    "stage", String.valueOf(r.stagePos + 1),
                    "stages", String.valueOf(lv.stageCount()),
                    "name", levelName(lv),
                    "fails", Msg.num(r.fails));
        }
    }

    private boolean restingOnBlock(Player p) {
        BoundingBox bb = p.getBoundingBox();
        BoundingBox under = new BoundingBox(bb.getMinX() + 0.01, bb.getMinY() - 0.06, bb.getMinZ() + 0.01,
                bb.getMaxX() - 0.01, bb.getMinY() - 0.001, bb.getMaxZ() - 0.01);
        return world.hasCollisionsIn(under);
    }

    private boolean untamper(Player p) {
        boolean bad = false;
        if (p.getAllowFlight() || p.isFlying()) {
            p.setFlying(false);
            p.setAllowFlight(false);
            bad = true;
        }
        if (p.getGameMode() != playerGameMode()) {
            p.setGameMode(playerGameMode());
            bad = true;
        }
        for (PotionEffectType t : BANNED_EFFECTS) {
            if (p.hasPotionEffect(t)) {
                p.removePotionEffect(t);
                bad = true;
            }
        }
        return bad;
    }

    private int nextStageDelay() {
        return Math.max(1, Math.min(100, cfgInt("next-stage-delay", 10)));
    }

    private int nextLevelDelay() {
        return Math.max(1, Math.min(200, cfgInt("next-level-delay", 20)));
    }

    private int finishDelay() {
        return Math.max(20, Math.min(1200, cfgInt("finish-delay", 100)));
    }

    private int failCooldown() {
        return Math.max(2, Math.min(20, cfgInt("fail-cooldown", 10)));
    }

    private void updateBar(Run r) {
        Level lv = r.currentLevel();
        String mapUpper = levelName(lv).toUpperCase(Locale.ROOT);
        if (r.startMs < 0) {
            r.bar.set(Msg.component("dropper.bar-ready",
                    "map_upper", mapUpper,
                    "level", String.valueOf(r.mapPos + 1),
                    "levels", String.valueOf(r.sequence.size())), 0f);
            return;
        }
        long ms = (r.endMs >= 0 ? r.endMs : System.currentTimeMillis()) - r.startMs;
        String key = r.endMs >= 0 ? "dropper.bar-finished" : "dropper.bar-running";
        float prog = r.endMs >= 0 ? 1f : r.completedStages() / (float) Math.max(1, r.totalStages());
        r.bar.set(Msg.component(key,
                "map_upper", mapUpper,
                "time", Msg.timeExact(ms),
                "level", String.valueOf(r.mapPos + 1),
                "levels", String.valueOf(r.sequence.size()),
                "stage", String.valueOf(r.stagePos + 1),
                "stages", String.valueOf(lv.stageCount())), Math.max(0f, Math.min(1f, prog)));
    }

    private void fallParticles(Player p, Level lv, Location l) {
        boolean chimney = "hearth".equals(lv.key);
        boolean aurora = "aurora".equals(lv.key);
        for (int i = 0; i < 3; i++) {
            double a = random.nextDouble() * Math.PI * 2, rad = 1.6 + random.nextDouble() * 1.2;
            Location at = l.clone().add(Math.cos(a) * rad, 0.5 + random.nextDouble() * 2.5, Math.sin(a) * rad);
            if (chimney) {
                p.spawnParticle(i == 0 ? Particle.SMALL_FLAME : Particle.ASH, at, i == 0 ? 1 : 4, 0.2, 0.4, 0.2, 0.0);
            } else if (aurora) {
                p.spawnParticle(Particle.END_ROD, at, 1, 0.2, 0.4, 0.2, 0.0);
            } else {
                p.spawnParticle(Particle.SNOWFLAKE, at, 1, 0.2, 0.4, 0.2, 0.0);
            }
        }
    }

    // =====================================================================================
    // Outcomes
    // =====================================================================================

    private void splat(Player p, Run r, Level lv, Stage st, String why) {
        if (cfgBool("debug", false)) {
            Location w = p.getLocation();
            log().info(String.format(Locale.ROOT, "Chimney Drop debug: %s splat on %s (%s) at %.2f %.2f %.2f",
                    p.getName(), st.id(), why, w.getX(), w.getY(), w.getZ()));
        }
        r.phase = Phase.LEDGE;
        r.cooldown = failCooldown();
        Location where = p.getLocation();
        toBoard(p, st);
        r.fails++;
        p.spawnParticle(Particle.ITEM_SNOWBALL, where, 25, 0.4, 0.2, 0.4, 0.1);
        Sfx.fail(p);
        Msg.title(p, "dropper.splat-title", "dropper.splat-subtitle", 0, 20, 8,
                "fails", Msg.num(r.fails),
                "name", levelName(lv),
                "stage", String.valueOf(st.stageIndex + 1),
                "stages", String.valueOf(lv.stageCount()));
    }

    private void landed(Player p, Run r, Level lv, Stage st) {
        long now = System.currentTimeMillis();
        if (r.stageDropMs > 0 && now - r.stageDropMs < st.minFallMs) {
            log().warning("Chimney Drop: " + p.getName() + " reached the " + st.id() + " pool in "
                    + (now - r.stageDropMs) + " ms (free fall needs at least " + st.minFallMs + " ms): splat");
            splat(p, r, lv, st, "too fast");
            return;
        }
        r.phase = Phase.LANDED;
        r.phaseTick = ticks;
        if (r.startMs < 0) r.startMs = now;
        if (r.mapStartMs < 0) r.mapStartMs = now;
        long totalMs = now - r.startMs;
        p.setFallDistance(0f);
        p.spawnParticle(Particle.SPLASH, p.getLocation().add(0, 0.8, 0), 40, 0.6, 0.3, 0.6, 0.2);
        Sfx.play(p, Sound.ENTITY_PLAYER_SPLASH, 0.8f, 1.2f);

        boolean lastStageOfMap = r.stagePos >= lv.stageCount() - 1;
        if (!lastStageOfMap) {
            // Advance to next stage inside the same map
            Sfx.play(p, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.3f);
            int nextSt = r.stagePos + 2;
            Msg.title(p, "dropper.stage-title", "dropper.stage-subtitle", 2, 18, 6,
                    "stage", String.valueOf(nextSt),
                    "stages", String.valueOf(lv.stageCount()),
                    "name", levelName(lv),
                    "time", Msg.timeExact(totalMs));
            UUID u = p.getUniqueId();
            r.pending = later(nextStageDelay(), () -> {
                Player q = Bukkit.getPlayer(u);
                if (q == null || runs.get(u) != r || !isPlaying(q) || r.phase != Phase.LANDED) return;
                advanceAfterLanding(q, r);
            });
            return;
        }

        // Completed all stages of this map — record per-map best time & pay scaling Candy Canes if ranked
        long mapMs = now - r.mapStartMs;
        int awarded = 0;
        if (!r.unranked) {
            int levelNum = r.mapPos + 1;
            int candy = Rewards.dropperLevelCandyCanes(levelNum);
            if (candy > 0) {
                awarded = Rewards.giveDailyCandyCanes(p, id(), "level-" + levelNum, candy,
                        "Chimney Drop Level " + levelNum + " (" + levelName(lv) + ")");
            }
            if (mapMs > 0) {
                boolean mapPb = recordBest(p, mapBestField(lv), mapMs);
                if (mapPb && Msg.has("dropper.map-best")) {
                    Msg.send(p, "dropper.map-best", "name", levelName(lv), "time", Msg.timeExact(mapMs));
                }
            }
        }

        if (r.mapPos >= r.sequence.size() - 1) {
            finish(p, r, totalMs, awarded);
            return;
        }

        Sfx.success(p);
        Level nextMap = r.sequence.get(r.mapPos + 1);
        Msg.title(p,
                awarded > 0 ? "dropper.level-canes-title" : "dropper.level-title",
                "dropper.level-subtitle", 4, 30, 10,
                "canes", Msg.comma(awarded),
                "level", String.valueOf(r.mapPos + 2),
                "levels", String.valueOf(r.sequence.size()),
                "stage", "1",
                "stages", String.valueOf(nextMap.stageCount()),
                "name", levelName(nextMap),
                "time", Msg.timeExact(totalMs));
        UUID u = p.getUniqueId();
        r.pending = later(nextLevelDelay(), () -> {
            Player q = Bukkit.getPlayer(u);
            if (q == null || runs.get(u) != r || !isPlaying(q) || r.phase != Phase.LANDED) return;
            advanceAfterLanding(q, r);
        });
    }

    private void advanceAfterLanding(Player p, Run r) {
        r.pending = null;
        Level lv = r.currentLevel();
        if (r.stagePos < lv.stageCount() - 1) {
            r.stagePos++;
        } else {
            r.mapPos = Math.min(r.sequence.size() - 1, r.mapPos + 1);
            r.stagePos = 0;
            r.mapStartMs = -1;
        }
        r.phase = Phase.LEDGE;
        r.cooldown = 5;
        r.stageDropMs = -1;
        toBoard(p, r.currentStage());
        Sfx.play(p, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 1.4f);
    }

    private void finish(Player p, Run r, long ms, int awarded) {
        r.phase = Phase.FINISHED;
        r.phaseTick = ticks;
        r.endMs = r.startMs + ms;
        p.resetPlayerTime();

        boolean pb = false;
        long old = -1;
        if (!r.unranked) {
            old = bestTime(p.getUniqueId());
            pb = recordBest(p, ms);
            stats().addWin(p, id());
            Rewards.give(id(), Rewards.COMPLETE, p);
        }

        p.setVelocity(new Vector());
        p.setFallDistance(0f);
        p.setRemainingAir(p.getMaximumAir());
        p.teleport(DropperLevels.finishSpot(world));
        updateBar(r);
        fireworks(p);

        String time = Msg.timeExact(ms), fails = Msg.num(r.fails);
        log().info("Chimney Drop: " + p.getName() + " finished " + r.sequence.size() + " maps in " + time
                + " with " + r.fails + " fails" + (r.unranked ? " (unranked)" : pb ? " (personal best)" : ""));
        Msg.title(p,
                awarded > 0 ? "dropper.win-canes-title" : "dropper.win-title",
                pb ? "dropper.win-best-subtitle" : "dropper.win-subtitle", 5, 70, 20,
                "canes", Msg.comma(awarded), "time", time, "fails", fails);
        Msg.send(p, "dropper.finished", "time", time, "fails", fails, "levels", String.valueOf(r.sequence.size()));
        if (r.unranked) {
            Msg.send(p, "dropper.unranked-finish");
        } else if (pb && old >= 0) {
            Msg.send(p, "dropper.new-best", "old", Msg.timeExact(old));
        } else if (pb) {
            Msg.send(p, "dropper.first-best");
        } else {
            Msg.send(p, "dropper.your-best", "best", Msg.timeExact(old));
        }
        Msg.actionBar(p, "dropper.action-finished", "time", time);
        int delay = finishDelay();
        Msg.send(p, "dropper.going-home", "seconds", String.valueOf(delay / 20));
        UUID u = p.getUniqueId();
        r.pending = later(delay, () -> {
            Player q = Bukkit.getPlayer(u);
            if (q == null || runs.get(u) != r || !isPlaying(q)) return;
            r.pending = null;
            plugin.games().leave(q, LeaveReason.FINISHED);
        });
    }

    private void fireworks(Player p) {
        Sfx.win(p);
        Location base = p.getLocation();
        UUID u = p.getUniqueId();
        for (int i = 0; i < 10; i++) {
            Location at = base.clone().add((random.nextDouble() - 0.5) * 10, 1 + random.nextDouble() * 2,
                    4 + random.nextDouble() * 6);
            later(i * 6L, () -> {
                Firework fw = Fx.firework(at, Fx.randomEffect(random), 1);
                if (fw == null) return;
                for (Player o : players()) {
                    if (!o.getUniqueId().equals(u)) o.hideEntity(plugin, fw);
                }
            });
        }
    }

    private void toBoard(Player p, Stage st) {
        syncSky(p, st);
        p.setVelocity(new Vector());
        p.setFallDistance(0f);
        p.setFireTicks(0);
        p.teleport(st.boardSpawn(world));
        p.setVelocity(new Vector());
        p.setFallDistance(0f);
    }

    private static void syncSky(Player p, Stage st) {
        if (st != null && st.nightSky) p.setPlayerTime(18000L, false);
        else p.resetPlayerTime();
    }

    private static String levelName(Level lv) {
        return Msg.has("dropper.levels." + lv.key) ? Msg.raw("dropper.levels." + lv.key) : lv.key;
    }

    // =====================================================================================
    // Menu
    // =====================================================================================

    @Override
    protected List<Component> statusLines(Player viewer) {
        if (isBuilding()) return List.of(Msg.item("menu.status-building"));
        if (!isReady()) return List.of(Msg.item("menu.status-closed"));
        return List.of(Msg.item("menu.status-playing", "count", String.valueOf(playerCount())));
    }

    @Override
    public SidebarInfo sidebarInfo(Player p) {
        Run r = runs.get(p.getUniqueId());
        long best = bestTime(p.getUniqueId());
        String bestStr = best < 0 ? "None yet" : Msg.timeExact(best);
        if (r == null) return new SidebarInfo("Ready", "Fails", "&#FF44440", "Best", bestStr, "Ready");
        Level lv = r.currentLevel();
        String status = r.phase == Phase.FINISHED ? "Finished"
                : "Map " + (r.mapPos + 1) + "/" + r.sequence.size() + " (" + (r.stagePos + 1) + "/" + lv.stageCount() + ")";
        String timeStr = r.startMs < 0 ? "Ready"
                : Msg.time((r.endMs >= 0 ? r.endMs : System.currentTimeMillis()) - r.startMs);
        return new SidebarInfo(status, "Fails", "&#FF4444" + Msg.num(r.fails), "Best", bestStr, timeStr);
    }

    private static int maxRunCanes() {
        int total = 0;
        for (int i = 1; i <= RUN_MAPS; i++) total += Rewards.dropperLevelCandyCanes(i);
        return total;
    }

    @Override
    public MenuRowInfo menuRowInfo(Player viewer) {
        String payout = Rewards.candyCanesEnabled() ? MenuRowInfo.formatPayout(maxRunCanes()) : "";
        String left = "SOLO · " + RUN_MAPS + " MAPS";
        if (isBuilding()) return new MenuRowInfo(payout, left, "gold", "BUILDING");
        if (!isReady()) return new MenuRowInfo(payout, left, "red", "CLOSED");
        int n = playerCount();
        return new MenuRowInfo(payout, left, n > 0 ? "green" : "grey", n + " PLAYING");
    }

    @Override
    protected String[] menuArgs() {
        return new String[]{
                "levels", String.valueOf(RUN_MAPS),
                "total", String.valueOf(DropperLevels.count()),
                "max_canes", Msg.comma(maxRunCanes())
        };
    }
}
