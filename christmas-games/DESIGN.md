# Christmas Games: design spec

Owner's brief (2026-12-01): four Christmas event game modes, each with its own fully built map.
1. **TNT Run**, snow-themed, works like Hypixel's TNT Run.
2. **Spleef**, Christmas-themed.
3. and 4. **Two single-player modes**: you can win alone, with no other players needed. They are Christmas-themed and based on Hypixel modes.

Picks for 3 and 4:
- **Chimney Drop** is a dropper, like Hypixel Arcade's Dropper. You fall down five Christmas shafts and land in the water at the bottom.
- **Santa's Sneak** is a stealth delivery game, like Hypixel's holiday Santa Simulator. You drop down chimneys and leave presents under every tree without the kids seeing you.

The names, maps and art are our own. Only the mechanics follow the Hypixel genres.

Everything is one self-contained Paper plugin, **XmasGames** (display name "Christmas Games"):
- No other plugins are needed.
- Every map is built **by code** inside the plugin, in its own void world.
- It runs on **Paper 26.2**, Java 25 (`io.papermc.paper:paper-api:26.2.build.132-stable`, `api-version: '26.2'`).

## 1. Layout

```
christmas-games/
  DESIGN.md  README.md  build.gradle.kts  settings.gradle.kts  gradlew(.bat) gradle/wrapper/*  build.ps1
  src/main/resources/plugin.yml  config.yml  messages.yml
  src/main/java/net/petsmc/xmas/
    XmasGames.java                 plugin main: loads config/messages, registers games from GameRegistry, commands, listeners
    core/   GameMode.java  GameManager.java  ArenaGame.java  ArenaState.java  LeaveReason.java
            PlayerStash.java  Msg.java  Sfx.java  Stats.java  Rewards.java  Menu.java  XmasCommand.java
            WorldUtil.java  VoidGenerator.java  GameWorldListener.java  Timers.java
    build/  Blueprint.java  BuildQueue.java  Shapes.java  Decor.java  Palette.java  Dir.java
    games/tntrun/   TntRunGame.java  TntRunMap.java
    games/spleef/   SpleefGame.java  SpleefMap.java
    games/dropper/  ChimneyDropGame.java  DropperLevels.java (+ one class per level if it helps)
    games/sneak/    SantaSneakGame.java  SneakVillage.java  Watcher.java
```

Package ownership is strict:
- One agent owns `core/` + `build/` + resources skeleton.
- Each game agent owns only `games/<id>/` and its own section in `config.yml` / `messages.yml`.
  - These sections are marked `# --- <id> ---`.
  - Edit only between your own markers.

## 2. Core API (what `core/` and `build/` provide)

### GameMode (interface, one per mode)

```java
String id();                      // "tntrun" | "spleef" | "dropper" | "sneak"
void enable(XmasGames plugin);    // create/load world, build the map if missing or outdated (map version), register listeners
void disable();                   // end everything, every player restored (called on plugin disable)
boolean join(Player p);           // false (+ message) when it can't
void leave(Player p, LeaveReason reason);   // remove from game, restore stash (QUIT: restore what is possible, see stash)
boolean isPlaying(Player p);      // includes spectators/waiting
ItemStack menuIcon(Player p);     // icon + lore for the /xmas menu (status line: waiting players, your best)
void forceStart(CommandSender s); // admin: start now (solo allowed; arena games end when that player is out)
void stop(CommandSender s);       // admin: end current game(s), restore everyone, reset map
void rebuild(CommandSender s);    // admin: rebuild the whole map from code (players removed first)
Location visitLocation();         // admin /xmas visit <id>: a nice viewpoint over the map (spectator use)
```

### GameManager
- Holds the registered modes: `GameRegistry` lists class names, and each is instantiated by reflection. A missing class logs a warning and is skipped, so a game can be developed alone.
- Holds `Map<UUID, GameMode>` (one game per player).
- `join(p, id)` refuses when the player is already in a game.
- Routes quit, kick and plugin disable to `leave`.

### ArenaGame (abstract, shared by TNT Run and Spleef)

The state machine is WAITING → COUNTDOWN → RUNNING → ENDING → RESETTING → WAITING.

**Lobby and countdown**
- The lobby spawn and the arena spawn points come from the subclass.
- Countdown starts when `min-players` are waiting:
  - 30 s, cut to 10 s at `max-players`;
  - a title on 5-4-3-2-1;
  - a boss bar during the lobby countdown.
