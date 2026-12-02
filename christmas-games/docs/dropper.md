# Chimney Drop (`dropper`)

Single-player dropper (DESIGN.md 4.3). Five Christmas shafts, one clock. Class
`net.petsmc.xmas.games.dropper.ChimneyDropGame` (extends `BaseGame`), package `games/dropper/`:

| File | What |
|---|---|
| `ChimneyDropGame.java` | the game: runs, tick checks, titles/bars, finish, rewards, menu status |
| `DropperLevels.java` | level geometry (main-thread safe): centres, heights, ledge/bounds/pool tests, spawns, finish spot |
| `DropperMap.java` | the whole map as a Blueprint (async), one method per level + shared pieces + surroundings |
| `DropperFairness.java` | static fairness check run on the finished Blueprint at build time |

`MAP_VERSION = 4`.

## How it plays

1. `/xmas join dropper` (or the menu). Your things are stashed, you get only the red-bed **Leave Game** item (slot 9),
   ADVENTURE mode, and you start in the cosy start room of level 1, facing the shaft. Other dropper players are
   hidden from you and you from them (`hide-others`).
2. Walk out through the doorway onto the striped **diving board** (3 wide, it reaches 7 blocks into the shaft).
   Step off any side of it or its tip, steer while you fall (look + walk keys) and land in the **water** at the bottom.
3. **Splat:** any of these sends you back to the level's start at once (velocity zeroed, fall distance reset,
   "Splat!" title, sound, fail counted):
   - the client says you are on the ground (`isOnGround()`) anywhere but the start room / board;
   - server-side, your feet rest on a collidable block (`World#hasCollisionsIn` on a 0.06-deep box under the feet,
     so light blocks, water and thin snow never count). Unlike a "not going down" timer this never fires on a
     client or network hitch in open air, and a client that hides its on-ground flag still splats;
   - you leave the shaft bounds;
   - mid-fall you have flight, another game mode, or Slow Falling / Levitation / Jump Boost / Speed / Dolphin's
     Grace (these are always taken away at once; flight toggles are cancelled);
   - you reach a pool faster than vanilla free fall from the board allows (70% of the free-fall time; a
     modified fast-fall client): logged as a warning with the player's name.
   After a splat or a level change, `fail-cooldown` ticks (default 10, clamped 2-20) debounce the fail count: a
   player who is off the ledge during it is put back without another fail (the checks never switch off).
4. **Water:** "Level 2/5 » Ornament Drop / Splash! » 12.34s" title, splash particles and sound; 1 s later
   (`next-level-delay`) you are on the next level's **board root** with a chime (no running time spent walking
   through the start room). Splats once the clock runs also put you on the board root; only level 1 before the
   first jump starts in the room.
5. **Clock:** starts (bell) the moment your feet drop below the first board, stops when you land in the 5th pool.
   Boss bar = total time + level; action bar = level, name and fails.
6. **Finish** (5th pool): you are lifted out of the cocoa pot onto the **finish balcony** on the crown of Santa's
   Chimney (open sky, facing the village), the boss bar turns green, "You Made It!" title (or "New Personal Best"),
   harmless fireworks over the village + jingle, chat summary, personal best (`Stats.best-ms`, `/xmas stats`,
   `/xmas top dropper`, menu "Your Best"), `wins` + 1, then home with all your things after 5 s (`finish-delay`), or
   `/xmas leave` at any time. The `going-home` line has a clickable `/xmas join dropper`: clicking it (or the menu)
   during the 5 s sends you home at once and starts a new run (`hasFinished` is true in `Phase.FINISHED`).
   `plays` + 1 on every join. The console logs
   `Chimney Drop: <name> finished in <time> with <n> fails`.
   The fireworks are hidden from every other dropper player (they are on their own runs).
7. **Rewards** `rewards.dropper.complete` run only after the stash is restored (items or XP given while the player
   still holds the game inventory would be wiped by the restore). Since the full-plugin review this is the core's
   job for every game: the finish calls `Rewards.give`, which stores `reward-owed-complete` in `stats.yml` while the
   player is still in the game (only when `rewards.enabled`); `BaseGame.leave` pays it on the next tick after the
   restore (natural finish, `/xmas leave`, the bed, stop, rebuild), or 2 s after the next join after a quit or server
   stop. An old `reward-owed` counter from earlier builds is still paid as `complete`.
8. Small client-only particles while falling, on a ring beside / above you (never between you and the hole):
   snowflakes (levels 1-4), embers and ash (level 5).

