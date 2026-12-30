"""Razdeli prenesene slike na učno, validacijsko in testno množico ter zapiše mnozice.csv.

Uporaba (iz mape vid/podatki, po prenesi_zbirke.py):
    python pripravi_mnozice.py

Slik ne kopira ali premika; vsaka vrstica v mnozice.csv pove, kateri množici slika pripada.
Rezultat je ob enakih slikah vedno enak. Potreben je samo Python 3.8+.

Množice:
    ucna, validacijska, testna   PlantVillage + CD&S, 70/15/15
    test_plantdoc                ves PlantDoc: preizkus na slikah iz narave
    test_teren                   300 slik s terena iz drugih zbirk: zunanji preizkus, nikoli za učenje
    test_lastni                  lastne fotografije: končni preizkus, nikoli za učenje
"""
import csv
import hashlib
import json
import random
import re
import sys
import urllib.request
from collections import Counter, defaultdict
from pathlib import Path

TU = Path(__file__).resolve().parent
SLIKE = TU / "slike"
LASTNE = SLIKE / "lastne"
IZHOD = TU / "mnozice.csv"

DELEZI = {"ucna": 0.70, "validacijska": 0.15, "testna": 0.15}
SEME = 42
KONCNICE = {".jpg", ".jpeg", ".png"}
STOLPCI = ["pot", "mnozica", "zbirka", "rastlina", "bolezen", "kakovost", "resnost", "delez_poskodb", "skupina"]

RASTLINE = ["koruza", "krompir", "trta"]
KAKOVOSTI = ["zdrava", "blaga", "huda"]

# CD&S oceni resnost 1-5; preslikava v naše stopnje kakovosti
RESNOST = {"one": 1, "two": 2, "three": 3, "four": 4, "five": 5}
KAKOVOST_IZ_RESNOSTI = {1: "blaga", 2: "blaga", 3: "huda", 4: "huda", 5: "huda"}

# Bolni listi PlantVillage: samodejno ocenjen delež poškodb iz ocena_poskodb.py
POSKODBE = TU / "poskodbe.csv"
MEJA_HUDA = 0.10  # od tega deleža poškodovanega lista naprej je okužba huda

PLANTVILLAGE = {
    "Corn_(maize)___healthy": ("koruza", "zdrava"),
    "Corn_(maize)___Common_rust_": ("koruza", "rja"),
    "Corn_(maize)___Northern_Leaf_Blight": ("koruza", "listni_ozig"),
    "Corn_(maize)___Cercospora_leaf_spot Gray_leaf_spot": ("koruza", "siva_pegavost"),
    "Potato___healthy": ("krompir", "zdrava"),
    "Potato___Early_blight": ("krompir", "zgodnja_plesen"),
    "Potato___Late_blight": ("krompir", "krompirjeva_plesen"),
    "Grape___healthy": ("trta", "zdrava"),
    "Grape___Black_rot": ("trta", "crna_gniloba"),
    "Grape___Esca_(Black_Measles)": ("trta", "esca"),
    "Grape___Leaf_blight_(Isariopsis_Leaf_Spot)": ("trta", "listna_pegavost"),
}
PLANTDOC = {
    "Corn rust leaf": ("koruza", "rja"),
    "Corn leaf blight": ("koruza", "listni_ozig"),
    "Corn Gray leaf spot": ("koruza", "siva_pegavost"),
    "Potato leaf early blight": ("krompir", "zgodnja_plesen"),
    "Potato leaf late blight": ("krompir", "krompirjeva_plesen"),
    "grape leaf": ("trta", "zdrava"),
    "grape leaf black rot": ("trta", "crna_gniloba"),
}
TEREN = {  # mapa v slike/teren: (rastlina, bolezen)
    "koruza/healthy": ("koruza", "zdrava"),
    "koruza/mln": ("koruza", "virusna_nekroza"),
    "koruza/msv": ("koruza", "virusna_crtavost"),
    "krompir/healthy": ("krompir", "zdrava"),
    "krompir/bacteria": ("krompir", "bakterijska"),
    "krompir/fungi": ("krompir", "glivicna"),
    "krompir/nematode": ("krompir", "ogorcice"),
    "krompir/pest": ("krompir", "skodljivci"),
    "krompir/phytopthora": ("krompir", "krompirjeva_plesen"),
    "krompir/virus": ("krompir", "virusna"),
    "trta/healthy": ("trta", "zdrava"),
    "trta/esca": ("trta", "esca"),
}
CDS_BOLEZNI = {"gls": "siva_pegavost", "nlb": "listni_ozig", "nls": "severna_pegavost"}