- Players teleport to spread spawn points.
- `onGo()` then gives a short countdown with titles and the GO title.

**Running**
- `onTick()` runs every tick.
- `eliminate(p, cause)`:
  - the player becomes SPECTATOR at the spectate point and stays inside the arena bounds;
  - a broadcast goes to the game's players;
  - the player keeps watching and can `/xmas leave`.

**Winning and the end of a round**
- The last one alive wins. In a solo force-start the round ends when that player is out ("You lasted 1m 12s").
- Winner: title, fireworks (they can't hurt anyone), sound and a chat broadcast to the game.
  - Rewards run via `Rewards.give(id, "win" | "play", p)`.
  - Stats `wins` and `plays` are updated.
- After `ENDING` 6 s, everyone is restored and the game moves to RESETTING.
- `resetArena(Runnable done)` (subclass) rebuilds only the floors through `BuildQueue`, then WAITING.

**Players**
- Joining while RUNNING puts you in the queue for the next round, in the waiting lobby.
- Leaving mid-game counts as elimination.

**Hooks the subclass implements:** `lobbySpawn()`, `spawnPoints()`, `spectateSpot()`, `inBounds(Location)`, `deathY()`, `onRoundStart(List<Player>)`, `onTick(int tick)`, `onRoundEnd()`, `resetArena(Runnable)`, `prepareKit(Player)`.

### PlayerStash (crash-safe)

**`save(Player)`**
- Saves: inventory, armour, offhand, ender-chest untouched, xp+level, health, food, saturation, gamemode, location (the ground below when riding, gliding or falling), potion effects (not never-ending ones: plugins such as pets give those back themselves; `stash.keep-infinite-effects`), allowFlight/flying, walk/fly speed, fire ticks, fall distance.
- Items are written as `ItemStack.serializeAsBytes` Base64 to `plugins/XmasGames/stash/<uuid>.yml`, **before** anything is cleared. The file is flushed to disk and moved into place whole; its last key `end` marks it complete.

**`prepare(Player, GameMode mode, Location at)`**
- Only from `join.worlds` and never while a `join.busy-marks` mark of another plugin's game is on the player (checked by `GameManager.join` before anything is saved).
- Saves, puts a token matching the file in the player's own data, then clears the inventory and effects, sets full health and food, sets ADVENTURE (or the mode's choice), and teleports (off any vehicle, a held pet put down). A refused teleport puts everything back at once and refuses the join.

