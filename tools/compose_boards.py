"""
Composes chess board screenshots from lichess' open-source board textures and piece sets
(downloaded by tools/render_lichess_assets.mjs) for building and testing ezchess' piece library.

  python tools/compose_boards.py [assets-dir] [out-dir] [n-tests]

  out/start/<set>.png      starting position (white at the bottom), used to learn the set
  out/test/<name>.png+.fen phone-sized screenshots: random position, theme, set, orientation
"""
import os, random, sys
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.join(os.path.dirname(__file__), "..")
ASSETS = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, "build", "lichess-assets")
OUT = sys.argv[2] if len(sys.argv) > 2 else os.path.join(ROOT, "build", "lichess-data")
N_TESTS = int(sys.argv[3]) if len(sys.argv) > 3 else 120

START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR"
FENS = [  # (placement, last move)
    ("r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR", "g8f6"),
    ("r3r1k1/1pq1npbp/p2p2p1/2pPn1B1/P1P5/3B2QP/1P1N1PP1/R3R1K1", "c8c7"),
    ("2r2rk1/pp1bqppp/2n1pn2/3p4/2PP4/P1NBPN2/1P3PPP/R2Q1RK1", "a8c8"),
    ("8/5pk1/6p1/3P3p/1p5P/1P3KP1/8/8", "e4f3"),
    ("r1b2rk1/2q1bppp/p2p1n2/np2p3/3PP3/2P2N1P/PPBN1PP1/R1BQR1K1", "d8c7"),
    ("4rrk1/pb3pp1/1p2p2p/2q1P3/2P2Q2/P4N2/1B3PPP/3R1RK1", "d6c5"),
    ("rnbqk2r/pp2ppbp/3p1np1/8/3NP3/2N1B3/PPP2PPP/R2QKB1R", "f8g7"),
    ("6k1/5ppp/8/8/8/8/1r3PPP/4R1K1", "b8b2"),
    ("r4rk1/1bq2ppp/p3pn2/1p6/3NP3/2N1BQ2/PPP3PP/R4R1K", "d1f3"),
    ("8/8/4k3/8/2Q5/8/5K2/q7", "a2a1"),
    ("rnbqkbnr/pp1ppppp/8/2p5/4P3/5N2/PPPP1PPP/RNBQKB1R", "g1f3"),
    ("r2q1rk1/pp2bppp/2n1pn2/3p4/3P1B2/2PBPN2/PP1N1PPP/R2QK2R", "e8g8"),
]


def expand(placement):
    rows = []
    for r in placement.split("/"):
        row = ""
        for c in r:
            row += "." * int(c) if c.isdigit() else c
        rows.append(row)
    return rows  # rows[0] = rank 8


def board_image(theme, size, placement, pieces, black=False, last=None, coords=True):
    img = Image.open(os.path.join(ASSETS, "boards", theme)).convert("RGB").resize((size, size), Image.LANCZOS)
    sq = size / 8
    rows = expand(placement)

    def screen(file, rank):  # file 0..7, rank 0..7 -> top-left pixel
        col, row = (7 - file, rank) if black else (file, 7 - rank)
        return int(round(col * sq)), int(round(row * sq))

    over = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(over)
    if last:
        for s in (last[:2], last[2:]):
            x, y = screen(ord(s[0]) - 97, int(s[1]) - 1)
            d.rectangle([x, y, x + int(sq) - 1, y + int(sq) - 1], fill=(155, 199, 0, 105))
    img = Image.alpha_composite(img.convert("RGBA"), over)
    if coords:
        font = ImageFont.load_default(size=max(10, int(sq * 0.2)))
        d = ImageDraw.Draw(img)
        light, dark = img.getpixel((int(sq * 0.5), int(sq * 0.05))), img.getpixel((int(sq * 1.5), int(sq * 0.05)))
        for i in range(8):
            rank = i if black else 7 - i       # row i from the top
            file = 7 - i if black else i       # col i from the left
            # ranks on the right edge (top-right corner), files on the bottom edge (bottom-left corner)
            col_bg_light = ((7 + i) % 2 == 0)
            d.text((size - sq * 0.18, i * sq + sq * 0.02), str(rank + 1), font=font, fill=dark if col_bg_light else light)
            d.text((i * sq + sq * 0.04, size - sq * 0.26), "abcdefgh"[file], font=font, fill=dark if (i + 7) % 2 == 0 else light)
    cache = {}
    for r, row in enumerate(rows):
        for f, c in enumerate(row):
            if c == ".":
                continue
            key = ("w" if c.isupper() else "b") + c.upper()
            if key not in cache:
                cache[key] = Image.open(os.path.join(ASSETS, "pieces", pieces, key + ".png")).convert("RGBA").resize((int(sq), int(sq)), Image.LANCZOS)
            img.alpha_composite(cache[key], screen(f, 7 - r))
    return img.convert("RGB")


def phone(board, top, bg):
    canvas = Image.new("RGB", (1080, 2340), bg)
    canvas.paste(board, ((1080 - board.width) // 2, top))
    return canvas


def main():
    sets = sorted(s for s in os.listdir(os.path.join(ASSETS, "pieces"))
                  if len(os.listdir(os.path.join(ASSETS, "pieces", s))) == 12)
    themes = sorted(os.listdir(os.path.join(ASSETS, "boards")))
    os.makedirs(os.path.join(OUT, "start"), exist_ok=True)
    os.makedirs(os.path.join(OUT, "test"), exist_ok=True)
    for s in sets:
        board_image("brown.png", 720, START, s).save(os.path.join(OUT, "start", s + ".png"))
    rnd = random.Random(7)
    for i in range(N_TESTS):
        placement, last = rnd.choice(FENS)
        s, t = rnd.choice(sets), rnd.choice(themes)
        black = rnd.random() < 0.35
        size = rnd.choice([1080, 1080, 1032, 960])
        b = board_image(t, size, placement, s, black, last)
        name = f"{i:03d}_{t.split('.')[0]}_{s}_{'b' if black else 'w'}"
        phone(b, rnd.randint(380, 900), rnd.choice([(22, 21, 18), (38, 36, 33), (250, 250, 250)])).save(os.path.join(OUT, "test", name + ".png"))
        with open(os.path.join(OUT, "test", name + ".fen"), "w") as f:
            f.write(placement + "\n" + ("black" if black else "white") + "\n")
    print(f"{len(sets)} piece sets, {len(themes)} themes, {N_TESTS} test boards -> {OUT}")


if __name__ == "__main__":
    main()