# Podatek avtorjev PlantVillage o tem, katere fotografije prikazujejo isti list
LEAF_MAP_URL = "https://raw.githubusercontent.com/spMohanty/PlantVillage-Dataset/master/leaf-map.json"
LEAF_MAP = SLIKE / "plantvillage-leaf-map.json"


def slike_v(mapa: Path) -> list:
    return sorted(p for p in mapa.iterdir() if p.suffix.lower() in KONCNICE)


def vrstica(pot: Path, zbirka, rastlina, bolezen, kakovost="", resnost="", skupina="") -> dict:
    return {"pot": pot.relative_to(SLIKE).as_posix(), "mnozica": "", "zbirka": zbirka, "rastlina": rastlina,
            "bolezen": bolezen, "kakovost": kakovost, "resnost": resnost, "delez_poskodb": "", "skupina": skupina}


def skupina_po_stevilki(ime: str) -> str:
    """Zaporedne fotografije pogosto kažejo isti list, zato gre vsakih 10 številk skupaj."""
    m = re.match(r"(.*?)[ _](\d+)", ime)
    return f"{m.group(1)}#{int(m.group(2)) // 10}" if m else ime


def preberi_plantvillage() -> list:
    if not LEAF_MAP.exists():
        with urllib.request.urlopen(LEAF_MAP_URL, timeout=60) as odgovor:
            LEAF_MAP.write_bytes(odgovor.read())
    listi = {k.strip().lower(): v for k, v in json.loads(LEAF_MAP.read_text(encoding="utf-8")).items()}

    if not POSKODBE.exists():
        raise SystemExit("Manjka poskodbe.csv. Najprej zaženi: python ocena_poskodb.py")
    with open(POSKODBE, encoding="utf-8", newline="") as f:
        poskodbe = {v["pot"]: v["delez_poskodb"] for v in csv.DictReader(f)}

    vrstice = []
    for razred, (rastlina, bolezen) in PLANTVILLAGE.items():
        for pot in slike_v(SLIKE / "plantvillage" / razred):
            # "<uuid>___RS_HL 1864 copy 2.JPG" -> "rs_hl 1864"
            ime = re.sub(r"(\s*copy(\s*\d+)?)+$", "", pot.stem.split("___")[-1], flags=re.I).strip().lower()
            znan_list = [x for x in listi.get(ime, []) if x.startswith(razred + ":::")]
            skupina = znan_list[0] if znan_list else f"{razred}:{skupina_po_stevilki(ime)}"
            v = vrstica(pot, "plantvillage", rastlina, bolezen, skupina=skupina)
            v["delez_poskodb"] = poskodbe.get(v["pot"], "")
            if bolezen == "zdrava":
                v["kakovost"] = "zdrava"
            elif v["delez_poskodb"]:
                v["kakovost"] = "huda" if float(v["delez_poskodb"]) >= MEJA_HUDA else "blaga"
            vrstice.append(v)
    return vrstice


