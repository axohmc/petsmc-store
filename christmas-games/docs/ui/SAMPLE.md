# Christmas Games picker: drawn UI history

**Now Clean 3B (2026-12-05, XmasGames 0.12.2, pack 1.2.0).** Owner Axoh approved **Clean 3B** (`clean-3b.png`), replacing
the 6-row 2x2 picture cards with a clean, exact 5-row (`45`-slot) `#C6C6C6` inventory-shell chest:
- Four full-width `#8B8B8B` sunken inventory-slot row plates (`162 x 18` px, 1:1 with chest rows `0..3`), each carrying
  a 3px game-colour left stripe, native 16x16 Minecraft texture, normal 7px game title, right-aligned Candy Cane payout
  (`500-1K`, `7,500`, `950`), crisp no-outline 5px silver context (`PVP · 6/16`, `SOLO · 5 MAPS`, `SOLO · 3 LAPS`), and
  a right-aligned live status dot + white status (`STARTS 8S`, `WAITING`, `2 PLAYING`, `RESETTING`).
- Row 4 (slots `36..44`) shows the viewer's live Candy Canes balance (`PickupsHook` via PlaceholderAPI
  `%petspickups_count_candy_canes%`) on the left in normal `#404040` text and the red `X` Close button at slot `44`.
- Built by `ui/build_xmas_ui.py` (`PetsMC-XmasGames-1.2.0.zip`, `layout=list3b`, `rows=5`, PetsMC UI pack `3.12.188`)
  with live per-viewer retitling in `core/Menu.java` + `core/MenuArt.java`. Bedrock/fallback uses the matching 5-row
  plain chest layout.

**Previous: A (2026-12-04, XmasGames 0.9.0, pack 1.1.0).** The owner: "When you right-click Santa, it should be a 2x2 UI
with the icons of the games ... You had made a previous version previously. Use that one if possible." Sample A is
built: `ui/build_xmas_ui.py` draws the four `h:9x3` cards, the `g:1x1:red:close:-` X in Spleef's notch, the window,
tab and lights from the PetsMC kit (UI pack 3.12.187), with Ice Skating (0.8.0's fourth game, green, the blue ice
block) where Santa's Sneak was. The four pictures are the client's textures read from the 26.2 jar at build time, as
the sample took them; they are still not in the PetsMC icon set. The plain chest uses A's slot map below. B's live
lines on the bars are gone; the state stays in the tooltips. The B notes below are history.

**Picked: B (2026-12-02), now built.** The owner picked sample B. It is built as `ui/build_xmas_ui.py` (the pack
`PetsMC-XmasGames-<version>.zip` and `src/main/resources/ui/xmas-ui.properties`) plus `core/Menu.java`, `MenuArt.java`
and `TitleSender.java`; the README's "The drawn menu" says how it ships. Decisions taken for the open questions below:
B with live lines that are redrawn while the menu is open (6), the 5-row slots for the plain chest too (5), the
PetsMC faces in `messages.yml` (7), `1m 42s` in the menu (8), Bedrock keeps the plain chest (4), the lights on
(`menu.drawn.lights`, can be switched off) (3), and the pieces taken from the newest PetsMC UI pack, 3.12.175 (9).
The rest of this page is the samples write-up as it was.

**Samples only.** The owner asked for the `/xmas` picker to "look cool like how our UI looks based on the Bible". The
PetsMC style bible says a drawn version of a placeholder screen is its own task, **samples first**: nothing is built
yet. There is no pack and no plugin change. `core/Menu.java` (the plain 27-slot chest) stays as it is until the owner
picks a sample.

| File | What it shows |
|---|---|
| [sample-a-cards.png](sample-a-cards.png) | **A: four picture cards** (6-row chest). Two cards a row, each half the window. Each card has a big picture with the game's name in capitals under it. The red X sits in Spleef's corner notch. The pointer is on Spleef's right edge. |
| [sample-b-rows.png](sample-b-rows.png) | **B: one game a row** (5-row chest). Each game is a full-width bar in its colour, with its name on the left and its live line on the right, both in the bar's capitals. CLOSE runs across the bottom row. The pointer is on Chimney Drop's last slot. |

