# TNT Run: "North Pole Plaza" (`tntrun`)

Class `net.petsmc.xmas.games.tntrun.TntRunGame` (extends `ArenaGame`), map in `TntRunMap`.
Spec: DESIGN.md section 4.1. World `xmas_tntrun` (config `worlds.tntrun`).

## How it plays

- `/xmas join tntrun` puts you in the lobby: a railed balcony with a log cabin on a rock tower over the
  north side of the arena. You can see every floor from there but can't drop in (anyone who leaves the
  balcony area is put back on the spawn).
- At `min-players` (2) the core countdown starts (30 s, 10 s when full). Players are spread over 16
  spawn spots on the top floor (the six arm spots first, in a random order each round, then the hexagon
  ring, then the middle), get 3 feathers (= double jumps) in hotbar slot 1 and the Leave bed in slot 9.
- 5 s "Get Ready" countdown: nothing vanishes yet. At **GO** the floor starts to go:
  - every tick, for each alive player, every floor block under the bounding box (x +-0.3, z +-0.3) at the
    block below the feet and up to 2 blocks lower (so jumping doesn't save you) is scheduled;
  - `remove-delay` ticks later (8) that block **and the TNT under it** (and any icicle hanging under it)
    are set to air without physics, with a small snowflake puff and a soft snow sound;
  - a Set dedupes the scheduling; standing still drops you through.
- Five floors, 11 blocks apart (`y 104, 93, 82, 71, 60`), **nested bottom-up**: every floor lies inside
  the nesting outline of the floor under it (the map code clips any leftover overhang and logs the count
  at enable), so a block that vanishes under you drops you onto the next floor, except over deliberate
  cut-outs and chokepoint gaps.
- Out:
  - below y 50 ("fell through every floor") — into a glowing icy chasm below (`y 16..46`);
  - more than 34 blocks from the middle ("flew out of the plaza"); the biggest floor ends at r 32.5 and
    everything else (alpine cliffs, lobby lodge and its decor) starts at r >= 38;
  - standing on anything that is not a floor block for 10 ticks (anti-perch: decor, ledges, a block an
    admin left behind): cause `perch`, broadcast "stood off the floors", logged as "stood on a non-floor block
    at x y z";
  - if the meltdown has taken every ring and someone is still "alive" 5 s later, they are out too (a round
    can always end).
  Eliminated players watch as spectators from a point high above the south side (a chat line offers a
  clickable `/xmas leave`, since spectators can't use the bed). Each elimination is logged
  (`TNT Run: <name> is out (<cause>) after <n> s`).
- **Double jump**: jump in the air (allowFlight trick: the flight toggle is cancelled and turned into a boost
  up and forward), or right-click the feather. 3 per round, 1 s cooldown, **one per landing** for both ways
  (the feather says "Land first" in the air). With none left slot 1 shows a grey "None Left" marker and a
  try says "No double jumps left!". The jump counter can't be moved, dragged or swapped to the offhand.
- **Meltdown**: the action bar counts down to it from GO ("Meltdown in 2m 30s", red for the last 10 s with a
  chat warning). At `meltdown-after` (150 s) the outer ring of every floor melts, one ring (1 block of
  radius) every 2 s, inwards. The ring that goes next is turned to **magma** one step ahead, so you can see
  where it is coming. Blocks already scheduled under a player melt too. Titles, sounds and chat about the
  meltdown go to the round's players and spectators only (not to the next round's queue in the lobby).
- Round settings (`remove-delay`, `meltdown-*`) are read once at round start, so `/xmas reload` mid-round
  applies from the next round.
- Last one alive wins (core: title, fireworks, jingle, broadcast, stats, rewards). Solo force-start ends
  when that player is out ("You lasted ..."). The loser's "Better luck next round" subtitle is white here
  (the core grey disappears against the snow).
- After the round only the floor blueprint (tops + TNT + icicles, ~16K blocks) is pasted back. The
  "already scheduled" set is cleared at every round start and before `/xmas rebuild`, so a rebuild in the
  middle of a round can't leave blocks that never vanish.
- TNT never primes or explodes: the core cancels it, and the game cancels `TNTPrimeEvent`,
  `ExplosionPrimeEvent` and any `TNTPrimed` spawn in its world at HIGHEST as well.

## Config (`config.yml`, `tntrun:` section)

| key | default | meaning |
|---|---|---|
| `time` | 6000 | world time |
| `snowing` | false | snowfall (off by default so distant landmarks stay crisp) |
| `icon` | TNT | menu icon |
| `min-players` / `max-players` | 2 / 16 | core arena settings (also `lobby-countdown`, `full-countdown`, `go-countdown`, `ending-seconds` from `arena:`) |
| `remove-delay` | 8 | ticks between touching a block and it vanishing |
| `double-jumps` | 3 | double jumps per round |
| `double-jump-cooldown` | 20 | ticks between two double jumps |
| `double-jump-power` | 0.75 | forward speed of a double jump (blocks/tick) |
| `double-jump-height` | 0.62 | upward speed of a double jump (blocks/tick) |
| `meltdown-after` | 150 | seconds after GO before the meltdown |
| `meltdown-interval` | 40 | ticks between meltdown rings |
| `meltdown-warning` | 10 | seconds of warning before the meltdown (0 = none; never more than `meltdown-after`) |

## Messages (`messages.yml`, `tntrun:` section)

`how-to` (list, sent on lobby join), `round-start`, `lobby-sign` (TextDisplay over the cabin door),
`countdown-subtitle`, `get-ready-subtitle`, `go-subtitle`, `winner-subtitle` (overrides of `arena.*`),
`eliminated-fell`, `eliminated-out`, `eliminated-perch`, `item-jump-name`, `item-jump-lore`, `item-jump-none-name`,
`item-jump-none-lore`, `jump-used`, `jump-none`, `jump-wait`, `hud` (with `<time>` to the meltdown),
`hud-meltdown-soon`, `hud-meltdown` (all three start with the ice ❄), `meltdown-warning`, `meltdown-start`,
`meltdown-title`, `meltdown-subtitle`. Placeholders: `<jumps>`, `<alive>`, `<seconds>`, `<time>`, `<player>`, `<left>`.
Every other line comes from the core `arena.*` set.

## Map (MAP_VERSION 7, 312,020 blocks, builds in ~14 s on upgrade)

Everything is centred on x 0, z 0.

| what | where |
|---|---|
| Floor 1 (top) | y 104, TNT y 103: six-armed crystalline snowflake (hexagon core + arms to r 22.8). Calm matte snow/calcite/light-blue terracotta palette that strongly contrasts with the magma meltdown telegraph |
| Floor 2 | y 93: pine-wreath ring with 4 timber bridges and central hub (r 25.5), calm moss/green terracotta & pale oak |
| Floor 3 | y 82: archipelago of a centre island plus 6 perimeter islands linked by 2-wide chokepoint bridges (r 28.0), calm purple/magenta terracotta & calcite |
| Floor 4 | y 71: 8-point polar star with 4 diagonal cut-outs (r 30.2), calm cyan/light-blue terracotta & snow |
| Floor 5 (bottom) | y 60: glacier basin with cut-outs (r 32.5), calm light-gray concrete / snow / calcite / cyan rim |
| Icicles | packed ice + blue ice + downward end rod tips under floor edges (vanish with their block) |
| Death y / bounds | y < 50; horizontal distance > 34 |
| Ice chasm | y 16..46 below the arena: sculpted deepslate canyon, glowing sea-lantern/ice veins, crystal spires |
| Spawns | 16 on floor 1 (y 105): 6 on the arms, 6 on the inner ring, 4 near the centre, all facing inward |
| Lobby | Alpine Timber & Stone Lodge on the north overlook: deck y 112 (stand on 113), spawn (0.5, 113, -43.5) facing south over the arena; railed deck x -13..13, z -66..-38 with explicitly connected spruce/glass railings (no barrier wall); warm hearth cabin behind |
| Spectate | (0.5, 122, 38.5), yaw 180, pitch 36 |
| Visit / world spawn | (36.5, 126, -34.5), yaw 42, pitch 22 |
| Surroundings | Sculpted alpine crater cliffs (r 38..94) with geological strata (snow cap -> calcite -> stone/andesite/tuff -> deepslate base), carved overhangs, rock buttresses, deep 3D frozen waterfalls with splash pools, organic multi-tier pine groves, and four asymmetric orientation landmarks: Grand Santa's Workshop & Clock Tower (South), Sleigh Launch Ramp with Reindeer (East), Holiday Express Train on a stone cliff viaduct (West), and the Alpine Lodge Lobby (North). All fences, panes, walls and corner stairs have explicit connected states via `Connect.finish`. |

## Testing (local stack, server `tntrun`, port 25641)

Screenshots: `%USERPROFILE%\xmas-teststack\shots\tntrun\` (`final-01..06.png` = map v6; `t-*` = the
verify-and-fix test runs, `v6-*` = review viewpoints). Verify-and-fix run (2026-12-01), hidden client c2 solo
plus c1 + c2 together:

- feathers: x3 in slot 1 at GO; clicking them in the inventory and pressing F (offhand) changed nothing;
  right-click jump twice within 0.3 s used only one (3 -> 2); after landing it worked again (2 -> 1); the
  double-tap trick used the last one and slot 1 became the grey "None Left" marker;
- HUD: "Double Jumps 3 » 1 alive » Meltdown in 13s" at GO;
- meltdown (meltdown-after 30, remove-delay 400): the outer ring was magma before the first step, the
  next ring kept turning to magma ahead of the melt (screenshot), the solo player was finally out (fell);
- anti-perch: a stone placed at (2, 103, 2) and the player put on it -> out; the player put on the tower-face
  wreath at (0.5, 90, -35.7) -> out (bounds);
- `/xmas rebuild tntrun` in the middle of a round: the player went home; in the next round the block under
  the old spawn (part of the aborted round's trail) vanished under the player again;
- every round ended with the player back in the overworld, adventure, 5 diamonds and XP 7 as before.
- full two-player round to a win and exact restore: see the final report of the verify-and-fix run.
