"""Doučitev MobileNetV3 na učni množici in izbira modela na validaciji."""
import argparse
import csv
import random
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import numpy as np
import torch
from torch.nn import functional as F

from model import ARHITEKTURA, KAKOVOSTI, RASTLINE, REZULTATI, KiberKmet
from predobdelava import (PODATKI, SLIKE, nalozi, pomanjsaj, pot_256,
                          pripravi_za_model, pripravi_za_ucenje)

BREZ_OCENE = -1
ZAMRZNJENIH = 7


def preberi_mnozico(ime, csv_pot=PODATKI / "mnozice.csv", zbirka=None):
    """Ohrani skupine in razdelitev iz projekta. Neznana kakovost ima indeks -1."""
    vzorci = []
    with open(csv_pot, encoding="utf-8-sig", newline="") as f:
        for v in csv.DictReader(f):
            if v["mnozica"] != ime or (zbirka and v["zbirka"] != zbirka):
                continue
            pot = pot_256(v["pot"])
            if not pot.is_file():
                pot = SLIKE / v["pot"]
            if not pot.is_file():
                raise FileNotFoundError(f"Manjka {pot}. Preveri prenos zbirk v podatki/slike.")
            kakovost = KAKOVOSTI.index(v["kakovost"]) if v["kakovost"] else BREZ_OCENE
            vzorci.append((pot, RASTLINE.index(v["rastlina"]), kakovost))
    if not vzorci:
        raise ValueError(f"Prazna množica {ime}.")
    return vzorci


def preberi_sliko(vzorec, seme):
    pot, r, k = vzorec
    if seme is None:
        x = pripravi_za_model(pot)
    else:
        x = pripravi_za_ucenje(pomanjsaj(nalozi(pot)), random.Random(seme))
    return x, (r, k)


def paketi(vzorci, velikost, niti, seme=None):
    # Vsaka slika dobi svoje seme. Vrstni red dokončanja niti ne vpliva na augmentacijo.
    vrsta = list(vzorci)
    rng = random.Random(seme)
    if seme is not None:
        rng.shuffle(vrsta)

    def pripravi(zacetek):
        skupina = vrsta[zacetek:zacetek + velikost]
        return [niti.submit(preberi_sliko, v, rng.getrandbits(64) if seme is not None else None)
                for v in skupina]

    # Med izračunom mreže pripravimo naslednji paket, brez nalaganja vseh slik v RAM.
    naslednji = pripravi(0)
    for i in range(0, len(vrsta), velikost):
        trenutni = naslednji
        naslednji = pripravi(i + velikost)
        slike, oznake = zip(*(f.result() for f in trenutni))
        yield torch.from_numpy(np.stack(slike)), torch.tensor(oznake)


def utezi_razredov(vzorci, stolpec, razredi):
    # Manj številni razredi imajo večjo težo. Štejemo samo znane učne oznake.
    st = np.bincount([v[stolpec] for v in vzorci if v[stolpec] >= 0], minlength=len(razredi))
    if (st == 0).any():
        raise ValueError(f"V učni množici manjka razred iz {razredi}.")
    return torch.tensor(np.sqrt(st.mean() / st), dtype=torch.float32)


def izguba(ocene, cilj, utezi):
    # Pri sliki brez kakovosti ostane prispevek vrste rastline. Če v celotnem
    # paketu ni ocen kakovosti, je izguba te glave 0 in gradient ostane definiran.
    vsota = F.cross_entropy(ocene.float(), cilj, weight=utezi, ignore_index=BREZ_OCENE,
                            reduction="sum")
    masa = (utezi[cilj.clamp_min(0)] * (cilj != BREZ_OCENE)).sum()
    return vsota, masa


def merila(cilji, napovedi, n):
    znani = cilji != BREZ_OCENE
    cm = np.bincount(n * cilji[znani] + napovedi[znani], minlength=n*n).reshape(n, n)
    if cm.sum() == 0:
        raise ValueError("Za to meritev ni nobene znane oznake.")
    tp = cm.diagonal()
    imenovalec = cm.sum(0) + cm.sum(1)
    f1 = np.divide(2 * tp, imenovalec, out=np.zeros(n), where=imenovalec > 0)
    return float(tp.sum() / cm.sum()), float(f1.mean())


def faza(model, podatki, utezi, naprava, optimizator=None, scaler=None, glavi=False):
    ucenje = optimizator is not None
    model.train(ucenje)
    if ucenje:
        # eval zamrzne tudi statistiko BatchNorm v blokih, ki jih ne učimo.
        for i, blok in enumerate(model.telo):
            zamrzni = glavi or i < ZAMRZNJENIH
            blok.requires_grad_(not zamrzni).train(not zamrzni)

    vsote = torch.zeros(2, 2, device=naprava)
    napovedi, cilji = [], []
    with torch.set_grad_enabled(ucenje):
        for x, y in podatki:
            cilji.append(y)
            x, y = x.to(naprava), y.to(naprava)
            if ucenje:
                optimizator.zero_grad(set_to_none=True)
            with torch.autocast(device_type=naprava, enabled=naprava == "cuda"):
                ocene = model(x)
            deli = [izguba(o, y[:, j], utezi[j]) for j, o in enumerate(ocene)]
            loss = sum(s / m.clamp_min(1e-8) for s, m in deli)
            if ucenje:
                scaler.scale(loss).backward()
                scaler.step(optimizator)
                scaler.update()
            vsote += torch.stack([torch.stack(par) for par in deli]).detach()
            napovedi.append(torch.stack([o.detach().argmax(1) for o in ocene], dim=1))

    pravi = torch.cat(cilji).numpy()
    pred = torch.cat(napovedi).cpu().numpy()
    tr, fr = merila(pravi[:, 0], pred[:, 0], len(RASTLINE))
    tk, fk = merila(pravi[:, 1], pred[:, 1], len(KAKOVOSTI))
    return {"izguba": float((vsote[:, 0] / vsote[:, 1]).sum()), "tocnost_rastlina": tr,
            "tocnost_kakovost": tk, "f1_rastlina": fr, "f1_kakovost": fk}


