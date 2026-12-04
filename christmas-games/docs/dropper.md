# Chimney Drop (`dropper`)

Single-player multi-stage dropper (DESIGN.md 4.3). **10 original Christmas maps** (4 easy, 4 medium, 2 hard; **31 vertical stages**, 450–840 blocks of total fall per map) arranged in two scenic rows across a sculpted snowy valley with a frozen lake and an alpine mountain backdrop.

Class `net.petsmc.xmas.games.dropper.ChimneyDropGame` (extends `BaseGame`), package `games/dropper/`:

| File | What |
|---|---|
| `ChimneyDropGame.java` | game runtime: 5-of-10 runs, stage checkpoints, splat/pool checks, per-player night sky, `/xmas dropper goto`, `best-ms-v5` & per-map stats |
| `DropperLevels.java` | 10 maps / 31 stages pure geometry (thread-safe): centres, heights, pool y, ledge/bounds/pool tests, spawns, signs, visit & finish spots |
| `DropperFairness.java` | static fairness verifier run on every stage of the finished Blueprint at build time (any FAIL aborts the build safely before clearing the old map) |
| `DropperKit.java` | shared shaft shells (1-thick underground walls), diving boards, unmistakable glowing pools, sculpted snowy valley, frozen lake, custom pines & mountain backdrop |
| `DropperEasyMaps.java` | Maps 1–4 (`pines`, `peppermint`, `giftwrap`, `chandelier`) |
| `DropperMedMaps.java` | Maps 5–8 (`gingerbread`, `workshop`, `icecave`, `stables`) |
| `DropperHardMaps.java` | Maps 9–10 (`aurora`, `chimney`) and the Grand Finish Balcony |
| `DropperMap.java` | async build coordinator + `Connect.finish(bp)` + per-map block count logging |

`MAP_VERSION = 5`.

## How it plays

1. `/xmas join dropper` (or `/xmas` menu). Each ranked run picks **5 of the 10 maps at random**: 2 easy, 2 medium, 1 hard (in ladder order). Your inventory is stashed, you receive only the red-bed **Leave Game** item (slot 9) in ADVENTURE mode, and other dropper players are hidden (`hide-others`).
2. Each map consists of **3–4 vertical stages** (140–250 blocks per stage). Walk off the striped diving board, steer while falling, and land in the glowing water pool at the bottom.
3. **Stage checkpoints & splats:** touching any solid ground outside the board (client `isOnGround()` or server-side `World#hasCollisionsIn`), leaving shaft bounds, using flight/banned effects, or beating `minFallMs` counts a fail and returns you immediately to **the current stage's board** (velocity and fall distance zeroed).
4. **Advancing:** landing in an intermediate stage pool advances you after `next-stage-delay` (default 10 ticks) to the next stage's board. Landing in a map's final stage pool records your per-map best time (`best-ms.<mapKey>`) and advances after `next-level-delay` (default 20 ticks) to the next map.
5. **Night sky (`aurora`):** stages of Northern Lights Abyss set per-player midnight (`p.setPlayerTime(18000, false)`) and always reset via `p.resetPlayerTime()` on stage exit, leave, finish, or rejoin.
6. **Finish:** clearing the 5th map's final stage lifts you onto the **Grand Finish Balcony** on Map 10's crown overlooking the valley, launches private fireworks, records your 5-map run time in `best-ms-v5` (leaving legacy pre-v5 `best-ms` untouched), awards `wins` + `Rewards.COMPLETE`, and sends you home after `finish-delay` (default 100 ticks).
7. **Admin testing:** `/xmas dropper goto <map> <stage>` (`xmas.admin` only) marks the run **unranked** and teleports the tester directly onto that stage's board.

## The 10 maps (31 stages, 1,559,097 blocks total)

World `xmas_dropper` (void, SNOWY_PLAINS, time 6000, snowing false; live `view-distance=10`). Compact 2-row layout across `x -196..196`, `z -152..94`, `y -54..232`. Visit / world spawn: `(0.5, 122.0, 146.5)`, yaw `180`, pitch `15`.

