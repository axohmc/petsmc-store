#!/usr/bin/env python3
"""Builds the art of the drawn /xmas picker (sample B, "one game a row", the owner's pick of 2026-12-02) as its own
small resource pack, PetsMC-XmasGames-<version>.zip (namespace xmasgames), and the glyph table the plugin reads,
src/main/resources/ui/xmas-ui.properties.

Every pixel comes from the PetsMC UI pack's own builder in a checkout of axohmc/petsmc (textures/ui-rev3: the
5-row window frame_image(5), the cat-ear tab frame.tab, the gem bars g:9x1:<colour>:-:-, the CLOSE bar
g:9x1:red:close:CLOSE, the 5 px trophy g:1x1:<colour>:trophy:-:inline and the bars' 5 px capitals cap_<colour>), so the
menu has exactly the live menus' look. The string of lights and the snow are the ADVENT CALENDAR's decoration
(deco.advent_lights, look C), read from the PetsMC repo's history (the calendar was removed on 2026-11-30, edda1b83);
the plugin draws them only while config menu.drawn.lights is true. Nothing from the PetsMC repo is copied into this repo:
this script imports it at build time, and the pack zip is a build output (ui/dist/, not committed), like the jar.

Why an own pack: petsmc:r3, the font every PetsMC menu is drawn from, is full (6,143 of 6,144 glyphs in UI pack
3.12.175), and the CHRISTMAS GAMES tab, the lights and the trophy on these bars are not in it. This pack has its own
font, xmasgames:menu, so no code point can collide with a PetsMC one, and it does not depend on which PetsMC UI pack
is live.

Run (Windows):
    python -I -B christmas-games\\ui\\build_xmas_ui.py --petsmc <path to an axohmc/petsmc checkout of origin/main>
It writes ui/dist/PetsMC-XmasGames-<version>.zip, ui/dist/MANIFEST.json and src/main/resources/ui/xmas-ui.properties
(set GIT to a git.exe when git is not on PATH).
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

VERSION = '1.0.0'
NS = 'xmasgames'
FONT = 'menu'
TITLE_BASE = 13            # a glyph with ascent A has its top at GUI y 13 - A (the chest title is drawn at y 6)
PEN_START = 8              # the chest title starts at GUI x 8
ROWS = 5                   # the 5-row chest
TAB_TEXT = 'CHRISTMAS GAMES'
# the bars, top to bottom: each game in its identity colour (TNT Run red, Spleef blue, Chimney Drop gold, Santa's Sneak
# green); 'dark' is a game that is switched off
COLOURS = ['red', 'blue', 'gold', 'green', 'dark']
GAME_ROWS = 4
CLOSE_ROW = 4
CLOSE_PIECE = 'g:9x1:red:close:CLOSE'
TEXT_STYLES = ['cap_' + c for c in COLOURS]
# B's text geometry (GUI x, the window's left edge = 0): a bar's body is x 8..167 of slot row r (y 18 + 18 r ..
# 33 + 18 r); the name's fill starts 6 px into the body, its 5 px capitals' fill top 5 px into it; the live line
# ends (its last fill pixel) before the bar's last slot column (slot 8 starts at x 151) and keeps 10 px from the name
NAME_X = 14
VALUE_END = 149
VALUE_GAP = 10
TROPHY_GAP = 3             # px from the trophy's ink to the first letter's fill
TEXT_TOP0 = 23             # fill top of row 0's letters; + 18 per row
TROPHY_TOP0 = 21           # the trophy's ink top on row 0; + 18 per row

CP_FRAME, CP_TAB, CP_LIGHTS = 0xE000, 0xE001, 0xE002
CP_BAR = 0xE010            # + row * 8 + colour index
CP_CLOSE = 0xE050
CP_TROPHY = 0xE060         # + row * 8 + colour index
CP_TEXT = 0xE100           # + row * 0x200 + style index * 96 + (char - 32)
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
    import lettering as LET
    import sample_kit as SK
    return B, F, GEM, LET, SK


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


def png(img):
    b = io.BytesIO()
    img.save(b, 'PNG', optimize=True)
    return b.getvalue()


def actual_width(im):
    bbox = im.getchannel('A').getbbox()
    return 0 if bbox is None else bbox[2]


def build(petsmc):
    B, F, GEM, LET, SK = kit(petsmc)
    from PIL import Image
    deco = deco_module(petsmc, F)
    files, providers, props, checks = {}, [], [], []
    newest = SK.newest_pack()

    def glyph(name, img, top_y, cp):
        """One bitmap glyph: img with its top at GUI y top_y (padded below so ascent <= height)."""
        ascent = TITLE_BASE - top_y
        if ascent > img.height:
            pad = Image.new('RGBA', (img.width, ascent), (0, 0, 0, 0))
            pad.alpha_composite(img, (0, 0))
            img = pad
        path = 'font/%s/%s.png' % (FONT, name)
        files['assets/%s/textures/%s' % (NS, path)] = png(img)
        providers.append({'type': 'bitmap', 'file': '%s:%s' % (NS, path), 'ascent': ascent, 'height': img.height,
                          'chars': [chr(cp)]})
        return img

    def from_kit(pid):
        im = SK.piece(pid)
        same = SK.same_as_pack(pid, newest)
        checks.append('%s: %s' % (pid, 'same as ' + os.path.basename(newest) if same else 'built by the kit (not in the '
                                  'live pack yet)'))
        return im

    # the window (container top at GUI y 0), the tab (GUI y -16, x left), the lights and snow (GUI y -20, x 0)
    fr = B.frame_image(ROWS)
    glyph('frame_5', fr, 0, CP_FRAME)
    props.append('frame=%04X,0,%d' % (CP_FRAME, actual_width(fr) + 1))
    tab, left = F.tab(TAB_TEXT)
    glyph('tab', tab, -16, CP_TAB)
    props.append('tab=%04X,%d,%d' % (CP_TAB, left, actual_width(tab) + 1))
    lights = deco.advent_lights()
    top = deco.TOP['advent_lights']
    glyph('lights', lights, top, CP_LIGHTS)
    props.append('lights=%04X,0,%d' % (CP_LIGHTS, actual_width(lights) + 1))

    # the bars: every colour on every game row (a row's own colour, or dark when its game is off), and CLOSE
    for r in range(GAME_ROWS):
        for ci, colour in enumerate(COLOURS):
            pid = 'g:9x1:%s:-:-' % colour
            im = from_kit(pid) if r == 0 else SK.piece(pid)
            cp = CP_BAR + r * 8 + ci
            glyph('bar_%d_%s' % (r, colour), im, 17 + 18 * r - GEM.piece_up(pid), cp)
            props.append('bar.%d.%s=%04X,7,%d' % (r, colour, cp, actual_width(im) + 1))
    im = from_kit(CLOSE_PIECE)
    glyph('close', im, 17 + 18 * CLOSE_ROW - GEM.piece_up(CLOSE_PIECE), CP_CLOSE)
    props.append('close=%04X,7,%d' % (CP_CLOSE, actual_width(im) + 1))

    # the trophy before a best time: the 5 px glyph cut to its ink, its top 2 px above the letters' fill top
    for r in range(GAME_ROWS):
        for ci, colour in enumerate(COLOURS):
            pid = 'g:1x1:%s:trophy:-:inline' % colour
            im = from_kit(pid) if r == 0 else SK.piece(pid)
            im = im.crop(im.getbbox())
            cp = CP_TROPHY + r * 8 + ci
            glyph('trophy_%d_%s' % (r, colour), im, TROPHY_TOP0 + 18 * r, cp)
            # ink: the cut glyph without its last column (its shadow), as the sample measured it
            props.append('trophy.%d.%s=%04X,%d,%d' % (r, colour, cp, im.width - 1, actual_width(im) + 1))

    # the bars' 5 px capitals (cap_<colour>, the live t<Y> fonts' lettering): one atlas, one provider per text row
    n = len(TEXT_STYLES)
    atlas = Image.new('RGBA', (16 * LET.CELL_W, 6 * n * LET.CELL_H), (0, 0, 0, 0))
    for si, style in enumerate(TEXT_STYLES):
        for code in range(32, 128):
            ch = chr(code)
            if ch != ' ' and LET.cap_rows(ch) is not None:
                k = code - 32
                atlas.alpha_composite(LET.glyph(ch, style), ((k % 16) * LET.CELL_W, (si * 6 + k // 16) * LET.CELL_H))
    files['assets/%s/textures/font/%s/letters.png' % (NS, FONT)] = png(atlas)
    for r in range(GAME_ROWS):
        y = TEXT_TOP0 + 18 * r
        base = CP_TEXT + r * 0x200
        chars = [''.join(chr(base + si * 96 + row * 16 + c) for c in range(16)) for si in range(n) for row in range(6)]
        providers.append({'type': 'bitmap', 'file': '%s:font/%s/letters.png' % (NS, FONT),
                          'ascent': TITLE_BASE + 1 - y, 'height': LET.CELL_H, 'chars': chars})
        props.append('text.%d=%04X' % (r, base))
    props.append('text.styles=' + ','.join(TEXT_STYLES))
    props.append('text.widths=' + ','.join(str(v) for v in LET.cap_widths()))
    props.append('text.gap=%d' % LET.GAP['cap'])
    props.append('text.space=%d' % LET.SPACE)
    props.append('text.neg=%04X' % LET.NEG['cap'])
    props.append('layout.name.x=%d' % NAME_X)
    props.append('layout.value.end=%d' % VALUE_END)
    props.append('layout.value.gap=%d' % VALUE_GAP)
    props.append('layout.trophy.gap=%d' % TROPHY_GAP)

    # the pen: U+F800 + i moves -2^i px, U+F820 + i +2^i (the same as petsmc:r3); the letters' space and their
    # negative step after each glyph (advance = fill width + gap)
    adv = {' ': LET.SPACE}
    adv.update({chr(c): a for c, a in LET.NEG_ADV.items()})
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
              '# <name>=<code point>,<GUI x of its left edge>,<advance>; trophy: <cp>,<ink width>,<advance>;',
              '# text.<row>: the first code point of that row\'s letters (+ style index * 96 + char - 32).',
              'version=' + VERSION, 'pack=PetsMC-XmasGames-%s.zip' % VERSION, 'font=%s:%s' % (NS, FONT)]
    return files, header + props, checks, kit_head, newest, (fr, tab, left, lights, top, LET, SK, GEM, B)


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
    a = ap.parse_args()
    if not a.petsmc:
        raise SystemExit('pass --petsmc <axohmc/petsmc checkout> or set PETSMC_REPO')
    files, props, checks, kit_head, newest, parts = build(os.path.abspath(a.petsmc))
    os.makedirs(DIST, exist_ok=True)
    name = 'PetsMC-XmasGames-%s.zip' % VERSION
    data = write_zip(files, os.path.join(DIST, name))
    # the plugin draws only while exactly this zip (name + sha1) is in the folder Nexo merges into the server pack
    props.insert(props.index('pack=' + name) + 1, 'pack.sha1=' + hashlib.sha1(data).hexdigest())
    os.makedirs(os.path.dirname(PROPS), exist_ok=True)
    with open(PROPS, 'w', encoding='utf-8', newline='\n') as f:
        f.write('\n'.join(props) + '\n')
    manifest = {'pack': name, 'version': VERSION, 'bytes': len(data), 'sha1': hashlib.sha1(data).hexdigest(),
                'sha256': hashlib.sha256(data).hexdigest(), 'files': len(files), 'petsmc_kit': kit_head,
                'petsmc_ui_pack': os.path.basename(newest), 'pieces': checks}
    with open(os.path.join(DIST, 'MANIFEST.json'), 'w', encoding='utf-8', newline='\n') as f:
        json.dump(manifest, f, indent=1)
    print(json.dumps(manifest, indent=1))
    print('wrote', os.path.join(DIST, name), 'and', PROPS)


if __name__ == '__main__':
    main()