These are offline renders at GUI scale 3 over a darkened `tntrun-01` showcase shot, not game screenshots. Every frame,
header, card, bar, glyph and button comes from the PetsMC UI pack's own builder (`textures/ui-rev3/sample_kit.py`,
`SK.piece`), checked against the newest built pack. The PetsMC files used are a **read-only snapshot of the old
monorepo from 2026-11-21 (UI pack 3.12.138)**. The PetsMC repo has moved on since then, so re-check every piece against
the newest pack and bible before building (the bible's rule: "only the latest UI").
The scripts that make the pictures are outside this repo, in `%USERPROFILE%\xmas-teststack\ui-sample\`
(`make_sample.py`, `kit.py`).

## What changed since round 1

A bible check of round 1 found these problems. They are fixed:

- **Durations** are G2's `1m 42s` (on the art `1M 42S`), not a stopwatch `1:42`.
- **A uses the live picture-card style**: the language screen's half-window cards (`h:9x3`). Each has a 2x picture in
  the PetsMC icon set's style over the name in capitals. There is no sunken vanilla slot, no name on top, no wrapped
  names and no dead columns. The gaps are 2 px both ways, like every live card grid. The X is in a card's notch, like
  the Backpack hub's X in SHOP.
- **B uses full-width bars** (`g:9x1`, PetsChat's ChoiceArt rows). The live line is in the bar's own capitals (J8),
  not white plain text on a coloured bar.
- **Every live line is checked at its longest value**, not just the sample's moment. The render script stops if any
  value doesn't fit (see "Live lines" below).
- **The tooltips no longer cover the menu.** Both pointers sit on a card's or bar's right-edge slot, which still
  belongs to that game, so the tooltip opens outside the window. The script checks this too.
- **Tooltip words follow the text rules.** There is no `!` in an instruction (C2), and the description is whole
  sentences, one config line each.
- **No made-up block pictures.** Round 1's hand-built 3D TNT and shulker box are gone.
- **The open questions now include** the Advent lights (approved only for the ADVENT CALENDAR so far), the Bedrock
  plan and the card patterns.

Two suggestions were applied differently, for these reasons:

- **The card pattern.** The checker suggested snowflakes or the gift as the pattern. The pack has neither as a pattern
  glyph. All four cards use the /events cards' lightning pattern instead. It already means "an event's card", so it
  borrows no other meaning (round 1's `gift_giver` was Candy Cane's Gift Giver, `island_snow` was the SNOWY island).
- **TNT's picture.** The checker suggested taking items from a real client screenshot. B no longer shows items, so
  only A's card picture is left. The client's TNT, cut down to 16 x 16, loses its lettering. A's card shows the TNT
  block's own side texture at 2x instead. It reads as TNT and is whole pixels, as the icon set needs.

## Bible rules these follow

- **Gem Shop style, built from the pack's pieces** (`STYLE_BIBLE.md` row "All UI", AGENTS.md rule 8). Nothing is
  hand-drawn. The pieces are:
  - A: `h:9x3:<colour>:big_px2_<picture>:<NAME>:left|right`, the language screen's half-window card. Column 4 lies
    under both cards of a row and does nothing, as on the language screen.
  - A's Close: Spleef's card with its notch (`...:right:check`, the notch the language screen puts its check in),
    with `g:1x1:red:close:-` in it (slot 8). This is how the Backpack hub puts its X in SHOP's notch.
  - B: `g:9x1:<colour>:-:-` bars, `g:9x1:red:close:CLOSE` (the language screen's) on the bottom row, and the 5 px
    `trophy` glyph (`g:1x1:<colour>:trophy:-:inline`, the piece for a glyph before words a menu letters itself).
  - The window: frame 5 or 6 of the pack, with the game's own slots and the Inventory label kept.
  - The header: the bevelled cat-ear tab with the paws (`frame.tab`), reading `CHRISTMAS GAMES`.
- **Pictures** (A): the PetsMC icon set's look, each picture's 16 x 16 icon doubled with the card's 1 px bright edge
  (`icon_set.card_picture`), one pixel size on the whole screen.
- **Words.** Names and B's live lines are in the pack's 5 px capitals (`cap_<colour>`, the words on buttons and bars,
  J8). Title Case lives in the tooltips (B1).
- **Colours.** Each game keeps its colour: TNT Run red, Spleef blue, Chimney Drop gold, Santa's Sneak green. These
  are identity colours, like the Backpack's cards (an approved exception). Close is red, which means "no".
- **Tooltip.** This is the PetsMC tooltip that PetsTooltips puts on every plugin's items. The lines go in the bible's
  order: name, description sentences, facts (`Players: 2-16`, `Your Wins: 2`, `Your Best: 1m 42s`), the state
  (`Waiting: 1/16`), one empty line, then `Click to play` with Click in green (D1-D3). Tooltips use no `»` (C4).
- **Nothing moves.** No shine sweeps across (owner rule T-0819).

## What the PetsMC pack would need first

The samples add these in memory only; nothing was written to the PetsMC repo. The bible says "a new icon goes into the
set first", so they come before any build:

1. **Three new icon-set pictures**, all from the 26.2 client's own textures, the way `loot` and `backpack` are the
   inventory items' own icons:
   - `tnt`: the TNT block's side.
   - `diamond_shovel`.
   - `water_bucket`.

   Santa's Sneak uses the set's existing `gift` (the red present, today on DAILY REWARDS' MYSTERY GIFT).
2. **The /events lightning pattern for these four cards** (`gem.PX_GLYPH`). The lightning is drawn only behind the
   cards' pictures.
3. **The apostrophe in the kit font**, for `SANTA'S SNEAK` as a card label. The `cap_` lettering already has it; the
   piece labels' font doesn't.
4. **A red X in a half card's notch.** Today only the green check goes there, so this needs a new piece id variant.
   The pixels are the same as the X piece placed over the notch.

## Slot maps (the plain chest moves to the picked one)

Rule 8b says a placeholder is laid out like the drawn screen will be. Today's chest uses slots 10/12/14/16 and Close
in 22, which fit neither drawing, so the plain chest moves to the picked layout in the same change. After that, the
two versions differ only in their art. Every slot of a card or bar is its button. The drawn version keeps those slots
empty of pictures, and the plain chest shows the game's vanilla item in the middle one (as the language screen's
fallback does).

