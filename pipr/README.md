# PIPR – rudarjenje blokov (C++)

## Zahteve
- CMake >= 3.16 in C++17 prevajalnik
- macOS: `brew install cmake open-mpi`
- Linux: `sudo apt install cmake g++ libopenmpi-dev`
- Windows: Visual Studio (C++) ali CLion; MPI: MS-MPI (potreben šele za MPI del)

## Prevajanje
    cmake -B build
    cmake --build build --config Release

## Dogodki v verigi blokov
Zaledje za vsak nov dogodek zažene `rudar` (`src/rudar.cpp`), ki narudari blok, zaledje pa ga shrani
v tabelo `Blok`. Podatek v bloku je JSON z `id`, `tema`, `opis`, `latitude`, `longitude` in `cas`,
brez uporabnika.

- Dogodek se najprej shrani v bazo, blok nastane v ozadju. Dogodki brez bloka pridejo na vrsto ob
  naslednjem dogodku ali zagonu zaledja, po napaki pa čez minuto.
- `GET /api/veriga` (s prijavo) ponovno preveri celo verigo in vrne zadnjih 100 blokov. Podatek je
  viden samo pri lastnih dogodkih; `dogodekUstreza: false` pomeni, da je bil dogodek v bazi spremenjen.
- `GET /api/dogodki` pri vsakem dogodku vrne še `blok` (indeks in hash), dokler ga ni, pa `null`.
- Težavnost ne pade pod 4, ker so dogodki redki.
- Podatek ostane v verigi tudi po izbrisu uporabnika, sicer veriga ne bi bila več veljavna.
- V Dockerju se `rudar` prevede sam. Zunaj njega nastavi `VERIGA_PROGRAM` v `backend/.env`; brez te
  nastavitve se dogodki shranjujejo samo v bazo.

Ročni preizkus (v Dockerju):

    printf '{"tema":"toca"}\n' | docker compose exec -T backend rudar nov

## Zagon
macOS/Linux:

    ./build/pipr
    ./build/test_sha256
    ./build/test_block
    ./build/test_blockchain

Windows (Visual Studio):

    build\Release\pipr.exe
    build\Release\test_sha256.exe
    build\Release\test_block.exe
    build\Release\test_blockchain.exe
