# Santa's Sneak (`sneak`)

Single-player stealth delivery, in the style of Hypixel's Santa Simulator (DESIGN.md 4.4).
Code: `net.petsmc.xmas.games.sneak`.

| Class | Does |
|---|---|
| `SantaSneakGame` | the game (extends `BaseGame`): instances and queue, runs, tick, vision, delivery, win/lose, items, events |
| `SneakVillage` | the map blueprint (async, pure computation): terrain, forest, hill and sleigh, street, square, houses, bridges, fence |
| `SneakHouse` | one house: local frame, gameplay spots (chimney, delivery spot, roof spot, name plate, eave bulbs, presents), watcher specs |
| `Watcher` | one kid or parent: a villager with AI off that the game moves along waypoints, plus its vision check |

## How it plays

- `/xmas join sneak` (or the menu). Each player gets their own copy of the village, so **one player per copy**.
  - There are `instances` copies (default 4).
  - When every copy is busy (or others are already waiting), the player **waits in line**:
    - Waiting players are **not in the game**: they stay where they are, keep their things and play normally
      (a death while waiting is a normal death, a world change doesn't drop them from the line).
    - The action bar shows their place in line every second (not while another plugin's game holds them or they
      stand where they can't join from, `join.*`, so a level's, the Pit's or a parkour timer's action bar stays,
      nor over a spawn event's mini-game line, `join.quiet-marks`).
    - The first free sleigh lets the head of the line in for real ("Your sleigh is ready!"). A dead,
      riding or sleeping player keeps the place and is tried again a second later; a player who joined
      another game meanwhile is dropped from the line. New joins never take a sleigh ahead of the line.
  - `/xmas leave` gives up the place in line (joining again only repeats the place); joining another game drops the place within a second (`queue-dropped`), and `/xmas leave` from inside another game leaves both; `/xmas stop sneak` and a rebuild clear the line.
- **Start:** Santa stands next to the sleigh on the snowy hill at rooftop height (y 78).
  - Hotbar slots 1-6 hold six presents, one per family ("Present #1 » The Hollys"). They are worthless paper
    drawn as coloured shulker boxes (item model), so nothing real can leave the game. Slot 8 is the
    **Village Map** (paper drawn as a map) and slot 9 is the Leave bed.
  - If the move to the sleigh is refused (another plugin, a vehicle), the join is refused and everything is restored.
  - Santa has 3 lives and a 6-minute limit. The boss bar shows the time to sunrise and how many are delivered.
  - The action bar shows the hearts, houses left and time. On a house it shows the family and how many watchers are awake.
- **Getting around:**
  - From the hill, plank bridges ("To the Rooftops" signs) lead onto the roof ridges of the first two houses.
  - Ridge-to-ridge bridges join each row, and a cross bridge joins the two rows at the far end.
  - Every house also has a ladder and a snow ramp at the back, and a staircase leads from the street back up the hill.
  - Front doors are locked iron doors (interaction is denied).
- **Chimneys:**
  - Each chimney is a 1x1 brick shaft with four lanterns on its crown. It sits on the back slope, so walk down from the ridge onto its rim.
  - The crown corners are the family's colour (the same colour as that present in the hotbar), and a
    label "#1 The Hollys" floats over the chimney (it turns into "✔ The Hollys" once delivered).
  - The shaft has a ladder all the way down, so Santa slides into the fireplace and climbs back out the same way.
  - Holding sneak on the ladder with the feet about 2.5 blocks above the hearth (above the fireplace opening)
    keeps Santa out of every watcher's sight, while the house's name tags (through the walls) show where
    everyone is and who dozes. Letting go slides him to the hearth in about 0.9 s.
  - Out of the chimney: climb, then step sideways onto the crown's snow and down onto the back slope. The roof
    rows are stairs (half steps), but the last step onto a ridge is a full block: jump.
  - Undelivered chimneys and spots sparkle with end-rod particles, which only that player sees.
- **Delivering:**
  - Step on the glowing floor block (pearlescent froglight with a gold plate on it) beside the family's tree;
    the rug stops two cells short of it, so it stands out.
  - Presents appear under the tree and the house's eave bulbs light up in colours.
  - The door plate and chimney label get a ✔, and the "Delivered!" title, chat line, sound and a small firework play.
    The action bar switches to the house's ✔ line at once.
  - That house's watchers **fall asleep for good** (Zzz): they never see or bump Santa again, and the
    house is no longer checked at all.
- **Watchers:** villagers (snow type, kids are babies) with AI off. They are silent, invulnerable and not collidable.
  - Each one walks its own waypoint lane at about 0.06-0.135 blocks/tick, using smooth teleports with yaw.
  - At every waypoint it stops and looks around (a ±70° sweep, at most 6° per tick).
  - Sometimes it dozes for 3-5.5 s: the name shows "Zzz", cloud puffs appear, and it can't see.
  - Name tags show only for the house Santa is in or on (or whose chimney he is within 10 blocks of), so the
    other houses don't clutter the screen through the walls.
- **Vision:**
  - A ±40° cone with range 8, or 4 while Santa sneaks.
  - It needs a clear line of sight from the watcher's eye to Santa's eye or body (`rayTraceBlocks`, passable blocks ignored). Walls, glass, leaves and the bookshelf islands all block it.
  - **Notice meter:** being in sight fills a meter over `vision.notice-ticks` (10 ticks = 0.5 s; twice as fast
    within 4 blocks) and it drains at 1/20 a tick out of sight. The first moment a watcher notices, its name
    turns into "? Name", a villager "hm" plays and the action bar says "Hm? Get out of sight!". A full meter spots Santa.
  - Within 1.2 blocks, Santa is always seen at once (bump), also by a dozing watcher, never by one asleep for good.
  - It is checked only for the watchers of the undelivered house Santa is in.
- **Difficulty ramp** (lanes in house-local cells: lx 0..W-1 along the front wall, lz 0 back .. 8 front; the
  fireplace is at lx 3, the spot at (W-6, 5), the tree at (W-3, 5)). Every lane keeps at least 2 blocks from the
  spot, off the island's hearth side and off the present cells; `SneakVillage.checkPaths` warns if an edit breaks that.

  | House | Watchers (speed factor, doze chance) and lanes | Walk clear* | On foot, measured** |
  |---|---|---|---|
  | 1 | Sleepy Kid (0.6, 0.55): left side and front row (1,4)-(1,7)-(4,7) | 77% | 6/6 first try, wait 2-8 s |
  | 2 | Little Tommy (0.9, 0.25): hearth front, left side and the whole front row to (7,7) | 66% | 5/5 first try, wait 2-11 s |
  | 3 | Little Sue (0.8, 0.3) front row (2..9, 7); Billy (0.6, 0.45) hearth-side row (7..10, 3) | 54% | 5/5 first try, wait 2-7 s |
  | 4 | Jimmy (1.0, 0.2) left side + front row; Rosie (0.8, 0.3) hearth-side row (7..10, 3) | 47% | 5/5 first try, wait 2-9 s |
  | 5 | Noah (0.9, 0.25) left side + front row to (11,7); Dad (0.85, 0.15) hearth-side row (8..12, 3) | 39% | 5/5 first try, wait 2-11 s |
  | 6 | Ellie (1.0, 0.2) front row; Max (0.8, 0.3) by the island (3, 4..6); Mum (1.35, 0.06) hearth-side row (8..12, 3) | 28% | 5/5 first try, wait 5-21 s |

  \* share of moments the 1.5 s walk from the hearth to the spot is never noticed, from a model of
  `Watcher.java` (perfect timing, 300 s per house). Before this pass it was 40/35/27/4/18/5% with an instant
  spot, house 4 was harder than house 6, and lanes crossed the spot in houses 2-6.

  \*\* real deliveries in the hidden client, walking from the fireplace with no teleports and no admin rights
  (see "On-foot fairness" below). The wait is how long Santa hung in the chimney watching before he went.

  Houses 3-6 have a 2-high bookshelf island to hide behind.
- **Spotted:**
  - "SPOTTED!" title, plus the kid's line in the action bar (for example "Mum! Santa's here!") and a sound.
  - Santa loses a life and is teleported onto that house's roof next to the chimney, with 2 s of grace
    (`grace-ticks`, also at the start). Every watcher's notice meter is emptied.
- **Time:** the boss bar counts down to sunrise; warnings at 60/30/10 s (only those below the limit). The
  limit and lives are fixed per run when it starts, so `/xmas reload` never ends a running game. With
  `sunrise-sky` the player's own sky slowly brightens from midnight towards dawn (23000) as time runs out.
- **End:**
  - 0 lives means "Caught!", and the time running out means "Sunrise!".
  - Delivering all six means a win:
    - The "Merry Christmas!" title and win jingle play, and the boss bar shows "Merry Christmas".
    - After 1.25 s Santa is lifted back to the sleigh hill to watch fireworks over the village.
    - The personal best `best-ms` is recorded ("New Personal Best!"), plus `wins`, and `Rewards.give(complete)` is
      called (the core pays it the tick after the stash restore).
  - Either way, Santa goes home 5 s later (`finish-delay-ticks`) with everything restored.
  - The lose line has a clickable "Try Again!" (`/xmas join sneak`). Clicking it (or the menu) during those 5 s
    sends Santa home at once and starts a new run (`hasFinished` is true once `run.ended` is set).
  - The log gets one line per finished run.
- **Out of bounds:** past the fence or below y 58, Santa goes back to the sleigh with a message, and no life is lost.
- **Village Map** (right-click): prints each house with ✔, or the chimney distance and compass direction plus how many watch. Right-clicking a present prints that house's line.
- **Cleanup:** on finish, `/xmas leave`, quit, kick, world change, `/xmas stop`, rebuild or plugin disable:
  - That copy's watchers are removed.
  - Its houses go back to undelivered (presents removed, eave bulbs back to unlit grey glass, door plates and labels without ✔).
  - Its chunk tickets are released, the player's sky is reset, and the line is polled half a second later
    (not on plugin disable or rebuild, when the plugin can't schedule).
  - The core restores the player's stash.
- **Keeping a run honest** (players with `xmas.admin` are exempt from the first two):
  - Only the commands in `allowed-commands` work during a run (default: /xmas and its aliases, /msg, /tell,
    /w, /r, /reply, /me, /list, /help): no /home, /tpa, /back, /ec, /pv, /sell, /fly, /speed... The core does
    this for every game (`protections.allowed-commands`); this section's list replaces it for Santa's Sneak (an
    empty list means the global one) and the blocked line is `sneak.command-blocked`. /xmas and its aliases always
    work, whatever either list says.
  - Teleports inside the village that this game didn't make are cancelled ("No shortcuts, Santa!"). A teleport
    to another world is allowed and ends the run (the core's world-change leave restores the player).
  - No other inventory opens during a run (ender chests, vaults, shops), except the /xmas menu, and present items
    can't be clicked into another inventory (the core's guards, the same in every game).
  - A player waiting in line who is busy when a sleigh frees up (riding, on a parkour run, in a world they can't
    join from: `join.*`) keeps their place and is asked again the next second.
  - Every tick: flight is switched off and the walk speed is put back to normal (not in creative/spectator).
- **Stats:** `topStat()` is `best-ms`. `plays` goes up at each start and `wins` at each win.

## Config (`config.yml`, section `sneak:`)

| key | default | meaning |
|---|---|---|
| `time` | `18000` | world time (midnight) |
| `snowing` | `true` | snowfall |
| `icon` | `RED_SHULKER_BOX` | menu icon |
| `instances` | `4` | village copies (1-8). It is part of the map version, so changing it rebuilds the map on the next start |
| `lives` | `3` | lives per run |
| `time-limit` | `360` | seconds until sunrise |
| `grace-ticks` | `40` | after being spotted (and at the start), watchers can't see Santa |
| `finish-delay-ticks` | `100` | win/lose titles before the player goes home |
| `hide-others` | `true` | hide other Santas (only players with a run) from each other |
| `sunrise-sky` | `true` | the player's sky brightens towards dawn as the time runs out (night `time` only) |
| `vision.angle` | `40` | half-angle of the view cone (degrees) |
| `vision.range` | `8.0` | sight range |
| `vision.range-sneaking` | `4.0` | sight range while Santa sneaks (also the "near" distance of the notice meter) |
| `vision.bump` | `1.2` | always seen closer than this |
| `vision.notice-ticks` | `10` | ticks of unbroken sight before a spot (half within `range-sneaking`); 0 = instant |
| `watcher-speed` | `0.1` | base speed (blocks/tick). Each watcher has a factor: slow kid 0.6, Mum 1.35 |
| `doze-chance-scale` | `1.0` | multiplies every watcher's doze chance per stop |
| `allowed-commands` | xmas, christmas, xmasgames, msg, tell, w, r, reply, me, list, help | the only commands during a run, instead of `protections.allowed-commands` (namespaces like `essentials:` are stripped first; empty = the global list; /xmas, /christmas, /xmasgames always work) |

Rewards: `rewards.sneak.complete` (global `rewards:` section, off by default).

## Messages (`messages.yml`, section `sneak:`)

| Group | Keys |
|---|---|
| Data | `families` (6, in house order), `watchers.<key>` (watcher names), `watcher-name`, `dozing-name`, `watcher-noticing`, `lines.kid` / `lines.parent` (shouts when spotted), `directions` (8, clockwise from north) |
| Queue | `queued`, `queue-bar`, `queue-ready`, `queue-left`, `queue-dropped`, `queue-cancelled` |
| Start | `start-title`, `start-subtitle`, `start-chat` (list), `your-best`, `start-failed` |
| HUD | `heart-full`, `heart-lost`, `hud`, `hud-house`, `hud-house-done`, `hud-noticed`, `bar`, `bar-over`, `bar-won`, `time-warning` (60/30/10 s) |
| Rules | `command-blocked`, `teleport-blocked` |
| Delivery | `delivered-title`, `delivered-subtitle`, `delivered-chat` |
| Spotted | `spotted-title`, `spotted-subtitle`, `spotted-line` (action bar), `spotted-chat` |
| Bounds | `out-of-bounds` |
| Lose | `lose-caught-title` / `-subtitle`, `lose-time-title` / `-subtitle`, `lose-chat` |
| Win | `win-title`, `win-subtitle`, `win-chat`, `new-best` |
| Displays | `door`, `door-done` (name plates, with the house number), `chimney-label`, `chimney-label-done`, `bridge-sign`, `sign` (the sign by the sleigh) |
| Items | `items.present-name`, `items.present-lore`, `items.map-name`, `items.map-lore` |
| Map item | `map-header`, `map-todo`, `map-done` |
| Menu | `menu-status` |

## Map

**World and version**
- The world is `xmas_sneak`: void, SNOWY_PLAINS, time 18000 and snowing.
- `MAP_VERSION = 5`. `mapVersion()` returns `MAP_VERSION * 100 + instances` (504 with the defaults).
- Building it is 125k blocks per copy, or 500,956 for 4 copies. A rebuild alone takes about 14 s at TPS 20 with
  the shipped 10 ms build budget (4-6 s at the old 25 ms); 15 s in the full jar's first boot.

**Instance origins**
- Copies sit on a 2-column grid, 256 apart: `origin(i) = ((i % 2) * 256, (i / 2) * 256)`.
- Copy 1 is at (0, 0), copy 2 at (256, 0), copy 3 at (0, 256) and copy 4 at (256, 256).
- All coordinates below are village-local, so add the origin.

**Key points**

| What | Where |
|---|---|
| Ground | y 64 inside houses/street; gentle snow contours and curbs outside watcher lanes |
| Fenced village | x ±38, z -60..56; hollow snow-capped alpine mountain ring and North Pole spire silhouette beyond |
| Start | (0.5, 78, -47.5), facing south, on the timber plateau (x ±16, z -60..-40, top y 77); bridge signs over rope bridges at x ±13.5 |
| Sleigh | x -12..-4, z -58..-54, with two reindeer and Rudolph in front of it |
| Rooftop bridges & loops | Rope suspension bridges from the hill to H1/H2 (x ±13), stepped timber skywalks along the staggered West/East spines, an **arched stone bridge** across the curving street at z -15, a **covered timber skywalk** at z +5, a **south square arched stone bridge** at z +24 (zero candy pillars in the street), plus back-garden gravel paths, ladders and snow ramps |
| Curved street | S-curve cobblestone street with raised stone curbs (`streetCenterX(z)`), trodden stone paths to every front door, warm window light pools & timber bracket lanterns (moody night lighting) |
| Landmarks & square | **Clock-Tower Church** (0, 47, copper spire to y 95, four glowing clock faces, brass bell), **Holly-Bough Inn** (27, 35, jettied timber upper floor), **Santa's Workshop** (-27, -42, toyshop & awning), **Reindeer Stable** (27, -44, open stalls & paddock), focal square tree (-2, 33), frozen skating pond (-26, 36) |
| Admin viewpoint (`/xmas visit sneak`) | (28.5, 102, 66.5), yaw 155, pitch 24 |

**Houses**
- Every house has: flat floor y 64, room y 65-69, ceiling y 70, **varied ridge heights (y 76-79)** and **varied chimney heights (y 75-77)**, detailed snow-capped roofs with overhanging bargeboards, icicles and front dormers/bay windows/jettied eaves, distinct partitioned interiors (parlor, alpine kitchen, study/bedroom wing, gingerbread bakery, manor dining hall, Nordic lodge), and **2-block-tall cover in all 6 houses** (including Houses 1-2).
- `SneakVillage.checkPaths` verifies watcher lanes, flat floors, delivery spots, empty present cells, gray-stained-glass eave bulbs and closed chimney shafts (> y 66) on every build.

| # | Family | Centre | Door faces | Width | Ridge / Chimney | Watchers |
|---|---|---|---|---|---|---|
| 1 | The Hollys | -13,-25 | E | 11 | 76 / 75 | Sleepy Kid |
| 2 | The Frosts | 13,-23 | W | 11 | 78 / 77 | Little Tommy (retuned around cover) |
| 3 | The Pines | -11,-6 | E | 13 | 77 / 76 | Little Sue, Billy |
| 4 | The Jollys | 15,-4 | W | 13 | 79 / 77 | Jimmy, Rosie |
| 5 | The Snows | -15,14 | E | 15 | 78 / 76 | Noah, Dad |
| 6 | The Merrys | 11,16 | W | 15 | 77 / 75 | Ellie, Max, Mum |

**House styles:** timber frame with calcite plaster, spruce boards, brick, gingerbread (candy corners and icing), a stone cottage, and red Scandinavian. The roofs are dark oak, deepslate tile, deepslate brick, red nether brick and blackstone; the style shows on the
lower 4-5 rows and through about half of the snow above, so each house keeps its colour from the hill.

After each build, `SneakVillage.checkPaths` logs a warning if any watcher lane crosses furniture or comes within
1.9 blocks of the delivery spot or 1.3 of the island's hearth side (none do).

## Verify pass (2026-12-01, after two reviews)

Fixed: presents are paper with a shulker item model (no real containers); other inventories, non-whitelisted
commands, same-world teleports, flight and speed are blocked during a run; waiting players are no longer bound
to the game (no keep-inventory on death, no tab hiding); watchers asleep for good never spot; a refused join
teleport restores the player; no scheduling while the plugin disables; new joins can't jump the line; stale plates
after a rebuild are removed; the time limit, lives and start grace are fixed per run; lanes moved off the spot and
the island cover; a 0.5 s notice meter with a "?" warning; slower head sweeps; stockings above the mantel; name
tags only for the current house; numbered plates, chimney labels and family-coloured chimney crowns; a gold plate
on the spot; coloured roofs; a clearer start view (sign, bridge signs, lamp posts); a brightening sunrise sky.

Re-tested in the hidden client (server `sneak`, port 25644):
- Boot clean, map v404 (and v401 with `instances: 1`) builds in 4-15 s, the lane check logs nothing.
- Kit: slot 0 is `minecraft:paper` with `minecraft:item_model` (shows as a red shulker box in the hotbar).
- Deopped: `/home` → "Not on Christmas Eve!", an RCON same-world `tp` was cancelled (position unchanged);
  a cross-world `tp` ended the run with a world-change leave and the inventory came back.
- Notice meter: standing in the Hollys' room, the kid's name turned "? Sleepy Kid" 0.3 s before the spot.
- Name tags: on the Hollys' roof `CustomNameVisible` was 1 for Sleepy Kid and unset for Mum; in the Merrys, 1 for Mum.
- Standing 0.6 blocks from a sleeping kid in a delivered house for 2 s: not spotted.
- Walking deliveries from the hearth: houses 1 and 4 (after a 7.4 s wait); house 2 and 6 attempts by a crude
  script were spotted (house 6's Mum lane was then moved off the route: 22% → 28% clear in the model).
  Superseded by the measured on-foot pass below: every house is deliverable on foot.

## On-foot fairness (2026-12-01, measured)

Goal: a careful player who watches the watchers can deliver every house on foot (no teleports, no admin).
No gameplay change was needed; the numbers below are from the unchanged v404 map and `Watcher.java`.
One small fix from the run: on the last delivery the action bar kept the house's "1 awake" line under the win
title (the run ended before the next HUD tick); `deliver` now shows the house's ✔ line before `win`.

**The honest walker** (test scripts in `%USERPROFILE%\xmas-teststack\sneak-fair\`, outside the repo):
- XmasTester1 is deopped (no `xmas.admin`), adventure mode, hidden client c1 on the `sneak` server.
- It only uses what the client sees: every ~40 ms the watchers' positions, facing and names ("Zzz" = dozing,
  "?" = noticing) from the bridge's `fb_entities`, plus the rules a player learns by watching (lanes, the ±70°
  sweep at stops, the 40° cone, ranges, the notice meter). A particle filter tracks each watcher's hidden state
  (pause phase and sweep side, doze time left).
- It walks off the roof spot into the chimney, catches the ladder with sneak (feet ~67.6, hidden), faces the
  room and watches. Every 3 polls it predicts, for 6 plans (walk / sprint / sneak × straight to the plate or
  along the island's hearth side), whether anyone's meter would pass 55% on the way, with safety margins
  (range +0.6, cone 46°, bump 1.5). When a plan's risk is ≤ 2% it lets go, slides down and walks on the
  movement keys (`fb_walk`), aiming a little past the plate's centre.
- Roof travel: plank path → west bridge → ridges and ridge bridges (1 → 3 → 5 → cross bridge → 6 → 4 → 2);
  after each delivery it climbs the shaft, steps onto the crown's snow, drops to the back slope and jumps onto
  the ridge.

**Per house** (all attempts with the final walker; 31 of 31 delivered on the first try, 0 spotted):

| House | Deliveries | Plans used | Notes |
|---|---|---|---|
| 1 | 6/6 | sprint, sneak (straight) | the kid's front row is mostly out of reach |
| 2 | 5/5 | sprint, sneak (straight) | go while Tommy is on the front row; sneak (range 4) also works |
| 3 | 5/5 | sprint (straight / island), sneak (island) | one "?" from Billy in a full run, never filled |
| 4 | 5/5 | sprint / walk (island) | |
| 5 | 5/5 | sprint (straight), walk / sneak (island) | |
| 6 | 5/5 | sprint / walk (island) | longest waits (5-21 s): go while Mum walks away or dozes; from her row the chimney breast hides the shaft, so the slide down is safe |

Failures seen while building the walker were all the walker's own: a stale doze state in its filter (house 1),
stopping 0.05 short of the plate (house 5, then Dad woke), and filter collapse on Mum's doze length (house 6).

**Complete honest run** (deopped, no teleports, sleigh to sleigh): all six houses delivered on the first try,
**won in 3m 32.20s with 0 lives lost** (server log: `won in 3m 32.20s (6/6 delivered, 3 lives ...)`), about
10 s per house spent watching from the chimney.
Shots: `shots\sneak\fair-6-walking.png` (the Merrys: Mum walking away, Ellie behind the island, the HUD
"3 awake"), `fair-6-delivered.png` ("Delivered!", Max Zzz), `fair-2-walking.png` (Tommy facing away),
`fair-2-delivered.png`.
- Full game won (1m 17.84s, new best), home after 5 s with an identical inventory (diamonds, logs, sword);
  every present cell air again, eave bulbs grey, no villagers left.
- `instances: 1`: c2's join while c1 played kept c2 in the overworld; `/xmas leave` → "You left the line";
  joined again; `kill` while waiting dropped c2's diamonds (no keep-inventory); c1 left while c2 was dead,
  c2 kept the place and got the sleigh right after respawning; c2's leave restored it.
- Server stop while c1 was mid-run: "Disabling XmasGames" came before the disconnect, no SEVERE/threw lines;
  after the restart c1 was back in the overworld with an identical inventory.
- `/xmas rebuild sneak` right after a boot, then force-loading copy 2: exactly 15 TextDisplays (6 plates,
  6 chimney labels, the sign, 2 bridge signs), no duplicates.
- Shots: `shots\sneak\v4-*`, `v4b-*`, and the refreshed `final-*.png`.

## How it was tested (2026-12-01, local server `sneak` on port 25644, hidden client c1, plus c2 for two-player tests)

All of these passed:

1. **Build.**
   - `build.ps1 -Game sneak` compiles with no warnings.
   - Boot is clean (only the 5 known oshi lines).
   - The map builds in 4-15 s, and the path check reports no warnings.
2. **Visual passes.** I took three rounds of screenshots (`shots\sneak\v1-*`, `v2-*`, `v3-*`) from 10-12 viewpoints, including the player's own view. Fixes after each round:
   - The forest was too tall and hid the sky. The hills are lower now, with shorter and fewer trees, and some decorated ones at the edge.
   - String lights hung at head height. They are higher and fewer now.
   - I removed the icicles under the bridges, moved the candy canes and lamp posts out of the start view, and gave the plateau a plank path.
   - The bare hill flanks got trees, rocks and lanterns.
   - The door name plates were hidden behind the garlands. They now sit in front of them, scaled 1.35.
   - The win fireworks went off in the player's face inside the house. The winner is now lifted to the hill.
   - The final shots are `shots\sneak\final-01.png` .. `final-08-*.png`.
3. **Win run.**
   - The kit was checked.
   - Walked the plateau path, the bridge and the ridge, then down to the Hollys' chimney rim, and dropped in (2.4 s ladder slide).
   - Walked into the room and was **spotted** by Sleepy Kid: title, kid line, roof teleport, 2 lives.
   - Delivered all 6 (house 1 by timing and walking in a later run, the rest tp-assisted onto the spot while no awake watcher was within 4.7 blocks and Santa sneaked).
   - Result: "Merry Christmas!", a new best of 1m 58.93s (later 1m 47.11s), and home after 5 s with the **inventory identical** (diamonds and logs).
   - `/xmas top sneak` and `/xmas stats` show the time.
   - Every present cell was back to air, the eave bulbs were back to grey glass, and no villagers were left.
4. **Walking delivery.** Hung hidden in the chimney shaft (sneak on the ladder) until the kid dozed away from the path, slid down and walked to the spot (2.8 s). Delivered unseen.
5. **Lose run.**
   - Climbed out of a chimney by its ladder onto the roof, and the Village Map printed its list.
   - Out of bounds sent me back to the sleigh with no life lost.
   - Lost every life to watchers (bump), which gave "Caught!" and sent me home with an identical inventory.
6. **Leaving.**
   - `/xmas leave` mid-run restored everything.
   - Disconnecting mid-run and rejoining restored the player in the overworld with their items.
   - Stopping the server mid-run and rejoining also restored them (the location-only stash was used).
7. **Two players at once.** c1 was in copy 1 (x 0.5) and c2 in copy 2 (x 256.5). Each saw only themselves and their own 11 watchers, and both were restored on leaving.
8. **Queue** (`instances: 1`). c2 was queued and stayed home with its items. When c1 left, c2's sleigh started at once. `/xmas stop sneak` restored c2.
9. **Performance.**
   - While playing, MSPT averaged 0.8-2.1 ms with a max of about 20 ms.
   - The join tick peaked at about 45 ms (the core's join teleport and stash write).
   - `/xmas rebuild sneak` kept TPS at 20 with a 38 ms max tick.
   - No exceptions from XmasGames in any log.
10. **Bug found and fixed in testing.** On the tick Santa was spotted, the delivery check still used the pre-teleport position, so a delivery could count in the same tick. The tick now ends right after a spot.

## Known limits

- The current house's name tags show through walls. This is intended: it lets Santa time a drop from the roof.
- Windows (stained glass) block the watchers' sight, so Santa can't be seen from the street. Glass is treated as a wall.
- The name plates, chimney labels and signs are spawned when the map is ready, and their chunks are loaded async.
  - A plate's ✔ is only updated while its chunk is loaded. During a run the run's chunk tickets keep it loaded, and the plate is reset at the start of every run.
  - Each map-ready tags them with a new generation id (PDC `xmasgames:sneak_plate`); older copies (for example the ones a
    `/xmas rebuild` leaves in unloaded chunks) are removed when they are found next to a new plate or when their chunk loads.
- Changing `instances` needs a restart (and rebuilds the map). `/xmas reload` changes the other settings for new runs.
- Admins (`xmas.admin`) can still teleport and use any command during a run (the tests use that).
- Teleports into `xmas_sneak` from outside a game (an old /home there, /tpa, /back) are refused by the core world
  guard (CORE_API.md §8), so they no longer reach the village outside a run.