| | TNT Run | Spleef | Chimney Drop | Santa's Sneak | Close | Nothing |
|---|---|---|---|---|---|---|
| A (54 slots) | 0-3, 9-12, 18-21; item 11 | 5-7, 14-17, 23-26; item 15 | 27-30, 36-39, 45-48; item 38 | 32-35, 41-44, 50-53; item 42 | 8 | 4, 13, 22, 31, 40, 49 |
| B (45 slots) | 0-8; item 4 | 9-17; item 13 | 18-26; item 22 | 27-35; item 31 | 36-44; item 40 | - |

## Live lines (B; A keeps them in the tooltip)

A's cards are as full as the live cards: a 2x picture and a name, with no room for a third line. On A, the live state
is in the tooltip's state line. On B it is drawn on the bar. On a bar the value ends before the last slot column
(clear of the glint and of a hover there) and starts at least 10 px after the name. The render script checks every
value below at its longest against the longest name of the games that use it.

Proposed new `messages.yml` keys `menu.card.*` (UPPERCASE in the config, the way they are drawn; the card font draws a
time's `m` and `s` as capitals):

| Key | Drawn | Longest | Used by |
|---|---|---|---|
| `waiting` | `<count>/<max> WAITING` | `16/16 WAITING` 71 px | TNT Run, Spleef (room 87 / 91 px) |
| `starting` | `STARTS IN <seconds>S` | `STARTS IN 30S` 73 px | TNT Run, Spleef |
| `playing` | `<count> PLAYING` | `16 PLAYING` 55 px | TNT Run, Spleef |
| `resetting` | `RESETTING` | 53 px | TNT Run, Spleef |
| `best` | the trophy glyph, then `<time>` | `59M 59S` 49 px with the glyph | Chimney Drop, Santa's Sneak (room 57 / 55 px) |
| `solo` | `SOLO` (no best yet) | 23 px | Chimney Drop, Santa's Sneak |
| `in-line` | `<queued> IN LINE` | `12 IN LINE` 53 px | Santa's Sneak (no sleigh free) |
| `building` / `closed` | `BUILDING` / `CLOSED` | 47 / 35 px | all |

A word like `BEST` doesn't fit beside `SANTA'S SNEAK` or `CHIMNEY DROP` (`BEST 1M 42S` is 59 px against 55-57). The
trophy glyph says "best" in 8 px.

## Tooltip words (proposed `menu.games.<id>.description`, one sentence a line)

At GUI scale 3 on a 1080p screen there is about 230 px right of the window. A tooltip wider than that opens over the
menu. The card wraps at 250 px, so short sentences keep the menu visible.

- **TNT Run:** `The floor vanishes under your feet.` / `Keep running and save your double jumps.` /
  `The last one standing wins.`
- **Spleef:** `Dig the snow out from under the others.` / `Knock them down with snowballs.` /
  `The last one standing wins.`
- **Chimney Drop:** `Fall past candy canes and ornaments.` / `Land in the water at the bottom.` /
  `Beat your best time.`
- **Santa's Sneak:** `Slide down the chimneys.` / `Leave a present under every tree.` /
  `Don't let the kids see you.`

Facts: `Players: 2-16` or `Players: Solo`, `Shafts: 5` (Chimney Drop), `Your Wins: 2` or `Your Best: 1m 42s`.
State, just above the Click line: `Waiting: 1/16`, `Starts in 8s`, `Playing Now: 12/16`, `Closed`. Then one empty line
and `Click to play`.

## How it would be built (after the owner picks)

- **The pack.** Either XmasGames ships its own Nexo external pack, `XmasGames-UI-<version>.zip`, or the art goes into
  the PetsMC UI pack (see the Bedrock question). The own-pack version has:
  - its own `xmasgames:menu` fonts, so no code point collides with `petsmc:r3`, which is 99 % full (6,081 of 6,144
    in the 3.12.138 manifest);
  - negative-space glyphs for the shifts;
  - text rows in the 5 px capitals at each row's ascent.

  Either way, the pictures are made by the PetsMC builder at pack-build time (`SK.piece`, `deco.advent_lights`,
  `lettering`), not drawn again.
- **The title component.** The Java title is one component: the frame glyph, shifts, the tab and lights, the cards
  or bars, then B's live lines from `menu.card.*`. A generated glyph table goes in the jar. The chest's plain title is
  `Christmas Games` (B2: no colour, no symbol; today it is `❄ Christmas Games` in red). The title is drawn when the
  menu opens and sent again only when a live line changes. The tooltip lore keeps its 1-second refresh.
- **Words** (`messages.yml`):
  - Close: `Close` (red), lore `Click to close` (D5), not `Close this menu`.
  - Click line: `Click to play` with Click green and the rest grey, not `▶ Click to Play`.
  - No `»` or `❄` inside tooltips.
  - Progress: the first number in its meaning's colour, the second grey (G3).
  - Names: the tooltip name takes its art's colour, so Spleef becomes PetsMC blue, not ice `#9ED8F5` (see open
    question 7).
  - Durations: the menu uses `Msg.time` (`1m 42s`), not `Msg.timeExact` (`1m 42.37s`); see open question 8.
