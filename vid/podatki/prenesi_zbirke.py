"""Prenos javnih zbirk slik za prepoznavo rastlin in oceno kakovosti (koruza, krompir, vinska trta).

Uporaba (iz mape vid/podatki):
    python prenesi_zbirke.py                       # PlantVillage + PlantDoc (~410 MB)
    python prenesi_zbirke.py plantvillage-maske    # bolni listi brez ozadja, za ocena_kakovosti.py (~93 MB)
    python prenesi_zbirke.py cds-resnost           # samo CD&S z oceno resnosti (~2,4 GB)
    python prenesi_zbirke.py vse                   # vse zbirke (~6,5 GB)

Slike se shranijo v mapo slike/, ki je v .gitignore. Že prenesena zbirka se preskoči.
Potrebna sta samo Python 3.8+ in git.
"""
import hashlib
import re
import shutil
import stat
import subprocess
import sys
import tempfile
import urllib.parse
import urllib.request
import zipfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

CILJ = Path(__file__).resolve().parent / "slike"

PLANTVILLAGE_REPO = "https://github.com/spMohanty/PlantVillage-Dataset.git"
PLANTVILLAGE_RAZREDI = [
    "Corn_(maize)___Cercospora_leaf_spot Gray_leaf_spot",
    "Corn_(maize)___Common_rust_",
    "Corn_(maize)___Northern_Leaf_Blight",
    "Corn_(maize)___healthy",
    "Grape___Black_rot",
    "Grape___Esca_(Black_Measles)",
    "Grape___Leaf_blight_(Isariopsis_Leaf_Spot)",
    "Grape___healthy",
    "Potato___Early_blight",
    "Potato___Late_blight",
    "Potato___healthy",
]

PLANTDOC_REPO = "https://github.com/pratikkayal/PlantDoc-Dataset.git"
PLANTDOC_RAW = "https://raw.githubusercontent.com/pratikkayal/PlantDoc-Dataset/master/"
PLANTDOC_RAZREDI = [
    "Corn Gray leaf spot",
    "Corn leaf blight",
    "Corn rust leaf",
    "Potato leaf early blight",
    "Potato leaf late blight",
    "grape leaf black rot",
    "grape leaf",
]

# CD&S na OSF (osf.io/s6ru5); mapa se prenese kot zip
CDS_ZIP = "https://files.osf.io/v1/resources/s6ru5/providers/osfstorage/{id}/?zip="
CDS_MAPE = {
    "cds-resnost": ("61070c337c835401168241c8", "resnost"),   # Dataset_Severity, ~2,4 GB
    "cds-original": ("60be295acb2a5e0501690f31", "original"),  # Dataset_Original, ~3,5 GB
}


def _odstrani(mapa: Path) -> None:
    """Izbriše mapo; na Windows so datoteke v .git samo za branje."""
    def popravi(func, pot, _):
        Path(pot).chmod(stat.S_IWRITE)
        func(pot)
    shutil.rmtree(mapa, onerror=popravi)


def _git_del(repo: str, mape: list, cilj: Path) -> None:
    """Iz GitHub repozitorija prenese samo podane mape (brez zgodovine in ostalih slik)."""
    with tempfile.TemporaryDirectory() as tmp:
        klon = Path(tmp) / "repo"
        subprocess.run(["git", "clone", "--depth", "1", "--filter=blob:none", "--sparse", repo, str(klon)],
                       check=True)
        subprocess.run(["git", "-C", str(klon), "sparse-checkout", "set", *mape], check=True)
        for mapa in mape:
            vir = klon / mapa
            if not vir.is_dir():
                raise RuntimeError(f"V repozitoriju ni mape {mapa}")
            shutil.move(str(vir), str(cilj / mapa))
        _odstrani(klon)


def prenesi_plantvillage(vrsta: str = "color", ime: str = "plantvillage", razredi: list = PLANTVILLAGE_RAZREDI) -> None:
    cilj = CILJ / ime
    if cilj.exists():
        print(f"{ime} že obstaja, preskočeno.")
        return
    print(f"Prenašam {ime} ({len(razredi)} razredov) ...")
    zacasno = cilj.with_name(ime + ".tmp")
    if zacasno.exists():
        _odstrani(zacasno)
    zacasno.mkdir(parents=True)
    _git_del(PLANTVILLAGE_REPO, [f"raw/{vrsta}/{r}" for r in razredi], zacasno)
    # raw/<vrsta>/<razred> -> <ime>/<razred>
    (zacasno / "raw" / vrsta).rename(cilj)
    _odstrani(zacasno)


def prenesi_plantvillage_maske() -> None:
    """Iste slike z odstranjenim ozadjem; samo bolni listi, za oceno kakovosti (~93 MB)."""
    prenesi_plantvillage("segmented", "plantvillage_maske",
                         [r for r in PLANTVILLAGE_RAZREDI if not r.endswith("healthy")])