Leaving: `/xmas leave`, the Leave bed, quit, kick, death, world change, `/xmas stop dropper`, `/xmas rebuild dropper`
and plugin disable all go through `BaseGame.leave`; `onLeave` cancels the player's pending step (next level / go home)
and hides their boss bar; the core restores the stash and un-hides players. One main-thread task (`every(1)`) does all
checks; it does nothing when nobody is playing. Robustness:
- a failed join (an exception after the run was created) removes the run, the boss bar and the hiding before the
  core restores the stash;
- `splat` and the next-level step set the run state before teleporting, so a failing teleport can't count a fail
  every tick or leave a player stuck;
- watchdog: a run still LANDED `next-level-delay + 40` ticks after landing (a lost step) moves on, and one still
  FINISHED `finish-delay + 40` ticks after the finish is sent home;
- the tick logs the first 20 exceptions with stack traces.

## Levels and map layout

World `xmas_dropper` (void, SNOWY_PLAINS, time 6000, no snowfall). Each shaft is a 2-thick walled square tower on a
snowy plain; shaft centre `(cx, 0)`, interior `cx-h .. cx+h`, `-h .. h` (the outer interior ring is the "margin" where
wall decor may stick out). Water: y 3..6 in every pool (surface ~6.9); the floor round it is flush with the water.
Start room: outside the north wall, interior z `-h-3 .. -h-8`, x `cx-4 .. cx+4`, floor = board height.
Board root spawn (levels 2-5, and after splats once the clock runs): `cx+0.5, ledgeY+1, -h+0.5`, yaw 0, pitch 35.

| # | Name | Diff. | cx | h (interior) | board y | room spawn (feet) | obstacle layers (y) | pool |
|---|---|---|---|---|---|---|---|---|
| 1 | Candy Cane Forest | Easy | 0 | 9 (19x19) | 101 | 0.5 102 -12.5 | peppermint lollipops 77-78; candy-cane forest on a snowy plate with 4-5 wide holes 45-63 | rounded square, half 6 |
| 2 | Ornament Drop | Easy | 48 | 9 | 111 | 48.5 112 -12.5 | 3 log branches with hanging baubles (r 2-3.5) 78-91, 49-61, 18-33 | circle r 6.2 at (0,-2) |
| 3 | Gingerbread Tower | Medium | 96 | 9 | 121 | 96.5 122 -12.5 | 5 icing floors with 2x2-3x3 holes, candy frames, corner lamps: 99-106, 79-86, 59-66, 39-46, 21-28 | circle r 3.2 at (4,-4) |
| 4 | Present Avalanche | Medium | 144 | 9 | 126 | 144.5 127 -12.5 | 3 piles of giant presents with 2-wide gaps: 92-101, 64-74, 34-43 | circle r 4.2 at (3,-3) |
| 5 | Santa's Chimney | Hard | 192 | 7 (15x15) | 136 | 192.5 137 -10.5 | 5 stone dampers with offset openings framed in embers + lanterns on chains: 111-114, 89-92, 67-70, 45-48, 25-28 | 3x3 "cocoa pot" by the hearth at (4,-3) |

Level 5 route: from the board get over to local x 3..4, z -4..-3 before the First Damper (about 2 blocks of steering
in the first 23 blocks: the hard part), then hold that 2x2 column. Every route opening has a different, offset shape
(3x3, 3x3 shifted, 2x3, 3x2, 3x2) but all of them share that column. The other openings are decoys.

Every shaft: themed inner/outer walls (fir forest + candy stripes; stripped/spruce trunk + drooping snowy boughs;
gingerbread with piped icing and gumdrops; red polka-dot wrapping paper + gold ribbons and a gold bow; soot-streaked
bricks with embers), lit windows, garlands with bulbs, invisible light blocks in the margin and a sparse interior grid,
a lit crown (merlons, corner towers with little trees, icicles, string lights over the opening), the start room
(carpet runner, fireplace with stockings, presents, lanterns, garland), a TextDisplay sign over the board root
("Level 1/5 » Candy Cane Forest / Easy » Land in the water"), rim lights and candy lamps round the pool, a 2-high
stone-brick plinth with snow and sea-lantern lights round the foot, and presents at the south foot.

Map v4 details (from the review):
- every hole has a continuous 1-block frame (8 neighbours: red/white candy on the candy plate and icing floors,
  magma/blackstone embers on the dampers);
- peppermints: small discs (r < 3.5) are concentric red/white rings, the big one has six curved swirl arms;
- icing floors: snow-white icing with a piped white-terracotta grid every 4 blocks, a 2-block gingerbread border,
  ~10% sprinkles;
