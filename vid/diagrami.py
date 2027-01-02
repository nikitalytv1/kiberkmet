"""Ponoven izris iz ucenje.csv brez nalaganja modela ali slik."""
import argparse
import csv
import math
from pathlib import Path

from matplotlib.figure import Figure
from matplotlib.ticker import FuncFormatter, MaxNLocator, PercentFormatter


def narisi(mapa):
    with open(mapa / "ucenje.csv", encoding="utf-8", newline="") as f:
        vrstice = [{k: float(v) for k, v in vrstica.items()} for vrstica in csv.DictReader(f)]
    najboljsa = max(vrstice, key=lambda x: x["ocena"])
    epohe = [int(v["epoha"]) for v in vrstice]
    izbrana = int(najboljsa["epoha"])
    fig = Figure(figsize=(12, 7.6), facecolor="#f6f7f2")
    osi = fig.subplots(2, 2).ravel()
    fig.subplots_adjust(left=.085, right=.965, bottom=.105, top=.80, hspace=.51, wspace=.23)
    temna = "#173b32"
    fig.text(.055, .927, "KiberKmet    /    Doučevanje MobileNetV3", weight="bold", size=19, color=temna)
    fig.text(.055, .878, f"Izbrana epoha {izbrana} od {len(epohe)}    ·    "
             f"Validacija    /    Povprečni makro F1 obeh nalog {najboljsa['ocena']:.3f}".replace(".", ","),
             size=11, color=temna)
    grafi = [("izguba", "Skupna izguba"), ("tocnost_rastlina", "Točnost prepoznave rastline"),
             ("tocnost_kakovost", "Točnost ocene kakovosti"), ("f1_kakovost", "Makro F1 za kakovost")]
    for ax, (kljuc, naslov) in zip(osi, grafi):
        ax.set_title(naslov, loc="left", fontsize=12, weight="bold", color=temna, pad=10)
        vrednost = najboljsa["val_" + kljuc]
        oznaka = f"{vrednost:.2%}" if kljuc.startswith("tocnost") else f"{vrednost:.3f}"
        ax.set_title(oznaka.replace(".", ","), loc="right", fontsize=12, weight="bold",
                     color="#b45120", pad=10)
        ax.spines[:].set_visible(False)
        ax.tick_params(length=0, pad=6, colors=temna)
        ax.grid(axis="y", color="#dde6df")
        ax.set_axisbelow(True)
        ax.xaxis.set_major_locator(MaxNLocator(nbins=10, integer=True))
        ax.set_xlim(.7, epohe[-1] + .3)
        minimum = 1.0
        ax.set_xlabel("Epoha", color=temna)
        for oznaka, ime, barva, znak in [("ucna", "Učna", "#087865", "o"),
                                         ("val", "Validacijska", "#b45120", "s")]:
            y = [v[oznaka + "_" + kljuc] for v in vrstice]
            minimum = min(minimum, min(y))
            ax.plot(epohe, y, label=ime, color=barva, marker=znak, markersize=4, lw=2)
        ax.axvline(izbrana, color="#687473", linestyle="--", lw=1.2, label="Izbrana epoha")
        if kljuc.startswith("tocnost"):
            ax.yaxis.set_major_formatter(PercentFormatter(1, decimals=0))
        else:
            ax.yaxis.set_major_formatter(FuncFormatter(lambda y, _: f"{y:.2f}".replace(".", ",")))
        if kljuc != "izguba":
            # Pri skoraj popolni prepoznavi približamo os, da se krivulji vidno ločita.
            spodaj = max(0, math.floor((minimum - .01) * 20) / 20)
            ax.set_ylim(spodaj, 1 + .05 * (1 - spodaj))
            ax.set_yticks([spodaj + i * (1 - spodaj) / 5 for i in range(6)])
        else:
            ax.set_ylim(bottom=0)
    fig.legend(*osi[0].get_legend_handles_labels(), loc="upper right",
               bbox_to_anchor=(.975, .958), ncol=3, frameon=False, labelcolor=temna)
    fig.savefig(mapa / "diagrami.png", dpi=160)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mapa", type=Path, nargs="?", default=Path(__file__).parent / "rezultati")
    narisi(parser.parse_args().mapa)
