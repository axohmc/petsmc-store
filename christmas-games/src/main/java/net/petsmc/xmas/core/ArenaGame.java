package net.petsmc.xmas.core;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A last-one-standing arena (TNT Run, Spleef). The state machine, lobby countdown, boss bar,
 * spectators, eliminations, winner fireworks, rewards, stats and the next-round queue are all
 * here; a subclass implements the map (from {@link BaseGame}) and these hooks:
 * {@link #lobbySpawn()}, {@link #spawnPoints()}, {@link #spectateSpot()}, {@link #inBounds},
 * {@link #deathY()}, {@link #onRoundStart}, {@link #onTick}, {@link #onRoundEnd},
 * {@link #resetArena}, {@link #prepareKit}.
 * <p>Flow: players wait in the lobby (WAITING). At {@code min-players} the lobby countdown starts
 * (COUNTDOWN, 30 s, cut to 10 s at {@code max-players}, titles on 5-4-3-2-1, boss bar). Then
 * everyone is teleported to the spawn points, gets {@link #prepareKit} + the Leave item and a
 * short in-arena countdown runs ({@code go-countdown}, titles) before GO: {@link #isGo()} turns
 * true, {@link #onGo()} runs and {@link #onTick} starts ticking. Below {@link #deathY()} or
 * outside {@link #inBounds} = eliminated (spectator at {@link #spectateSpot()}). The last one
 * alive wins (solo force-start: the round ends when that player is out). ENDING lasts
 * {@code ending-seconds}, then everyone in the round is restored, {@link #resetArena} runs
 * (RESETTING) and the lobby queue gets the next round.
 * <p>Settings (per game section, falling back to the global {@code arena} section):
 * min-players, max-players, lobby-countdown, full-countdown, go-countdown, ending-seconds.
 * <p>Messages: every key is looked up as {@code <id>.<suffix>} first, then {@code arena.<suffix>}
 * (see {@link #akey}), so a game can override any arena line in its own section.
 */
public abstract class ArenaGame extends BaseGame {

    private ArenaState state = ArenaState.RESETTING;
    private final Set<UUID> lobby = new LinkedHashSet<>();
    private final Set<UUID> alive = new LinkedHashSet<>();
    private final Set<UUID> spectators = new LinkedHashSet<>();
    private final Set<UUID> participants = new LinkedHashSet<>();
    private final Set<UUID> playRewarded = new LinkedHashSet<>();
    private final List<UUID> eliminated = new ArrayList<>();
    private Timers.Countdown lobbyCountdown, goCountdown;
    private BukkitTask endingTask, resetTimeout;
    private GameBar bar;
    private boolean go, forced;
    private long goAtMs, roundStartMs;
    private int tick, roundSize, barTick, hookErrors;

    protected ArenaGame(String id) {
        super(id);
    }

    // =====================================================================================
    // Hooks
    // =====================================================================================

    /** Where joiners wait (a lobby the arena can be seen from). */
    protected abstract Location lobbySpawn();

    /** Round start positions, spread over the arena (used round-robin). */
    protected abstract List<Location> spawnPoints();

    /** Where eliminated players watch from (they are SPECTATOR). */
    protected abstract Location spectateSpot();

    /** False = this alive player is out (left the arena area). Checked every tick. */
    protected abstract boolean inBounds(Location l);

    /** Alive players below this y are eliminated. */
    protected abstract double deathY();

    /** Players are on their spawn points with their kit; the in-arena countdown starts now. */
    protected abstract void onRoundStart(List<Player> players);

    /** Every tick after GO; {@code tick} counts from 0 at GO. */
    protected abstract void onTick(int tick);

    /** The round ended (winner known or stopped): stop your floor removal etc. */
    protected abstract void onRoundEnd();

    /**
     * Rebuild the floors (usually {@code paste(floorsBlueprint).thenRun(done)}) and call
     * {@code done} when finished (any thread). The lobby re-opens after that.
     */
    protected abstract void resetArena(Runnable done);

    /** Give the round kit (inventory is already empty; keep hotbar slot 9 free for Leave). */
    protected abstract void prepareKit(Player p);

    // ---- optional hooks

    /** GO! (blocks may vanish now). */
    protected void onGo() {
    }

    /** A player was just eliminated (already spectator). {@code cause}: "fell", "out" or yours. */
    protected void onEliminated(Player p, String cause) {
    }

    /** A player entered the lobby (already prepared, has the Leave item). */
    protected void onLobbyJoin(Player p) {
    }

    /** A player is leaving (any state, still counted in players()). */
    protected void onPlayerLeave(Player p, LeaveReason reason) {
    }

    /** Bukkit game mode during the round (default ADVENTURE; Spleef uses SURVIVAL). */
    protected org.bukkit.GameMode roundGameMode() {
        return org.bukkit.GameMode.ADVENTURE;
    }

    /** Is a lobby player still in the lobby? (default: within 40 blocks and not 8+ below the spawn). */
    protected boolean inLobby(Location l) {
        Location s = lobbySpawn();
        if (s == null || l.getWorld() != s.getWorld()) return false;
        double dx = l.getX() - s.getX(), dz = l.getZ() - s.getZ();
        return l.getY() >= s.getY() - 8 && dx * dx + dz * dz <= 40 * 40;
    }

    /** May a spectator be here? (default: within 90 blocks of the spectate spot). */
    protected boolean spectatorInBounds(Location l) {
        Location s = spectateSpot();
        return s != null && l.getWorld() == s.getWorld() && l.distanceSquared(s) <= 90 * 90;
    }

    // =====================================================================================
    // Settings
    // =====================================================================================

    private int arenaInt(String key, int def) {
        if (config().contains(key)) return config().getInt(key);
        return plugin.getConfig().getInt("arena." + key, def);
    }

    public int minPlayers() {
        return Math.max(1, arenaInt("min-players", 2));
    }

    public int maxPlayers() {
        return Math.max(minPlayers(), arenaInt("max-players", 16));
    }

    protected int lobbyCountdownSeconds() {
        return arenaInt("lobby-countdown", 30);
    }

    protected int fullCountdownSeconds() {
        return arenaInt("full-countdown", 10);
    }

    protected int goCountdownSeconds() {
        return arenaInt("go-countdown", 5);
    }

    protected int endingSeconds() {
        return arenaInt("ending-seconds", 6);
    }

    /** {@code <id>.<suffix>} if that message exists, else {@code arena.<suffix>}. */
    protected String akey(String suffix) {
        String own = key(suffix);
        return Msg.has(own) ? own : "arena." + suffix;
    }

    // =====================================================================================
    // Queries
    // =====================================================================================

    public ArenaState state() {
        return state;
    }

    /** True after GO while RUNNING. */
    public boolean isGo() {
        return go && state == ArenaState.RUNNING;
    }

    /** ms since GO (0 before GO). */
    public long elapsedMs() {
        return go || goAtMs > 0 ? System.currentTimeMillis() - goAtMs : 0;
    }

    /** Players still in the round. */
    public List<Player> alivePlayers() {
        return online(alive);
    }

    /** Eliminated players watching. */
    public List<Player> spectators() {
        return online(spectators);
    }

    /** Players waiting in the lobby / queue. */
    public List<Player> lobbyPlayers() {
        return online(lobby);
    }

    /** Everyone who started this round and has not left. */
    public List<Player> participants() {
        return online(participants);
    }

    public boolean isAlive(Player p) {
        return alive.contains(p.getUniqueId());
    }

    public boolean isSpectator(Player p) {
        return spectators.contains(p.getUniqueId());
    }

    public boolean isInLobby(Player p) {
        return lobby.contains(p.getUniqueId());
    }

    /** True only while actively alive in a 2+ player live match (blocks Backpack during PvP rounds). */
    @Override
    public boolean isInActiveMultiplayerMatch(Player p) {
        if (p == null || !isPlaying(p) || isInLobby(p)) return false;
        return roundSize >= 2 && (state == ArenaState.RUNNING || state == ArenaState.ENDING) && isAlive(p);
    }

    /** Awards 50-100 Candy Canes to a killer for eliminating an opponent in this arena, with on-screen popup. */
    protected void awardKillCandyCanes(Player killer, Player victim, int killCount) {
        if (killer == null || !killer.isOnline() || victim == null || killer.equals(victim)) return;
        int amount = Rewards.arenaKillCandyCanes(killCount);
        if (amount > 0) {
            int awarded = Rewards.giveCandyCanes(killer, amount, "Eliminated " + victim.getName());
            if (awarded > 0) {
                Msg.title(killer, akey("kill-canes-title"), akey("kill-canes-subtitle"), 2, 22, 6,
                        "canes", Msg.comma(awarded), "player", victim.getName());
            }
        }
    }

    /** Players the round started with. */
    public int roundSize() {
        return roundSize;
    }

    private static List<Player> online(Set<UUID> set) {
        List<Player> out = new ArrayList<>(set.size());
        for (UUID u : set) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) out.add(p);
        }
        return out;
    }

    // =====================================================================================
    // Lifecycle (package hooks from BaseGame)
    // =====================================================================================

    @Override
    void coreEnable() {
        bar = new GameBar(Component.empty(), BossBar.Color.PINK);
        every(1, this::tickArena);
    }

    @Override
    void coreMapReady(boolean fresh) {
        if (fresh) {
            state = ArenaState.WAITING;
            checkLobby();
        } else {
            beginReset();
        }
    }

    @Override
    void coreBeforeDisable() {
        cancelTimers();
        if (state == ArenaState.RUNNING) safeRoundEnd();
        state = ArenaState.RESETTING;
    }

    @Override
    void coreDisable() {
        if (bar != null) bar.hideAll();
    }

    @Override
    void coreBeforeRebuild() {
        cancelTimers();
        if (state == ArenaState.RUNNING) safeRoundEnd();
        go = false;
        state = ArenaState.RESETTING;
        lobby.clear();
        alive.clear();
        spectators.clear();
        participants.clear();
        eliminated.clear();
    }

    private void cancelTimers() {
        if (lobbyCountdown != null) lobbyCountdown.cancel();
        if (goCountdown != null) goCountdown.cancel();
        if (endingTask != null) endingTask.cancel();
        if (resetTimeout != null) resetTimeout.cancel();
        lobbyCountdown = goCountdown = null;
        endingTask = resetTimeout = null;
    }

    // =====================================================================================
    // Join / leave
    // =====================================================================================

    @Override
    protected final boolean onJoin(Player p) {
        Location l = lobbySpawn();
        if (l == null) {
            Msg.send(p, "general.not-ready", "game", name());
            return false;
        }
        if (!prepare(p, l)) return false;
        lobby.add(p.getUniqueId());
        Items.giveLeaveItem(p);
        p.getInventory().setHeldItemSlot(0);
        HotbarHook.allowBackpack(p);
        bar.show(p);
        try {
            onLobbyJoin(p);
        } catch (Throwable t) {
            log().warning(id() + " onLobbyJoin threw: " + t);
        }
        Sfx.join(p);
        Msg.broadcast(lobbyPlayers(), akey("joined"), "player", p.getName(),
                "count", String.valueOf(lobby.size()), "max", String.valueOf(maxPlayers()), "game", name());
        if (state.inRound() || state == ArenaState.RESETTING) {
            Msg.send(p, akey("queued"), "game", name());
        } else if (lobby.size() < minPlayers()) {
            Msg.send(p, akey("waiting"), "count", String.valueOf(lobby.size()), "min", String.valueOf(minPlayers()));
        }
        checkLobby();
        updateBar();
        return true;
    }

    @Override
    public void hideBar(Player p) {
        if (bar != null) bar.hide(p);
    }

    @Override
    protected final void onLeave(Player p, LeaveReason reason) {
        UUID u = p.getUniqueId();
        if (bar != null) bar.hide(p);
        boolean wasAlive = alive.remove(u);
        lobby.remove(u);
        spectators.remove(u);
        participants.remove(u);
        try {
            onPlayerLeave(p, reason);
        } catch (Throwable t) {
            log().warning(id() + " onPlayerLeave threw: " + t);
        }
        if (wasAlive && state == ArenaState.RUNNING) {
            eliminated.add(u);
            List<Player> others = players();
            others.remove(p);
            Msg.broadcast(others, akey("quit-eliminated"), "player", p.getName(), "left", String.valueOf(alive.size()));
            later(1, this::checkEnd);
        }
    }

    // =====================================================================================
    // Lobby countdown
    // =====================================================================================

    private void checkLobby() {
        if (!isReady()) return;
        if (state == ArenaState.WAITING && lobby.size() >= minPlayers()) {
            startCountdown();
        } else if (state == ArenaState.COUNTDOWN && lobbyCountdown != null && lobby.size() >= maxPlayers()
                && lobbyCountdown.remaining() > fullCountdownSeconds()) {
            lobbyCountdown.setRemaining(fullCountdownSeconds());
            Msg.broadcast(lobbyPlayers(), akey("countdown-full"), "seconds", String.valueOf(fullCountdownSeconds()));
        }
    }

    private void startCountdown() {
        state = ArenaState.COUNTDOWN;
        int secs = lobbyCountdownSeconds();
        if (lobby.size() >= maxPlayers()) secs = Math.min(secs, fullCountdownSeconds());
        Msg.broadcast(lobbyPlayers(), akey("countdown-start"), "seconds", String.valueOf(secs), "game", name());
        lobbyCountdown = Timers.countdown(secs, s -> {
            if (!forced && lobby.size() < minPlayers()) {
                lobbyCountdown.cancel();
                lobbyCountdown = null;
                state = ArenaState.WAITING;
                Msg.broadcast(lobbyPlayers(), akey("countdown-cancelled"), "min", String.valueOf(minPlayers()));
                updateBar();
                return;
            }
            if (s <= 5) {
                String sc = countdownColour(s);
                String num = countdownTitle(s);
                for (Player p : lobbyPlayers()) {
                    Msg.title(p, akey("countdown-title"), akey("countdown-subtitle"), 0, 22, 4,
                            "seconds", String.valueOf(s), "colour", sc, "num", num, "game", name());
                    Sfx.countdown(p, s);
                }
            } else if (s % 10 == 0) {
                Msg.broadcast(lobbyPlayers(), akey("countdown-tick"), "seconds", String.valueOf(s));
            }
            updateBar();
        }, () -> {
            lobbyCountdown = null;
            startRound();
        });
        updateBar();
    }

    // =====================================================================================
    // Round
    // =====================================================================================

    private void startRound() {
        if (state != ArenaState.WAITING && state != ArenaState.COUNTDOWN) return;
        List<Player> list = new ArrayList<>();
        for (Player p : lobbyPlayers()) {
            if (list.size() >= maxPlayers()) break;
            list.add(p);
        }
        if (list.isEmpty()) {
            state = ArenaState.WAITING;
            forced = false;
            updateBar();
            return;
        }
        state = ArenaState.RUNNING;
        go = false;
        goAtMs = 0;
        tick = 0;
        hookErrors = 0;
        alive.clear();
        spectators.clear();
        participants.clear();
        eliminated.clear();
        playRewarded.clear();
        roundSize = list.size();
        roundStartMs = System.currentTimeMillis();
        List<Location> spawns = spawnPoints();
        for (int i = 0; i < list.size(); i++) {
            Player p = list.get(i);
            UUID u = p.getUniqueId();
            lobby.remove(u);
            participants.add(u);
            alive.add(u);
            Location sp = spawns == null || spawns.isEmpty() ? lobbySpawn() : spawns.get(i % spawns.size());
            plugin.stash().keepIncoming(p); // anything that reached them in the lobby goes home with them
            PlayerStash.clear(p, roundGameMode());
            PlayerStash.moveTo(p, sp);
            try {
                prepareKit(p);
            } catch (Throwable t) {
                log().warning(id() + " prepareKit threw: " + t);
            }
            Items.giveLeaveItem(p);
            if (p.getInventory().getHeldItemSlot() == Items.LEAVE_SLOT) p.getInventory().setHeldItemSlot(0);
            if (roundSize >= 2) HotbarHook.hideBackpack(p);
            else HotbarHook.allowBackpack(p);
            stats().addPlay(p, id());
        }
        for (Player q : lobbyPlayers()) Msg.send(q, akey("queued-full"), "game", name());
        try {
            onRoundStart(list);
        } catch (Throwable t) {
            log().severe(id() + " onRoundStart threw: " + t);
            t.printStackTrace();
        }
        int g = Math.max(0, goCountdownSeconds());
        if (g == 0) {
            doGo();
        } else {
            goCountdown = Timers.countdown(g, s -> {
                String sc = countdownColour(s);
                String num = countdownTitle(s);
                for (Player p : participants()) {
                    Msg.title(p, akey("get-ready-title"), akey("get-ready-subtitle"), 0, 22, 4,
                            "seconds", String.valueOf(s), "colour", sc, "num", num, "game", name());
                    Sfx.countdown(p, s);
                }
            }, () -> {
                goCountdown = null;
                doGo();
            });
        }
        updateBar();
    }

    private void doGo() {
        if (state != ArenaState.RUNNING) return;
        go = true;
        goAtMs = System.currentTimeMillis();
        tick = 0;
        for (Player p : participants()) {
            Msg.title(p, akey("go-title"), akey("go-subtitle"), 0, 25, 8, "game", name());
            Sfx.go(p);
        }
        try {
            onGo();
        } catch (Throwable t) {
            log().severe(id() + " onGo threw: " + t);
            t.printStackTrace();
        }
    }

    private void tickArena() {
        if (!isReady()) return;
        if (state == ArenaState.RUNNING) {
            for (Player p : alivePlayers()) {
                if (isLeaving(p)) continue;
                Location l = p.getLocation();
                if (l.getWorld() != world) continue; // world change is handled by GameManager
                if (l.getY() < deathY()) eliminate(p, "fell");
                else if (!inBounds(l)) eliminate(p, "out");
                if (state != ArenaState.RUNNING) break;
            }
            if (state == ArenaState.RUNNING && go) {
                try {
                    onTick(tick);
                } catch (Throwable t) {
                    if (hookErrors++ < 10) {
                        log().severe(id() + " onTick threw: " + t);
                        t.printStackTrace();
                    }
                }
                tick++;
            }
        }
        for (Player p : spectators()) {
            if (!isLeaving(p) && p.getWorld() == world && !spectatorInBounds(p.getLocation())) p.teleport(spectateSpot());
        }
        for (Player p : lobbyPlayers()) {
            if (!isLeaving(p) && p.getWorld() == world && !inLobby(p.getLocation())) {
                p.teleport(lobbySpawn());
                p.setFallDistance(0f);
            }
        }
        if (++barTick % 10 == 0 && playerCount() > 0) updateBar(); // state changes update it themselves
    }

    /** Knocks a player out of the round (they become a spectator). No-op if not alive/RUNNING. */
    public void eliminate(Player p) {
        eliminate(p, "out");
    }

    /**
     * Knocks a player out: spectator at {@link #spectateSpot()}, title + sound, broadcast
     * ({@code <id>.eliminated-<cause>} if it exists, else {@code eliminated}), then the end check.
     */
    public void eliminate(Player p, String cause) {
        UUID u = p.getUniqueId();
        if (state != ArenaState.RUNNING || !alive.remove(u)) return;
        eliminated.add(u);
        spectators.add(u);
        long lasted = go ? System.currentTimeMillis() - goAtMs : 0;
        plugin.stash().keepIncoming(p);
        p.getInventory().clear();
        HotbarHook.allowBackpack(p);
        p.setAllowFlight(true);
        p.setGameMode(org.bukkit.GameMode.SPECTATOR);
        Location spot = spectateSpot();
        if (spot != null) PlayerStash.moveTo(p, spot);
        p.setFallDistance(0f);
        p.setFireTicks(0);
        Msg.title(p, akey("eliminated-title"), akey("eliminated-subtitle"), 5, 50, 10, "time", Msg.time(lasted));
        // spectators have no hotbar, so the Leave bed can't be used: say how to go back now
        boolean goesOn = roundSize >= 2 ? alive.size() > 1 : !alive.isEmpty();
        if (goesOn) Msg.send(p, akey("spectating"));
        Sfx.eliminated(p);
        String specific = key("eliminated-" + cause);
        String bk = Msg.has(specific) ? specific : akey("eliminated");
        Msg.broadcast(players(), bk, "player", p.getName(), "left", String.valueOf(alive.size()));
        for (Player o : players()) if (!o.equals(p)) Sfx.otherEliminated(o);
        try {
            onEliminated(p, cause);
        } catch (Throwable t) {
            log().warning(id() + " onEliminated threw: " + t);
        }
        givePlay(p);
        checkEnd();
    }

    private void givePlay(Player p) {
        if (playRewarded.add(p.getUniqueId())) Rewards.give(id(), Rewards.PLAY, p);
    }

    private void checkEnd() {
        if (state != ArenaState.RUNNING) return;
        if (roundSize >= 2) {
            if (alive.size() > 1) return;
            Player w = null;
            if (alive.size() == 1) w = Bukkit.getPlayer(alive.iterator().next());
            if (w == null) {
                for (int i = eliminated.size() - 1; i >= 0 && w == null; i--) {
                    UUID u = eliminated.get(i);
                    if (participants.contains(u)) w = Bukkit.getPlayer(u);
                }
            }
            endRound(w);
        } else if (alive.isEmpty()) {
            endRound(null);
        }
    }

    private void endRound(Player winner) {
        state = ArenaState.ENDING;
        if (goCountdown != null) goCountdown.cancel();
        goCountdown = null;
        long dur = System.currentTimeMillis() - (goAtMs > 0 ? goAtMs : roundStartMs);
        go = false;
        safeRoundEnd();
        for (Player p : participants()) HotbarHook.allowBackpack(p);
        String time = Msg.time(dur);
        if (winner != null) {
            int winCanes = Rewards.giveCandyCanes(winner, Rewards.arenaWinCandyCanes(roundSize), Msg.plain(name()) + " Win");
            Msg.title(winner,
                    winCanes > 0 ? akey("win-canes-title") : akey("win-title"),
                    akey("win-subtitle"), 10, 80, 20,
                    "canes", Msg.comma(winCanes), "player", winner.getName(), "time", time);
            // the round's players only: people queued in the lobby were not in it (they get the chat line)
            List<Player> round = new ArrayList<>(participants());
            for (Player sp : spectators()) if (!round.contains(sp)) round.add(sp);
            for (Player o : round) {
                if (o.equals(winner)) continue;
                Msg.title(o, akey("winner-title"), akey("winner-subtitle"), 10, 60, 20, "player", winner.getName(), "time", time);
            }
            Sfx.win(winner);
            Fx.celebrate(winner.getLocation(), 12, 5);
            Msg.broadcast(players(), akey("win"), "player", winner.getName(), "game", name(), "time", time);
            stats().addWin(winner, id());
            Rewards.give(id(), Rewards.WIN, winner);
            givePlay(winner);
        } else if (roundSize == 1) {
            for (Player solo : participants()) {
                Msg.title(solo, akey("solo-title"), akey("solo-subtitle"), 10, 60, 20, "time", time);
                Msg.send(solo, akey("solo-lasted"), "time", time, "game", name());
                givePlay(solo);
            }
        } else {
            Msg.broadcast(players(), akey("no-winner"), "game", name());
        }
        updateBar();
        endingTask = later(Math.max(1, endingSeconds()) * 20L, this::finishRound);
    }

    private void safeRoundEnd() {
        try {
            onRoundEnd();
        } catch (Throwable t) {
            log().severe(id() + " onRoundEnd threw: " + t);
            t.printStackTrace();
        }
    }

    private void finishRound() {
        endingTask = null;
        List<Player> round = new ArrayList<>(participants());
        for (Player p : spectators()) if (!round.contains(p)) round.add(p);
        for (Player p : round) {
            Msg.send(p, akey("round-over"), "game", name());
            leave(p, LeaveReason.FINISHED);
        }
        alive.clear();
        spectators.clear();
        participants.clear();
        eliminated.clear();
        beginReset();
    }

    private void beginReset() {
        state = ArenaState.RESETTING;
        updateBar();
        AtomicBoolean once = new AtomicBoolean();
        Runnable done = () -> {
            if (!once.compareAndSet(false, true)) return;
            runMain(() -> {
                if (resetTimeout != null) resetTimeout.cancel();
                resetTimeout = null;
                if (state != ArenaState.RESETTING || !isReady()) return;
                state = ArenaState.WAITING;
                forced = false;
                go = false;
                goAtMs = 0;
                checkLobby();
                updateBar();
            });
        };
        resetTimeout = later(20L * 90, () -> {
            if (!once.get()) log().warning(id() + ": resetArena did not finish in 90 s, reopening anyway");
            done.run();
        });
        try {
            resetArena(done);
        } catch (Throwable t) {
            log().severe(id() + " resetArena threw: " + t);
            t.printStackTrace();
            done.run();
        }
    }

    // =====================================================================================
    // Admin
    // =====================================================================================

    @Override
    public void forceStart(CommandSender s) {
        if (!isReady()) {
            Msg.send(s, "general.building", "game", name());
            return;
        }
        if (state != ArenaState.WAITING && state != ArenaState.COUNTDOWN) {
            Msg.send(s, "command.forcestart-running", "game", name());
            return;
        }
        if (lobby.isEmpty()) {
            Msg.send(s, "command.forcestart-empty", "game", name());
            return;
        }
        if (lobbyCountdown != null) lobbyCountdown.cancel();
        lobbyCountdown = null;
        forced = true;
        startRound();
        Msg.send(s, "command.forcestart-ok", "game", name());
    }

    @Override
    public void stop(CommandSender s) {
        cancelTimers();
        if (state == ArenaState.RUNNING) safeRoundEnd();
        state = ArenaState.ENDING; // no eliminations / end checks while everyone leaves
        go = false;
        for (Player p : players()) leave(p, LeaveReason.STOPPED);
        lobby.clear();
        alive.clear();
        spectators.clear();
        participants.clear();
        eliminated.clear();
        Msg.send(s, "command.stop-ok", "game", name());
        if (isReady()) beginReset();
    }

    @Override
    protected List<Component> statusLines(Player viewer) {
        if (isBuilding()) return List.of(Msg.item("menu.status-building"));
        if (!isReady()) return List.of(Msg.item("menu.status-closed"));
        String n = String.valueOf(lobby.size()), max = String.valueOf(maxPlayers());
        return switch (state) {
            case WAITING -> List.of(Msg.item("menu.status-waiting", "count", n, "max", max,
                    "min", String.valueOf(minPlayers())));
            case COUNTDOWN -> List.of(Msg.item("menu.status-starting", "count", n, "max", max, "seconds",
                    String.valueOf(lobbyCountdown == null ? 0 : lobbyCountdown.remaining())));
            case RUNNING, ENDING -> withLine(Msg.item("menu.status-running", "alive", String.valueOf(alive.size()),
                    "queued", n), lobby.size());
            case RESETTING -> withLine(Msg.item("menu.status-resetting", "queued", n), lobby.size());
        };
    }

    /** A state line, then "In Line: n" when players wait for the next round. */
    private static List<Component> withLine(Component state, int queued) {
        if (queued <= 0) return List.of(state);
        return List.of(state, Msg.item("menu.status-in-line", "queued", String.valueOf(queued)));
    }

    @Override
    protected String[] menuArgs() {
        return new String[]{
                "min", String.valueOf(minPlayers()),
                "max", String.valueOf(maxPlayers()),
                "win_min", Msg.comma(Rewards.arenaWinCandyCanes(2)),
                "win_max", Msg.comma(Rewards.arenaWinCandyCanes(6)),
                "kill_min", Msg.comma(Rewards.arenaKillCandyCanes(1)),
                "kill_max", Msg.comma(Rewards.arenaKillCandyCanes(3))
        };
    }

    /** The drawn menu's live line: n/max WAITING, STARTS IN nS, n PLAYING, RESETTING (or BUILDING / CLOSED). */
    @Override
    public MenuLine menuLine(Player viewer) {
        if (isBuilding()) return MenuLine.of("building");
        if (!isReady()) return MenuLine.of("closed");
        String n = String.valueOf(lobby.size()), max = String.valueOf(maxPlayers());
        return switch (state) {
            case WAITING -> MenuLine.of("waiting", "count", n, "max", max);
            case COUNTDOWN -> MenuLine.of("starting", "seconds",
                    String.valueOf(lobbyCountdown == null ? 0 : lobbyCountdown.remaining()), "count", n, "max", max);
            case RUNNING, ENDING -> MenuLine.of("playing", "count", String.valueOf(alive.size()));
            case RESETTING -> MenuLine.of("resetting");
        };
    }

    @Override
    public MenuRowInfo menuRowInfo(Player viewer) {
        String payout = Rewards.candyCanesEnabled()
                ? MenuRowInfo.formatRange(Rewards.arenaWinCandyCanes(2), Rewards.arenaWinCandyCanes(6))
                : "";
        int min = minPlayers(), max = maxPlayers();
        if (isBuilding()) return new MenuRowInfo(payout, "PVP · " + min + "-" + max, "gold", "BUILDING");
        if (!isReady()) return new MenuRowInfo(payout, "PVP · " + min + "-" + max, "red", "CLOSED");
        int queued = lobby.size();
        return switch (state) {
            case WAITING -> new MenuRowInfo(payout, "PVP · " + queued + "/" + max,
                    queued > 0 ? "green" : "grey", "WAITING");
            case COUNTDOWN -> new MenuRowInfo(payout, "PVP · " + queued + "/" + max,
                    "gold", "STARTS " + (lobbyCountdown == null ? 0 : lobbyCountdown.remaining()) + "S");
            case RUNNING, ENDING -> new MenuRowInfo(payout,
                    queued > 0 ? "PVP · " + queued + " QUEUED" : "PVP · " + min + "-" + max,
                    "blue", alive.size() + " LIVE");
            case RESETTING -> new MenuRowInfo(payout,
                    queued > 0 ? "PVP · " + queued + " QUEUED" : "PVP · " + min + "-" + max,
                    "blue", "RESETTING");
        };
    }

    // =====================================================================================
    // Boss bar (always BossBar.Color.PINK so PetsMC's custom UI pack bar skin renders)
    // =====================================================================================

    /** PetsMC 3-2-1 countdown ramp: 3 red, 2 orange, 1 gold, 4+ white (STYLE_BIBLE). */
    public static String countdownColour(int seconds) {
        return switch (seconds) {
            case 3 -> "#FF4444";
            case 2 -> "#FF9428";
            case 1 -> "#FFCC24";
            default -> "#FFFFFF";
        };
    }

    /** MiniMessage countdown number coloured with {@link #countdownColour(int)} and bolded. */
    public static String countdownTitle(int seconds) {
        String c = countdownColour(seconds);
        return "<" + c + "><bold>" + seconds + "</bold></" + c + ">";
    }

    /** Override in arena subclasses to supply game-specific live detail (Double Jumps, Snowballs) during active play. */
    protected String[] activeSidebarDetail(Player p) {
        return new String[]{"Alive", "&f" + alive.size() + "&7/" + Math.max(1, roundSize)};
    }

    @Override
    public SidebarInfo sidebarInfo(Player p) {
        String wins = Msg.num(stats().get(p.getUniqueId(), id(), Stats.WINS));
        String status = switch (state) {
            case WAITING -> "Waiting " + lobby.size() + "/" + minPlayers();
            case COUNTDOWN -> "Starts in " + (lobbyCountdown == null ? 0 : lobbyCountdown.remaining()) + "s";
            case RUNNING -> isSpectator(p) ? "Spectating" : (go ? alive.size() + " Alive" : "Get Ready");
            case ENDING -> "Round Over";
            case RESETTING -> "Resetting";
        };
        String detailLabel;
        String detailValue;
        if (state == ArenaState.RUNNING && isAlive(p)) {
            String[] d = activeSidebarDetail(p);
            detailLabel = d[0];
            detailValue = d[1];
        } else {
            detailLabel = "Players";
            detailValue = "&f" + (state.inRound() ? alive.size() : lobby.size()) + "&7/" + maxPlayers();
        }
        String timeStr = (state == ArenaState.RUNNING && go) ? Msg.time(elapsedMs()) : "Waiting";
        return new SidebarInfo(status, detailLabel, detailValue, "Wins", wins, timeStr);
    }

    private void updateBar() {
        if (bar == null) return;
        String n = String.valueOf(lobby.size());
        String upper = Msg.plain(name()).toUpperCase(java.util.Locale.ROOT);
        bar.colour(BossBar.Color.PINK);
        switch (state) {
            case WAITING -> bar.set(Msg.component(akey("bar-waiting"), "game", name(), "game_upper", upper, "count", n,
                    "min", String.valueOf(minPlayers()), "max", String.valueOf(maxPlayers())),
                    Math.min(1f, lobby.size() / (float) minPlayers()));
            case COUNTDOWN -> {
                int rem = lobbyCountdown == null ? 0 : lobbyCountdown.remaining();
                int tot = lobbyCountdown == null ? 1 : Math.max(1, lobbyCountdown.total());
                bar.set(Msg.component(akey("bar-countdown"), "game", name(), "game_upper", upper, "seconds",
                        String.valueOf(rem), "count", n, "max", String.valueOf(maxPlayers())), rem / (float) tot);
            }
            case RUNNING -> bar.set(Msg.component(akey(go ? "bar-running" : "bar-starting"), "game", name(),
                    "game_upper", upper, "alive", String.valueOf(alive.size()), "time", Msg.time(elapsedMs()),
                    "queued", n), roundSize <= 0 ? 1f : alive.size() / (float) roundSize);
            case ENDING -> bar.set(Msg.component(akey("bar-ending"), "game", name(), "game_upper", upper, "queued", n), 1f);
            case RESETTING -> bar.set(Msg.component(akey("bar-resetting"), "game", name(), "game_upper", upper, "queued", n), 1f);
        }
    }
}