def shrani(model, mapa, epoha, nastavitve):
    # Shranimo samo uteži in osnovne podatke, potrebne za ponovno nalaganje.
    zapis = {"arhitektura": ARHITEKTURA, "rastline": RASTLINE, "kakovosti": KAKOVOSTI,
             "epoha": epoha, "nastavitve": nastavitve, "utezi": model.state_dict()}
    pot = mapa / "model.pt"
    torch.save(zapis, pot.with_suffix(".tmp"))
    pot.with_suffix(".tmp").replace(pot)


def uci(izhod, epohe=10, paket=64, niti=6, seme=42, zbirka=None):
    izhod.mkdir(exist_ok=True, parents=True)
    if any(izhod.iterdir()):
        raise FileExistsError("Mapa ni prazna. Za nov poskus izberi drugo mapo z --izhod.")
    naprava = "cuda" if torch.cuda.is_available() else "cpu"
    torch.manual_seed(seme)
    torch.set_num_threads(4)
    ucna = preberi_mnozico("ucna", zbirka=zbirka)
    val = preberi_mnozico("validacijska", zbirka=zbirka)
    utezi = [utezi_razredov(ucna, 1, RASTLINE).to(naprava),
             utezi_razredov(ucna, 2, KAKOVOSTI).to(naprava)]
    print(f"{naprava} | učna {len(ucna)} | validacijska {len(val)}", flush=True)
    model = KiberKmet(preducen=True).to(naprava)
    # Nižja stopnja učenja za že naučene filtre. V prvi epohi učimo samo novi glavi.
    opt = torch.optim.AdamW([
        {"params": model.telo.parameters(), "lr": 0.0002},
        {"params": [*model.rastlina.parameters(), *model.kakovost.parameters()], "lr": 0.002}
    ], weight_decay=0.0001)
    urnik = torch.optim.lr_scheduler.CosineAnnealingLR(opt, T_max=epohe)
    scaler = torch.amp.GradScaler("cuda", enabled=naprava == "cuda")
    nastavitve = dict(epohe=epohe, paket=paket, niti=niti, seme=seme, zbirka=zbirka,
                      naprava=naprava, torch=str(torch.__version__), ucna=len(ucna),
                      validacijska=len(val), znana_kakovost_ucna=sum(v[2] >= 0 for v in ucna),
                      znana_kakovost_val=sum(v[2] >= 0 for v in val))
    najboljsi = -1
    with ThreadPoolExecutor(niti) as izvajalec, open(izhod / "ucenje.csv", "w", newline="",
                                                   encoding="utf-8") as f:
        for ep in range(1, epohe + 1):
            t = time.perf_counter()
            u = faza(model, paketi(ucna, paket, izvajalec, seme + ep), utezi, naprava,
                     opt, scaler, glavi=ep == 1)
            v = faza(model, paketi(val, paket, izvajalec), utezi, naprava)
            ocena = (v["f1_rastlina"] + v["f1_kakovost"]) / 2
            if not np.isfinite([*u.values(), *v.values()]).all():
                raise ValueError("Neveljavna vrednost pri učenju. Preveri podatke in stopnjo učenja.")
            if ocena > najboljsi:
                shrani(model, izhod, ep, nastavitve)
                najboljsi = ocena
            vrstica = {"epoha": ep, **{"ucna_" + k: a for k, a in u.items()},
                       **{"val_" + k: a for k, a in v.items()}, "ocena": ocena}
            if ep == 1:
                pisec = csv.DictWriter(f, fieldnames=vrstica)
                pisec.writeheader()
            pisec.writerow(vrstica)
            f.flush()
            urnik.step()
            print(f"{ep}/{epohe} | {time.perf_counter()-t:.1f} s | validacija "
                  f"rastlina {v['tocnost_rastlina']:.2%}, kakovost {v['tocnost_kakovost']:.2%}, "
                  f"makro F1 kakovosti {v['f1_kakovost']:.3f}", flush=True)

    from diagrami import narisi
    narisi(izhod)
    print(f"Model, meritve in diagrami so v {izhod}.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--izhod", type=Path, help="Prazna mapa za nov model in diagrame.")
    parser.add_argument("--epohe", type=int, default=10)
    parser.add_argument("--paket", type=int, default=64)
    parser.add_argument("--niti", type=int, default=6)
    parser.add_argument("--seme", type=int, default=42)
    parser.add_argument("--zbirka", choices=["plantvillage"], help="Omeji poskus na PlantVillage.")
    args = parser.parse_args()
    if min(args.epohe, args.paket, args.niti) < 1:
        parser.error("Epohe, velikost paketa in število niti morajo biti pozitivni.")
    if args.izhod is None:
        args.izhod = REZULTATI
        if REZULTATI.exists() and any(REZULTATI.iterdir()):
            args.izhod = REZULTATI.parent / "poskusi" / time.strftime("%Y%m%d-%H%M%S")
    if (PODATKI / ".torch" / "hub").is_dir():
        torch.hub.set_dir(str(PODATKI / ".torch" / "hub"))
    uci(**vars(args))
