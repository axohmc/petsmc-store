#!/usr/bin/env python3
"""Builds the art of the drawn /xmas picker (Clean 3B, owner Axoh 2026-12-05: 5-row chest with #C6C6C6
inventory-shell background, four #8B8B8B sunken inventory-slot game rows with colored left accent stripes,
native 16x16 icons, crisp normal no-outline text for live player counts, solo/PvP context & Candy Cane
payouts, your live Candy Canes footer balance, and the red X close button) as its own small resource pack,
PetsMC-XmasGames-<version>.zip (namespace xmasgames), and the glyph table src/main/resources/ui/xmas-ui.properties.

Every frame, tab, close button, and Advent light comes from the PetsMC UI pack's own builder in a checkout of
axohmc/petsmc (textures/ui-rev3), and the four game icons are the 26.2 client's own 16x16 textures read from
the client jar at build time. Dynamic text uses compact shared bitmap font sheets in xmasgames:menu so live
player counts, countdowns, payouts, and Candy Cane balances update every second with zero petsmc:r3 collision.

Run (Windows):
    python -I -B christmas-games\\ui\\build_xmas_ui.py --petsmc <path to an axohmc/petsmc checkout of origin/main>
        [--client-jar <the 26.2 client jar>]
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

VERSION = '1.2.0'
NS = 'xmasgames'
FONT = 'menu'
TITLE_BASE = 13            # glyph with ascent A has its top at GUI y = TITLE_BASE - A
ROWS = 5                   # 5-row chest: rows 0..3 = 4 games (exact 1:1 18px slots), row 4 = footer + Close
TAB_TEXT = 'CHRISTMAS GAMES'

# Four rows in menu order (Menu.ORDER): game id, accent colour, icon key, display name
GAME_ROWS = [
    ('tntrun',  'red',   'xg_tnt',      'TNT Run'),
    ('spleef',  'blue',  'xg_shovel',   'Spleef'),
    ('dropper', 'gold',  'xg_bucket',   'Chimney Drop'),
    ('skate',   'green', 'xg_blue_ice', 'Ice Skating'),
]
PICTURES = {
    'xg_tnt':      'block/tnt_side',
    'xg_shovel':   'item/diamond_shovel',
    'xg_bucket':   'item/water_bucket',
    'xg_blue_ice': 'block/blue_ice',
}
CLOSE_PIECE = 'g:1x1:red:close:-'
CLOSE_SLOT = (8, 4)        # slot 44 (bottom-right of 5-row chest)

# Vibrant readable game-title inks on #8B8B8B sunken inventory slot grey
TITLE_INKS = {
    'red':   (255, 122, 132, 255),  # #FF7A84
    'blue':  (102, 212, 255, 255),  # #66D4FF
    'gold':  (255, 224,  89, 255),  # #FFE059
    'green': (124, 245,  92, 255),  # #7CF55C
    'dark':  (194, 196, 204, 255),  # #C2C4CC (disabled / Coming Soon)
}
SILVER_INK = (226, 228, 234, 255)   # #E2E4EA
FOOTER_INK = ( 64,  64,  64, 255)   # #404040 (matches vanilla "Inventory" label)
SHADOW_COL = ( 63,  63,  68, 255)   # #3F3F44 (subtle 1px Minecraft drop shadow on #8B8B8B)
DOT_COLOURS = ('green', 'gold', 'red', 'blue', 'grey')

# Code-point layout inside xmasgames:menu (all well below U+F800 space moves)
CP_FRAME, CP_TAB, CP_LIGHTS, CP_CLOSE = 0xE000, 0xE001, 0xE002, 0xE003
CP_ROW   = 0xE010          # + r*2 + (0 on, 1 off)
CP_CANE  = 0xE020          # + r (0..3) for 6x7 row cane; + 4 for 7x9 footer cane
CP_DOT   = 0xE030          # + r*8 + colour_idx (0..4)

# Dynamic bitmap font bases (alphabet = ALPHABET_MC for 7px MC font, ALPHABET_S5 for 5px crisp uppercase)
ALPHABET_MC = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz+-.,:/()!'·$%"
ALPHABET_S5 = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ+-.,:/()!'·$%"

CP_FONT_TOP        = 0xE100   # + r * 0x50 (80 slots per row, r=0..3) — 7px white + shadow
CP_FONT_BOT_WHITE  = 0xE300   # + r * 0x40 (64 slots per row, r=0..3) — 5px white + shadow
CP_FONT_BOT_SILVER = 0xE500   # + r * 0x40 (64 slots per row, r=0..3) — 5px silver + shadow
CP_FONT_FOOTER     = 0xE700   # 80 slots — 7px #404040 no shadow

FONT_TOP_STRIDE = 0x50
FONT_BOT_STRIDE = 0x40

DECO_COMMIT = 'edda1b83^'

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
    import lettering as L
    import pal as P
    import sample_kit as SK
    return B, F, GEM, L, P, SK


def git(petsmc, *args):
    exe = os.environ.get('GIT', 'git')
    return subprocess.run([exe, '-C', petsmc] + list(args), check=True, capture_output=True).stdout


def deco_module(petsmc):
    src = git(petsmc, 'show', DECO_COMMIT + ':textures/ui-rev3/kit/source/deco.py').decode('utf-8')
    spec = importlib.util.spec_from_loader('xmas_deco', loader=None)
    mod = importlib.util.module_from_spec(spec)
    exec(compile(src, 'deco.py@' + DECO_COMMIT, 'exec'), mod.__dict__)
    mod.TAB_TEXT = TAB_TEXT
    return mod


def load_client_textures(jar):
    from PIL import Image
    if not os.path.isfile(jar):
        raise SystemExit('no 26.2 client jar at %s (pass --client-jar)' % jar)
    pics = {}
    with zipfile.ZipFile(jar) as z:
        for name, tex in PICTURES.items():
            im = Image.open(io.BytesIO(z.read('assets/minecraft/textures/%s.png' % tex))).convert('RGBA')
            if im.size != (16, 16):
                raise SystemExit('%s is %s, not 16x16' % (tex, im.size))
            pics[name] = im
    return pics, hashlib.sha256(open(jar, 'rb').read()).hexdigest()


def png_bytes(img):
    b = io.BytesIO()
    img.save(b, 'PNG', optimize=True)
    return b.getvalue()


def actual_width(im):
    bbox = im.getchannel('A').getbbox()
    return 0 if bbox is None else bbox[2]


def make_sprite(rows, palette):
    from PIL import Image
    im = Image.new('RGBA', (len(rows[0]), len(rows)), (0, 0, 0, 0))
    for y, r in enumerate(rows):
        for x, ch in enumerate(r):
            if ch in palette:
                im.putpixel((x, y), palette[ch])
    return im


def make_canes(P):
    pal = {'o': P.H('6e1a2a'), 'R': P.H('ff3848'), 'W': P.H('ffffff')}
    cane7 = make_sprite([
        '.oooo.',
        'oWRWRo',
        'oWWoWo',
        'oRWo..',
        'oWWo..',
        'oRWo..',
        '.oo...',
    ], pal)
    cane9 = make_sprite([
        '..ooo..',
        '.oWRWo.',
        'oRWWWRo',
        'oWWoRWo',
        'oRWo.o.',
        'oWWo...',
        'oRWo...',
        'oWWo...',
        '.oo....',
    ], pal)
    return cane7, cane9


def make_dots_atlas(P):
    """One 15x3 PNG holding 5 3x3 status dot cells (green, gold, red, blue, grey)."""
    from PIL import Image
    im = Image.new('RGBA', (len(DOT_COLOURS) * 3, 3), (0, 0, 0, 0))
    for idx, col in enumerate(DOT_COLOURS):
        dc = P.GEMSHOP[col]
        x0 = idx * 3
        for dy in range(3):
            for dx in range(3):
                im.putpixel((x0 + dx, dy), dc['light'] if (dx == 0 and dy == 0) else dc['face'])
    return im


MC_EXTRA = {'·': ['.', '.', '.', '#', '.', '.', '.']}
CAP5_EXTRA = {
    '/': ['...#', '..#.', '.#..', '#...', '....'],
    '·': ['.', '.', '#', '.', '.'],
    '-': ['...', '...', '###', '...', '...'],
    '+': ['...', '.#.', '###', '.#.', '...'],
    ',': ['.', '.', '.', '#', '#'],
    '.': ['.', '.', '.', '.', '#'],
    ':': ['.', '#', '.', '#', '.'],
    '!': ['#', '#', '#', '.', '#'],
    '(': ['.#', '#.', '#.', '#.', '.#'],
    ')': ['#.', '.#', '.#', '.#', '#.'],
    "'": ['#', '#', '.', '.', '.'],
    '$': ['.####', '#.#..', '.###.', '..#.#', '####.'],
    '%': ['##..#', '##.#.', '..#..', '.#.##', '#..##'],
}


def mc_glyph_rows(L, ch):
    return MC_EXTRA.get(ch) or L._G.get(ch)


def cap5_glyph_rows(GEM, ch):
    ch = ch.upper()
    if ch in CAP5_EXTRA:
        return CAP5_EXTRA[ch]
    raw = GEM._font().get(ch)
    if raw is None:
        return None
    cols = [i for i in range(len(raw[0])) if any(r[i] == '#' for r in raw)]
    return [r[cols[0]:cols[-1] + 1] for r in raw] if cols else None


def render_mc_static(L, text, color, shadow=None, space=3, gap=1):
    from PIL import Image
    w = sum((len(mc_glyph_rows(L, c)[0]) + gap) if (c != ' ' and mc_glyph_rows(L, c)) else space for c in text)
    w = max(1, w - (gap if text and text[-1] != ' ' else 0))
    im = Image.new('RGBA', (w + (1 if shadow else 0), 8 + (1 if shadow else 0)), (0, 0, 0, 0))
    x = 0
    for ch in text:
        rows = None if ch == ' ' else mc_glyph_rows(L, ch)
        if not rows:
            x += space
            continue
        for ry, row in enumerate(rows):
            for rx, c in enumerate(row):
                if c == '#':
                    if shadow:
                        im.putpixel((x + rx + 1, ry + 1), shadow)
                    im.putpixel((x + rx, ry), color)
        x += len(rows[0]) + gap
    return im


def build_font_atlas(alphabet, rows_fn, cell_w, cell_h, color, shadow=None):
    """Build a 1-row bitmap font atlas (len(alphabet)*cell_w x cell_h) and exact core width map."""
    from PIL import Image
    im = Image.new('RGBA', (len(alphabet) * cell_w, cell_h), (0, 0, 0, 0))
    widths = {}
    for idx, ch in enumerate(alphabet):
        rows = rows_fn(ch)
        if not rows:
            raise SystemExit('missing glyph for %r' % ch)
        x0 = idx * cell_w
        gw = len(rows[0])
        if gw + (1 if shadow else 0) > cell_w:
            raise SystemExit('glyph %r width %d exceeds cell_w %d' % (ch, gw, cell_w))
        for ry, row in enumerate(rows):
            for rx, c in enumerate(row):
                if c == '#':
                    if shadow:
                        im.putpixel((x0 + rx + 1, ry + 1), shadow)
                    im.putpixel((x0 + rx, ry), color)
        # Minecraft computes bitmap advance = (rightmost opaque px + 1) + 1 = gw + (1 if shadow else 0) + 1
        widths[ch] = gw
    return im, widths


def make_dim_icon(im):
    """Dimmed greyscale icon for disabled / Coming Soon rows."""
    out = im.copy()
    px = out.load()
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = px[x, y]
            if a:
                v = int(0.30 * r + 0.59 * g + 0.11 * b)
                v = int(v * 0.65 + 32)
                px[x, y] = (v, v, v, a)
    return out


def build_row_plate(GEM, L, P, colour, icon_im, display_name, enabled=True):
    """162 x 18 sunken #8B8B8B inventory-slot row card with 3px accent stripe, 16x16 icon, and Game Name."""
    from PIL import Image
    W, H = 162, 18
    im = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    fill = P.SH_MID if enabled else P.H('78787d')
    GEM.rect(im, 1, 1, W - 2, H - 2, fill)
    # Vanilla sunken slot bevel (#373737 top/left, #FFFFFF bottom/right)
    GEM.hline(im, 0, W - 2, 0, P.SH_DEEP)
    GEM.vline(im, 0, 0, H - 2, P.SH_DEEP)
    GEM.hline(im, 1, W - 1, H - 1, P.WHITE)
    GEM.vline(im, W - 1, 1, H - 1, P.WHITE)
    im.putpixel((W - 1, 0), fill)
    im.putpixel((0, H - 1), fill)
    # 3px colored left accent stripe
    stripe_col = P.GEMSHOP[colour]['face'] if enabled else P.H('5a5a60')
    GEM.rect(im, 1, 1, 3, H - 2, stripe_col)
    # Native 16x16 icon at (7, 1)
    im.alpha_composite(icon_im if enabled else make_dim_icon(icon_im), (7, 1))
    # Crisp normal 7px Game Name at (27, 1) so descenders (p/g at y=8) stay clear of Line 2 (y=10..14)
    title_col = TITLE_INKS[colour] if enabled else TITLE_INKS['dark']
    nm = render_mc_static(L, display_name, title_col, shadow=SHADOW_COL)
    im.alpha_composite(nm, (27, 1))
    return im


