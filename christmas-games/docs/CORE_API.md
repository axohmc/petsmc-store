# XmasGames core API (for game authors)

Everything below lives in `net.petsmc.xmas.core` (game plumbing) and `net.petsmc.xmas.build` (map building).
Your game lives only in `net.petsmc.xmas.games.<id>/` plus your own marked sections of `config.yml` and
`messages.yml`. The core is loaded by reflection from `GameRegistry` (public no-arg constructor):

| id | class |
|---|---|
| `tntrun` | `net.petsmc.xmas.games.tntrun.TntRunGame` |
| `spleef` | `net.petsmc.xmas.games.spleef.SpleefGame` |
| `dropper` | `net.petsmc.xmas.games.dropper.ChimneyDropGame` |
| `sneak` | `net.petsmc.xmas.games.sneak.SantaSneakGame` |

A missing class is a warning and is skipped, so each game can be built and tested alone.

Not a game, but part of the core: the Santa NPC.

| piece | class | what |
|---|---|---|
| Santa NPC | `net.petsmc.xmas.npc.SantaNpc` (`plugin.npc()`) | Vanilla Mannequin + TextDisplay label (`npc.title` / `npc.hint`), placed by `/xmas npc set\|remove\|tp` (set snaps to the ground under the admin and faces the admin's look), spot in its own `plugins/XmasGames/npc.yml` as a world name + coordinates (resolved each time, so a world loaded later or reloaded works; an old config.yml `npc.location` is moved there once), skin `npc.skin.*`. Non-persistent, PDC tag `xmasgames:santa-npc` (`body` / `label`): respawned on enable, on `/xmas reload`, on his world's load, when his chunk's entities load and by a 1 s watchdog that also puts a moved body/label back and clears effects and fire; any other tagged entity is removed. His own spawns are un-cancelled at HIGHEST (spawn protection); a spawn that still fails logs one warning and retries every 30 s. Potion effects and combustion are cancelled. The head skips spectators, invisible and `vanished`-metadata players. Right/left click (cancelled, 10-tick cooldown, needs `xmas.play`, `Sfx.santa`) calls `openPicker(p)` = `plugin.menu().open(p, false)` (no second click sound), the one place to swap in a drawn picker. `location()`, `spotWorld()`, `isSanta(Entity)`. `Menu.onClick` also checks `xmas.play` before a join |

> Name clash: `net.petsmc.xmas.core.GameMode` (our interface) vs `org.bukkit.GameMode`. Import ours and write
> `org.bukkit.GameMode.SURVIVAL` fully qualified.

## 1. Build and test

```powershell
cd "%USERPROFILE%\Edit Lab\petsmc-store\christmas-games"
.\build.ps1 -Game tntrun          # core + build + XmasGames.java + games\tntrun\** -> build\libs\XmasGames-tntrun.jar
.\build.ps1                       # everything -> build\libs\XmasGames-0.1.0.jar (javac fallback)
.\gradlew.bat build --offline     # everything -> build\libs\XmasGames-0.1.0.jar (JAVA_HOME = the JDK 25)
```

- `-Game <id>` compiles only your game against the core, so the other games' unfinished code can't break your build.
  Each id uses its own work folder (`build\ps1-<id>`), so four agents can build at the same time. Don't run
  `gradle clean` while others build (it deletes `build\`).
- Test servers / hidden clients: `%USERPROFILE%\xmas-teststack\TESTING.md`. Start the server with your jar
  (`stack.py start <name> --jar ...\XmasGames-<id>.jar`).
- Replies contain `❄`: run the harness as `python -I -X utf8 ...` or `stack.py rcon` crashes printing on cp1252.
- `plugins/XmasGames/config.yml` and `messages.yml` are replaced by the jar's newer copy on start as long as nobody
  edited them (sha check), so your new keys and changed lines show up after a restart. Edited files are kept.
- `/xmas visit <id>` (op) = spectator tour of your map with the stash saved; `/xmas leave` brings you back.
  `/xmas rebuild <id>` rebuilds from code. `/xmas forcestart <id>` starts an arena with 1 player.
  `/xmas bypass` lets an admin (`xmas.admin`) break/place in game worlds.
- `config.yml` `games.<id>: false` switches a game off: no world, no build, menu slot "Coming Soon" (next start).

## 2. Pick a base class

| Kind | Extend | You write |
|---|---|---|
| Last one standing (TNT Run, Spleef) | `ArenaGame` | map + the hooks in §4 |
| Solo / anything else (Dropper, Sneak) | `BaseGame` | map + `onJoin` / `onLeave` + your own run logic |

Both implement `GameMode` and `org.bukkit.event.Listener`: **the game object is registered as a listener in
`enable()`**, so just add `@EventHandler` methods to it. Filter with `isPlaying(p)` or `e.getPlayer().getWorld() == world`.
Extra listener objects: `listen(Listener)` (unregistered on disable).

```java
public final class TntRunGame extends ArenaGame {
    static final int MAP_VERSION = 1;                     // bump whenever map code changes -> rebuild
    public TntRunGame() { super("tntrun"); }
    @Override protected int mapVersion() { return MAP_VERSION; }
    @Override protected Blueprint blueprint() { ... }     // OFF the main thread: pure computation only
    @Override public Location visitLocation() { return new Location(world, 0.5, 120, 40.5, 180f, 30f); }
    ... ArenaGame hooks ...
}
```

## 3. BaseGame (abstract, `implements GameMode, Listener`)

Lifecycle done for you: `enable()` creates/loads the void world `worlds.<id>` (config; default `xmas_<id>`,
SNOWY_PLAINS everywhere, game rules, fixed time, snowfall), claims it for the protections, registers the listener,
then checks `plugins/XmasGames/maps.yml`: if the built version != `mapVersion()` (or the world was recreated) it
clears the previous build's bounds and builds your map through `BuildQueue` (joins refused with
"<game> is building its map..." meanwhile). `disable()` restores every player, cancels your tasks, unregisters
listeners and removes your spawned entities. Fields: `protected XmasGames plugin; protected World world;`

**Must implement**

| Signature | Notes |
|---|---|
| `protected abstract int mapVersion()` | return your `static final int MAP_VERSION` |
| `protected abstract Blueprint blueprint()` | the whole map, **runs async**: Blueprint/Shapes/Decor/Palette only, never `world`, entities or players |
| `protected abstract boolean onJoin(Player p)` | (BaseGame only; ArenaGame does it) map is ready, player is in no other game. Usually `if (!prepare(p, start)) return false;` then give items. `false` = refused (send your own message) |
| `protected abstract void onLeave(Player p, LeaveReason r)` | (BaseGame only) stop their run, hide bars. Stash restore / Leave item / titles / un-isolate happen after it automatically |
| `public abstract Location visitLocation()` | admin viewpoint; also becomes the world spawn |

**Optional hooks** (all have defaults)

| Signature | Default |
|---|---|
| `protected void onEnable()` | after world + listener, before the map check |
| `protected void onMapReady(boolean freshlyBuilt)` | map ready (also on every start). **Spawn TextDisplays/Villagers here with `spawn(...)`** |
| `protected void onDisable()` / `onReload()` / `beforeRebuild()` | plugin disable (players already restored) / `/xmas reload` / before `/xmas rebuild` (players already out) |
| `protected CompletableFuture<Void> buildMap(World w)` | `BuildQueue.build(w, this::blueprint, perTick)`. Override for multi-step builds (chain several `paste`s) |
| `protected long worldTime()` / `boolean snowing()` / `Biome biome()` / `String worldName()` | config `time` (6000) / `snowing` (true) / SNOWY_PLAINS / `worlds.<id>` |
| `protected Material iconMaterial()` / `List<Component> statusLines(Player viewer)` | config `icon` or SNOWBALL / "building", "N playing now" |
| `public org.bukkit.GameMode playerGameMode()` | ADVENTURE (what `prepare` sets) |
| `public String topStat()` | `Stats.WINS`; solo timed games return `Stats.BEST_MS` (menu + `/xmas top` + stats lines) |
| `public boolean hasFinished(Player)` | false. Solo games return true while the player's run is over and they only wait out the finish delay: a join then (a "play again" link, the menu) sends them home with `FINISHED` first and joins, instead of "already in a game" (Chimney Drop, Santa's Sneak) |
| `public DamagePolicy damagePolicy()` | `DamagePolicy.NONE` (§6) |
| `public BuildPolicy buildPolicy()` | `BuildPolicy.NONE` (§6) |
| `public boolean allowDrop(Player, ItemStack)` / `allowPickup(Player, Item)` | false |
| `public boolean allowInteract(Player, Block)` | false: doors, trapdoors, buttons, chests, pressure plates all locked |
| `public void forceStart(CommandSender)` | BaseGame: "single player" message; ArenaGame: starts now |

**Helpers**

```java
String name()                                  // display name (MiniMessage) from menu.games.<id>.name
String key(String suffix)                      // "<id>.<suffix>" message key
List<Player> players(); int playerCount(); boolean isPlaying(Player)
boolean prepare(Player p, Location at)         // stash save (to disk FIRST) + clear + playerGameMode() + teleport (off vehicles,
                                               // passengers ejected); false (stash failed, or teleport refused: all put back) = refuse the join
void giveLeaveItem(Player p)                   // red bed "Leave Game" in hotbar slot 9 (index Items.LEAVE_SLOT = 8)
void broadcast(String key, String... kv)       // Msg.send to every player of this game
BukkitTask every(long periodTicks, Runnable r) // main thread, cancelled on disable, exceptions logged (not rethrown)
BukkitTask later(long delayTicks, Runnable r)
void listen(Listener l)
<T extends Entity> T spawn(Location at, Class<T> type, Consumer<T> setup)  // tagged + removed on rebuild/disable/next boot
void despawn(Entity e)
void isolate(Player p); void showAll(Player p) // hide players of this game from each other (solo runs); undone on leave
void celebrate(Player p)                       // harmless fireworks + win jingle
Stats stats(); boolean recordBest(Player p, long ms)   // true = new personal best
CompletableFuture<Void> paste(Blueprint bp)    // priority paste into this world (resets), main thread
void runMain(Runnable r); Logger log()
ConfigurationSection config()                  // your config section (top-level key = id), never null
int cfgInt(path, def); long cfgLong; double cfgDouble; boolean cfgBool; String cfgString; List<String> cfgStringList(path)
boolean isReady(); boolean isBuilding(); World world(); String id()
```

Solo games do their own bookkeeping: `stats().addPlay(p, id())`, `recordBest(p, ms)`,
`Rewards.give(id(), Rewards.COMPLETE, p)`, then `plugin.games().leave(p, LeaveReason.FINISHED)` to send them home
(it calls your `onLeave`, restores and teleports back). Calling `Rewards.give` while the player is still in the game is
correct: the core owes the reward and pays it the tick after the stash restore (or after the next join).

## 4. ArenaGame (abstract, extends BaseGame)

State machine `ArenaState`: `WAITING → COUNTDOWN → RUNNING → ENDING → RESETTING → WAITING`.

1. Join = `prepare(p, lobbySpawn())` + Leave item + boss bar; `onLobbyJoin(p)`. Joining during RUNNING/ENDING/RESETTING = queued in the lobby for the next round.
2. `min-players` waiting → COUNTDOWN `lobby-countdown` s (30; cut to `full-countdown` 10 at `max-players`), boss bar, titles on 5-4-3-2-1, chat every 10 s. Falls back to WAITING if players leave (unless force-started).
3. RUNNING: up to `max-players` lobby players are cleared (`roundGameMode()`), teleported round-robin to `spawnPoints()`, get `prepareKit(p)` + Leave item, `stats.plays+1`; `onRoundStart(players)`; then `go-countdown` s of titles (5) → GO title, `isGo()` = true, `onGo()`, then `onTick(tick)` every tick (tick 0 = GO).
4. Every tick while RUNNING: alive player `y < deathY()` → `eliminate(p, "fell")`; `!inBounds(loc)` → `eliminate(p, "out")`. Lobby players outside `inLobby()` are put back; spectators outside `spectatorInBounds()` go back to `spectateSpot()`.
5. `eliminate(p, cause)`: inventory cleared (Leave item kept), SPECTATOR at `spectateSpot()`, title "Eliminated! You lasted 1m 12s", sound, broadcast (`<id>.eliminated-<cause>` if that key exists, else `arena.eliminated`), `onEliminated(p, cause)`, reward `play`. If the round goes on, `arena.spectating` tells them `/xmas leave` (clickable; a spectator can't use the Leave bed). Leaving mid-round = elimination. Causes used: `fell`, `out` (core), `perch` (TNT Run, Spleef).
6. Last alive wins (solo force-start: ends when that player is out, "You lasted ..."). Winner: titles, harmless fireworks, jingle, broadcast, `stats.wins+1`, rewards `win` + `play`. The "<player> Wins!" title goes only to the round's players and spectators, not to people queued in the lobby. `onRoundEnd()` is called as soon as the round ends (stop your floor removal there).
7. ENDING `ending-seconds` (6) → everyone in the round is restored home → RESETTING: `resetArena(done)` → WAITING (the queue starts the next countdown). If `done` is not called within 90 s the lobby reopens anyway.
   On every server start (map already built) `resetArena` also runs once before the lobby opens.

**Must implement**

```java
protected abstract Location lobbySpawn();               // waiting lobby (see the arena from it)
protected abstract List<Location> spawnPoints();        // round start spots (used round-robin)
protected abstract Location spectateSpot();             // eliminated players watch from here
protected abstract boolean inBounds(Location l);        // false -> alive player eliminated ("out")
protected abstract double deathY();                     // below -> eliminated ("fell")
protected abstract void onRoundStart(List<Player> players);
protected abstract void onTick(int tick);               // every tick after GO
protected abstract void onRoundEnd();
protected abstract void resetArena(Runnable done);      // usually paste(floorsBlueprint()).whenComplete((v, e) -> done.run());
protected abstract void prepareKit(Player p);           // inventory already empty; keep slot 9 free
```

**Optional:** `onGo()`, `onEliminated(Player, String cause)`, `onLobbyJoin(Player)`, `onPlayerLeave(Player, LeaveReason)`,
`org.bukkit.GameMode roundGameMode()` (ADVENTURE; Spleef: SURVIVAL), `boolean inLobby(Location)` (40 blocks / 8 below the
lobby spawn), `boolean spectatorInBounds(Location)` (90 blocks of the spectate spot).

**Queries / actions:** `ArenaState state()`, `boolean isGo()`, `long elapsedMs()`, `List<Player> alivePlayers()`,
`spectators()`, `lobbyPlayers()`, `participants()`, `boolean isAlive(Player)`, `isSpectator(Player)`, `isInLobby(Player)`,
`int roundSize()`, `int minPlayers()`, `int maxPlayers()`, `void eliminate(Player)`, `void eliminate(Player, String cause)`,
`String akey(String suffix)` (= `<id>.<suffix>` if it exists, else `arena.<suffix>`).

Settings (your section first, then global `arena:`): `min-players`, `max-players`, `lobby-countdown`, `full-countdown`,
`go-countdown`, `ending-seconds`. Messages: any `arena.*` line can be overridden as `<id>.*` in your messages section.

## 5. Players, leaving, stash

- `LeaveReason`: `COMMAND` (/xmas leave), `ITEM` (Leave bed), `QUIT`, `DEATH`, `WORLD_CHANGE`, `FINISHED`, `STOPPED`, `REBUILD`, `DISABLE`.
  `teleportBack()` is false for QUIT and WORLD_CHANGE.
- `GameManager` (`plugin.games()`): `boolean join(Player, String id)`, `boolean leave(Player, LeaveReason)`, `GameMode modeOf(Player)`,
  `boolean isInGame(Player)`, `GameMode mode(String id)`, `boolean isEnabled(GameMode)`, `static String gameName(String id)`.
  One game per player. A join while in another game first leaves it when the player is only waiting in an arena lobby,
  spectating after being knocked out, or `hasFinished` (then owed rewards are paid at once); anyone alive in a round or
  on a solo run is refused ("already in a game"). `String joinRefusal(Player)`: a messages key when the player may not
  join from where they are (`join.worlds`, `join.busy-marks`; checked by `join` before anything is saved), else null.
  `boolean heldByOther(Player)`: a `join.busy-marks` mark is on them (another plugin's game holds their things; admins
  too). `boolean barTaken(Player)`: a `join.quiet-marks` mark is on them (another plugin's action-bar line; send none
  of yours outside a game). A join is also refused while the player's stash still waits to come back.
  While a player is in a game or on a visit they carry the Bukkit metadata mark `join.mark` (`xmasgames.game`).
  It routes quit/kick, death (keep inventory, then leave), world change, plugin disable and the Leave item to `leave`.
- `PlayerStash` (`plugin.stash()`): `prepare` writes `plugins/XmasGames/stash/<uuid>.yml` (inventory incl. armour/offhand as
  `serializeAsBytes` Base64, xp, health, food, saturation, game mode, location, effects except never-ending ones, flight,
  speeds, fire, fall) **before** clearing. `restore(p, teleport)` puts it all back, adds every item without the game-item
  mark that reached the player meanwhile (what doesn't fit is owed in `stash/owed/`), saves the player's data and
  deletes the file (safe to call twice; the data is saved on a plugin disable too). While `heldByOther` is true it
  applies nothing: the file is marked `elsewhere` and restored (teleported back) once the player is out of that game,
  and after a restart 40 ticks after the join, behind that plugin's own give back. `has(p)` stays true meanwhile. `keepIncoming(Player)`: call it before clearing a player's game inventory
  mid-game (ArenaGame does at round start and knock-out) so such items are written into the file first (owed
  instead when the file can't be read or written, so your clear never takes them).
  Owed items are given every 2 s, only while the player is out of every game (ours, and `joinRefusal` != null:
  another plugin's `join.busy-marks` mark or a world outside `join.worlds`), with a crash-safe `giving` journal +
  token in the player's data (never given twice, never lost); never dropped (held in memory if no file can be written).
  Quit mid-game: everything but the location is restored at once; the next join teleports them back.
  Crash: the file is restored on the next join; an unreadable file goes to `stash/failed/`, never applied (the player
  loses the game items and gets SURVIVAL, no flight, default speeds, then the main spawn).
  `static void clear(Player, org.bukkit.GameMode)` resets a player in place.
  `static boolean moveTo(Player, Location)` teleports off vehicles / without passengers, true when they arrived.
  **Never clear a player's inventory before `prepare` succeeded.**
- `Items`: `LEAVE_SLOT` (8), `leaveItem()`, `isLeaveItem(ItemStack)`, `giveLeaveItem(Player)` (it can't be dropped, moved or
  swapped; right-click leaves), `named(Material, Component, List<Component>)`, `named(Material, nameKey, loreKey, kv...)`,
  `tag(ItemStack, String)` / `tagOf(ItemStack)` (a PDC string, e.g. which house a present is for).
  Every `named` item carries the game-item mark (`isGameItem(ItemStack)`): **make every kit item with `named`**, or the
  restore treats it as the player's own and they keep it.

## 6. Protections (GameWorldListener, every xmas world)

Cancelled at `EventPriority.LOW` unless your policy allows it: all damage (also void/fall/fire), hunger loss, explosions,
TNT priming, fire, leaf decay, **all block physics**, fading/melting/forming (snow and ice never melt), liquid flow, growth,
creature spawns (only entities tagged by this plugin's `spawn` pass as CUSTOM/DEFAULT, so other plugins' NPCs
stay out; a plugin that un-cancels its own spawn later, like PetMCPets' pets, still gets in; `/summon` and spawn eggs
are allowed for admins), non-player entities teleporting in from another world,
portals, beds, ender pearls, item drops/pickups, block break/place, buckets, item frames / armour stands, and
right-click use of blocks. Plugin fireworks never hurt anyone anywhere. Weather: snowfall follows the game's `snowing`
(a `weather clear` is cancelled), thunder never starts.

For players in a game (any phase): commands outside `protections.allowed-commands` (or a non-empty
`<id>.allowed-commands`; an empty one means the global list; message `<id>.command-blocked` if it exists, else
`general.command-blocked`) are cancelled unless `xmas.admin`, except `/xmas` and its aliases, which always work; no
inventory opens except CRAFTING / PLAYER / the `/xmas` menu; game items can't be clicked into another inventory;
`protections.blocked-effects` (speed, jump_boost, slow_falling, levitation, dolphins_grace) are refused when added or
changed (other plugins' pets re-add theirs every tick; they come back after the leave, which unbinds before the restore).

```java
@FunctionalInterface interface DamagePolicy { boolean allow(Entity victim, EntityDamageEvent e);   NONE, ALL }
interface BuildPolicy { default boolean canBreak(Player, Block); default boolean canPlace(Player, Block);
                        NONE; static BuildPolicy of(BiPredicate<Player,Block> canBreak, BiPredicate<Player,Block> canPlace) }
```

Example (Spleef): `public BuildPolicy buildPolicy() { return BuildPolicy.of((p, b) -> isGo() && isAlive(p) && isFloor(b), (p, b) -> false); }`.
Allowed breaks never drop items. Your own `@EventHandler` at NORMAL+ sees the cancelled event and may `setCancelled(false)`.
Game code that changes blocks itself (`block.setType(..., false)` / `setBlockData(data, false)`) is never blocked.

## 7. Messages and feedback

`messages.yml` (MiniMessage). Your lines go between `# --- <id> ---` and `# --- end <id> ---` under a top-level `<id>:` key.
Palette: red `#E23C3C`, green `#3FBF5F`, gold `#F2C14E`, ice `#9ED8F5`, white `#FFFFFF`, grey `#7A8794`; Title Case names,
`»` is the only separator, numbers `Msg.num(1234)` = "1.2K", times `Msg.time(72000)` = "1m 12s", `Msg.timeExact(ms)` = "1m 12.34s".
Every player-visible line must come from messages.yml.

```java
Msg.send(CommandSender, String key, String... kv)        // prefix + line; kv pairs fill <placeholders>; blank line = not sent
Msg.sendRaw(...); Msg.broadcast(Collection<? extends Player>, key, kv...)
Msg.title(Player, String titleKey, String subKey, int fadeIn, int stay, int fadeOut, String... kv)  // ticks; null key = empty
Msg.title(Player, titleKey, subKey, kv...)               // 5/30/10
Msg.actionBar(Player, key, kv...)
Component Msg.component(key, kv...); Msg.item(key, kv...) (non-italic); List<Component> Msg.lore(key, kv...) (list key)
boolean Msg.has(key); String Msg.raw(key); String Msg.escape(playerText); String Msg.plain(mini)
```

`Sfx` (all vanilla): `click`, `countdown(p, secondsLeft)`, `go`, `join`, `eliminated`, `otherEliminated`, `fail` (Splat), `success`
(level done / delivered), `spotted`, `error`, `win`, `jingle`, `santa` (NPC click), `play(p, Sound, vol, pitch)`, `at(Location, Sound, vol, pitch)`.
`play` / `at` use the **Players** sound slider; overloads `play(p, Sound, SoundCategory, vol, pitch)` / `at(.., SoundCategory, ..)`
pick another. The win toast and the Jingle Bells tune are on Jukebox/Note Blocks (`RECORDS`), `spotted` on Master on purpose.
`Fx.celebrate(Location, int bursts, double spread)`, `Fx.firework(Location, FireworkEffect, int power)` (harmless).
`GameBar(Component, BossBar.Color)`: `set(Component, float)`, `colour`, `show(p)`, `hide(p)`, `hideAll()` (boss bar = main timer,
action bar = live info). `Timers.countdown(int seconds, IntConsumer each, Runnable done)` (`remaining()`, `setRemaining`, `cancel()`),
`Timers.later/repeat/nextTick` (prefer the game's `later/every`, which are cancelled on disable).

## 8. Stats, rewards, config, map versions

- `Stats` (`plugins/XmasGames/stats.yml`): `PLAYS`, `WINS`, `BEST_MS`; `get(UUID, game, field)`, `add(Player, game, field, n)`,
  `addPlay`, `addWin`, `best(UUID, game)` (-1 = none), `recordBest(Player, game, ms)`, `top(game, field, n)` → `List<Entry(uuid, name, value)>`.
- `Rewards.give(String game, String kind, Player)` with `Rewards.WIN | PLAY | COMPLETE`: runs `rewards.<game>.<kind>` console commands
  when `rewards.enabled` (off by default). While the player is in a game or has a stash, the reward is owed instead
  (`stats.yml` `<uuid>.<game>.reward-owed-<kind>`) and `Rewards.payOwed(Player)` runs it once their own things are back
  (BaseGame.leave, next tick, except QUIT and DISABLE; 2 s after the next join; 2 s after the plugin enables for players
  already online). At most 5 of one kind are paid at once; owed rewards lapse if `rewards.enabled` is off by then.
  Item and XP rewards are therefore safe. There is no cooldown or daily limit.
- Teleports into a game world from elsewhere are refused unless the player is in that world's game, visiting, or has
  `xmas.bypass` (child of `xmas.admin`); respawns there go to the main spawn, and so does anyone who arrives some other way
  or stays after losing op / the bypass (checked every 2 s; `/xmas bypass` only counts while the player still has `xmas.admin`).
  A game's own `prepare()` teleport passes because `BaseGame.join` adds the player before `onJoin`.
- `config.yml`: your keys between `# --- <id> ---` / `# --- end <id> ---` under top-level `<id>:`. Core-read keys there:
  `time`, `snowing`, `icon`, and for arenas the arena settings above. Read with `config()` / `cfgInt(...)`.
- Map versions: `plugins/XmasGames/maps.yml` (`Maps`, `plugin.maps()`): `builtVersion(id)`, `needsBuild(id, version[, world])`,
  `markBuilt(id, version, world, bounds)`, `invalidate(id)`, `bounds(id)`. BaseGame does all of it. A rebuild first sets the
  **whole bounding box of everything pasted in your world** to air, so keep the map in one region.

## 9. build/: Blueprint, BuildQueue, Shapes, Decor, Palette, Dir, Pattern, Pos

All coordinates are absolute world block coordinates. Nothing in `build/` touches a World except `BuildQueue`.

```java
Blueprint bp = new Blueprint();                       // Long2Object map of packed xyz -> BlockData (y -2048..2047)
bp.set(x, y, z, BlockData | Material | "minecraft:spruce_leaves[persistent=true]" | Pattern);   // later set wins; AIR carves
bp.setIfAbsent(...); bp.replace(...)  /* only over non-air */; bp.get/has/solid/is(x,y,z[,Material]); bp.remove(x,y,z)
bp.fill(x1,y1,z1, x2,y2,z2, BlockData|Material|Pattern); bp.merge(other, dx, dy, dz); bp.forEach((x,y,z,d) -> ...)
bp.count(); bp.bounds() /* max exclusive */; bp.minX()..maxZ()
```
Leaves are always stored `persistent=true`. Don't change a Blueprint after handing it to BuildQueue. Don't mutate shared
`BlockData` constants (clone first).

```java
CompletableFuture<Void> BuildQueue.paste(World, Blueprint[, int blocksPerTick[, boolean priority]])  // main thread; future completes on main
CompletableFuture<Void> BuildQueue.build(World, Supplier<Blueprint> makerRunsAsync, int blocksPerTick)
CompletableFuture<Void> BuildQueue.clear(World, BoundingBox, boolean priority)    // non-air -> air
int BuildQueue.defaultPerTick(); boolean BuildQueue.isBusy(World)
```
One shared queue: `build.blocks-per-tick` (60k) and `build.max-ms-per-tick` (10 ms in the shipped config, 25 if the key is
missing) per tick, chunks loaded async and
ticketed, `setBlockData(data, false)` (no physics), progress logged at 25/50/75% for big jobs, priority jobs (resets) first.
It refuses any world that is not an xmas world.

`Pattern` (`BlockData at(x,y,z)`, null = skip): `Pattern.of(d)`, `random(seed, List<BlockData>)`, `sprinkle(seed, main, accent, chance)`,
`bandsY(w, d...)`, `diagonal(w, d...)` (candy stripes), `stripesX/stripesZ(w, d...)`, `checker(size, a, b)`.

`Shapes` (each with a `Pattern` and a `BlockData` overload): `box`, `hollowBox`, `walls` (corners any order);
`disc(bp, cx,y,cz, r, p)`, `ring(.., rOuter, rInner, p)`, `cylinder(.., r, height, p)`, `tube(.., r, thickness, height, p)`,
`cone(.., r, height, p)`, `roundedSquare(bp, cx,y,cz, half, corner, p)`, `star(bp, cx,y,cz, rOuter, rInner, points, rotation, p)`,
`inCircle`, `inStar`; `sphere(bp, cx,cy,cz, r, p, hollow)`, `ellipsoid(.., rx,ry,rz, p, hollow[, yMin, yMax])`;
`linePoints/line(bp, x1,y1,z1, x2,y2,z2, p)`, `catenary(Pos a, Pos b, sag)` → `List<Pos>` / `catenary(bp, a, b, sag, p)`;
`scatter(Random, x1,z1,x2,z2, count, minDist)` → `List<int[]{x,z}>`, `circlePoints(cx, cz, r, count, startRad)`;
deterministic `hash(seed,x,y,z)`, `rand01(seed,x,y,z)`, `noise2(seed, x, z, scale)`. Fractional radii (e.g. 9.5) give rounder circles.

`Decor` (deterministic per seed; (x,y,z) = the ground block the object stands on unless noted):

| Call | What |
|---|---|
| `christmasTree(bp, x,y,z, height, seed)` | spruce trunk, jagged snowy tiers of persistent leaves, baubles, a spiral string of light bulbs, lanterns (h≥10), gold star (5x5 at h≥14, 7x7 at h≥28) |
| `presentsAround(bp, x,y,z, radius, count, seed)` | a ring of presents (under a tree) |
| `present(bp, x,y,z, w,h,d, Material box, Material ribbon)` / `present(.., Random)` | min corner; ribbon bands + bow (carpet bow on ≤2x2) |
| `candyCane(bp, x,y,z, height, Dir hookFacing, thickness 1-4)` | diagonal red/white stripes, curved hook |
| `snowman(bp, x,y,z, scale 1-5, Dir facing)` | 3 balls, coal face, carrot, scarf, buttons, stick arms, top hat (13 tall at scale 1, 20 at scale 2, about +7 per step) |
| `lampPost(bp, x,y,z, height)` / `lampPost(.., height, Dir hook)` | candy post + holly + gold + lantern / hooked with a hanging lantern |
| `stringLights(bp, Pos from, Pos to, sag, seed[, every])` / `(bp, x1,y1,z1, x2,y2,z2, sag, seed)` | catenary of coloured light bulbs on a chain wire (every 2 by default) |
| `gingerbreadHouse(bp, x,y,z, w,d,h, Dir door, seed)` | min corner; icing trim, candy corners, lit windows, striped roof + gumdrops, eave lights, wreath, chimney smoke |
| `cabin(bp, x,y,z, w,d,h, Dir door, seed)` | min corner; log cabin, open doorway, lantern posts, rug, snowy roof, stone chimney smoke |
| `int ornamentBall(bp, cx,cy,cz, r, Material colour)` | centre; hollow bauble, gold band with glowing gems (opaque colours, r ≥ 3), glowing core (glass colours), gold cap + chain; returns the hook's top y |
| `wreath(bp, x,y,z, Dir facing)` | centre; vertical ring of leaves, berries, lights, bow and bell |
| `snowGround(bp, x1,z1, x2,z2, y, seed)` | snow blocks at y + drifts of snow layers + mounds (no powder snow) |
| `iceSpike(bp, x,y,z, length, hanging, seed)` / `iceSpikes(bp, cx,y,cz, spread, count, maxLength, hanging, seed)` | packed/blue ice spikes or stalactites |
| `star(bp, x,y,z, String[] rows)` | pixel star in both vertical planes (`X` gold, `O` glowstone) |

`Palette`: `of(String state)` (cached, async-safe, namespace optional), `of(Material)`, `first(String...)`, `persistent(BlockData)`,
`stairs(id, Dir facing, upsideDown)`, `snowLayer(1-8)`, `axis(id, 'x'|'y'|'z')`, `chain(axis)`, `light(level)` (invisible light block),
`pick(List, Random)`, `ribbonFor(Material box, Random)`; constants `AIR, SNOW_BLOCK, SNOW, PACKED_ICE, BLUE_ICE, ICE, SPRUCE_LEAVES,
DARK_OAK_LEAVES, SPRUCE_LOG, SPRUCE_WOOD, STRIPPED_SPRUCE_LOG, SPRUCE_PLANKS, DARK_OAK_PLANKS, SPRUCE_FENCE, DARK_OAK_FENCE, RED, WHITE,
GREEN, LIME, BLACK, ORANGE (concretes), GOLD, QUARTZ, RED_WOOL, WHITE_WOOL, BROWN_TERRACOTTA, WHITE_TERRACOTTA, BRICKS, STONE_BRICKS,
COBBLESTONE, COAL_BLOCK, GLOWSTONE, SEA_LANTERN, SHROOMLIGHT, OCHRE/VERDANT/PEARLESCENT_FROGLIGHT, LIGHT (level 15), LANTERN,
HANGING_LANTERN, CHAIN, END_ROD_UP, CAMPFIRE, YELLOW_GLASS, GLASS, CARVED_PUMPKIN, WATER`; lists `LIGHTS`, `ORNAMENTS` (BlockData),
`BALL_COLOURS`, `PRESENT_BOXES`, `RIBBONS` (Material).

`Dir` (`NORTH/EAST/SOUTH/WEST`, aliases `N/E/S/W`): fields `dx`, `dz`, `yaw`, `face`; `right()`, `left()`, `opposite()`, `id()`/`state()`
("north"), `axis()` ("x"/"z"), `alongX()`, `localX(right, forward)`, `localZ(right, forward)`, `x(x, forward, right)`, `z(z, forward, right)`,
`fromYaw(float)`, `of(BlockFace)`, `toward(fromX, fromZ, toX, toZ)`. `Pos(x, y, z)` record: `of`, `add`, `distance`.

Map rules: leaves always persistent; no gravity blocks (sand, gravel, concrete powder, anvils); water only as sources that can't
flow into air (flow is also cancelled); light generously (`Palette.light(15)` blocks are invisible); nothing outside your own world.
