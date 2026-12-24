"""Oceni delež poškodovane površine bolnih listov iz PlantVillage in zapiše poskodbe.csv.

Uporaba (iz mape vid/podatki):
    pip install -r requirements.txt
    python prenesi_zbirke.py plantvillage plantvillage-maske
    python ocena_poskodb.py            # nato: python pripravi_mnozice.py

List vzamemo iz slike z odstranjenim ozadjem. Poškodovane so točke, ki niso zelene: rjave, sive,
rdečkaste in skoraj črne. Rumenenja ne štejemo. Ocena je samodejna in približna: pri koruzi
včasih šteje tudi svetlo srednjo žilo, senca na listu pa lahko velja za poškodbo.
"""
import csv
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np
from PIL import Image, ImageFilter

TU = Path(__file__).resolve().parent
SLIKE = TU / "slike"
MASKE = SLIKE / "plantvillage_maske"
IZHOD = TU / "poskodbe.csv"
MIN_LIST = 0.10  # če maska pokrije manj kot 10 % slike, lista ni zanesljivo našla


def id_fotografije(ime: str) -> str:
    """'<uuid>___RS_HL 1864_final_masked.jpg' in '<uuid>___RS_HL 1864.JPG' -> 'rs_hl 1864'"""
    return Path(ime.replace("_final_masked", "")).stem.split("___")[-1].strip().lower()


def poskodovane_tocke(slika: Image.Image, brez_ozadja: Image.Image):
    """Vrne (maska lista, maska poškodb)."""
    list_ = Image.fromarray(((np.asarray(brez_ozadja).max(axis=2) > 25) * 255).astype("uint8"))
    # zapolni drobne luknje in odreže rob, kjer ostane malo ozadja
    list_ = np.asarray(list_.filter(ImageFilter.MaxFilter(5)).filter(ImageFilter.MinFilter(7))) > 0

    tocke = np.asarray(slika.filter(ImageFilter.GaussianBlur(1))).astype(float)
    r, g, b = tocke[..., 0], tocke[..., 1], tocke[..., 2]
    rumeno = (b < 0.62 * g) & (g > 95) & (r < 1.18 * g)
    poskodbe = (((r > 0.985 * g) & ~rumeno) | (tocke.max(axis=2) < 38)) & list_
    # odstrani posamezne točke in tanke žile
    p = Image.fromarray((poskodbe * 255).astype("uint8"))
    return list_, np.asarray(p.filter(ImageFilter.MinFilter(3)).filter(ImageFilter.MaxFilter(3))) > 0


def oceni(par: tuple):
    """Vrne delež poškodb (0-1) ali None, če lista ni bilo mogoče najti."""
    pot, maska = par
    with Image.open(pot) as s, Image.open(maska) as m:
        slika, brez_ozadja = s.convert("RGB"), m.convert("RGB")
    if slika.size != brez_ozadja.size:
        return None
    list_, poskodbe = poskodovane_tocke(slika, brez_ozadja)
    return poskodbe.sum() / list_.sum() if list_.mean() >= MIN_LIST else None


def pari() -> list:
    rezultat = []
    for mapa in sorted(MASKE.iterdir()):
        maske = {id_fotografije(p.name): p for p in mapa.iterdir()}
        for pot in sorted((SLIKE / "plantvillage" / mapa.name).iterdir()):
            maska = maske.get(id_fotografije(pot.name))
            if maska:
                rezultat.append((pot, maska))
            else:
                print(f"OPOZORILO: ni maske za {pot.name}")
    return rezultat


def main() -> int:
    if not MASKE.is_dir():
        print("Manjka slike/plantvillage_maske. Zaženi: python prenesi_zbirke.py plantvillage-maske")
        return 1
    seznam = pari()
    with ProcessPoolExecutor() as izvajalec:
        delezi = list(izvajalec.map(oceni, seznam, chunksize=64))
    with open(IZHOD, "w", newline="", encoding="utf-8") as f:
        pisec = csv.writer(f, lineterminator="\n")
        pisec.writerow(["pot", "delez_poskodb"])
        for (pot, _), delez in zip(seznam, delezi):
            if delez is not None:
                pisec.writerow([pot.relative_to(SLIKE).as_posix(), f"{delez:.3f}"])
    print(f"Ocenjenih {sum(d is not None for d in delezi)} od {len(seznam)} slik -> {IZHOD.name}")
    return 0


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.exit(main())