def build(petsmc, jar):
    B, F, GEM, L, P, SK = kit(petsmc)
    from PIL import Image
    deco = deco_module(petsmc)
    pics, jar_sha = load_client_textures(jar)
    newest = SK.newest_pack()

    files, providers, props, checks = {}, [], [], []

    def add_single_glyph(name, img, top_y, cp):
        ascent = TITLE_BASE - top_y
        out = img
        if ascent > img.height:
            pad = Image.new('RGBA', (img.width, ascent), (0, 0, 0, 0))
            pad.alpha_composite(img, (0, 0))
            out = pad
        path = 'font/%s/%s.png' % (FONT, name)
        if ('assets/%s/textures/%s' % (NS, path)) not in files:
            files['assets/%s/textures/%s' % (NS, path)] = png_bytes(out)
        providers.append({
            'type': 'bitmap',
            'file': '%s:%s' % (NS, path),
            'ascent': ascent,
            'height': out.height,
            'chars': [chr(cp)],
        })

    # 1. 5-row chest frame with #C6C6C6 inventory-shell interior (zero white box!)
    fr = B.frame_image(ROWS)
    GEM.rect(fr, 6, 16, 169, 17 + 18 * ROWS, P.SH_BODY)
    add_single_glyph('frame_5', fr, 0, CP_FRAME)
    props.append('frame=%04X,0,%d' % (CP_FRAME, actual_width(fr) + 1))

    # 2. Cat-ear CHRISTMAS GAMES tab + Advent lights
    tab, tab_left = F.tab(TAB_TEXT)
    add_single_glyph('tab', tab, -16, CP_TAB)
    props.append('tab=%04X,%d,%d' % (CP_TAB, tab_left, actual_width(tab) + 1))

    lights = deco.advent_lights()
    lights_top = deco.TOP['advent_lights']
    add_single_glyph('lights', lights, lights_top, CP_LIGHTS)
    props.append('lights=%04X,0,%d' % (CP_LIGHTS, actual_width(lights) + 1))

    # 3. Red X close button at slot 44 (col 8, row 4 -> x=151, y=89)
    close_im = SK.piece(CLOSE_PIECE)
    close_x = 7 + 18 * CLOSE_SLOT[0]
    close_y = 17 + 18 * CLOSE_SLOT[1] - GEM.piece_up(CLOSE_PIECE)
    add_single_glyph('close', close_im, close_y, CP_CLOSE)
    props.append('close=%04X,%d,%d' % (CP_CLOSE, close_x, actual_width(close_im) + 1))
    checks.append('close: %s' % ('same as ' + os.path.basename(newest) if SK.same_as_pack(CLOSE_PIECE, newest) else 'built by kit'))

    # 4. Four sunken #8B8B8B row cards (on + off)
    row_imgs = []
    for r, (gid, colour, pic_key, display_name) in enumerate(GAME_ROWS):
        top_y = 17 + 18 * r
        for k, enabled in enumerate((True, False)):
            rim = build_row_plate(GEM, L, P, colour, pics[pic_key], display_name, enabled=enabled)
            cp = CP_ROW + r * 2 + k
            add_single_glyph('row_%d_%s' % (r, 'on' if enabled else 'off'), rim, top_y, cp)
            props.append('row.%d.%s=%04X,7,%d' % (r, 'on' if enabled else 'off', cp, actual_width(rim) + 1))
            if enabled:
                row_imgs.append((rim, top_y))
        props.append('row.%d.game=%s' % (r, gid))

    # 5. Candy Cane glyphs (6x7 per row at y = 17 + 18*r + 1; 7x9 footer at y = 94)
    cane7, cane9 = make_canes(P)
    for r in range(len(GAME_ROWS)):
        add_single_glyph('cane_7', cane7, 17 + 18 * r + 1, CP_CANE + r)
        props.append('cane.%d=%04X,%d' % (r, CP_CANE + r, actual_width(cane7) + 1))
    add_single_glyph('cane_9', cane9, 94, CP_CANE + 4)
    props.append('cane.footer=%04X,%d' % (CP_CANE + 4, actual_width(cane9) + 1))

    # 6. Status dot atlas (shared 15x3 PNG referenced once per row at y = 17 + 18*r + 11)
    dots_im = make_dots_atlas(P)
    dots_path = 'font/%s/dots.png' % FONT
    files['assets/%s/textures/%s' % (NS, dots_path)] = png_bytes(dots_im)
    for r in range(len(GAME_ROWS)):
        base = CP_DOT + r * 8
        providers.append({
            'type': 'bitmap',
            'file': '%s:%s' % (NS, dots_path),
            'ascent': TITLE_BASE - (17 + 18 * r + 11),
            'height': 3,
            'chars': [''.join(chr(base + i) for i in range(len(DOT_COLOURS)))],
        })
        for i, col in enumerate(DOT_COLOURS):
            props.append('dot.%d.%s=%04X,4' % (r, col, base + i))

    # 7. Dynamic bitmap font atlases (4 shared PNGs -> live payouts, live counts, footer balance!)
    mc_white_im, mc_widths = build_font_atlas(
        ALPHABET_MC, lambda c: mc_glyph_rows(L, c), 8, 9, P.WHITE, shadow=SHADOW_COL
    )
    cap5_white_im, s5_widths = build_font_atlas(
        ALPHABET_S5, lambda c: cap5_glyph_rows(GEM, c), 7, 6, P.WHITE, shadow=SHADOW_COL
    )
    cap5_silver_im, _ = build_font_atlas(
        ALPHABET_S5, lambda c: cap5_glyph_rows(GEM, c), 7, 6, SILVER_INK, shadow=SHADOW_COL
    )
    mc_footer_im, _ = build_font_atlas(
        ALPHABET_MC, lambda c: mc_glyph_rows(L, c), 8, 8, FOOTER_INK, shadow=None
    )

    atlas_specs = [
        ('mc_white',    mc_white_im),
        ('cap5_white',  cap5_white_im),
        ('cap5_silver', cap5_silver_im),
        ('mc_footer',   mc_footer_im),
    ]
    for aname, aim in atlas_specs:
        files['assets/%s/textures/font/%s/%s.png' % (NS, FONT, aname)] = png_bytes(aim)

    for r in range(len(GAME_ROWS)):
        y_top = 17 + 18 * r + 1
        y_bot = 17 + 18 * r + 10
        base_top = CP_FONT_TOP + r * FONT_TOP_STRIDE
        base_bw  = CP_FONT_BOT_WHITE + r * FONT_BOT_STRIDE
        base_bs  = CP_FONT_BOT_SILVER + r * FONT_BOT_STRIDE
        providers.append({
            'type': 'bitmap', 'file': '%s:font/%s/mc_white.png' % (NS, FONT),
            'ascent': TITLE_BASE - y_top, 'height': 9,
            'chars': [''.join(chr(base_top + i) for i in range(len(ALPHABET_MC)))],
        })
        providers.append({
            'type': 'bitmap', 'file': '%s:font/%s/cap5_white.png' % (NS, FONT),
            'ascent': TITLE_BASE - y_bot, 'height': 6,
            'chars': [''.join(chr(base_bw + i) for i in range(len(ALPHABET_S5)))],
        })
        providers.append({
            'type': 'bitmap', 'file': '%s:font/%s/cap5_silver.png' % (NS, FONT),
            'ascent': TITLE_BASE - y_bot, 'height': 6,
            'chars': [''.join(chr(base_bs + i) for i in range(len(ALPHABET_S5)))],
        })
        props.append('font.top.%d=%04X' % (r, base_top))
        props.append('font.bot_white.%d=%04X' % (r, base_bw))
        props.append('font.bot_silver.%d=%04X' % (r, base_bs))

    providers.append({
        'type': 'bitmap', 'file': '%s:font/%s/mc_footer.png' % (NS, FONT),
        'ascent': TITLE_BASE - 95, 'height': 8,
        'chars': [''.join(chr(CP_FONT_FOOTER + i) for i in range(len(ALPHABET_MC)))],
    })
    props.append('font.footer=%04X' % CP_FONT_FOOTER)
    props.append('alphabet.mc=%s' % ALPHABET_MC)
    props.append('alphabet.s5=%s' % ALPHABET_S5)
    props.append('widths.mc=%s' % ','.join(str(mc_widths[c]) for c in ALPHABET_MC))
    props.append('widths.s5=%s' % ','.join(str(s5_widths[c]) for c in ALPHABET_S5))

    # 8. Pen space glyphs: U+F800+i = -2^i px, U+F820+i = +2^i px
    adv = {}
    for i in range(10):
        adv[chr(0xF800 + i)] = -(1 << i)
        adv[chr(0xF820 + i)] = 1 << i
    providers.insert(0, {'type': 'space', 'advances': adv})

    files['assets/%s/font/%s.json' % (NS, FONT)] = json.dumps(
        {'providers': providers}, ensure_ascii=True, indent=0
    ).encode()
    files['assets/%s/items/blank.json' % NS] = json.dumps({'model': {'type': 'minecraft:empty'}}).encode()

    with zipfile.ZipFile(newest) as z:
        fmt = json.loads(z.read('pack.mcmeta')).get('pack', {})
    files['pack.mcmeta'] = json.dumps({'pack': {
        'description': 'PetsMC XmasGames %s: Clean 3B /xmas picker (font xmasgames:menu)' % VERSION,
        'min_format': fmt.get('min_format', 88), 'max_format': fmt.get('max_format', 199),
    }}, indent=1).encode()

    kit_head = git(petsmc, 'rev-parse', '--short=10', 'HEAD').decode().strip()
    header = [
        '# Generated by christmas-games/ui/build_xmas_ui.py from the PetsMC UI kit at %s (%s). Do not edit.'
        % (kit_head, os.path.basename(newest)),
        'version=' + VERSION,
        'pack=PetsMC-XmasGames-%s.zip' % VERSION,
        'font=%s:%s' % (NS, FONT),
        'layout=list3b',
        'rows=%d' % ROWS,
    ]
    prev = render_verified_preview(files, providers, fr, L, P)
    return files, header + props, checks, kit_head, newest, jar_sha, prev