- Gingerbread Tower crown: stained-glass gumdrops on the merlons and a white icing cornice with drips;
- Present Avalanche: big boxes (5x5+) get a flat two-loop bow (Decor's 1-thick fin read as a comb from above);
- Santa's Chimney: stone-brick damper tops (they stand out from the brick walls), no random magma on the open
  surface; the cocoa pot glows (shroomlight basin, froglight/copper pot wall with shroomlight corners, marshmallows,
  invisible lights over it); outside: plain brick with stone quoins and bands, a row-based soot band at the top, a
  corbelled stone cap ring, and the finish balcony (spruce deck on corbels, fence railing, corner lanterns, garland,
  potted tree, present) on the south face of the crown.
Surroundings: snowy plain x -56..248, z -72..118 at y 6, a lamp-lit path with string lights at z 20-23, big trees with
presents between the towers, a forest behind, gingerbread houses / cabins / snowmen / ice spikes in front, string lights
swinging between the tower tops and a big wreath on each tower's south face.
Visit / world spawn: `96.5 118 116.5`, yaw 180, pitch 15. 308,921 blocks, built in ~6-9 s (9 s in the full jar's
first boot with the shipped 10 ms build budget).
Finish balcony spot: `192.5 146 11.5` (feet), yaw 0, pitch -12.

## Fairness (checked in code at build time)

`DropperFairness.verify` runs on the finished Blueprint for each level and logs
`Chimney Drop fairness Level N (key): PASS|FAIL (...)`; the full report with ASCII maps of every layer, a sample
path and the **safe line** is written to `plugins/XmasGames/dropper-fairness.txt`.

- Layers are declared as data (`LayerSpec(label, yTop, yBottom)`); the mask of a layer = every collidable block in its
  y range (`Material.isCollidable`, with the invisible LIGHT block excluded by hand), margin ring always solid.
- Player = 0.6x0.6 box, centre on a 0.25 grid. Usable where the box hits only open blocks and the centre block is in
  a fully open `minHole x minHole` square (3 on easy levels, 2 otherwise).
- Fall: `vy = (vy - 0.08) * 0.98` from rest at the board (walk-off, gravity-first = slightly less time).
- Steering between two layers: only the ticks after the head clears the upper layer and before the feet reach the
  lower one; reach from REST without sprint (`v = (v + 0.02) * 0.91`, top ~0.22 b/t); the move needed must be at
  most **half** of that reach. Straight moves may not pass through blocks hanging in a gap, and every block in a gap
  must be capped (nothing to land on).
- **Overshoot slack (momentum):** air drag leaves ~10x the last strafe speed as drift, so a keyboard player lands up to
  ~0.5 block past the spot they aimed for. A level therefore also needs a safe line: at every layer a centre whose
  whole +/-0.5 square is usable, within the allowed move of the previous layer's safe centre (in practice:
  consecutive route openings share at least a 2x2 column). The old level 5 (consecutive openings sharing one block,
  a 0.4-block window) fails this rule; map v4 passes it on every level.
- Start = centres beside / in front of the board; goal = a reachable centre over pool water. PASS = a full path and a
  full safe line exist.

Results for map v4 (reachable centres per layer; centres with +/-0.5 slack on the safe line):

| Level | Result | Reachable per layer | With +/-0.5 slack | Safe line (world x, z), board → pool |
|---|---|---|---|---|
| 1 | PASS | 154 784 286 263 | 154 531 116 92 | (2.55,-6.20) → (2.05,-4.70) → (1.55,-4.45) |
| 2 | PASS | 154 770 293 141 141 | 154 624 114 26 26 | (50.55,-3.45) → (51.05,-2.20) |
| 3 | PASS | 154 98 46 40 24 24 24 | 154 30 12 12 4 4 4 | (98.55,-4.20) → (99.80,-4.20) |
| 4 | PASS | 154 351 163 105 97 | 154 98 6 4 4 | (146.55,-6.45) → (147.80,-5.20) |
| 5 | PASS | 122 96 48 36 36 36 36 | 122 28 8 4 4 4 4 | (194.55,-4.45) → (195.80,-3.45) → (195.80,-3.20) |

Because speed builds fast, the allowed move between deep layers is tiny (0.1-0.3 blocks): the real choice is where
you leave the board and the first 1-2 blocks of steering; after that you hold your column. Decoy holes that cannot
be reached, and a trap route on level 3 (left side, dead-ends on the kitchen floor), are on purpose.

## Config (`config.yml`, section `dropper:`)

