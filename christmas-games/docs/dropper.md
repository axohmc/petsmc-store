# Chimney Drop (`dropper`)

Class `net.petsmc.xmas.games.dropper.ChimneyDropGame` (extends `BaseGame`), map code in `DropperLevels`, `DropperMap`, `DropperXdrop`, `DropperFairness`.
**MAP_VERSION = 6** (`522,231` blocks total; pastes in ~2 s on Paper 26.2).

## How it plays

- **5-of-10 random ranked runs:** each `/xmas join dropper` picks 5 of the 10 full-height Christmas dropper maps at random (**2 Easy, 2 Medium, 1 Hard**) in order.
- **Per-map & run leaderboards:** tracks `best-ms-v5` for the 5-map run total and `best-ms.<mapKey>` per map (leaving legacy pre-v5 `best-ms` untouched).
- **Dropper mechanics:** walk off the west diving board facing east (`yaw -90`), steer through the 210–229 block Christmas shaft, and land in the 2-deep glowing water catch pool. Splatting returns you immediately to the board and increments fails.
- **Midnight Aurora sky:** Map 10 (`aurora`) sets per-player midnight time (`18000`) and resets it cleanly on exit, leave, finish, or rejoin.
- **Admin practice:** `/xmas dropper goto <map> 1` jumps directly to any map (marks the run unranked; requires `xmas.admin`).

## The 10 Christmas Maps (`src/main/resources/dropper/*.xdrop`)

All 10 shafts are `39×39` full-height Christmas-themed dropper towers arranged in a compact `5×2` snowy North Pole valley (`x -142..142`, `z -64..70`), loaded off-thread from compact gzipped `.xdrop` resources (`215.5 KB` total), with `Connect.finish` resolving all connected fences, panes, walls, and corner stairs, and `DropperFairness.checkXdrop` verifying 3D fall reachability on every boot.

| # | Key | Display Name | Difficulty | Drop Height | Pool Size | Blocks |
|---|---|---|---|---:|---:|---:|
| 1 | `canopy` | Snowy Pine Canopy | Easy | 229 blk | 110 blk | 43,220 |
| 2 | `hotel` | Grand North Pole Hotel | Easy | 228 blk | 17 blk | 87,897 |
| 3 | `boulevard` | Santa's Town Boulevard | Easy | 229 blk | 101 blk | 44,866 |
| 4 | `mineshaft` | Candy Cane Mineshaft | Easy | 229 blk | 53 blk | 42,015 |
| 5 | `hearth` | Santa's Chimney Hearth | Medium | 229 blk | 10 blk | 45,090 |
| 6 | `glacier` | Glacier Crystal Spire | Medium | 229 blk | 12 blk | 52,427 |
| 7 | `ravine` | Starlight Alpine Ravine | Medium | 210 blk | 230 blk | 52,661 |
| 8 | `gingerbread` | Gingerbread Canyon | Medium | 219 blk | 22 blk | 50,540 |
| 9 | `peppermint` | Peppermint Ribbon Drop | Hard | 224 blk | 9 blk | 39,340 |
| 10 | `aurora` | Midnight Aurora Spire (`nightSky`) | Hard | 218 blk | 9 blk | 40,910 |
