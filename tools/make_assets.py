"""Generates every Donut AMP texture, the font atlases and the sounds (all original)."""
import json, math, os, random, subprocess, wave, tempfile
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'donutamp')
TEX = os.path.join(ROOT, 'textures', 'gui')
SND = os.path.join(ROOT, 'sounds')
FONT = '/usr/share/fonts/truetype/google-fonts/Poppins-Bold.ttf'

def save(img, name):
    img.save(os.path.join(TEX, name + '.png'))
    with open(os.path.join(TEX, name + '.png.mcmeta'), 'w') as f:
        json.dump({"texture": {"blur": True, "clamp": True}}, f)

def wobble(cx, cy, r, amp, lobes, phase, n=360):
    pts = []
    for i in range(n):
        a = i / n * math.tau
        rr = r + amp * math.sin(a * lobes + phase) + amp * 0.5 * math.sin(a * (lobes * 2 + 1) + phase * 2)
        pts.append((cx + rr * math.cos(a), cy + rr * math.sin(a)))
    return pts

def donut(size):
    random.seed(7)
    S = 1536; c = S / 2
    img = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    hole = 205
    def disc(r, col, dx=0, dy=0):
        d.ellipse([c - r + dx, c - r + dy, c + r + dx, c + r + dy], fill=col)
    disc(720, (74, 36, 22, 255))                 # outline
    disc(694, (196, 116, 48, 255))               # crust
    disc(672, (232, 154, 72, 255), -8, -12)      # baked dough
    d.polygon(wobble(c, c - 6, 596, 26, 9, 0.6), fill=(226, 66, 128, 255))     # icing edge
    d.polygon(wobble(c - 6, c - 14, 572, 25, 9, 0.6), fill=(255, 105, 164, 255))
    # soft highlight on the icing
    hl = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(hl).arc([c - 470, c - 480, c + 470, c + 460], 190, 285, fill=(255, 200, 222, 210), width=62)
    img.alpha_composite(hl.filter(ImageFilter.GaussianBlur(14)))
    colours = [(255, 244, 222), (255, 160, 46), (110, 56, 32), (255, 214, 90), (255, 244, 222)]
    placed = []
    tries = 0
    while len(placed) < 42 and tries < 20000:
        tries += 1
        a = random.random() * math.tau; r = random.uniform(300, 515)
        x, y = c + r * math.cos(a), c + r * math.sin(a)
        if any((x - px) ** 2 + (y - py) ** 2 < 90 ** 2 for px, py in placed):
            continue
        placed.append((x, y))
        t = random.random() * math.pi; L = 34
        ax, ay = x - L * math.cos(t), y - L * math.sin(t); bx, by = x + L * math.cos(t), y + L * math.sin(t)
        col = colours[len(placed) % len(colours)] + (255,)
        d.line([ax, ay, bx, by], fill=col, width=36)
        for ex, ey in ((ax, ay), (bx, by)):
            d.ellipse([ex - 18, ey - 18, ex + 18, ey + 18], fill=col)
    d.polygon(wobble(c, c, hole + 58, 14, 7, 2.0), fill=(226, 66, 128, 255))
    disc(hole + 30, (214, 133, 58, 255))
    disc(hole + 4, (74, 36, 22, 255))
    mask = Image.new('L', (S, S), 0)
    ImageDraw.Draw(mask).ellipse([c - hole + 20, c - hole + 20, c + hole - 20, c + hole - 20], fill=255)
    img.paste((0, 0, 0, 0), (0, 0), mask)
    return img.resize((size, size), Image.LANCZOS)

def circle():
    img = Image.new('L', (256, 256), 0)
    ImageDraw.Draw(img).ellipse([0, 0, 255, 255], fill=255)
    out = Image.new('RGBA', (64, 64), (255, 255, 255, 0)); out.putalpha(img.resize((64, 64), Image.LANCZOS))
    return out

def radial(fn, n=256):
    y, x = np.mgrid[0:n, 0:n].astype(float)
    x = (x - n / 2 + .5) / (n / 2); y = (y - n / 2 + .5) / (n / 2)
    a = np.clip(fn(np.hypot(x, y), np.arctan2(y, x)), 0, 1)
    rgba = np.full((n, n, 4), 255, np.uint8); rgba[..., 3] = (a * 255).astype(np.uint8)
    return Image.fromarray(rgba, 'RGBA')

def sprinkle():
    img = Image.new('RGBA', (256, 96), (255, 255, 255, 0))
    ImageDraw.Draw(img).rounded_rectangle([4, 4, 251, 91], radius=44, fill=(255, 255, 255, 255))
    return img.resize((64, 24), Image.LANCZOS)

def drip():
    """Horizontally tileable icing drip: white, tinted in game. Top edge is solid."""
    W, H, k = 512, 128, 4
    img = Image.new('L', (W * k, H * k), 0); d = ImageDraw.Draw(img)
    base = 34
    d.rectangle([0, 0, W * k, base * k], fill=255)
    drips = [(30, 34, 70), (92, 22, 30), (140, 40, 96), (214, 26, 48), (268, 34, 120), (330, 22, 26),
             (380, 38, 82), (448, 24, 56), (490, 18, 24)]
    for x, w, length in drips:
        d.rounded_rectangle([(x - w / 2) * k, 0, (x + w / 2) * k, (length + 4) * k], radius=w / 2 * k, fill=255)
    # round off the joins between drips
    img = img.filter(ImageFilter.GaussianBlur(6 * k)).point(lambda v: 255 if v > 120 else 0)
    ImageDraw.Draw(img).rectangle([0, 0, W * k, 20 * k], fill=255)
    a = img.resize((W, H), Image.LANCZOS)
    out = Image.new('RGBA', (W, H), (255, 255, 255, 0)); out.putalpha(a)
    return out

