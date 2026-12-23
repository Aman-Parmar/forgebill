#!/usr/bin/env python3
"""Regenerate Play assets in Archivo. Inputs: Roborazzi screenshots in docs/screenshots/.
Outputs: docs/play/icon-512.png, feature-graphic-1024x500.png,
docs/play/screenshots/phone/* (9:16 story order), headline-variant/*.
Fonts: bundled subsets in app/src/main/res/font (Archivo OFL)."""
import pathlib
from PIL import Image, ImageDraw, ImageFont

ROOT = pathlib.Path(__file__).resolve().parent.parent
FONT = ROOT / "app/src/main/res/font"
STEEL = (23, 26, 29); PAPER = (244, 241, 232); SAFETY = (255, 196, 0)
exp = lambda s: ImageFont.truetype(str(FONT / "archivo_expanded_extrabold.ttf"), s)
bold = lambda s: ImageFont.truetype(str(FONT / "archivo_bold.ttf"), s)

def icon():
    im = Image.new("RGBA", (512, 512), STEEL + (255,))
    d = ImageDraw.Draw(im)
    d.polygon([(96, 150), (150, 104), (392, 104), (430, 132), (430, 196),
               (392, 224), (150, 224)], fill=SAFETY)          # hammer head
    d.polygon([(238, 224), (306, 224), (356, 448), (288, 462)], fill=PAPER)  # handle
    im.save(ROOT / "docs/play/icon-512.png")

def hazard(d, y, h, w):
    x = -h
    i = 0
    while x < w:
        d.polygon([(x, y + h), (x + h * .55, y), (x + h * 1.1, y), (x + h * .55, y + h)],
                  fill=SAFETY if i % 2 == 0 else STEEL)
        x += h * .55; i += 1

def feature():
    im = Image.new("RGB", (1024, 500), STEEL)
    d = ImageDraw.Draw(im)
    for i, (word, color) in enumerate([("Invoices.", PAPER), ("Timer.", PAPER), ("Paid.", SAFETY)]):
        d.text((64, 78 + i * 104), word, font=exp(84), fill=color)
    # Board UI crop from the fresh home screenshot (buttons + timer strip area).
    shot = Image.open(ROOT / "docs/screenshots/phone01Home.png").convert("RGB")
    w, h = shot.size
    crop = shot.crop((0, int(h * .345), w, int(h * .62))).resize((420, int(420 * h * .275 / w)))
    im.paste(crop, (1024 - 420 - 48, (500 - crop.height) // 2 - 16))
    hazard(d, 500 - 26, 26, 1024)
    im.save(ROOT / "docs/play/feature-graphic-1024x500.png")

STORY = [  # Play order -> Roborazzi source
    ("01-board-outstanding.png", "phone01Home.png"),
    ("02-phone-timer.png", "phone05Timer.png"),
    ("03-invoice-detail.png", "phone03InvoiceDetail.png"),
    ("04-invoice-editor.png", "phone04InvoiceEditor.png"),
    ("05-clients-owed.png", "phone06Clients.png"),
    ("06-reports-aging.png", "phone07Reports.png"),
    ("07-watch-timer.png", "phone21WatchOnPhone.png"),
    ("08-estimate-convert.png", "phone20EstimateConvert.png"),
]
HEADLINES = {
    "01-board-outstanding.png": "Know who owes you.",
    "02-phone-timer.png": "On the clock. On the invoice.",
    "03-invoice-detail.png": "Sent. Part paid. Tracked.",
}

def screenshots():
    phone = ROOT / "docs/play/screenshots/phone"
    variant = ROOT / "docs/play/screenshots/headline-variant"
    phone.mkdir(parents=True, exist_ok=True); variant.mkdir(parents=True, exist_ok=True)
    for out, src in STORY:
        im = Image.open(ROOT / "docs/screenshots" / src).convert("RGB")
        assert im.size == (1080, 1920), (src, im.size)
        im.save(phone / out)
        if out in HEADLINES:
            band = int(1920 * .14)
            v = Image.new("RGB", (1080, 1920), STEEL)
            v.paste(im.resize((1080, 1920 - band)), (0, band))
            d = ImageDraw.Draw(v)
            d.rectangle([64, band - 14, 140, band - 6], fill=SAFETY)
            d.text((64, 56), HEADLINES[out], font=exp(58), fill=PAPER)
            v.save(variant / out)
    wear = ROOT / "docs/play/screenshots/wear"
    wear.mkdir(parents=True, exist_ok=True)
    for out, src in [("01-watch-timer-running.png", "watch01TimerRunning.png"),
                     ("02-watch-start.png", "watch02Start.png")]:
        Image.open(ROOT / "docs/screenshots" / src).convert("RGB").save(wear / out)

if __name__ == "__main__":
    icon(); feature(); screenshots(); print("assets done")
