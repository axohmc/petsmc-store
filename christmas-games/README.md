# Christmas Games (XmasGames)

XmasGames is one Paper plugin with four Christmas game modes. Each game has its own world and its own map.
The plugin builds every map itself, in code. You do not need any other plugin or any map download.

- Plugin name: `XmasGames` (shown to players as "Christmas Games")
- Version: 0.1.0
- Server: Paper 26.2, Java 25
- Main command: `/xmas` (also `/christmas` and `/xmasgames`)

Players open the menu with `/xmas` (or by clicking the Santa NPC at spawn) and click a game. Their inventory, XP, health, game mode, effects and
position are saved to disk first. They play with a clean game kit. When they leave, everything comes back
as it was (plus anything delivered to them during the game, such as a store purchase or a crate key), and they
go back to where they stood.

## The four games

### TNT Run: "North Pole Plaza" (`tntrun`)

The floor vanishes a moment after you step on it. There are four floors stacked 12 blocks apart. When a
block goes, you drop to the floor below. Keep running and do not fall through the last floor. You get 3
double jumps (feathers in the hotbar): press jump again in mid-air, one per landing. Standing on decorations
puts you out. The last player standing wins. It needs 2 to 16 players. The lobby counts down 30 seconds
once 2 players wait (10 seconds when full). After 2.5 minutes the meltdown starts: the floors melt from the
edge inwards, one ring every 2 seconds, so a round always ends. Most rounds last 1 to 4 minutes.

### Spleef: "Snow Globe" (`spleef`)

The round is played on three round snow floors inside a giant glass snow globe. Everyone gets a Frost
Shovel that digs snow in one hit. Every block you dig gives you a snowball (up to 16). A snowball breaks
the floor block it hits, or pushes a player back (no damage). Dig the snow out from under the others. If
you fall below the bottom floor, you are out. The last player standing wins. It needs 2 to 16 players, with
the same 30 second lobby countdown. Digging opens 3 seconds after GO. After 3 minutes the meltdown starts:
the snow melts from the edge inwards, so a round always ends. Most rounds last 1 to 4 minutes.

### Chimney Drop (`dropper`)