**Restoring**
- `restore(Player)` puts everything back, gives back on top any item without the game-item mark that reached the player during the game (store deliveries, crate keys; items that don't fit are owed in `stash/owed/<uuid>.yml`), teleports to the saved location, saves the player's data, then deletes the file.
- Live inventory items count as "new" only when the player's data carries the file's token (after a crash with data saved before the game, the old inventory must not be added twice). Items that arrive before a round start or a knock-out clear are written into the file (`incoming`) first; when the stash file can't be read or written they are owed instead, never cleared.
- Owed items are given every 2 s once there is room and the player is out of every game: ours (in a game, on a visit, a stash file, a game world) and other plugins' (`GameManager.joinRefusal`: a `join.busy-marks` mark, or a world outside `join.worlds`), whose own restore would overwrite them. A give is journalled: items are added, the file is rewritten with what is left plus `giving` (what was given) and a token (a failed write puts the inventory back: nothing given), the token goes into the player's data and the data is saved, and only then is `giving` removed. A `giving` found later is dropped when the player's data carries its token and given again when it does not, so neither a failed rewrite nor a crash gives twice or loses anything.
- Owed items are never dropped (pickups are cancelled in the game worlds): if the owed file can't be written they are held in memory, retried every 2 s (file, else straight into the inventory once out), and logged as Base64 for staff; plugin disable makes one last try.
- The player's data is saved before the file is deleted on every restore, a plugin disable included (`isEnabled()` is already false in `onDisable`, and a server stop saves players only after every plugin has disabled).
- While another plugin's game holds the player (a `join.busy-marks` mark: a Snow Spleef queue can pull staff out of our games) a full stash is not applied, because that game's round clear or its own give back would wipe it. The file gets `elsewhere: true` (before `end`) and `restoreWaiting` (every 5 ticks) restores it, with the teleport back, once no such mark is on the player; joins and owed items wait meanwhile. A visit (inventory untouched) never waits.
- On join (`PlayerJoinEvent`), a stash file that still exists (crash, or a quit mid-game) is restored the next tick, and the player is moved out of any xmas world. A file marked `elsewhere` is restored 40 ticks after the join instead, after the other plugin's own give back on the join (PetsSpleef: +2 ticks), which would otherwise overwrite it. A joining player without a stash file loses any game item they still carry.
- On quit mid-game, the inventory and stats are restored immediately so the player's own data saves with them. The return location stays in the file and is used on the next join.
- A file that can't be read (or was cut short) is never applied: it moves to `stash/failed/` and the log says so. The player keeps what they have minus game items (inventory, cursor, armour, offhand), is set to SURVIVAL with flight off and default walk/fly speeds, then goes to the main spawn (the same on a quit, without the teleport).

### Msg
- Uses MiniMessage. The lines are in `messages.yml`; the prefix is `<#E23C3C>❄ <#FFFFFF>Christmas Games <#7A8794>» `.
- Calls: `send(p, key, String... kv)` with `<placeholder>` pairs, `title(p, titleKey, subKey, fadeIn, stay, fadeOut, kv...)`, `actionBar(p, key, kv...)` and `component(key, kv...)`.
- Text rules:
  - Title Case names, `»` as the only separator, numbers like `1.2K` and times like `1m 12s`;
  - colours: red `#E23C3C`, green `#3FBF5F`, gold `#F2C14E`, ice `#9ED8F5`, white `#FFFFFF` and grey `#7A8794`.

### Other core pieces
- **Sfx**: small helpers for the game sounds.
- **Stats**: `plugins/XmasGames/stats.yml`, per uuid+game: `plays`, `wins`, `best-ms` and a `name` cache. It has `top(game, field, n)`.
- **Rewards**: `config.yml` `rewards.enabled` (default false) and `rewards.<game>.<win|play|complete>` as lists of console commands with `%player%`.

**Menu.** `/xmas` opens a 27-slot chest:
- the four game icons in slots 10, 12, 14 and 16, each with its description, live status and your best;
- slot 22: Close;
- a click joins.
- Use plain vanilla items and a clean layout, with no resource-pack art.

**XmasCommand.**

| Who | Commands |
|---|---|
| Everyone | `/xmas` (aliases `christmas`, `xmasgames`): `join <id>`, `leave`, `stats [player]`, `top <id>` |
| Admin (`xmas.admin`) | `forcestart <id>`, `stop <id>`, `rebuild <id or all>`, `visit <id>` (spectator teleport to `visitLocation()`, stash saved), `reload` |

Tab completion is included.

### World handling

**WorldUtil, VoidGenerator**
- `WorldUtil.voidWorld(name, Biome biome, long time, boolean snowing)`:
  - an empty chunk generator, the fixed biome everywhere (SNOWY_PLAINS for snowfall), no structures;
  - game rules: no daylight or weather cycle, no mob spawning, no fire tick, no TNT explosion block damage (`tntExplodes false` where it exists), keep inventory, no announced advancements, no immediate respawn needed;
  - the fixed time, and snow kept falling by weather storm with a long duration;
  - the world spawn is set.

**GameWorldListener**, in every xmas world:
- No hunger, no damage of any kind to players unless a game asks for it (`DamagePolicy`).
- No explosions, no TNT priming or igniting, no fire spread, no leaf decay, no block physics or fading or melting (snow and ice must never melt: `BlockFadeEvent`, `BlockFormEvent`).
- No item drops or pickups unless the game allows them, no creature spawns except plugin spawns, no portals, no bed use.
- No block breaking or placing unless `bypass` (a game-flagged admin) or the game's own handler allows it.

### build/
- **Blueprint**: an in-memory `Map<Long, BlockData>` keyed by packed xyz. It has `set(x,y,z, BlockData | Material | String blockStateString)`, `get`, `fill`, the bounds and the count. Strings go through `Bukkit.createBlockData("minecraft:...[...]")`, cached.
- **BuildQueue**: `CompletableFuture<Void> paste(World, Blueprint, int blocksPerTick)`. It loads chunks as needed, uses `setBlockData(data, false)` (no physics), defaults to 60k blocks a tick, and logs progress every 25%.
- **Shapes**: box (solid/hollow/walls), cylinder, disc, ring, sphere/ellipsoid (solid/hollow), cone, a 3D line, a catenary (a sagging string between two points) and a noise-free "random scatter" with a seeded `Random`.
- **Decor**: Christmas primitives. All of them are deterministic for a given seed and parameterised by size and facing (`Dir`):
  - `christmasTree(bp, x,y,z, height, seed)`: spruce trunk; **persistent** spruce leaves (`spruce_leaves[persistent=true]`; leaves must ALWAYS be persistent) in jagged cone tiers; ornaments as coloured wool/concrete/glass/lantern blocks on the leaf surface; light blocks (froglights, shroomlight, glowstone, sea lantern) for string lights; a gold block and end-rod star on top.
  - `candyCane(bp, x,y,z, height, Dir hookFacing, int thickness)`: diagonal red/white stripes with a curved hook.
  - `present(bp, x,y,z, w,h,d, Material box, Material ribbon)`: a box with ribbon bands on all sides and a bow on top.
  - `snowman(bp, x,y,z, scale, Dir facing)`: stacked snow spheres, a carved pumpkin or coal/black-concrete face, buttons, stick arms (fence), hat.
  - `lampPost(bp, x,y,z, height)`: a candy-cane post and a lantern.
  - `stringLights(bp, from, to, sag, seed)`: a catenary of coloured light blocks.
  - `gingerbreadHouse(bp, x,y,z, w,d,h, Dir door, seed)`: brown/terracotta walls, white icing trim (white concrete/quartz/snow), a candy roof, lit windows, a chimney.
  - `ornamentBall(bp, cx,cy,cz, r, Material colour)`: a hollow sphere with a gold cap and a hook.
  - `wreath(bp, x,y,z, Dir facing)`.
  - `snowGround(bp, x1,z1,x2,z2, y, seed)`: snow blocks, snow layers, a few powder-snow-free mounds.
  - `iceSpikes`, `cabin`.
  - Use light blocks generously: maps must look festive and well lit. Never use gravity blocks (sand, gravel, concrete powder) or anything that updates (water flowing next to air must be source-contained).
- **Palette**: named BlockData constants and colour lists (ornaments, lights, ribbons).
- **Dir**: N/E/S/W with yaw and offset helpers.

## 3. Shared rules for every game
- Every game world is its own void world:
  - `xmas_tntrun`, `xmas_spleef`, `xmas_dropper` and `xmas_sneak` (names in config);
  - the biome is SNOWY_PLAINS, with snowfall where the game says so.
- **Map version:** each game has `static final int MAP_VERSION`. The world's PDC (or `plugins/XmasGames/maps.yml`) stores the version built. On enable, if it differs, the map is (re)built before the game opens ("<game> is building its map..."; join is refused until it is ready).
- **Building while players are on:**
  - builds are throttled by BuildQueue;
  - nothing is ever built in another world;
  - building may never crash or freeze the server for more than one tick.
- **Leaving:** any player in a game can `/xmas leave` and is fully restored. On plugin disable, everyone is restored.
- **Hotbar:** a "Leave Game" item (red bed, slot 9) is in every game's hotbar. Clicking it leaves.
- **Messages:** every message lives in `messages.yml`. Nothing a player reads is hard-coded.
- **Feedback:** sounds and titles on every important moment (start, GO, eliminated, level complete, spotted, win).
- **Timers:** boss bar for the main timer, action bar for live info.
- **No resource pack.** Vanilla blocks, items, particles and sounds only.

## 4. The games

### 4.1 TNT Run: "North Pole Plaza" (`tntrun`)

**Mechanics (Hypixel TNT Run)**
- Players run on layered floors. Each floor block has a TNT block under it.
- The block under you **and** the TNT under it vanish `remove-delay` ticks (default 8) after you touch them. This covers every block under your bounding box (x±0.3, z±0.3): a block is "touched" when you are standing on it or are within 2 blocks above it while airborne, so jumping doesn't save you.
- Standing still doesn't help.
- Fall through every layer and below `deathY` → eliminated. Last alive wins.
- **Double jumps** (default 3, `double-jumps`):
  - press jump in the air (allowFlight toggle trick: cancel the flight and boost the velocity up and forward);
  - 1 s cooldown;
  - shown as feathers in the hotbar.
- **Grace:** no blocks vanish until GO, after the 5 s in-arena countdown.
- **Meltdown:** after `meltdown-after` (default 150 s), the outer ring of every floor starts collapsing inwards 1 ring every 2 s, so rounds end.
- **Players:** min-players 2, max 16.

**Map**
- 4 floors, about 12 blocks apart. Each floor is about 1,300 blocks or more and big enough for 16 players.
- The floor shapes differ: the top floor is a big snowflake/star; the others are round or rounded squares with cut-outs.
- Each floor has its own Christmas pattern in non-gravity blocks:
  1. snow with red/green border rings;
  2. candy-cane stripes (red/white wool/concrete);
  3. gingerbread (brown terracotta with white icing lines);
  4. wrapped present (red/green with gold ribbon lines).
- TNT sits under every floor block.
- **Surroundings** (outside the floor footprint so they don't block running, but visible from every floor):
  - a ring of snowy gingerbread houses and giant Christmas trees around the arena;
  - candy-cane lamp posts, string lights across the gap, a big tree towering over one side;
  - snow-covered cliffs/backdrop, snowfall;
  - far below, an icy abyss (void) with ice-spike stalactites hanging from the floor edges.
- **Lobby:** a cosy log cabin / balcony above the top floor. Players can see the arena but can't drop in, and are teleported back if they fall.
- **Spectate:** a high point overlooking the arena.

### 4.2 Spleef: "Snow Globe" (`spleef`)

**Mechanics**
- Players get an unbreakable diamond shovel with Efficiency V. Snow floor blocks break instantly (`BlockDamageEvent#setInstaBreak`).
- Game mode SURVIVAL inside the arena; only floor blocks can be broken, with no drops.
- Each block broken gives 1 snowball (max 16 held). A thrown snowball that hits a floor block breaks it. One that hits a player knocks them back (a velocity push, no damage).
- Fall below the bottom floor → eliminated. Last alive wins.
- **Grace:** 3 s after GO before breaking is allowed.
- **Meltdown:** after `meltdown-after` (default 180 s), floors melt from the edge inwards.
- **Players:** min-players 2, max 16.

**Map**
- A giant **snow globe**: a hollow glass sphere (radius about 30, glass + light-blue stained glass sparkle) on a big wooden/gold pedestal ("Merry Christmas" lettering in blocks on the pedestal is optional).
- Inside: 3 circular snow-block floors, about 8 blocks apart, radius about 16 / 14 / 12. The floor rims are gold/ice.
- Below the floors, a miniature snowy village scene at the globe's bottom (tiny houses, trees, a frozen pond). Falling to it eliminates you; eliminate at a y above it so nobody lands on it.
- **Outside the globe:** a snowy pedestal plaza with presents, trees and lights, so the view out of the glass is festive.
- **Lobby:** a balcony at the top of the globe (inside, above the top floor), or an attached cabin.
- **Weather:** snowfall.

### 4.3 Chimney Drop (`dropper`): single player

**Mechanics (Hypixel Dropper)**
- 5 levels in order, easy → hard. Jump off the start ledge, fall, and **land in the water** at the bottom.
- **Fail:** touching ground anywhere else (`isOnGround()` and not on the start ledge or in water), or leaving the shaft bounds. Sound + "Splat!" title, then instantly back to the level's start ledge (count the fails).
- **Success:** land in water → "Level 2/5 » Ornament Drop" title, then the next level's ledge 1 s later.
- No fall damage.
- **Timer:** starts when you leave the first ledge and stops when you land in the last pool. Boss bar total time; action bar shows level and fails.
- **Finish:** win title, fireworks, personal best saved (`best-ms`), rewards `complete`, then back to where you were after 5 s (or `/xmas leave`).
- Players may run at the same time, each with their own run. Others are hidden from each other (`hide-others: true`).

**Levels** (each its own shaft; interior about 15-21 blocks across, 90-140 tall, enclosed so nobody can leave):
1. **Candy Cane Forest** (easy): big striped candy canes and peppermint discs as obstacles.
2. **Ornament Drop** (easy): giant hanging ornament balls on strings inside a huge tree trunk.
3. **Gingerbread Tower** (medium): falling through a gingerbread house tower; icing floors with holes.
4. **Present Avalanche** (medium): stacks of giant presents with narrow gaps.
5. **Santa's Chimney** (hard): a narrow brick chimney with offset openings, soot and embers. Land in the hot-cocoa (water) pot by the fireplace.

**Fairness rules (must be checked by code or by reasoning written in comments)**
- Falling physics per tick: `vy = (vy - 0.08) * 0.98` (terminal about -3.92 blocks/tick).
- Air strafe accelerates about 0.02 (0.026 sprinting) per tick, with drag 0.91, so the top horizontal speed is about 0.22-0.29 blocks/tick.
- Between two obstacle layers, the sideways move needed must be **at most half** of what is reachable in the fall time between them.
- Holes are at least 2x2 (3x3 for easy levels).
- A complete path always exists.

**Map extras**
- Each level has a start ledge with the level name as a TextDisplay and a lit, decorated top.
- Each level has a landing pool with festive rim lights.
- The shafts have windows/lights so they aren't dark.

### 4.4 Santa's Sneak (`sneak`): single player

**Story:** it's Christmas Eve. Deliver a present under every family's tree **without any kid seeing you**, or the magic is ruined.

**Mechanics (Hypixel Santa Simulator)**
- The night village is instanced: `instances` copies (default 4), one player per copy. A queue forms when all are busy.
- **Start:** you begin at Santa's sleigh on a snowy hill at rooftop height, with presents in your hotbar (one per house, named after the family) and 3 lives.
- **Houses:** 6 houses, each with a chimney. Front doors are locked: Santa only uses chimneys.
  - Climb onto the roofs: snow ramps, ladders and rooftop plank paths link the houses to the sleigh hill.
  - Drop down the 1x1 chimney (no fall damage) into the fireplace.
  - Leave the present by stepping onto the glowing spot under the tree. A present block appears there, the house's roof lights turn on, with a "Delivered" title.
  - Climb out by the ladder inside the chimney.
- **Watchers (kids, plus a parent in the late houses):**
  - Villagers with AI off, silent, invulnerable, not collidable, moved by our own patrol script along per-house waypoints (smooth: teleport about 0.1 blocks/tick with yaw).
  - At each waypoint they pause, look around, turn and sometimes doze for a few seconds ("Zzz" particles; while dozing they can't see).
  - **Vision:** a cone of ±40°, range 8 blocks (4 when you are sneaking), with line of sight (`rayTraceBlocks`, passable ignored). Bumping within 1.2 blocks is always seen.
  - Difficulty ramps: house 1 has one slow kid; house 6 has three watchers including a faster parent.
- **Spotted:**
  - "SPOTTED!" title, a kid line in the action bar ("Mom! Santa's here!"), a sound;
  - lose a life and get teleported to that house's roof next to the chimney;
  - 2 s of grace.
- **End:**
  - 0 lives or the time is up (default 6 min) → you lose;
  - all houses delivered → you win: title, fireworks over the village, personal best `best-ms`, rewards `complete`.
- **Help and info:** a "Village Map" item and action bar hints (houses left, lives, time). Each house's door has a TextDisplay with the family name; the delivered state is shown (✔).

**Map**
- A snowy night village: lamp posts, string lights, a town-square tree and a frozen pond, with the hill and sleigh (decor: red/gold sleigh, presents, reindeer made of blocks or decor).
- **Inside every house:** furnished (rugs, tables, beds, bookshelves, stockings on the fireplace, candles) and lit enough to see, with a tree and a glowing delivery spot.
- **The world around:** time 18000 (night), with a fenced edge and a snow-covered forest, so the player stays inside the village.

## 5. Build, test and quality bar
- **Build:**
  - `gradle build --offline` (the Gradle 9.4.0 distribution is in `~/.gradle/wrapper/dists`; paper-api is in the Gradle cache), or the `build.ps1` javac fallback against the local Paper server libraries;
  - the output is `build/libs/XmasGames-<version>.jar`.
- **Local test servers** (machine-local, outside the repo): `%USERPROFILE%\xmas-teststack\` (see `TESTING.md` there once the harness is set up). Offline mode, its own ports, never any real server.
- **Done means:**
  - the jar builds;
  - the server boots with no errors from XmasGames;
  - each map builds and looks festive in real screenshots;
  - each game is played through in a real client (hidden, muted test clients) to the win;
  - the player's inventory comes back intact afterwards.