def preberi_cds() -> list:
    # Najprej resnost: pri dvojnikih z original obdržimo sliko, ki ima oceno resnosti.
    vrstice = []
    for mapa, resnost in RESNOST.items():
        for pot in slike_v(SLIKE / "cds" / "resnost" / mapa):
            vrstice.append(vrstica(pot, "cds", "koruza", CDS_BOLEZNI["nls"],
                                   kakovost=KAKOVOST_IZ_RESNOSTI[resnost], resnost=resnost,
                                   skupina="cds_resnost:" + skupina_po_stevilki(pot.stem.lower())))
    for del_ in ("train", "test"):
        for oznaka, bolezen in CDS_BOLEZNI.items():
            for pot in slike_v(SLIKE / "cds" / "original" / del_ / oznaka):
                vrstice.append(vrstica(pot, "cds", "koruza", bolezen,
                                       skupina="cds_original:" + skupina_po_stevilki(pot.stem.lower())))
    return vrstice


def preberi_plantdoc() -> list:
    vrstice = []
    for del_ in ("train", "test"):
        for razred, (rastlina, bolezen) in PLANTDOC.items():
            for pot in slike_v(SLIKE / "plantdoc" / del_ / razred):
                vrstice.append(vrstica(pot, "plantdoc", rastlina, bolezen,
                                       kakovost="zdrava" if bolezen == "zdrava" else "", skupina=pot.stem))
    return vrstice


def preberi_teren() -> list:
    return [vrstica(pot, "teren", rastlina, bolezen, kakovost="zdrava" if bolezen == "zdrava" else "",
                    skupina=f"{mapa}/{pot.stem}")
            for mapa, (rastlina, bolezen) in TEREN.items() for pot in slike_v(SLIKE / "teren" / mapa)]


def preberi_lastne() -> list:
    """slike/lastne/<rastlina>/<kakovost>/*.jpg; manjkajoče mape ustvari."""
    vrstice = []
    for rastlina in RASTLINE:
        for kakovost in KAKOVOSTI:
            mapa = LASTNE / rastlina / kakovost
            mapa.mkdir(parents=True, exist_ok=True)
            for pot in slike_v(mapa):
                vrstice.append(vrstica(pot, "lastne", rastlina, "zdrava" if kakovost == "zdrava" else "",
                                       kakovost=kakovost, skupina=pot.stem))
    uporabljene = {v["pot"] for v in vrstice}
    for pot in sorted(LASTNE.rglob("*")):
        if pot.is_file() and pot.relative_to(SLIKE).as_posix() not in uporabljene:
            print(f"OPOZORILO: preskočena {pot.relative_to(SLIKE)} (napačna mapa ali format, dovoljeno JPG/PNG)")
    return vrstice


def odstrani_dvojnike(vrstice: list) -> list:
    """Od enakih datotek obdrži prvo; če imajo različne oznake, odstrani vse, ker ne vemo, katera drži."""
    po_velikosti = defaultdict(list)  # enaki datoteki sta enako veliki, zato beremo le take
    for v in vrstice:
        po_velikosti[(SLIKE / v["pot"]).stat().st_size].append(v)
    enake = defaultdict(list)
    for kandidati in po_velikosti.values():
        if len(kandidati) > 1:
            for v in kandidati:
                enake[hashlib.sha1((SLIKE / v["pot"]).read_bytes()).hexdigest()].append(v)

    odstranjene, dvojniki, sporne = set(), 0, 0
    for skupina in enake.values():
        if len(skupina) < 2:
            continue
        oznake = {(v["rastlina"], v["bolezen"]) for v in skupina}
        ocene = {v["resnost"] for v in skupina if v["resnost"]}
        if len(oznake) > 1 or len(ocene) > 1:
            odstranjene.update(v["pot"] for v in skupina)
            sporne += len(skupina)
        else:
            odstranjene.update(v["pot"] for v in skupina[1:])
            dvojniki += len(skupina) - 1
    print(f"Odstranjenih dvojnikov: {dvojniki}, slik z nasprotujočimi si oznakami: {sporne}")
    return [v for v in vrstice if v["pot"] not in odstranjene]


def razred(v: dict) -> tuple:
    """Kar mora biti v vseh množicah v enakem razmerju."""
    return v["zbirka"], v["rastlina"], v["bolezen"], v["kakovost"], v["resnost"]