| Key | Default | Meaning |
|---|---|---|
| `time` | 6000 | world time (noon: daylight reaches down the open shafts) |
| `snowing` | false | snowfall off: falling snow hides the holes below you |
| `icon` | WATER_BUCKET | menu icon |
| `hide-others` | true | players on a run can't see each other |
| `next-level-delay` | 20 | ticks from landing to the next level's board (1-200) |
| `finish-delay` | 100 | ticks on the finish balcony before going home (20-1200) |
| `fail-cooldown` | 10 | ticks after a splat / level change that debounce the fail count (2-20) |
| `particles` | true | snowflakes / embers round falling players (only they see them) |
| `debug` | false | log every splat with its reason and position (testing only) |

Rewards: `rewards.dropper.complete` (global `rewards:` section, off by default); see "Rewards" above. Stats field
`reward-owed-complete` (per player, game `dropper`; core `Rewards`) holds rewards earned but not yet paid.

## Messages (`messages.yml`, section `dropper:`)

`levels.<candy|ornament|gingerbread|presents|chimney>`, `difficulty.<easy|medium|hard>`, `sign`, `welcome-title`,
`welcome-subtitle`, `welcome`, `your-best`, `level-title`, `level-subtitle`, `splat-title`, `splat-subtitle`,
`action-bar`, `action-finished`, `bar-ready`, `bar-running`, `bar-finished`, `win-title`, `win-subtitle`,
`win-best-subtitle`, `finished`, `new-best`, `first-best`, `going-home`, `menu-status`.
Placeholders: `<level> <levels> <name> <difficulty> <fails> <time> <best> <old> <seconds> <count>`.
`/xmas reload` updates the floating signs too (loaded ones at once, the others when their chunk loads).

## How it was tested

### 2026-12-01, first build (map v3)
Build, boot, map build, two full runs (one with 0 fails, 45.95 s), two players at once, every leave path
(`/xmas leave`, bed, quit + reconnect, stop, reload, rebuild, server stop), HUD and visit screenshots.

### 2026-12-01, review fixes (map v4; server `dropper` 25643, hidden client c1)
- Build `.\build.ps1 -Game dropper`; boot with no XmasGames errors; map v3 → v4 in 7 s; every level PASS including
  the new safe-line rule (the fairness report prints the safe line per level).
- Steering: a small closed-loop test bot (bridge position + 1-tick strafe taps, no teleports) follows each level's
  safe line from the board edge. Honest full runs: **33.80 s and 33.40 s with 0 fails** (debug on: no splat logged),
  plus 3 more full runs for the reward tests (35-36 s). The new level 5 route was landed every time.
- Paths touched, each seen in the client / log:
  - levels 2-5 start on the board root; splats once the clock runs go to the board root;
  - deliberate drop off the level 3 tip onto the attic floor: "Splat!", "Fails 1" in the action bar (screenshot);
  - `effect give ... slow_falling` mid-fall: splat, effect removed; `gamemode creative` and Speed on the board:
    back to adventure, Speed removed, no splat (not dropped);
  - RCON teleport from just below the board to above the level 3 pool: log
    `reached the gingerbread pool in 250 ms (free fall needs at least 2170 ms): splat`, back to the board;
  - finish: teleported onto the balcony, green boss bar, title, fireworks rising over the village, chat summary,
    home after 5 s, inventory and XP identical;
  - rewards (test config `give %player% minecraft:diamond 3` + `xp add %player% 5 levels`): natural finish, `/xmas leave`
    in the 5 s window, and quit in the window + rejoin: every time diamonds 5 → 8 and XP 3 → 8 after the restore
    (before the fix they would have been wiped);
  - `/xmas reload` with an edited `dropper.sign` while the sign chunks were unloaded: the sign shows the new text
    when the player arrives;
  - quit mid-run (the client was taken over by another test): restored and moved home on the next join.
- Not run in a client: a join that throws (code path only), fireworks hidden from a second player (needs c2,
  which another agent held), a real fast-fall / no-ground-flag cheat client (simulated with teleports and effects).

## Known limits

- The fairness model is deliberately strict (from rest, no sprint, half reach) plus the +/-0.5 slack rule, so deep
  layers are near-aligned columns.
- Water is vanilla blue in the "hot cocoa" pot (biomes are fixed by the core's void world); the pot glows instead.
- The plausibility check only compares the fall time to free fall with 30% slack; it can't catch a client that falls
  at normal speed but moves sideways faster than vanilla (Paper's own movement checks apply).
- Owed rewards wait in `stats.yml`; a player who never rejoins never receives them.
- Long-distance spectator teleports (`/xmas visit`, tp across the map) can cause a one-off chunk-load spike; players
  never cross more than one shaft at a time.
