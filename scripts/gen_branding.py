# Генерирует иконки и название приложения из branding/logo.png.
# Запускается из корня репозитория перед сборкой (см. .github/workflows/android.yml).
import glob
import os
import re
import sys

from PIL import Image, ImageDraw

RES = "app_mojo/src/main/res"
APP_NAME = "# Генерирует иконки и название приложения из branding/logo.png.
# Запускается из корня репозитория перед сборкой (см. .github/workflows/android.yml).
import glob
import os
import re
import sys

from PIL import Image, ImageDraw

RES = "app_mojo/src/main/res"
APP_NAME = "Mogger Launcher"
SRC = "logo.png"

if not os.path.exists(SRC):
    print("Нет файла", SRC, "- пропускаю брендинг")
    sys.exit(0)

logo = Image.open(SRC).convert("RGBA")
logo = logo.crop(logo.getbbox())
side = max(logo.size)
sq = Image.new("RGBA", (side, side), (0, 0, 0, 0))
sq.paste(logo, ((side - logo.width) // 2, (side - logo.height) // 2))
logo = sq


def fit(size, frac):
    """Логотип по центру пустого квадрата size x size, занимает frac от стороны."""
    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    s = max(1, int(size * frac))
    img = logo.resize((s, s), Image.LANCZOS)
    out.paste(img, ((size - s) // 2, (size - s) // 2), img)
    return out


def save(img, path, **kw):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path, **kw)


DENS = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}
for name, k in DENS.items():
    icon = int(48 * k)
    fg = int(108 * k)
    # для Android 8+ (adaptive): логотип в безопасной зоне, фон чёрный (ic_launcher_background)
    save(fit(fg, 0.62), f"{RES}/mipmap-{name}/ic_launcher_foreground.webp", lossless=True)
    # для старых Android: квадрат и круг на чёрном фоне
    sq_icon = Image.new("RGBA", (icon, icon), (0, 0, 0, 255))
    sq_icon.alpha_composite(fit(icon, 0.86))
    save(sq_icon, f"{RES}/mipmap-{name}/ic_launcher.webp", lossless=True)
    mask = Image.new("L", (icon * 4, icon * 4), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, icon * 4 - 1, icon * 4 - 1), fill=255)
    mask = mask.resize((icon, icon), Image.LANCZOS)
    rd = Image.new("RGBA", (icon, icon), (0, 0, 0, 0))
    rd.paste(sq_icon, (0, 0), mask)
    save(rd, f"{RES}/mipmap-{name}/ic_launcher_round.webp", lossless=True)

# значок уведомлений: белый силуэт зелёных частей логотипа
NOTIF = {"mdpi": 24, "hdpi": 36, "xhdpi": 48, "xxhdpi": 72, "xxxhdpi": 96}
big = logo.resize((384, 384), Image.LANCZOS)
sil = Image.new("RGBA", big.size, (255, 255, 255, 0))
px, sp = big.load(), sil.load()
for y in range(big.height):
    for x in range(big.width):
        r, g, b, a = px[x, y]
        if a > 128 and g > 120 and g > r + 40:
            sp[x, y] = (255, 255, 255, 255)
for name, s in NOTIF.items():
    save(sil.resize((s, s), Image.LANCZOS), f"{RES}/drawable-{name}/notif_icon.png")

# значок сборки по умолчанию и большой логотип для экрана загрузки
save(fit(256, 0.94), f"{RES}/drawable/ic_mojo_full.webp", lossless=True)
save(fit(512, 1.0), f"{RES}/drawable-nodpi/logo_mogger.png")

# название приложения во всех языках
changed = 0
for f in glob.glob(f"{RES}/values*/strings.xml"):
    t = open(f, encoding="utf-8").read()
    n = re.sub(r"MJ ?[Ll]auncher", APP_NAME, t)
    n = re.sub(r"\bMJ\b", "Mogger", n)
    if n != t:
        open(f, "w", encoding="utf-8").write(n)
        changed += 1
print("Брендинг готов, обновлено файлов строк:", changed)
Launcher"
SRC = "logo.png"

if not os.path.exists(SRC):
    print("Нет файла", SRC, "- пропускаю брендинг")
    sys.exit(0)

logo = Image.open(SRC).convert("RGBA")
logo = logo.crop(logo.getbbox())
side = max(logo.size)
sq = Image.new("RGBA", (side, side), (0, 0, 0, 0))
sq.paste(logo, ((side - logo.width) // 2, (side - logo.height) // 2))
logo = sq


def fit(size, frac):
    """Логотип по центру пустого квадрата size x size, занимает frac от стороны."""
    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    s = max(1, int(size * frac))
    img = logo.resize((s, s), Image.LANCZOS)
    out.paste(img, ((size - s) // 2, (size - s) // 2), img)
    return out


def save(img, path, **kw):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path, **kw)


DENS = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}
for name, k in DENS.items():
    icon = int(48 * k)
    fg = int(108 * k)
    # для Android 8+ (adaptive): логотип в безопасной зоне, фон чёрный (ic_launcher_background)
    save(fit(fg, 0.62), f"{RES}/mipmap-{name}/ic_launcher_foreground.webp", lossless=True)
    # для старых Android: квадрат и круг на чёрном фоне
    sq_icon = Image.new("RGBA", (icon, icon), (0, 0, 0, 255))
    sq_icon.alpha_composite(fit(icon, 0.86))
    save(sq_icon, f"{RES}/mipmap-{name}/ic_launcher.webp", lossless=True)
    mask = Image.new("L", (icon * 4, icon * 4), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, icon * 4 - 1, icon * 4 - 1), fill=255)
    mask = mask.resize((icon, icon), Image.LANCZOS)
    rd = Image.new("RGBA", (icon, icon), (0, 0, 0, 0))
    rd.paste(sq_icon, (0, 0), mask)
    save(rd, f"{RES}/mipmap-{name}/ic_launcher_round.webp", lossless=True)

# значок уведомлений: белый силуэт зелёных частей логотипа
NOTIF = {"mdpi": 24, "hdpi": 36, "xhdpi": 48, "xxhdpi": 72, "xxxhdpi": 96}
big = logo.resize((384, 384), Image.LANCZOS)
sil = Image.new("RGBA", big.size, (255, 255, 255, 0))
px, sp = big.load(), sil.load()
for y in range(big.height):
    for x in range(big.width):
        r, g, b, a = px[x, y]
        if a > 128 and g > 120 and g > r + 40:
            sp[x, y] = (255, 255, 255, 255)
for name, s in NOTIF.items():
    save(sil.resize((s, s), Image.LANCZOS), f"{RES}/drawable-{name}/notif_icon.png")

# значок сборки по умолчанию и большой логотип для экрана загрузки
save(fit(256, 0.94), f"{RES}/drawable/ic_mojo_full.webp", lossless=True)
save(fit(512, 1.0), f"{RES}/drawable-nodpi/logo_mogger.png")

# название приложения во всех языках
changed = 0
for f in glob.glob(f"{RES}/values*/strings.xml"):
    t = open(f, encoding="utf-8").read()
    n = re.sub(r"MJ ?[Ll]auncher", APP_NAME, t)
    n = re.sub(r"\bMJ\b", "Mogger", n)
    if n != t:
        open(f, "w", encoding="utf-8").write(n)
        changed += 1
print("Брендинг готов, обновлено файлов строк:", changed)