CHARS = ''.join(chr(c) for c in list(range(32, 127)) + list(range(160, 384))) + '€’–—…•'

def atlas(name, px):
    font = ImageFont.truetype(FONT, px)
    asc, desc = font.getmetrics()
    pad = max(3, px // 16)
    line = asc + desc
    W = 1024 if px < 64 else 2048
    x = y = 0; glyphs = {}
    cells = []
    for ch in CHARS:
        adv = font.getlength(ch)
        cw = int(math.ceil(max(adv, font.getbbox(ch)[2]))) + pad * 2
        ch_h = line + pad * 2
        if x + cw > W: x = 0; y += ch_h
        cells.append((ch, x, y, cw, ch_h, adv)); x += cw
    H = y + line + pad * 2
    img = Image.new('L', (W, H), 0); d = ImageDraw.Draw(img)
    for ch, gx, gy, cw, chh, adv in cells:
        d.text((gx + pad, gy + pad), ch, font=font, fill=255)
    out = Image.new('RGBA', (W, H), (255, 255, 255, 0)); out.putalpha(img)
    save(out, name)
    with open(os.path.join(ROOT, name + '.metrics'), 'w') as f:
        f.write(f'{W} {H} {px} {pad}\n')
        for ch, gx, gy, cw, chh, adv in cells:
            f.write(f'{ord(ch)} {gx} {gy} {cw} {chh} {adv:.2f}\n')

RATE = 44100
def tone(freq, dur, amp=0.5, decay=6.0, harmonics=((1, 1), (2, .3), (3, .12)), slide=0.0):
    t = np.arange(int(RATE * dur)) / RATE
    f = freq * (1 + slide * np.exp(-t * 30))
    ph = 2 * np.pi * np.cumsum(f) / RATE
    s = sum(a * np.sin(ph * h) for h, a in harmonics)
    env = np.minimum(1, t / 0.005) * np.exp(-t * decay)
    s = s * env * amp
    n = min(len(s), int(RATE * 0.02)); s[-n:] *= np.linspace(1, 0, n)
    return s

def mix(events, total):
    out = np.zeros(int(RATE * total))
    for start, s in events:
        i = int(RATE * start); j = min(len(out), i + len(s)); out[i:j] += s[:j - i]
    return out / max(1e-9, np.abs(out).max()) * 0.85

def noise(dur, decay, amp):
    rng = np.random.default_rng(3); t = np.arange(int(RATE * dur)) / RATE
    n = np.diff(rng.standard_normal(len(t) + 1))
    return n * np.exp(-t * decay) * amp * np.minimum(1, t / .003)

def write_ogg(name, data):
    with tempfile.TemporaryDirectory() as td:
        wav = os.path.join(td, 'a.wav')
        with wave.open(wav, 'wb') as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE)
            w.writeframes((data * 32767).astype('<i2').tobytes())
        subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', wav, '-c:a', 'libvorbis', '-q:a', '4',
                        os.path.join(SND, name + '.ogg')], check=True)

def sounds():
    write_ogg('small', mix([(0, tone(660, .12, .6, 25, slide=-.5)), (.08, tone(1318.5, .5, .4, 8))], .65))
    write_ogg('medium', mix([(i * .1, tone(f, .8, .45, 5)) for i, f in enumerate([784, 988, 1175, 1568])], 1.3))
    ev = [(0, tone(70, .9, 1.0, 4, ((1, 1), (2, .4)), slide=2.0)), (0, noise(.9, 5, .25))]
    for i, f in enumerate([523.25, 659.25, 783.99, 1046.5, 1318.5]):
        ev.append((.15 + i * .11, tone(f, .5, .35, 6)))
    for t, chord in [(.85, [523.25, 659.25, 783.99, 1046.5]), (1.45, [587.33, 739.99, 880, 1174.66]),
                     (2.05, [659.25, 830.61, 987.77, 1318.5])]:
        dur = 2.2 if t > 2 else .7
        ev += [(t, tone(f, dur, .28, 1.6 if t > 2 else 3, ((1, 1), (2, .5), (3, .3), (4, .15)))) for f in chord]
        ev.append((t, noise(.4, 10, .12)))
    rnd = random.Random(5)
    ev += [(2.1 + rnd.random() * 2.0, tone(rnd.choice([2093, 2637, 3136, 3951]), .25, .1, 14)) for _ in range(28)]
    write_ogg('mega', mix(ev, 4.6))

if __name__ == '__main__':
    os.makedirs(TEX, exist_ok=True); os.makedirs(SND, exist_ok=True)
    big = donut(512); save(big, 'donut'); save(donut(128), 'donut_small')
    big.resize((128, 128), Image.LANCZOS).save(os.path.join(ROOT, 'icon.png'))
    save(circle(), 'circle')
    save(radial(lambda r, a: (1 - r) ** 2), 'glow')
    save(radial(lambda r, a: np.clip(np.sin(a * 14) * 6, 0, 1) * np.clip((1 - r) * 1.6, 0, 1), 512), 'rays')
    save(sprinkle(), 'sprinkle'); save(drip(), 'drip')
    atlas('font_small', 36); atlas('font_large', 120)
    sounds()