def prenesi_plantdoc() -> None:
    cilj = CILJ / "plantdoc"
    if cilj.exists():
        print("PlantDoc že obstaja, preskočeno.")
        return
    print("Prenašam PlantDoc (7 razredov, ~730 slik, ~260 MB) ...")
    zacasno = cilj.with_name("plantdoc.tmp")
    if zacasno.exists():
        _odstrani(zacasno)
    zacasno.mkdir(parents=True)

    # Nekatera imena vsebujejo znake, ki jih Windows ne dovoli (npr. "slika.jpeg?itok=x.jpg"), zato
    # git checkout tam ne deluje. Seznam datotek preberemo iz klona brez vsebine, slike pa
    # prenesemo posamično s popravljenim imenom.
    mape = [f"{d}/{r}" for d in ("train", "test") for r in PLANTDOC_RAZREDI]
    with tempfile.TemporaryDirectory() as tmp:
        klon = Path(tmp) / "repo"
        subprocess.run(["git", "clone", "--depth", "1", "--filter=blob:none", "--no-checkout",
                        PLANTDOC_REPO, str(klon)], check=True)
        izpis = subprocess.run(["git", "-C", str(klon), "-c", "core.quotePath=false", "ls-tree", "-r",
                                "--name-only", "-z", "HEAD", "--", *mape],
                               check=True, capture_output=True).stdout.decode("utf-8")
        _odstrani(klon)
    poti = [p for p in izpis.split("\0") if p]

    # Imena določimo vnaprej: Windows ne loči velikih in malih črk, zato bi se dve sliki
    # z imenoma, ki se razlikujeta samo v tem, prepisali. Takšna dobi kratek hash.
    imena = {}
    zasedena = set()
    for pot in poti:
        mapa, ime = pot.rsplit("/", 1)
        ime = re.sub(r'[<>:"\\|?*%]', "_", ime)
        if len(ime) > 80 or f"{mapa}/{ime}".lower() in zasedena:  # Windows: pot največ 260 znakov
            osnova, pika, konc = ime.rpartition(".")
            ime = f"{osnova[:60]}_{hashlib.sha1(pot.encode()).hexdigest()[:8]}{pika}{konc}"
        zasedena.add(f"{mapa}/{ime}".lower())
        imena[pot] = zacasno / mapa / ime

    def prenesi(pot: str) -> None:
        izhod = imena[pot]
        izhod.parent.mkdir(parents=True, exist_ok=True)
        url = PLANTDOC_RAW + urllib.parse.quote(pot)
        zahteva = urllib.request.Request(url, headers={"User-Agent": "kiberkmet-vid"})
        with urllib.request.urlopen(zahteva, timeout=60) as odgovor:
            izhod.write_bytes(odgovor.read())

    with ThreadPoolExecutor(max_workers=8) as izvajalec:
        for i, _ in enumerate(izvajalec.map(prenesi, poti), 1):
            if i % 100 == 0 or i == len(poti):
                print(f"  {i}/{len(poti)} slik", flush=True)
    zacasno.rename(cilj)


def prenesi_cds(kljuc: str) -> None:
    mapa_id, ime = CDS_MAPE[kljuc]
    cilj = CILJ / "cds" / ime
    if cilj.exists():
        print(f"CD&S {ime} že obstaja, preskočeno.")
        return
    cilj.parent.mkdir(parents=True, exist_ok=True)
    zip_pot = cilj.with_suffix(".zip")
    print(f"Prenašam CD&S {ime} z OSF (več GB, lahko traja dolgo) ...")
    zahteva = urllib.request.Request(CDS_ZIP.format(id=mapa_id), headers={"User-Agent": "kiberkmet-vid"})
    with urllib.request.urlopen(zahteva, timeout=60) as odgovor, open(zip_pot, "wb") as izhod:
        preneseno = 0
        while True:
            kos = odgovor.read(1 << 20)
            if not kos:
                break
            izhod.write(kos)
            preneseno += len(kos)
            print(f"\r  {preneseno / (1 << 20):,.0f} MB", end="", flush=True)
    print()
    zacasno = cilj.with_name(ime + ".tmp")
    with zipfile.ZipFile(zip_pot) as z:
        z.extractall(zacasno)
    zacasno.rename(cilj)
    zip_pot.unlink()


ZBIRKE = {
    "plantvillage": prenesi_plantvillage,
    "plantvillage-maske": prenesi_plantvillage_maske,
    "plantdoc": prenesi_plantdoc,
    "cds-resnost": lambda: prenesi_cds("cds-resnost"),
    "cds-original": lambda: prenesi_cds("cds-original"),
}
PRIVZETO = ["plantvillage", "plantdoc"]


def main(argumenti: list) -> int:
    izbrane = argumenti or PRIVZETO
    if izbrane == ["vse"]:
        izbrane = list(ZBIRKE)
    neznane = [z for z in izbrane if z not in ZBIRKE]
    if neznane:
        print(f"Neznana zbirka: {', '.join(neznane)}. Možnosti: {', '.join(ZBIRKE)}, vse")
        return 2
    CILJ.mkdir(exist_ok=True)
    for zbirka in izbrane:
        ZBIRKE[zbirka]()
    for zbirka in sorted(p for p in CILJ.rglob("*") if p.is_dir() and not any(c.is_dir() for c in p.iterdir())):
        print(f"{len(list(zbirka.iterdir())):6d}  {zbirka.relative_to(CILJ)}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
