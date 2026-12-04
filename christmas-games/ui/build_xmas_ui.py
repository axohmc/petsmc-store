#!/usr/bin/env python3
"""Builds the art of the drawn /xmas picker (sample A, "four picture cards", a 2x2 grid: owner Owen 2026-12-04, "When
you right-click Santa, it should be a 2x2 UI with the icons of the games") as its own small resource pack,
PetsMC-XmasGames-<version>.zip (namespace xmasgames), and the glyph table the plugin reads,
src/main/resources/ui/xmas-ui.properties.

Every pixel comes from the PetsMC UI pack's own builder in a checkout of axohmc/petsmc (textures/ui-rev3: the 6-row
window frame_image(6), the cat-ear tab frame.tab, the language screen's half-window picture cards
h:9x3:<colour>:big_px2_<picture>:<NAME>:<left|right>[:check] with the /events cards' lightning pattern, and the red X
g:1x1:red:close:- that sits in the top-right card's notch the way the Backpack hub's X sits in SHOP's), so the menu has
exactly the live menus' look. The four card pictures are the 26.2 client's own textures at 2x, read from the client jar
at build time (the TNT block's side, the diamond shovel, the water bucket, the blue ice block: each game's own menu
item), drawn by the kit's card_picture as every big card picture is. The string of lights and the snow are the ADVENT
CALENDAR's decoration (deco.advent_lights, look C), read from the PetsMC repo's history (the calendar was removed on
2026-11-30, edda1b83); the plugin draws them only while config menu.drawn.lights is true. Nothing from the PetsMC repo or
the client is copied into this repo: this script reads them at build time, and the pack zip is a build output
(ui/dist/, not committed), like the jar.

Each card is built twice: in its game's colour, and dark (the game switched off). Its picture and name stay.

Why an own pack: petsmc:r3, the font every PetsMC menu is drawn from, is full, and the CHRISTMAS GAMES tab, the lights
and these cards are not in it. This pack has its own font, xmasgames:menu, so no code point can collide with a PetsMC
one, and it does not depend on which PetsMC UI pack is live.

Run (Windows):
    python -I -B christmas-games\\ui\\build_xmas_ui.py --petsmc <path to an axohmc/petsmc checkout of origin/main>
        [--client-jar <the 26.2 client jar>]
It writes ui/dist/PetsMC-XmasGames-<version>.zip, ui/dist/MANIFEST.json, ui/dist/preview.png (the window at 4x) and
src/main/resources/ui/xmas-ui.properties (set GIT to a git.exe when git is not on PATH).
"""
import argparse
import hashlib
import importlib.util
import io
import json
import os
import subprocess
import sys
import zipfile

VERSION = '1.1.0'
NS = 'xmasgames'
FONT = 'menu'
TITLE_BASE = 13            # a glyph with ascent A has its top at GUI y 13 - A (the chest title is drawn at y 6)
ROWS = 6                   # the 6-row chest
TAB_TEXT = 'CHRISTMAS GAMES'
# The cards in menu order (Menu.ORDER): game id, identity colour, picture, drawn name, the slot column and row of the
# card's piece, which half of the window. A switched-off game's card is 'dark'.
CARDS = [
    ('tntrun', 'red', 'xg_tnt', 'TNT RUN', 0, 0, 'left'),
    ('spleef', 'blue', 'xg_shovel', 'SPLEEF', 4, 0, 'right'),
    ('dropper', 'gold', 'xg_bucket', 'CHIMNEY DROP', 0, 3, 'left'),
    ('skate', 'green', 'xg_blue_ice', 'ICE SKATING', 4, 3, 'right'),
]
NOTCH_CARD = 1             # the card whose top-right notch holds the X (slot 8)
CLOSE_PIECE = 'g:1x1:red:close:-'
CLOSE_SLOT = (8, 0)
# The card pictures: the 26.2 client's own textures (each game's menu item), drawn by the kit as icon-set pictures
PICTURES = {
    'xg_tnt': 'block/tnt_side',
    'xg_shovel': 'item/diamond_shovel',
    'xg_bucket': 'item/water_bucket',
    'xg_blue_ice': 'block/blue_ice',
}
PATTERN = 'bolt'           # the /events cards' lightning: "an event's card" (SAMPLE.md)