A solo multi-stage dropper game across **10 original Christmas maps** (Frosted Pines, Peppermint Factory, Gift Wrap Avalanche, Ornament Ballroom, Gingerbread Skyscraper, Toy Workshop Gears, Frozen Falls Cavern, Reindeer Hayloft, Northern Lights Abyss, Santa's Last Chimney), each with 3–4 vertical stages. Each run picks 5 of the 10 maps at random (2 easy, 2 medium, 1 hard). Walk off the diving board, steer while you fall, and land in the glowing water pool at the bottom. If you hit anything, it is "Splat!": you return to that stage's board and a fail is counted. Per-map best times (`best-ms.<map>`) and your 5-map run best (`best-ms-v5`) go on the leaderboard. Any number of players can play at the same time, hidden from each other.

### Santa's Sneak (`sneak`)

A solo stealth game. You are Santa on Christmas Eve, with six presents for six houses. Cross the rooftops,
slide down each chimney and step on the glowing spot by the tree to leave the present. Kids and parents
walk around inside. If one of them sees you, you lose a life and go back to the roof. Sneak, stay behind
them, or wait until they doze off (Zzz). Deliver all six presents to win. You have 3 lives and 6 minutes
until sunrise. Your best time goes on the leaderboard. Each player gets their own copy of the village. There
are 4 copies by default, so 4 players can play at once. Others wait in line. While they wait, they keep
their things and play normally. A full careful run takes about 3 to 4 minutes.

## Install

1. Use a Paper 26.2 server with Java 25.
2. Put `XmasGames-0.1.0.jar` in the server's `plugins` folder.
3. Start the server.
4. If a command whitelist plugin (CommandWhitelist) hides commands from players, allow `xmas` (and `christmas`,
   `xmasgames` if wanted): every "/xmas leave" and "play again" line runs it. NPCs that run `/xmas` as the
   player (PetsCore) work without it.
5. Check `join.worlds` in `config.yml`: players join only from those worlds (the PetsMC spawn `world` and
   `skyblock_islands` by default).

On the first start the plugin creates four void worlds and builds a map in each one:

| Game | World |
|---|---|
| TNT Run | `xmas_tntrun` |
| Spleef | `xmas_spleef` |
| Chimney Drop | `xmas_dropper` |
| Santa's Sneak | `xmas_sneak` |

The maps are built in small steps, so the server keeps running. On our empty test server all four maps
were built in about **15 seconds** (TNT Run 5 s, Spleef 6 s, Chimney Drop 9 s, Santa's Sneak 15 s), about
1.6 million blocks in all. TPS stayed near 20. A busy server can take longer, so install in a quiet hour.
While a map is building, that game says "is building its map... Try again in a moment."

**Map updates are automatic.** The plugin keeps the built map version of each game in
`plugins/XmasGames/maps.yml`. When a new jar has a newer map, or a world folder was deleted, the old map is
cleared and the new one is built on the next start. You can also rebuild by hand with `/xmas rebuild <game>`
or `/xmas rebuild all` (about 21 seconds for all four on the test server).

Do not build in the `xmas_` worlds. A rebuild clears the whole area of the old map. Never point a world
name in the config at a real world.

**Config and messages update too.** If you never edited `config.yml` or `messages.yml`, a newer jar
replaces them with its newer copy. If you edited a file, the plugin keeps your file as it is.

## Commands

Every command needs `xmas.play`. Admin commands need `xmas.admin`.

| Command | Who | What it does |
|---|---|---|
| `/xmas` | everyone | Opens the games menu |
| `/xmas join <game>` | everyone | Joins a game (`tntrun`, `spleef`, `dropper`, `sneak`) |
| `/xmas <game>` | everyone | Short form of join, e.g. `/xmas spleef` |
| `/xmas leave` | everyone | Leaves the game (or the Santa's Sneak line) and gives everything back |
| `/xmas stats [player]` | everyone | Plays, wins and best times for every game |
| `/xmas top <game> [wins\|plays\|best-ms]` | everyone | Top 10 for a game |
| `/xmas help` | everyone | Lists the commands |
| `/xmas forcestart <game>` | admin | Starts a TNT Run or Spleef round now (1 player is allowed) |
| `/xmas stop <game>` | admin | Ends the game and sends everyone home with their things |
| `/xmas rebuild <game\|all>` | admin | Rebuilds a map from code (players in it are sent home first) |
| `/xmas visit <game>` | admin | Look around a map in spectator mode. `/xmas leave` brings you back |
| `/xmas bypass` | admin | Toggles breaking and placing blocks in the game worlds |
| `/xmas reload` | admin | Reloads `config.yml` and `messages.yml` |
| `/xmas npc set` | admin | Places the Santa NPC where you stand, facing where you look (see "Santa NPC") |
| `/xmas npc remove` | admin | Removes the Santa NPC |
| `/xmas npc tp` | admin | Takes you to the Santa NPC |

Players can also leave with the red bed (Leave Game) in hotbar slot 9.

## Permissions

| Permission | Default | What it allows |
|---|---|---|
| `xmas.play` | everyone | Play the games: menu, join, leave, stats, top |
| `xmas.admin` | op | All admin commands. Includes `xmas.play` and `xmas.bypass` |
| `xmas.bypass` | op | Enter the game worlds outside a game (teleports, respawns) and stay there |

## Santa NPC

A Santa players can click to pick a game. Right-click or left-click him (a tap on Bedrock) and the Christmas
Games menu opens; a click on a game joins it, exactly like `/xmas`. Bedrock players get the plain chest version of the same menu. Players without
`xmas.play` get the no-permission line, as with `/xmas`.

**Place him at spawn:**

1. Stand on the block where Santa should stand.
2. Look the way Santa should face: towards where players will come from.
3. Type `/xmas npc set`. He stands on the ground under you (also when you jump or fly), and the spot is saved in
   `plugins/XmasGames/npc.yml`, so he comes back after every restart. Run it again to move him; `/xmas npc remove`
   takes him away for good; `/xmas npc tp` takes you to him.

He can't be placed in an `xmas_` game world. His world may be one another plugin loads (Multiverse and the like):
he appears as soon as it is loaded, also after it is unloaded and loaded again. He is a vanilla Mannequin with his name over his head
(`npc.title` and `npc.hint` in `messages.yml`). He never moves (if something does move him, he is back on his
spot within a second), can't be hurt, pushed, set on fire or given potion effects, and turns his head to the nearest
player within 8 blocks (never to spectators, invisible players or vanished staff). He is not saved in the world: the plugin puts him back when the server
starts and whenever his chunk loads, and removes any extra copy, so there is only ever one.

**His skin:** `npc.skin.texture` is a texture in the server resource pack, `petsmc:entity/npc/santa` by default
(the PetsMC pack already has it, the same skin as the PetsCore Santa). Without that pack, set `texture: ''` and
`npc.skin.player-name` to the name of a player whose skin he should wear. `npc.skin.model` is `classic` or `slim`.
A Java player who declined (or failed to load) the server pack sees the purple-and-black missing-texture skin,
and Bedrock players (Geyser) cannot use a Java pack texture, so they most likely see a default skin. Check both on
the first live test; if the pack is optional on your server, use `player-name` instead.

**Spawn protection:** a Mannequin is a mob to spawn-control plugins, and WorldGuard's `mobs.block-plugin-spawning`
(on by default) applies a region's `mob-spawning deny` to plugin spawns, which is typical for a spawn region. The
plugin lets Santa's own spawn through anyway. If something still stops him, the log says `Santa NPC: his spawn
... was cancelled by another plugin` once and he is tried again every 30 seconds.

| Key | Default | Meaning |
|---|---|---|
| `npc.skin.texture` | `petsmc:entity/npc/santa` | Resource pack texture of his skin. Blank = use `player-name` |
| `npc.skin.model` | `classic` | `classic` or `slim` arms |
| `npc.skin.player-name` | `''` | Only when `texture` is blank: wear this player's skin |
| `npc.label-height` | 2.1 | Height of the name lines above his feet |
| `npc.look-radius` | 8 | His head follows the nearest player within this many blocks |
| `npc.click-cooldown-ticks` | 10 | Ticks between two clicks of one player |

His spot is in its own file, `plugins/XmasGames/npc.yml` (world, x, y, z, yaw), written by `/xmas npc set` and
cleared by `/xmas npc remove`; the plugin never writes `config.yml`. A spot saved by an older build in
`config.yml` `npc.location` is moved to `npc.yml` once at start-up.

**Or use the PetsCore Santa that is already at spawn (the PetsMC plan).** The live server has a PetsCore "SANTA"
NPC (`plugins/PetsCore/world/objects/santa.yml`). Make his click open this menu: in `santa.yml` set
`on-click: {type: player_command, value: xmas, permission: ''}` (as `discord.yml` does with `/discord`) and add
`xmas` to `allowed-command-roots` in `plugins/PetsCore/world.yml` **in the same edit**: PetsCore refuses a
`player_command` whose first word is not listed, and at a start that takes every spawn object down. Then
`/pw validate` and `/pw reload` (or restart). Don't place this plugin's own Santa then (no `npc.yml`).

The older way: his GAME MODES menu has four slots. You can make those four slots start the Christmas
Games: in `plugins/PetsCore/game-modes.yml` set the four `command:` values (each runs as the player):

```yaml
  mode-1: {slot: 10, icon: TNT, command: 'xmas join tntrun'}
  mode-2: {slot: 12, icon: DIAMOND_SHOVEL, command: 'xmas join spleef'}
  mode-3: {slot: 14, icon: WATER_BUCKET, command: 'xmas join dropper'}
  mode-4: {slot: 16, icon: RED_SHULKER_BOX, command: 'xmas join sneak'}
```

(Today `mode-1` runs `spleef join`, PetsSpleef's Snow Spleef queue; the line above replaces it with this plugin's
TNT Run.) Then rename the slots in PetsCore's `messages/game-modes.yml` (`mode.mode-1: '<destination>TNT Run</destination>'`,
Spleef, Chimney Drop, Santa's Sneak, and the `-about` lines) and run `/petscore reload`. Use one Santa or the other
at spawn, not both.

## Hooking it into your server

- **The menu:** players type `/xmas` (or click Santa). A 6-row chest of four cards in a 2x2 grid (owner 2026-12-04:
  "a 2x2 UI with the icons of the games"): TNT Run top left (slots 0-3, 9-12, 18-21), Spleef top right (5-7, 14-17,
  23-26), Chimney Drop bottom left (27-30, 36-39, 45-48), Ice Skating bottom right (32-35, 41-44, 50-53); any slot
  of a card is its button. Close is slot 8, in Spleef's corner; column 4 (slots 4, 13, 22, 31, 40, 49) lies under
  both cards of a row and does nothing. Each game's tooltip has its description, players, the player's own best
  time or wins and the live state (waiting, countdown, playing). See "The drawn menu" below.
- **The drawn menu (PetsMC look, picker A).** Java players get the menu drawn in the PetsMC UI style: the PetsMC
  window with the CHRISTMAS GAMES cat-ear tab, a string of lights, and the language screen's half-window picture
  cards, each in its game's colour with the lightning pattern of the /events cards, a 2x picture and the game's name
  in capitals: TNT Run red with the TNT block, Spleef blue with the diamond shovel, Chimney Drop gold with the water
  bucket, Ice Skating green with the blue ice block (the pictures are the 26.2 client's own textures, read from the
  client jar at build time). A switched-off game's card is dark. The red X sits in Spleef's corner notch, as the
  Backpack hub's X sits in SHOP's. The live state is in the tooltips. This needs the resource pack `PetsMC-XmasGames-<version>.zip` in Nexo's
  `plugins/Nexo/pack/external_packs/` (Nexo merges it into the server pack at the next start): the plugin draws only
  while that exact file (name and sha1, written into the jar at build time) is there. Bedrock players (Floodgate),
  and everyone while the pack is missing or a different build, get the plain chest in the same slots: each card as
  coloured glass with the game's item in its middle (11, 15, 38, 42), a barrier for Close, the title
  `Christmas Games`. Build the pack with `ui/build_xmas_ui.py` (it draws every piece with the PetsMC UI kit, so it
  needs an axohmc/petsmc checkout and the 26.2 client jar; see the script's header; it also writes
  `ui/dist/preview.png`). Rebuilding the pack changes its sha1, so the jar must be built after it and the two ship
  together.
- **The Santa NPC:** `/xmas npc set` at spawn (see "Santa NPC" above). A click opens the same menu.
- **Another NPC or a menu item:** make it run `/xmas join <game>` (or just `/xmas` for the menu). The command
  must run **as the player**, not from the console: there is no console form that joins someone else.
- Players join only from the worlds in `join.worlds` (spawn and the islands; admins from anywhere), and never
  while another plugin's game holds them: a parkour run, Snow Spleef, the Pit (`join.busy-marks`, Bukkit player
  metadata). Nothing is saved or cleared when a join is refused. When they leave, they go back to where they were.
- While in a game (or on a visit) a player carries the metadata mark `xmasgames.game` (`join.mark`), so other
  plugins can refuse their own games and menus. **Required on PetsMC before going live:** add `xmasgames.game` to
  PetsSpleef's `queue.busy-marks` and to PetsPerks' `busy-marks`. Without it a Snow Spleef queue start pulls staff
  with `petsspleef.admin` out of a game (their `away` check is waived). Their things are not lost either way: while
  another plugin's game holds a player (a `join.busy-marks` mark), their stash waits and comes back once that game
  lets them go (see "Safety of player things").
- Players waiting in a TNT Run or Spleef lobby, or watching after being knocked out, can join another game
  straight away. Players alive in a round or on a solo run must leave first.
- **The game worlds are locked.** Teleports into an `xmas_` world from outside a game (`/tpa`, `/back`,
  `/home`, warps) are refused. Respawns there go to the main world's spawn. Anyone who is in a game world
  without a reason is sent to the main spawn within 2 seconds. Other plugins' NPCs cannot spawn or teleport
  into the game worlds. Pets that their plugin forces in (PetMCPets) can follow their owner, but their effects
  are refused (see below); switch their abilities off in the pet plugin. Only `xmas.bypass` (admins) skips this.
- **In every game** (lobby, round, spectating and solo runs) only the commands in `protections.allowed-commands`
  work (Santa's Sneak: `sneak.allowed-commands`; an empty game list means the global one), and `/xmas`,
  `/christmas` and `/xmasgames` always work whatever the lists say (so `/xmas leave` can't be locked out), no
  other inventory opens (ender chest, vaults, shops, auction,
  other plugins' menus; the `/xmas` menu is fine), game items can't be moved into another inventory, and the
  effects in `protections.blocked-effects` (speed, jump boost, slow falling, levitation, dolphin's grace, as pets
  give them) are refused. Admins are not limited by the command list.

## Config (`plugins/XmasGames/config.yml`)

Most changes work after `/xmas reload` (round and run settings apply from the next round or run). The
`worlds:` names, the `games:` switches and `sneak.instances` need a restart.

**Global sections**

| Key | Default | Meaning |
|---|---|---|
| `worlds.<game>` | `xmas_<game>` | The world of each game |
| `join.worlds` | `[world, skyblock_islands]` | Players join only from these worlds (`xmas.admin`: anywhere). `[]` = any world |
| `join.busy-marks` | parkour, Snow Spleef, Pit, levels, bosses marks | No join, no stash restore and no owed items while one of these Bukkit metadata marks is on the player (another plugin holds their things). Never a HUD mark put on bystanders |
| `join.quiet-marks` | `petseventfx.game` | Another plugin's action-bar line: the Santa's Sneak queue line is not sent over it. Never refuses a join |
| `join.mark` | `xmasgames.game` | The mark this plugin sets on players in a game or on a visit (`''` = none) |
| `protections.allowed-commands` | xmas, christmas, xmasgames, msg, tell, w, r, reply, me, list, help, spawn | The only commands in a game; a game section's own non-empty `allowed-commands` wins (empty = this list). `/xmas`, `/christmas`, `/xmasgames` always work |
| `protections.blocked-effects` | speed, jump_boost, slow_falling, levitation, dolphins_grace | Effects nobody gets while in a game |
| `stash.foreign-buttons` | `petshotbar:backpack`, `petshotbar:other-pets` | Other plugins' button items (PDC keys) never carried home as new items |
| `stash.keep-infinite-effects` | false | Also save never-ending effects (off: pets / fullbright give theirs back themselves) |
| `build.blocks-per-tick` | 60000 | Most blocks placed per tick while building |
| `build.max-ms-per-tick` | 10 | Most milliseconds of building per tick. Raise it (up to 25) on an empty server for faster builds |
| `build.log-progress` | true | Log 25 / 50 / 75 % of big builds |
| `games.<game>` | true | `false` switches a game off: no world, no map, its menu row shows "Coming Soon" |
| `arena.*` | 2 / 16 / 30 / 10 / 5 / 6 | TNT Run and Spleef: `min-players`, `max-players`, `lobby-countdown`, `full-countdown`, `go-countdown`, `ending-seconds` |
| `menu.refresh-ticks` | 20 | How often an open menu updates |
| `menu.drawn.enabled` | true | Draw the menu for Java players while the pack is in place (`false` = the plain chest for everyone) |
| `menu.drawn.pack-folder` | `Nexo/pack/external_packs` | Where the pack zip must be (relative to `plugins/`, or absolute) |
| `menu.drawn.lights` | true | The string of Christmas lights and the snow over the window and its tab |
| `menu.drawn.retitle` | true | Redraw the cards when a game is switched on or off while the menu is open (`false` = drawn when it opens only) |
| `menu.drawn.colours.<game>` | red / blue / gold / green | Each game's glass colour in the plain chest (the drawn cards' colours are in the pack) |
| `npc.*` | see "Santa NPC" | The Santa NPC's skin, name height, head turning and click cooldown (his spot is in `npc.yml`) |
| `rewards` | off | See "Rewards" below |

Every game section can set `time` (world time), `snowing` and `icon` (menu item). TNT Run and Spleef can
also override any `arena.*` key in their own section.

**Main keys per game**

| Game | Main keys (defaults) |
|---|---|
| `tntrun` | `remove-delay` 8 ticks before a touched block vanishes, `double-jumps` 3, `double-jump-cooldown` 20 ticks, `double-jump-power` 0.75, `double-jump-height` 0.62, `meltdown-after` 150 s, `meltdown-interval` 40 ticks, `meltdown-warning` 10 s |
| `spleef` | `grace-seconds` 3, `snowballs-per-block` 1, `snowball-cap` 16, `start-snowballs` 0, `snowballs-break-floor` true, `snowball-knockback` 0.9, `snowball-lift` 0.35, `meltdown-after` 180 s, `meltdown-interval-ticks` 40, `meltdown-warning` 10 s, `globe-snow` true |
| `dropper` | `hide-others` true, `next-level-delay` 20 ticks, `finish-delay` 100 ticks, `fail-cooldown` 10 ticks, `particles` true, `debug` false |
| `sneak` | `instances` 4 (village copies = players at once; a change rebuilds the map), `lives` 3, `time-limit` 360 s, `grace-ticks` 40, `finish-delay-ticks` 100, `hide-others` true, `sunrise-sky` true, `vision.*` (angle 40, range 8, range-sneaking 4, bump 1.2, notice-ticks 10), `watcher-speed` 0.1, `doze-chance-scale` 1.0, `allowed-commands` |

The full list with every comment is in `config.yml`. Game details are in `docs/<game>.md`.

All player text is in `messages.yml` (MiniMessage format). You can change any line there.

## Rewards

Rewards are **off by default**. They are console commands. To turn them on:

```yaml
rewards:
  enabled: true
  tntrun:
    win:
      - "eco give %player% 500"
    play:
      - "eco give %player% 50"
  spleef:
    win:
      - "eco give %player% 500"
  dropper:
    complete:
      - "eco give %player% 300"
  sneak:
    complete:
      - "eco give %player% 300"
```

Then run `/xmas reload`.

- `win`: the winner of a TNT Run or Spleef round.
- `play`: every player in a TNT Run or Spleef round (also the winner).
- `complete`: finishing a Chimney Drop run, or delivering all six Santa's Sneak presents.
- `%player%` is the player's name and `%uuid%` their UUID.

Rewards are paid just after the player's own things are back, so item and XP rewards are safe. If the player
quit before that, they get the reward 2 seconds after they next join. There is **no cooldown or daily
limit**. With money rewards on, a player can repeat a solo game for more money.

## Stats

Stats are kept in `plugins/XmasGames/stats.yml` (saved every minute and on shutdown).

- Every game counts **plays** and **wins**.
- Chimney Drop and Santa's Sneak also keep each player's **best time**.
- `/xmas stats [player]` shows them. `/xmas top <game>` shows the top 10: by wins for TNT Run and Spleef,
  by best time for Chimney Drop and Santa's Sneak.
- The menu shows each player's own best time or wins.

Other files in `plugins/XmasGames/`: `maps.yml` (built map versions), `stash/<uuid>.yml` (saved player
things while they play; deleted when they get them back), `stash/owed/<uuid>.yml` (items that reached a player
during a game and did not fit afterwards; given once there is room and the player is out of every game; a
`giving` list in it is a give still being settled, see below), `stash/failed/` (stash files that could not be
read, kept for staff) and `dropper-fairness.txt` (the Chimney Drop fairness report).

## Safety of player things

- Player things are written to disk (flushed) **before** anything is cleared.
- Leaving, the Leave bed, quitting, dying, changing worlds, `/xmas stop`, `/xmas rebuild` and a server stop
  all give everything back. The player's data is saved before the stash file is deleted (a server stop and a
  plugin unload too), so a crash right after a game loses nothing.
- If another plugin's game takes a player out of one of ours (a `join.busy-marks` mark is on them, e.g. a Snow
  Spleef queue start), nothing is given back into that game, where its round would wipe it: the stash file stays
  (marked `elsewhere`) and is restored within a quarter second of that game letting them go, back to where they
  stood before our game. After a restart it is restored 2 seconds after the join, once the other plugin has given
  its own things back. Joins and owed items wait meanwhile.
- A player who joins without a stash file but still carries game items (kits, the Leave bed) loses those items.
- Items that reach a player during a game (store deliveries, crate keys, a key-all) are given back on top of
  their things. Whatever doesn't fit waits in `stash/owed/` and comes back once there is room, checked every
  2 seconds, and only while the player is out of every game: ours, and other plugins' (a `join.busy-marks` mark
  such as Snow Spleef, the Pit, a parkour run or a level, or a world outside `join.worlds`), whose own restore
  would otherwise overwrite them.
- Owed items are given crash-safely: the file first records what is being given (`giving` and a token that also
  goes into the player's data), the player's data is saved, and only then is the entry removed. A failed file
  write or a crash at any point never gives the same items twice and never loses them.
- If the stash file can't be written mid-game (round start, knock-out), the items that arrived are owed instead,
  never cleared. Owed items are never dropped on the ground: if even the owed file can't be written they are held
  in memory, given once the player is out of the game, and logged in full (Base64) for staff.
- Game items (the Leave bed, kits) never leave a game: they can't go into another inventory, can't be sold
  (commands and shop menus are blocked in games) and are dropped on restore.
- If a player quits during a game, they get their things back at once and return to their old spot on their
  next join.
- After a server crash, the saved file is restored when the player joins again. A file that can't be read is
  never applied: it moves to `stash/failed/` and the log says so (SEVERE). The player keeps what they have minus
  the game's items, goes back to survival with flight off and normal speeds, and is sent to the main spawn (unless
  they already left by changing worlds); staff give the rest back from the file in `stash/failed/`.
- The ender chest is never touched.
- **Staff refunds:** before refunding a "lost" inventory, look for `plugins/XmasGames/stash/<uuid>.yml`: if it
  exists, the player gets everything back on their next join. Never remove XmasGames while that folder holds a
  file with `partial: false`; stop the server cleanly first (a clean stop gives everyone their things back).

## Performance (test server, Paper 26.2, all four games)

- Idle with all maps built: about 0.2 ms per tick. No game world chunks stay loaded when nobody plays.
- Two games running at once: about 1 to 2 ms per tick on average.
- Joining causes a short one-off spike: about 45 ms for Santa's Sneak, about 17 to 22 ms for Chimney Drop
  and TNT Run.
- The whole test server (with `-Xmx3G`) used about 1.5 GB of memory.

## Known limits

- One server only. Stats are a YAML file, not a database, so they are not shared across a network.
- Changing `games:` or `sneak.instances` needs a restart. Changing `instances` also rebuilds the Sneak map.
- Santa's Sneak has one player per village copy (4 by default). More players wait in line.
- Players who are knocked out of TNT Run or Spleef watch as spectators. Spectators cannot use the Leave bed,
  so they use `/xmas leave` (a clickable line tells them).
- A reward earned by a player who quit is paid only when they join again.
- Admins (`xmas.admin`) are not limited by the game command lists and can teleport during a Santa's Sneak run.
- Commands another plugin runs for the player (an NPC, a hotbar button) skip the command list; their menus are
  still refused in a game. Keep other plugins' hotbar buttons out of the `xmas_` worlds (PetsHotbar
  `backpack.disabled-worlds`), or they push the Leave bed out of slot 9.
- With Multiverse, XmasGames loads after it (`softdepend`), so Multiverse never imports the game worlds. If the
  log says a game world "was already loaded without the XmasGames void generator", set it to not auto-load in
  Multiverse.
- `weather clear` does not work in the game worlds. The snowfall is on purpose.
- Only one game at a time per player.

## Building from source

The source is in `src/main/java/net/petsmc/xmas/` (`core/`, `build/` and `games/<game>/`). The resources
are in `src/main/resources/`. The design spec is `DESIGN.md`. The API for game code is `docs/CORE_API.md`.

**Gradle** (needs JDK 25):

```powershell
$env:JAVA_HOME = "<path to JDK 25>"
$env:Path = "$env:JAVA_HOME\bin;" + $env:Path
gradle build --offline -q
```

This makes `build\libs\XmasGames-0.1.0.jar`, the full plugin with all four games. `.\gradlew.bat build --offline`
works the same once the wrapper's Gradle 9.4.0 is downloaded. Use `--offline` when the Paper API is already in
the Gradle cache. Do not run `gradle clean` while someone else is building: it
deletes the whole `build\` folder.

**build.ps1** (no Gradle needed; compiles with `javac` against a local Paper 26.2 server's `libraries`
folder, which it only reads):

```powershell
.\build.ps1                  # everything -> build\libs\XmasGames-0.1.0.jar
.\build.ps1 -Game tntrun     # core + one game -> build\libs\XmasGames-tntrun.jar
.\build.ps1 -Jdk <JDK 25> -Libs <server>\libraries
```

A `-Game` jar holds only one game. It is for testing that game alone. The other games are skipped at
start with a "Game class ... not found" warning. Use the full `XmasGames-0.1.0.jar` on a real server.