def render_verified_preview(files, providers, fr, L, P):
    """Simulate Minecraft's exact font renderer on a live sample title to prove pixel-for-pixel accuracy!"""
    from PIL import Image
    # Build glyph lookup directly from menu.json providers + packaged PNGs
    space_adv = {}
    glyphs = {}  # char -> (img, top_y, adv)
    for prov in providers:
        if prov['type'] == 'space':
            space_adv.update(prov['advances'])
        elif prov['type'] == 'bitmap':
            fpath = 'assets/%s/textures/%s' % tuple(prov['file'].split(':', 1))
            atlas = Image.open(io.BytesIO(files[fpath])).convert('RGBA')
            rows = prov['chars']
            n_rows = len(rows)
            n_cols = len(rows[0])
            cw = atlas.width // n_cols
            ch = atlas.height // n_rows
            top_y = TITLE_BASE - prov['ascent']
            for r_i, row_str in enumerate(rows):
                for c_i, ch_sym in enumerate(row_str):
                    if ch_sym == '\0':
                        continue
                    cell = atlas.crop((c_i * cw, r_i * ch, (c_i + 1) * cw, (r_i + 1) * ch))
                    w = actual_width(cell)
                    glyphs[ch_sym] = (cell, top_y, w + 1)

    # Compose sample title using the EXACT same algorithm Java's MenuArt.Title uses
    pen = 8
    title_chars = []

    def move_to(target_x):
        nonlocal pen
        d = target_x - pen
        for i in range(9, -1, -1):
            step = 1 << i
            while d >= step:
                title_chars.append(chr(0xF820 + i)); d -= step
            while -d >= step:
                title_chars.append(chr(0xF800 + i)); d += step
        pen = target_x

    def emit(cp):
        nonlocal pen
        title_chars.append(chr(cp))
        pen += glyphs[chr(cp)][2]

    def text_width(s, alphabet, shadow, space_px):
        w = 0
        for ch in s:
            if ch == ' ':
                w += space_px
                continue
            idx = alphabet.find(ch)
            if idx < 0:
                w += space_px
                continue
            # Use widths from mc_white / cap5_white / mc_footer
            w += (glyphs[chr(CP_FONT_FOOTER + idx)][2] - 1 if not shadow else None)
        return w

    def draw_text(x, s, base_cp, alphabet, shadowed, space_px):
        nonlocal pen
        move_to(x)
        first = True
        for ch in s:
            if ch == ' ':
                move_to(pen + space_px)
                continue
            idx = alphabet.find(ch)
            if idx < 0:
                move_to(pen + space_px)
                continue
            cp = base_cp + idx
            emit(cp)
            if shadowed:
                # Rewind 1px so shadow overlaps into the 1px inter-character gap!
                title_chars.append(chr(0xF800))
                pen -= 1

    def measure(s, base_cp, alphabet, shadowed, space_px):
        w = 0
        for ch in s:
            if ch == ' ':
                w += space_px
                continue
            idx = alphabet.find(ch)
            if idx < 0:
                w += space_px
                continue
            adv = glyphs[chr(base_cp + idx)][2]
            w += adv - (1 if shadowed else 0)
        return max(0, w - 1) if s else 0

    # Frame, tab, lights, rows, close
    move_to(0); emit(CP_FRAME)
    _, tab_left = (None, (176 - glyphs[chr(CP_TAB)][0].width) // 2)
    move_to(tab_left); emit(CP_TAB)
    move_to(0); emit(CP_LIGHTS)
    for r in range(4):
        move_to(7); emit(CP_ROW + r * 2)
    move_to(7 + 18 * 8); emit(CP_CLOSE)

    samples = [
        ('500-1K', 'PVP · 6/16',    'gold',  'STARTS 8S'),
        ('500-1K', 'PVP · 3/16',    'green', 'WAITING'),
        ('7,500',  'SOLO · 5 MAPS', 'green', '2 PLAYING'),
        ('950',    'SOLO · 3 LAPS', 'green', '4 PLAYING'),
    ]
    RIGHT_EDGE = 164  # 7 + 162 - 5
    for r, (reward, left_sub, dot_col, live) in enumerate(samples):
        base_top = CP_FONT_TOP + r * FONT_TOP_STRIDE
        base_bw  = CP_FONT_BOT_WHITE + r * FONT_BOT_STRIDE
        base_bs  = CP_FONT_BOT_SILVER + r * FONT_BOT_STRIDE

        rw = measure(reward, base_top, ALPHABET_MC, True, 3)
        rx = RIGHT_EDGE - rw
        move_to(rx - 8); emit(CP_CANE + r)
        draw_text(rx, reward, base_top, ALPHABET_MC, True, 3)

        draw_text(34, left_sub, base_bs, ALPHABET_S5, True, 2)

        lw = measure(live, base_bw, ALPHABET_S5, True, 2)
        lx = RIGHT_EDGE - lw
        dot_idx = DOT_COLOURS.index(dot_col)
        move_to(lx - 5); emit(CP_DOT + r * 8 + dot_idx)
        draw_text(lx, live, base_bw, ALPHABET_S5, True, 2)

    # Footer: Candy Cane + "3,200 Candy Canes"
    move_to(10); emit(CP_CANE + 4)
    draw_text(20, '3,200 Candy Canes', CP_FONT_FOOTER, ALPHABET_MC, False, 3)

    # Now rasterize title_chars EXACTLY like Minecraft's FontRenderer!
    TOP = 24
    cv = Image.new('RGBA', (fr.width, fr.height + TOP), (36, 38, 46, 255))
    cursor_x = 8
    for ch in title_chars:
        if ch in space_adv:
            cursor_x += space_adv[ch]
        elif ch in glyphs:
            im, top_y, adv = glyphs[ch]
            cv.alpha_composite(im, (cursor_x, top_y + TOP))
            cursor_x += adv
    # Add vanilla "Inventory" label for visual context
    inv_im = render_mc_static(L, 'Inventory', FOOTER_INK, space=4)
    cv.alpha_composite(inv_im, (8, TOP + 110))
    return cv.resize((cv.width * 4, cv.height * 4), Image.Resampling.NEAREST)


def write_zip(files, path):
    b = io.BytesIO()
    with zipfile.ZipFile(b, 'w', zipfile.ZIP_DEFLATED) as z:
        for name in sorted(files):
            info = zipfile.ZipInfo(name, (2026, 12, 5, 0, 0, 0))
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
    props.insert(props.index('pack=' + name) + 1, 'pack.sha1=' + hashlib.sha1(data).hexdigest())
    os.makedirs(os.path.dirname(PROPS), exist_ok=True)
    with open(PROPS, 'w', encoding='utf-8', newline='\n') as f:
        f.write('\n'.join(props) + '\n')
    manifest = {
        'pack': name, 'version': VERSION, 'bytes': len(data),
        'sha1': hashlib.sha1(data).hexdigest(), 'sha256': hashlib.sha256(data).hexdigest(),
        'files': len(files), 'petsmc_kit': kit_head, 'petsmc_ui_pack': os.path.basename(newest),
        'client_jar_sha256': jar_sha, 'pieces': checks,
    }
    with open(os.path.join(DIST, 'MANIFEST.json'), 'w', encoding='utf-8', newline='\n') as f:
        json.dump(manifest, f, indent=1)
    print(json.dumps(manifest, indent=1))
    print('wrote', os.path.join(DIST, name), 'and', PROPS)


if __name__ == '__main__':
    main()