CP_FRAME, CP_TAB, CP_LIGHTS, CP_CLOSE = 0xE000, 0xE001, 0xE002, 0xE003
CP_CARD = 0xE010           # + card index * 2 + (0 its colour, 1 dark)
DECO_COMMIT = 'edda1b83^'  # the last PetsMC commit with kit/source/deco.py (the ADVENT CALENDAR's lights and snow)

HERE = os.path.dirname(os.path.abspath(__file__))
PLUGIN = os.path.dirname(HERE)
DIST = os.path.join(HERE, 'dist')
PROPS = os.path.join(PLUGIN, 'src', 'main', 'resources', 'ui', 'xmas-ui.properties')


def kit(petsmc):
    ui = os.path.join(petsmc, 'textures', 'ui-rev3')
    if not os.path.isfile(os.path.join(ui, 'build_ui_rev3.py')):
        raise SystemExit('no PetsMC UI builder in %s (pass --petsmc <axohmc/petsmc checkout>)' % petsmc)
    sys.dont_write_bytecode = True
    for p in (ui, os.path.join(ui, 'kit', 'source')):
        if p not in sys.path:
            sys.path.insert(0, p)
    import build_ui_rev3 as B
    import frame as F
    import gem as GEM
    import icon_set as IS
    import sample_kit as SK
    return B, F, GEM, IS, SK


def git(petsmc, *args):
    exe = os.environ.get('GIT', 'git')
    return subprocess.run([exe, '-C', petsmc] + list(args), check=True, capture_output=True).stdout


def deco_module(petsmc, F):
    """deco.py as it was before the calendar's removal, loaded from git (its frame import = today's kit frame.py)."""
    src = git(petsmc, 'show', DECO_COMMIT + ':textures/ui-rev3/kit/source/deco.py').decode('utf-8')
    spec = importlib.util.spec_from_loader('xmas_deco', loader=None)
    mod = importlib.util.module_from_spec(spec)
    exec(compile(src, 'deco.py@' + DECO_COMMIT, 'exec'), mod.__dict__)
    mod.TAB_TEXT = TAB_TEXT                      # the snow follows the CHRISTMAS GAMES tab's outline
    return mod


def client_pictures(jar, IS, GEM):
    """Teaches the kit the four card pictures (in memory only): the client's textures as icon-set pictures with the
    lightning pattern, so h:...:big_px2_xg_<name> cards draw them as the kit draws every big card picture."""
    from PIL import Image
    if not os.path.isfile(jar):
        raise SystemExit('no 26.2 client jar at %s (pass --client-jar)' % jar)
    pics = {}
    with zipfile.ZipFile(jar) as z:
        for name, tex in PICTURES.items():
            pics[name] = Image.open(io.BytesIO(z.read('assets/minecraft/textures/%s.png' % tex))).convert('RGBA')
            if pics[name].size != (16, 16):
                raise SystemExit('%s is %s, not 16 x 16' % (tex, pics[name].size))
    for name in pics:
        IS.ICONS.setdefault(name, {'client': True})
        GEM.PX_GLYPH[name] = PATTERN
    own = IS.picture
    IS.picture = lambda name, colour=None: pics[name].copy() if name in pics else own(name, colour)
    return hashlib.sha256(open(jar, 'rb').read()).hexdigest()


def png(img):
    b = io.BytesIO()
    img.save(b, 'PNG', optimize=True)
    return b.getvalue()


def actual_width(im):
    bbox = im.getchannel('A').getbbox()
    return 0 if bbox is None else bbox[2]


def slot_x(c):
    return 7 + 18 * c


def slot_top(r):
    return 17 + 18 * r