def razdeli(vrstice: list) -> None:
    """Cele skupine (isti list) razporedi tako, da je vsak razred čim bližje deležem 70/15/15."""
    skupine = defaultdict(list)
    for v in vrstice:
        skupine[v["skupina"]].append(v)
    vrstni_red = sorted(skupine)
    random.Random(SEME).shuffle(vrstni_red)
    vrstni_red.sort(key=lambda s: -len(skupine[s]))  # večje najprej, manjše zapolnijo razlike

    velikost = Counter(razred(v) for v in vrstice)
    stevilo = Counter()
    for s in vrstni_red:
        nove = Counter(razred(v) for v in skupine[s])

        def zapolnjenost(mnozica):
            # delež cilja po dodajanju skupine, v povprečju po slikah skupine
            return sum(n * (stevilo[mnozica, r] + n) / (velikost[r] * DELEZI[mnozica]) for r, n in nove.items())

        izbrana = min(DELEZI, key=zapolnjenost)
        for v in skupine[s]:
            v["mnozica"] = izbrana
        for r, n in nove.items():
            stevilo[izbrana, r] += n


def preveri(vrstice: list) -> None:
    mnozice_skupine = defaultdict(set)
    for v in vrstice:
        mnozice_skupine[v["zbirka"], v["skupina"]].add(v["mnozica"])
    if any(len(m) > 1 for m in mnozice_skupine.values()):
        raise RuntimeError("Ista skupina je v več množicah")
    if len({v["pot"] for v in vrstice}) != len(vrstice) or any(not v["mnozica"] for v in vrstice):
        raise RuntimeError("Podvojena ali nerazporejena slika")


def izpisi(vrstice: list) -> None:
    imena = list(DELEZI) + ["test_plantdoc", "test_teren", "test_lastni"]
    for naslov, kljuc in (("rastlina / bolezen", lambda v: f"{v['rastlina']} / {v['bolezen'] or '?'}"),
                          ("rastlina / kakovost", lambda v: f"{v['rastlina']} / {v['kakovost'] or '(brez oznake)'}"),
                          ("SKUPAJ", lambda v: "vse slike")):
        print(f"\n{naslov:32}" + "".join(f"{i:>14}" for i in imena))
        n = Counter((kljuc(v), v["mnozica"]) for v in vrstice)
        for k in sorted({k for k, _ in n}):
            print(f"{k:32}" + "".join(f"{n[k, i]:14d}" for i in imena))


def main() -> int:
    for zbirka in ("plantvillage", "plantdoc", "cds/resnost", "cds/original", "teren"):
        if not (SLIKE / zbirka).is_dir():
            print(f"Manjka slike/{zbirka}. Najprej zaženi: python prenesi_zbirke.py vse")
            return 1

    # Dvojnike iščemo po vseh zbirkah skupaj, da nobena testna slika ni tudi v učni množici.
    vrstice = odstrani_dvojnike(preberi_cds() + preberi_plantvillage() + preberi_plantdoc()
                               + preberi_teren() + preberi_lastne())
    razdeli([v for v in vrstice if v["zbirka"] in ("plantvillage", "cds")])
    for v in vrstice:
        if v["zbirka"] == "plantdoc":
            v["mnozica"] = "test_plantdoc"
        elif v["zbirka"] == "teren":
            v["mnozica"] = "test_teren"
        elif v["zbirka"] == "lastne":
            v["mnozica"] = "test_lastni"
    preveri(vrstice)

    with open(IZHOD, "w", newline="", encoding="utf-8") as f:
        pisec = csv.DictWriter(f, STOLPCI, lineterminator="\n")
        pisec.writeheader()
        pisec.writerows(sorted(vrstice, key=lambda v: v["pot"]))
    izpisi(vrstice)
    print(f"\nZapisano: {IZHOD.name}, {len(vrstice)} slik")
    return 0


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.exit(main())