| # | Key | Name | Diff | Stages | Fall Heights (Total) | Interior `h` | Signature Obstacle & Set Pieces | Blocks |
|---|---|---|---|---|---|---|---|---|
| 1 | `pines` | Frosted Pines | Easy | 3 | 140 + 150 + 160 (**450**) | 10 | Branch rings with radial gaps; giant star jump-off, bauble clusters | 105,512 |
| 2 | `peppermint` | Peppermint Factory | Easy | 3 | 145 + 155 + 170 (**470**) | 10 | 90°-switching candy-cane pipes; giant peppermint wheels, copper candy vat | 88,130 |
| 3 | `giftwrap` | Gift Wrap Avalanche | Easy | 3 | 150 + 165 + 175 (**490**) | 10 | Gaps between stacked giant presents & ribbon beams; colossal 3D bow loops | 91,163 |
| 4 | `chandelier` | Ornament Ballroom | Easy | 3 | 155 + 170 + 185 (**510**) | 10 | Dodging round glass ornaments & tiered chandeliers; mirror-ice floor | 97,236 |
| 5 | `gingerbread` | Gingerbread Skyscraper | Medium | 3 | 175 + 190 + 210 (**575**) | 9 | Offset 2×2 needle plates; furnished room vignettes, icing waterfall | 107,364 |
| 6 | `workshop` | Toy Workshop Gears | Medium | 3 | 180 + 195 + 215 (**590**) | 9 | 1×2 lattice slots; giant interlocking cogs, toy train viaduct, rocking horse | 102,549 |
| 7 | `icecave` | Frozen Falls Cavern | Medium | 3 | 185 + 200 + 220 (**605**) | 9 | Narrow chutes & blue-ice crystal pillars (blue-free last 65 blocks above pool) | 108,041 |
| 8 | `stables` | Reindeer Hayloft | Medium | 3 | 180 + 200 + 220 (**600**) | 9 | Stage 2 roofed dark hayloft lit only by hazard lanterns; rafters, hay bales, hanging sleigh | 102,648 |
| 9 | `aurora` | Northern Lights Abyss | Hard | 3 | 210 + 230 + 250 (**690**) | 8 | 1×1 holes & diagonal threading; midnight sky, floating islands, moon (blue/aurora-free last 65 blocks) | 106,708 |
| 10 | `chimney` | Santa's Last Chimney | Hard | 4 | 180 + 200 + 220 + 240 (**840**) | 8 | Everything combined, tight offsets; ember grates, mantel stockings, cocoa-pot pool & Finish Balcony | 131,309 |
| — | *valley+mountains* | Sculpted Valley, Frozen Lake & Alpine Backdrop | — | — | — | — | Rolling snow hills, frozen lake with pier, lantern paths, custom pines, rocky mountain ridge | 518,437 |

Total: **1,559,097 blocks**, clearing v4 and pasting v5 in **~13 s** at `build.max-ms-per-tick: 10`.

## Fairness model (`DropperFairness.java`, v5)

`DropperFairness.verify(Blueprint, Stage, List<LayerSpec>)` runs on every stage before pasting and writes the full ASCII report + both safe lines to `plugins/XmasGames/dropper-fairness.txt`. Any `FAIL` throws and aborts the map build before the old map is cleared.

- **State space:** player centre `(u, w)` on a quarter-block grid aligned to block centres (`0.00 / 0.25 / 0.50 / 0.75`) paired with a 2D sideways-velocity bucket `(vxBucket, vzBucket) ∈ {-1, 0, +1}` (9 states).
- **Physics:** vanilla fall `vy = (vy - 0.08) * 0.98`. Between layers, only ticks after the head clears the upper layer and before the feet reach the lower layer count. The first 5 ticks (0.25 s reaction delay) coast under air drag `0.91`; remaining ticks apply air strafe (`0.02` on easy, `0.026` sprint on medium/hard) scaled conservatively (`0.72 / 0.80 / 0.88`).
- **Per-layer opening spec (`OpeningSpec`):** `OPEN_3X3` (easy), `OPEN_2X2` or `OPEN_1X2` (medium), `OPEN_1X1` (hard).
- **Safe-line overshoot tolerance:** inflated 0.6×0.6 player box must remain clear under `±0.50` (easy), `±0.30` (medium; `±0.15` along the 1-wide axis of a `1×2` slot), or `±0.15` (hard; a 1×1 hole leaves `±0.20` clearance).
- **Two valid lines:** after finding `safe line 1`, a second 2-state DP verifies a second complete safe line (`safe line 2`) exists that differs from line 1 by `≥ 2.0` blocks at some obstacle layer.
- **Gap & margin rules:** the 1-block margin ring is always solid; any solid block in a gap between layers must be directly capped from above and never intersect the path segment.

All **31/31 stages PASS** with 2+ valid safe lines and 0 exposed gap blocks.

## Leaderboards & config

- **Stats fields:**
  - `best-ms-v5`: 5-map run best time (default for `/xmas top dropper`, `/xmas stats`, and the `/xmas` menu).
  - `best-ms.<mapKey>`: per-map best time (e.g. `/xmas top dropper best-ms.pines`).
  - `best-ms`: legacy pre-v5 times preserved untouched.
- **Config (`config.yml`, section `dropper:`):** `time`, `snowing`, `icon`, `hide-others`, `next-stage-delay` (10), `next-level-delay` (20), `finish-delay` (100), `fail-cooldown` (10), `particles`, `debug`.