def build(petsmc, jar):
    B, F, GEM, IS, SK = kit(petsmc)
    from PIL import Image
    deco = deco_module(petsmc, F)
    jar_sha = client_pictures(jar, IS, GEM)
    files, providers, props, checks = {}, [], [], []
    newest = SK.newest_pack()
    placed = []                                   # (image, GUI x, GUI top) for the preview, in drawing order

    def glyph(name, img, top_y, cp, x):
        """One bitmap glyph: img with its top at GUI y top_y (padded below so ascent <= height)."""
        placed.append((img, x, top_y))
        ascent = TITLE_BASE - top_y
        if ascent > img.height:
            pad = Image.new('RGBA', (img.width, ascent), (0, 0, 0, 0))
            pad.alpha_composite(img, (0, 0))
            img = pad
        path = 'font/%s/%s.png' % (FONT, name)
        files['assets/%s/textures/%s' % (NS, path)] = png(img)
        providers.append({'type': 'bitmap', 'file': '%s:%s' % (NS, path), 'ascent': ascent, 'height': img.height,
                          'chars': [chr(cp)]})

    def from_kit(pid):
        im = SK.piece(pid)
        same = SK.same_as_pack(pid, newest)
        checks.append('%s: %s' % (pid, 'same as ' + os.path.basename(newest) if same else 'built by the kit (not in the '
                                  'live pack)'))
        return im

    # the window (container top at GUI y 0), the tab (GUI y -16, x left), the lights and snow
    fr = B.frame_image(ROWS)
    glyph('frame_6', fr, 0, CP_FRAME, 0)
    props.append('frame=%04X,0,%d' % (CP_FRAME, actual_width(fr) + 1))
    tab, left = F.tab(TAB_TEXT)
    glyph('tab', tab, -16, CP_TAB, left)
    props.append('tab=%04X,%d,%d' % (CP_TAB, left, actual_width(tab) + 1))
    lights = deco.advent_lights()
    top = deco.TOP['advent_lights']
    glyph('lights', lights, top, CP_LIGHTS, 0)
    props.append('lights=%04X,0,%d' % (CP_LIGHTS, actual_width(lights) + 1))

    # the four cards, each in its colour and dark; the top-right one with the notch the X goes in
    preview_cards = []
    for i, (gid, colour, pic, label, c, r, side) in enumerate(CARDS):
        for k, col in enumerate((colour, 'dark')):
            pid = 'h:9x3:%s:big_px2_%s:%s:%s' % (col, pic, label, side) + (':check' if i == NOTCH_CARD else '')
            im = from_kit(pid)
            cp = CP_CARD + i * 2 + k
            name = 'card_%d_%s' % (i, 'on' if k == 0 else 'off')
            top_y = slot_top(r) - GEM.piece_up(pid)
            if k == 0:
                glyph(name, im, top_y, cp, slot_x(c))
            else:                                  # the dark one is not in the preview
                n = len(placed)
                glyph(name, im, top_y, cp, slot_x(c))
                placed.pop(n)
            props.append('card.%d.%s=%04X,%d,%d' % (i, 'on' if k == 0 else 'off', cp, slot_x(c), actual_width(im) + 1))
        props.append('card.%d.game=%s' % (i, gid))

    im = from_kit(CLOSE_PIECE)
    glyph('close', im, slot_top(CLOSE_SLOT[1]) - GEM.piece_up(CLOSE_PIECE), CP_CLOSE, slot_x(CLOSE_SLOT[0]))
    props.append('close=%04X,%d,%d' % (CP_CLOSE, slot_x(CLOSE_SLOT[0]), actual_width(im) + 1))

    # the pen: U+F800 + i moves -2^i px, U+F820 + i +2^i (the same as petsmc:r3)
    adv = {}
    for i in range(10):
        adv[chr(0xF800 + i)] = -(1 << i)
        adv[chr(0xF820 + i)] = 1 << i
    providers.insert(0, {'type': 'space', 'advances': adv})
    files['assets/%s/font/%s.json' % (NS, FONT)] = json.dumps({'providers': providers}, ensure_ascii=True,
                                                              indent=0).encode()
    # the drawn menu's slots: an item model that draws nothing (hover and tooltip stay)
    files['assets/%s/items/blank.json' % NS] = json.dumps({'model': {'type': 'minecraft:empty'}}).encode()
    with zipfile.ZipFile(newest) as z:       # the live UI pack's format range (Minecraft 26.2)
        fmt = json.loads(z.read('pack.mcmeta')).get('pack', {})
    files['pack.mcmeta'] = json.dumps({'pack': {
        'description': 'PetsMC XmasGames %s: the drawn /xmas picker (font xmasgames:menu)' % VERSION,
        'min_format': fmt.get('min_format', 88), 'max_format': fmt.get('max_format', 199)}}, indent=1).encode()

    kit_head = git(petsmc, 'rev-parse', '--short=10', 'HEAD').decode().strip()
    header = ['# Generated by christmas-games/ui/build_xmas_ui.py from the PetsMC UI kit at %s (%s). Do not edit.'
              % (kit_head, os.path.basename(newest)),
              '# <name>=<code point>,<GUI x of its left edge>,<advance>; card.<i>.on|off: card i in its colour or dark;',
              '# card.<i>.game: the game the card shows (its picture and name are in the art).',
              'version=' + VERSION, 'pack=PetsMC-XmasGames-%s.zip' % VERSION, 'font=%s:%s' % (NS, FONT),
              'layout=cards']
    return files, header + props, checks, kit_head, newest, jar_sha, preview(placed, fr)


