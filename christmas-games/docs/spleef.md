# Spleef: "Snow Globe" (`spleef`)

Class `net.petsmc.xmas.games.spleef.SpleefGame` (extends `ArenaGame`), map code in `SpleefMap`.
Spec: DESIGN.md section 4.2. **MAP_VERSION = 6.**

## How it plays

1. `/xmas join spleef` (or the menu) puts you on the **lobby balcony** high inside the glass globe, a step
   behind the glass-pane railing, looking down at the top floor. Each joiner gets a slightly different
   spot (so a full lobby doesn't stand inside each other). A floating sign over the hole explains the rules,
   and the how-to-play lines are sent in chat on joining the lobby.
2. At `min-players` (2) the 30 s lobby countdown starts. It is cut to 10 s when the lobby is full (16).
   Admins can use `/xmas forcestart spleef`, which works with 1 player.
3. Everyone is teleported to the **top floor**: 16 spots on a ring of radius 7.5 (the first players
   opposite each other, all facing the middle; more spots on rings of 3.5 and 10 if `max-players` is set
   above 16). Game mode is **SURVIVAL**.
   - The kit is the **Frost Shovel**: diamond shovel, unbreakable, Efficiency V, with a **tool rule**
     (speed 1000) for every floor material. The client therefore breaks the coloured, gold and
     sea-lantern cells at once too, exactly like plain snow (no server round trip, no crack animation).
   - The Leave bed is in slot 9.
4. A 5 s countdown runs, then **GO**. For the next **3 s (grace)** nothing can be dug: the action bar counts
   down, and hitting the snow shows "Not yet!" (the hit is cancelled). Then a **"Dig!"** title and a bell.
5. **Digging:** any floor block you hit breaks at once and drops nothing.
   - Floor blocks are the snow, the snowflake pattern and the gold/colour rim.
   - Each block dug gives **1 snowball** (at most 16 held; given in stacks of 16 if the cap is raised).
   - Nothing else can be broken or placed: not the glass, the balcony or the decor. Crafting is blocked,
     so you can't turn snowballs into snow blocks.
6. **Snowballs:**
   - A snowball that hits a floor block breaks it (block particles, a snow sound).
   - A snowball that hits another player pushes them away from the thrower (velocity 0.9 sideways,
     0.35 up). It does no damage. The target sees "<thrower> hit you with a snowball", the thrower
     "Hit! » <target>".
   - Only players still in the round can throw snowballs.
7. **Out:**
   - feet below **y 90** (through the bottom floor's blocks): out ("fell through the snow");
   - more than 19.5 blocks from the axis (nothing to land on out there) or above y 113: out ("was knocked
     out of the globe");
   - resting on anything that is **not a floor block** (a glass ledge of the globe, a lantern or light
     bulb under the balcony) for 10 ticks: out (cause `perch`, "hid off the snow"), so nobody can hide
     from the shovels;
   - leaving or disconnecting mid-round.
   Falls are judged by the game every tick (the core `deathY` is only a backstop at y 80). **Photo
   finish:** when every remaining player goes out in the same tick (the usual meltdown ending: the last
   cell melts under everyone), the highest one wins, and a coin toss decides a true tie, not the join
   order. A "Photo finish!" line goes to chat.
   The last player standing wins: title, fireworks, jingle, `wins` stat and `win`/`play` rewards. In a solo
   force-start the round ends when that player falls ("You lasted ...").
8. **In-round teleports:** `/tp`, `/tpa` and other command/plugin teleports inside the arena world are
   refused for players still in the round (a teleport would save a falling player). Leaving the world
   still works (the core then removes the player from the game).
9. **Meltdown** starts at `meltdown-after` (180 s), with a chat warning `meltdown-warning` (10 s) before:
   - the action bar always shows `Snowballs n/16 » N alive » Meltdown in 2m 52s`; in the last 10 s the
     countdown turns red with a hi-hat tick each second;
   - every 2 s the next ring of every floor turns to **ice** (the warning);
   - the ring that was ice before melts away, with snow particles and a fizz;
   - this goes from the rim inwards on all three floors at once, so every round ends;
   - safety net: 10 s after the last ring has melted, anyone still up is out (cause `perch`).
   Knocked-out players watch as spectators and get a clickable `/xmas leave` line (spectators can't use the bed).
10. After the 6 s ending, everyone gets their things back exactly as before. The floors are pasted back
    (priority BuildQueue job of about 2,100 blocks) and the lobby reopens for the next round.

## Config (`config.yml`, section `spleef:`)

| key | default | meaning |
|---|---|---|
| `time` | 6000 | world time (noon) |
| `snowing` | true | snowfall outside the globe |
| `icon` | DIAMOND_SHOVEL | menu icon |
| `min-players` / `max-players` | 2 / 16 | arena limits (spawn spots grow with `max-players`) |
| `grace-seconds` | 3 | seconds after GO before digging and snowball breaks work (0-60) |
| `snowballs-per-block` | 1 | snowballs for each block dug with the shovel |
| `snowball-cap` | 16 | most snowballs a player can hold (0-96) |
| `start-snowballs` | 0 | snowballs in the kit |
| `snowballs-break-floor` | true | a thrown snowball breaks the floor block it hits |
| `snowball-knockback` / `snowball-lift` | 0.9 / 0.35 | the push from a snowball hit (sideways speed, upward) |
| `meltdown-after` | 180 | seconds after GO before the meltdown (1-86400; clamped, no int overflow) |
| `meltdown-interval-ticks` | 40 | ticks between rings (each ring is ice for one interval, then gone) |
| `meltdown-warning` | 10 | seconds of chat warning before the meltdown (0 = none) |
| `globe-snow` | true | falling snowflake particles inside the globe (snow can't fall through glass) |

The arena keys `lobby-countdown`, `full-countdown`, `go-countdown` and `ending-seconds` can also go in this
section. Otherwise the global `arena:` values are used.

## Messages (`messages.yml`, section `spleef:`)

| key | where it shows |
|---|---|
| `shovel-name`, `shovel-lore` | the Frost Shovel |
| `snowball-name`, `snowball-lore` | the snowball item |
| `lobby-sign` (list) | floating TextDisplay over the hole in front of the lobby spawn |
| `how-to` (list) | chat on lobby join (with the prefix) |
| `dig-title`, `dig-subtitle` | title when the grace ends |
| `grace-bar` | action bar during the grace (`<seconds>`) |
| `not-yet` | action bar when hitting snow during the grace (held 1.5 s) |
| `bar` | action bar while playing (`<snowballs>`, `<cap>`, `<alive>`, `<meltdown>` = "2m 52s") |
| `bar-meltdown-soon` | the same in the last 10 s before the meltdown (`<seconds>`, red) |
| `melting-bar` | the action bar during the meltdown |
| `full` | action bar when the snowball cap is reached (held 1.5 s) |
| `hit`, `hit-by` | action bars for a snowball hit on a player (`<player>`) |
| `photo-finish` | chat when the last players go out in the same tick (`<player>` = winner) |
| `meltdown-soon` | chat warning (`<seconds>`) |
| `meltdown-start` | chat line when the meltdown starts |
| `meltdown-title`, `meltdown-subtitle` | title when the meltdown starts |
| `eliminated-fell`, `eliminated-out`, `eliminated-perch` | broadcasts when a player is out (below the bottom floor / out of bounds / resting off the snow or still up after the meltdown) |
| overrides of `arena.*`: `countdown-subtitle`, `get-ready-subtitle`, `go-subtitle` | arena lines with Spleef wording |

All other arena lines (`win`, `eliminated-title`, bars, ...) come from `arena.*`.

## Map layout (world `xmas_spleef`, everything round x 0, z 0, MAP_VERSION 6)

| what | where |
|---|---|
| Glass globe | hollow sphere, radius 40, centre (0, 104, 0). Frosted white/light-blue stained-glass gradient at the base (y 75-88) and snow-crown apex (y 136-144), crystal-clear glass at eye level (y 89-135) |
| Lobby balcony | deck at y 126, from radius 25.0 out to the glass (~33.4). Connected light-blue glass-pane railing with quartz posts and lanterns, red carpet ring, benches, lamps, and a **South Winter Arrival Gateway** framing the spawn |
| Lobby spawn | random spot at radius 27.4 ± 0.4, south ± 0.08 rad, y 127, facing the middle, pitch 28 |
| Lobby area (`inLobby`) | the deck only: y ≥ 125.5 and radius ≥ 25.0 (to R + 2). Queued players who drop in are sent back |
| Rules sign | TextDisplay at (0.5, 127.0, 15.0) — kept in chunk (0, 0), over the hole in front of the spawn |
| Top floor (2) | y 114: "Starlight Glade" — 40-wide 8-lobed alpine frost medallion with 4 diamond skylights at r 7.8. Snow/calcite + light-blue snowflake ribs, gold/sea-lantern rim gems (no ice). Spawns at y 115 on verified solid cells |
| Middle floor (1) | y 102 (12 below top): "Holly Archipelago" — offset (+2.5, -2.0) central octagonal hub + 5 outer islands linked by 3-wide chokepoint bridges and partial rim causeways. Snow/white + crimson/red terracotta trim (no ice) |
| Bottom floor (0) | y 90 (12 below middle): "Evergreen Crescent" — offset (-3.0, +3.0) scalloped arena with 4 large oval drop craters so upper edges aren't safe. Snow/calcite + green/lime holly veins (no ice). Out below y 90 |
| Melt rings | multi-source BFS distance from each floor's outer/hole edges (contiguous from 0) |
| Spectate spot | (0.5, 123, 22.5), yaw 180, pitch 38 |
| `inBounds` | radius 27.5 (`ARENA_R`) from the axis and below y 125; perch-free air band y 89-124 |
| Chandelier | sculpted gold/glowstone star (y 131-139) + six stained-glass baubles on chains high under the dome |
| Village | visible miniature alpine village at y 75-87 (below the perch-free band), seen through floor gaps and clear glass: frozen brook & arched stone footbridge, cobbled square, miniature clock-chapel, 7 warm-lit cottages, market stalls, plaza pine, snowmen, street lanterns |
| Pedestal | ornate sculpted base (y 53-74): stepped deepslate/dark-oak plinth, concave coving, recessed crimson drum with 16 proud pilasters, overhanging cornice with stair corbels & restrained gold trim, holly collar, and **raised Smooth Quartz `MERRY CHRISTMAS` lettering** (South & North) plus relief snowflakes (East & West) |
| Plaza island | sculpted rocky island (y 22-52, organic radius ~64-74) with layered rock strata and real cliff overhangs, icicles underneath, crystalline frozen lake with wooden skating pier, two alpine cottages, South Welcome Gate, custom leaning pines with clustered ornaments, and a hollow snow-capped alpine mountain & pine backdrop ring (r 76-110) |
| Visit view | (0.5, 84, 96.5), looking north through the Welcome Gate at the pedestal, globe, village and mountains |

Lighting: invisible light blocks sit on a grid 3 blocks under each floor, over the village and above the
balcony deck. Everything else is lit by froglights, sea lanterns and lanterns.

Safety band: between y 89 and y 109, nothing outside the floors is solid. A player knocked off a floor
always falls through to y 90 and never lands on decor. The perch rule (out after 10 ticks on a non-floor
block) and the 19.5 radius cover the rare cases where knockback could carry someone onto the glass or the
garlands under the balcony.

## Code

- `SpleefMap.floorBlocks()` lists every floor position with its block and melt ring
  (`ring = floor(r + 1.2 - dist)`, 0 = rim).
  - `SpleefGame` keeps them in a `Long2ObjectOpenHashMap`, and their materials (plus ice) for the
    shovel's tool rule.
  - `isFloor(block)` = that position is a floor position and isn't air.
  - The `BuildPolicy` allows breaking only floor blocks, only for alive players, only after the grace.
- `judgePlayers()` (every tick while RUNNING) does falls, perches and the photo-finish order
  (`knockOut`: shuffle, then a stable sort by height, lowest out first, so the last one left wins).
- `SpleefMap.full()` is the whole map (145,068 blocks, built async; 2 s for a rebuild alone, 6 s in the full
  jar's first boot while the other maps share the build budget).
  `SpleefMap.floors()` is the reset blueprint.
- No timers or entities leak: the meltdown and grace run inside `onTick`. Snowball entities are removed at
  round end. The snow-flurry, judge and sign tasks and the TextDisplay are owned by `BaseGame`
  (`every`/`spawn`).

## Testing

Scripts in the session scratchpad: `views.py` / `sp_views.py` (screenshot tours), `play.py` (builder's
play-tests and helpers), `sp_play.py` + `sp_hudshot.py` (verify pass).

### Verify pass (2026-12-01, map v5): all checks passed

- **Full 2-player round (31 checks):** lobby spots on the deck at radius 17.4-18.2, 1-2.5 blocks apart; a
  lobby player teleported onto the top floor went straight back to the deck; the shovel's
  `minecraft:tool` rule lists the floor materials; no break during the grace; an RCON `/tp` of an alive
  player during GO was refused; after the grace one hit broke a **light-blue concrete** cell and a
  **gold** rim cell (2 snowballs); a snowball knocked c2 2.2 blocks with no damage and showed "hit you
  with a snowball"; c1 dug under c2, c2 dug through the floors and was out, c1 won; both restored with
  identical inventory NBT, game mode, xp and position; the dug cells were back (checked with the chunk
  loaded); no errors.
- **Photo finish, twice:** both players on the bottom floor, the whole floor removed in one command. Both
  fell in the same tick; exactly one won (c1 the first time, c2 the second, so not join order); the
  floor was reset; both restored.
- **Perch:** c2 standing on a glass block placed inside the globe at y 95, radius 17, was out within
  about 0.5 s; c1 won; both restored.
- **Meltdown (`meltdown-after: 15`, solo):** action bar "Meltdown in 6s" in red before it, "Meltdown! »
  Snowballs 0/16 » 1 alive" during it; the meltdown ended the round at about 36 s; restored.
- **Leave mid-round:** the leaver was restored at once with no snowballs; the other player won and was
  restored.
- MSPT about 0.8-1.6 ms average while playing.
- Screenshots: `%USERPROFILE%\xmas-teststack\shots\spleef\final-01..08.png` (01 visit view, 02 aerial,
  03 lettering, 04 lobby spawn view, 05 top floor, 06 in-round HUD, 07 village through the glass,
  08 chandelier).

### Builder's pass (2026-12-01, map v4)

Full round 38/38, solo 10/10, `/xmas leave` 14/14, disconnect + reconnect 14/14, meltdown at 12 s 9/9,
TPS 20. (Its "floor reset" checks used `not is_air`, which also passes when the chunk is unloaded; the
verify pass re-checked resets with the chunk loaded.)

## Notes and known limits

- From inside, the vanilla glass texture makes the globe wall look like a tiled grid; the outside is seen
  through it.
- The village sits under three floors, so it is lit mostly by light blocks. Its snow has a warm cream tint
  compared with the sunlit outside.
- Snowballs drop over distance (vanilla physics). At 15 blocks you need to aim about 1.5 blocks high.
- A player can stand on the edge of two blocks (vanilla). Breaking only one of them doesn't drop them.
- During the grace the client still predicts the instant break; the server cancels it and the block
  flickers back with "Not yet!".
