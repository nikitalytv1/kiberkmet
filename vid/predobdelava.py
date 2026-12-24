"""Predobdelava slik za učenje in za spletno storitev.

Obe uporabljata iste funkcije, da model v aplikaciji dobi enako pripravljene slike kot pri učenju:
    pripravi_za_model(vir)          validacija, test in spletna storitev: vedno enak rezultat
    pripravi_za_ucenje(slika, rnd)  učna množica: vsakič nekoliko drugačna slika

Zagon kot program pomanjša vse slike iz mnozice.csv v podatki/slike_256/, da je učenje hitrejše:
    pip install -r podatki/requirements.txt
    python predobdelava.py
"""
import csv
import io
import os
import random
import shutil
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np
from PIL import Image, ImageEnhance, ImageFilter, ImageOps

PODATKI = Path(__file__).resolve().parent / "podatki"
SLIKE = PODATKI / "slike"
SLIKE_256 = PODATKI / "slike_256"

KRAJSA_STRANICA = 256
VELIKOST = 224  # vhod MobileNetV3 in EfficientNet-B0

# Povprečje in odklon ImageNet; s tem sta bili mreži predučeni
POVPRECJE = np.array([0.485, 0.456, 0.406], dtype=np.float32)
ODKLON = np.array([0.229, 0.224, 0.225], dtype=np.float32)


def nalozi(vir) -> Image.Image:
    """Odpre sliko (pot, bajti ali odprta datoteka), jo obrne pokonci in pretvori v RGB."""
    if isinstance(vir, (bytes, bytearray)):
        vir = io.BytesIO(vir)
    with Image.open(vir) as slika:
        if slika.mode == "RGB":
            # velik JPEG že pri branju pomanjša (na najmanj toliko), kar je precej hitreje
            slika.draft("RGB", (2 * KRAJSA_STRANICA, 2 * KRAJSA_STRANICA))
        slika = ImageOps.exif_transpose(slika)  # telefoni zasuk zapišejo le v EXIF
        if slika.mode in ("RGBA", "LA", "PA") or "transparency" in slika.info:
            slika = slika.convert("RGBA")
            podlaga = Image.new("RGBA", slika.size, "white")
            slika = Image.alpha_composite(podlaga, slika)
        return slika.convert("RGB")


def pomanjsaj(slika: Image.Image) -> Image.Image:
    """Krajša stranica postane 256 točk, razmerje stranic se ohrani."""
    sirina, visina = slika.size
    faktor = KRAJSA_STRANICA / min(sirina, visina)
    if faktor == 1:
        return slika
    nova = (max(KRAJSA_STRANICA, round(sirina * faktor)), max(KRAJSA_STRANICA, round(visina * faktor)))
    return slika.resize(nova, Image.Resampling.BICUBIC)


def sredinski_izrez(slika: Image.Image) -> Image.Image:
    sirina, visina = slika.size
    x, y = (sirina - VELIKOST) // 2, (visina - VELIKOST) // 2
    return slika.crop((x, y, x + VELIKOST, y + VELIKOST))


def nakljucno_spremeni(slika: Image.Image, rnd: random.Random) -> Image.Image:
    """Naključen izrez, zasuk in osvetlitev, da se model ne nauči slik na pamet.

    Odtenka barv ne spreminjamo in ne režemo premočno: barva in delež poškodb določata bolezen
    in kakovost, zato bi se oznaka sicer lahko nehala ujemati s sliko.
    """
    sirina, visina = slika.size
    stranica = round(min(sirina, visina) * rnd.uniform(0.8, 1.0))
    x, y = rnd.randint(0, sirina - stranica), rnd.randint(0, visina - stranica)
    slika = slika.resize((VELIKOST, VELIKOST), Image.Resampling.BICUBIC, box=(x, y, x + stranica, y + stranica))

    if rnd.random() < 0.5:
        slika = slika.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
    zasuk = rnd.choice([None, Image.Transpose.ROTATE_90, Image.Transpose.ROTATE_180, Image.Transpose.ROTATE_270])
    if zasuk is not None:
        slika = slika.transpose(zasuk)

    slika = ImageEnhance.Brightness(slika).enhance(rnd.uniform(0.7, 1.3))
    slika = ImageEnhance.Contrast(slika).enhance(rnd.uniform(0.8, 1.2))
    slika = ImageEnhance.Color(slika).enhance(rnd.uniform(0.85, 1.15))
    if rnd.random() < 0.2:  # neostra fotografija
        slika = slika.filter(ImageFilter.GaussianBlur(rnd.uniform(0.3, 1.2)))
    return slika


def v_polje(slika: Image.Image) -> np.ndarray:
    """RGB slika -> normalizirano polje float32 oblike (3, 224, 224), kot ga pričakuje PyTorch."""
    polje = np.asarray(slika, dtype=np.float32) / 255
    return ((polje - POVPRECJE) / ODKLON).transpose(2, 0, 1)


def pripravi_za_model(vir) -> np.ndarray:
    return v_polje(sredinski_izrez(pomanjsaj(nalozi(vir))))


def pripravi_za_ucenje(slika: Image.Image, rnd: random.Random) -> np.ndarray:
    """slika naj bo že pomanjšana (pomanjsaj ali datoteka iz slike_256)."""
    return v_polje(nakljucno_spremeni(slika, rnd))


def pot_256(pot: str) -> Path:
    """Pot pomanjšane slike za vrednost stolpca 'pot' iz mnozice.csv."""
    return SLIKE_256 / (pot if pot.lower().endswith((".jpg", ".jpeg")) else pot + ".jpg")


def _predelaj(pot: str):
    """Vrne None ob uspehu, sicer opis napake."""
    vir, cilj = SLIKE / pot, pot_256(pot)
    zacasno = cilj.with_name(cilj.name + ".tmp")
    try:
        if cilj.exists() and cilj.stat().st_mtime >= vir.stat().st_mtime:
            return None
        cilj.parent.mkdir(parents=True, exist_ok=True)
        with Image.open(vir) as s:
            ustreza = (s.format == "JPEG" and s.mode == "RGB" and min(s.size) == KRAJSA_STRANICA
                       and s.getexif().get(0x0112, 1) == 1)
        if ustreza:
            shutil.copyfile(vir, zacasno)  # brez ponovnega stiskanja
        else:
            pomanjsaj(nalozi(vir)).save(zacasno, "JPEG", quality=95)
        os.replace(zacasno, cilj)  # ob prekinitvi ne ostane napol zapisana slika
        return None
    except (OSError, ValueError) as napaka:
        return f"{pot}: {napaka}"


def main() -> int:
    with open(PODATKI / "mnozice.csv", encoding="utf-8", newline="") as f:
        poti = [v["pot"] for v in csv.DictReader(f)]
    if not SLIKE.is_dir():
        print("Manjka podatki/slike. Najprej zaženi: python podatki/prenesi_zbirke.py vse")
        return 1

    napake = []
    with ProcessPoolExecutor() as izvajalec:
        for i, napaka in enumerate(izvajalec.map(_predelaj, poti, chunksize=32), 1):
            if napaka:
                napake.append(napaka)
            if i % 2000 == 0 or i == len(poti):
                print(f"  {i}/{len(poti)} slik", flush=True)
    for napaka in napake[:20]:
        print("NAPAKA", napaka)
    print(f"Pripravljenih {len(poti) - len(napake)} slik v {SLIKE_256.relative_to(PODATKI.parent)}, napak: {len(napake)}")
    return 1 if napake else 0


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.exit(main())