def preview(placed, fr):
    """The window as the title draws it (Java), at 4x over a dark grey, for checking by eye."""
    from PIL import Image
    top = 24
    cv = Image.new('RGBA', (fr.width, fr.height + top), (40, 40, 48, 255))
    for im, x, y in placed:
        cv.alpha_composite(im, (x, y + top))
    return cv.resize((cv.width * 4, cv.height * 4), Image.NEAREST)


def write_zip(files, path):
    b = io.BytesIO()
    with zipfile.ZipFile(b, 'w', zipfile.ZIP_DEFLATED) as z:
        for name in sorted(files):
            info = zipfile.ZipInfo(name, (2026, 12, 1, 0, 0, 0))     # fixed time: the same art gives the same zip
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, files[name])
    data = b.getvalue()
    with open(path, 'wb') as f:
        f.write(data)
    return data


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--petsmc', default=os.environ.get('PETSMC_REPO'), help='an axohmc/petsmc checkout (origin/main)')
    ap.add_argument('--client-jar', default=os.path.join(os.environ.get('APPDATA', ''), '.minecraft', 'versions',
                                                         '26.2', '26.2.jar'), help='the Minecraft 26.2 client jar')
    a = ap.parse_args()
    if not a.petsmc:
        raise SystemExit('pass --petsmc <axohmc/petsmc checkout> or set PETSMC_REPO')
    files, props, checks, kit_head, newest, jar_sha, prev = build(os.path.abspath(a.petsmc), a.client_jar)
    os.makedirs(DIST, exist_ok=True)
    name = 'PetsMC-XmasGames-%s.zip' % VERSION
    data = write_zip(files, os.path.join(DIST, name))
    prev.save(os.path.join(DIST, 'preview.png'))
    # the plugin draws only while exactly this zip (name + sha1) is in the folder Nexo merges into the server pack
    props.insert(props.index('pack=' + name) + 1, 'pack.sha1=' + hashlib.sha1(data).hexdigest())
    os.makedirs(os.path.dirname(PROPS), exist_ok=True)
    with open(PROPS, 'w', encoding='utf-8', newline='\n') as f:
        f.write('\n'.join(props) + '\n')
    manifest = {'pack': name, 'version': VERSION, 'bytes': len(data), 'sha1': hashlib.sha1(data).hexdigest(),
                'sha256': hashlib.sha256(data).hexdigest(), 'files': len(files), 'petsmc_kit': kit_head,
                'petsmc_ui_pack': os.path.basename(newest), 'client_jar_sha256': jar_sha, 'pieces': checks}
    with open(os.path.join(DIST, 'MANIFEST.json'), 'w', encoding='utf-8', newline='\n') as f:
        json.dump(manifest, f, indent=1)
    print(json.dumps(manifest, indent=1))
    print('wrote', os.path.join(DIST, name), 'and', PROPS)


if __name__ == '__main__':
    main()