- **Fallback.** Clients without the art get the plain chest in the same slots.
- **Test.** Hover and click every slot with the hidden, muted test clients on the local stack, then hand off to the
  main session to commit.

## Open questions for the owner

1. A (picture cards; the live state only in the tooltip) or B (rows; the live state on screen)?
2. Are the colours and pictures OK: TNT Run red with TNT, Spleef blue with a diamond shovel, Chimney Drop gold with a
   water bucket, Santa's Sneak green with the gift? Is the /events lightning pattern on all four OK? The three new
   pictures would join the PetsMC icon set first.
3. **The Advent lights on /xmas too?** The bible approves the lights and snow only for the ADVENT CALENDAR. Should they
   go on /xmas as well? If yes, should they come off after December (back to the plain tab), or stay while the games
   run?
4. **Bedrock.** The bible's drawn Bedrock menus (T-1300, T-1323, T-1351) give Bedrock the Java screen pixel for pixel,
   built by `bedrock-port` from the PetsMC UI pack. An own `xmasgames` pack isn't in that pipeline, so /xmas would be
   the one plain screen on Bedrock. The options:
   - Bedrock keeps the plain chest for this plugin.
   - The art goes into the PetsMC UI pack and the Bedrock port, with the Bedrock corner X (the 11 px red X in the
     frame band).
5. Both layouts change today's slots (10/12/14/16, Close 22), so the plain chest moves to the picked layout's slots.
   OK?
6. B only: should the live line refresh by sending the title again when it changes (it can flicker), or only when
   the menu opens?
7. When XmasGames runs on PetsMC, should `messages.yml` move from its own palette (`#E23C3C`, `#3FBF5F`, `#F2C14E`,
   `#9ED8F5`) to the PetsMC faces, so names match their art?
8. **Best times.** Should they keep hundredths (`1m 42.37s` in chat today), like the parkour's stopwatch exception
   (`0:42.37`, G2)? Or should they be plain `1m 42s` everywhere? The art and the tooltips show `1m 42s`.
9. The PetsMC snapshot is from 2026-11-21. Does the current UI pack still have these exact pieces (`h:` cards, the
   notch, `deco.advent_lights`, the `trophy` glyph)?
