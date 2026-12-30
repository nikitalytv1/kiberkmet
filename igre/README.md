# Kiberkmet

## Pridobivanje uporabnikovih podatkov

`BackendData` ob zagonu igre izvede prijavo v obstojeci spletni API in pridobi
celoten seznam parcel prijavljenega uporabnika. Račun je isti kot v spletni aplikaciji.

Igra ob zagonu poskusi po vrsti: shranjeno prijavo, prijavni par iz okolja ali `.env`,
sicer odpre zaslon za prijavo in registracijo (`LoginScreen`). Tipka `L` pozneje odpre
prijavo ali odjavi uporabnika, `ESC` nadaljuje brez prijave.

```text
POST /api/users/register    { "name": "...", "email": "...", "password": "..." }
POST /api/users/login       { "email": "...", "password": "..." }
GET  /api/parcele           Authorization: Bearer <accessToken>
```

Backend sam doloci uporabnika iz JWT in v bazi uporabi `WHERE "userId" = ...`.
Igra ne posilja poljubnega ID-ja uporabnika. Za zamenjavo racuna uporabi drug
email in geslo; metoda `signIn` prej pocisti podatke prejsnje seje.

Za preizkus najprej zazeni backend in njegovo podatkovno bazo. Pri uporabi Dockerja
iz korenske mape `kiberkmet` uporabi `docker compose up -d db backend`.
Iz mape `igre` poženi `.\gradlew.bat lwjgl3:run`. Za razvoj se lahko prijaviš samodejno: v datoteki
`.env` v korenski mapi `kiberkmet` nastavi `KIBERKMET_EMAIL` in `KIBERKMET_PASSWORD`. Datoteke `.env` ne dodajaj v Git.

Če želiš podatke vnesti samo za trenutni zagon, jih lahko nastaviš v PowerShellu.
Prijavni par iz okolja ima prednost pred datoteko. Račun zamenjaš s tipko `L`.

```powershell
$env:KIBERKMET_EMAIL = Read-Host "E-posta"
$parcelPassword = Read-Host "Geslo" -AsSecureString
$env:KIBERKMET_PASSWORD = [System.Net.NetworkCredential]::new("", $parcelPassword).Password
.\gradlew.bat lwjgl3:run
Remove-Item Env:\KIBERKMET_PASSWORD
```

Privzeti osnovni naslov je `http://localhost:5001`, skladno z Docker preslikavo
vrat `5001:5000`. Za neposreden zagon Node.js na vratih 5000 pred zagonom igre
nastavi `$env:KIBERKMET_API_URL = "http://localhost:5000"`.

Pridobivanje teče v ozadju. Spletne parcele ostanejo v pomnilniku. Podatki so na voljo prek `backendData.getUser()` in
`backendData.getParcels()`. Ohranjen je celoten odgovor `/api/parcele`, vkljucno z
GeoJSON geometrijo, imenom, barvo, rabo tal, povrsino, `analysis`, `cropPlans`
in ostalimi polji, ki jih vrne backend. Getterja vrneta kopijo podatkov.

V igri se prikaže čas zadnje uspešne osvežitve ali napaka. `F5` ponovno
pridobi podatke istega računa. Brez veljavne prijave poskusi prijavo znova.
Ob poteku dostopnega zetona klient uporabi
`POST /api/users/refresh` in zahtevo ponovi enkrat. Ob neveljavni seji pocisti
podatke uporabnika. Igra gesla nikoli ne zapiše v datoteko ali dnevnik.
Samo če uporabnik izbere »Ostani prijavljen«, shrani žeton za obnovo prijave v
`~/.kiberkmet/session.json`; odjava ga izbriše.
Če prijavnih podatkov ni, igra deluje naprej brez pridobivanja parcel.

## Prikaz parcel na zemljevidu

Po prijavi in po vsaki uspešni osvežitvi s `F5` igra zamenja seznam prikazanih parcel.
Če osvežitev zaradi izpada povezave ne uspe, ostane zadnji uspešen prikaz.
Ob odjavi ali menjavi uporabnika se prejšnje parcele odstranijo.

Zemlja, narisana s traktorjem, se shrani na strežnik kot parcela uporabnika (`POST /api/parcele`, raba Njiva)
in je vidna tudi v spletni aplikaciji. Tipki `E` in `R` parcelo pod traktorjem preimenujeta (`PUT`) oziroma
po potrditvi izbrišeta (`DELETE`) tudi na strežniku. Če strežnik zemlje ne sprejme ali ni dosegljiv, zemlja
počaka v `~/.kiberkmet/fields-<id računa>.geojson`; igra jo pošlje znova po naslednji osvežitvi (`F5`) ali prijavi.
Brez prijave se ne prikažejo in jih ni mogoče risati. Stara skupna datoteka `fields.geojson` se ne bere več.

`MapPolygon` pretvori oglišča GeoJSON iz zapisa `[dolžina, širina]` v koordinate
zemljevida. `ParcelLayer` nariše polprosojen poligon z obrobo. Zelo majhne
parcele so pri oddaljenem pogledu označene s piko. S tipko `P` v načinu brez
traktorja približaš naslednjo parcelo. `F5` ohrani pogled.

Igra šteje tudi parcele zunaj območja zemljevida Slovenije, ki jih kamera ne more
prikazati. Če API za parcelo vrne površino 0, se izriše samo njen obris.

| Vrsta rabe (`typeOfUse`) | Barva |
| --- | --- |
| Njiva | zlato rumena |
| Travnik | svetlo zelena |
| Vinograd | vijolična |
| Sadovnjak | oranžna |
| Gozd | temno zelena |
| Vrt | turkizna |
| Ostalo ali neznana raba | siva |

A [libGDX](https://libgdx.com/) project generated with [gdx-liftoff](https://github.com/libgdx/gdx-liftoff).

This project was generated with a template including simple application launchers and an `ApplicationAdapter` extension that draws libGDX logo.

## Platforms

- `core`: Main module with the application logic shared by all platforms.
- `lwjgl3`: Primary desktop platform using LWJGL3; was called 'desktop' in older docs.

## Gradle

This project uses [Gradle](https://gradle.org/) to manage dependencies.
The Gradle wrapper was included, so you can run Gradle tasks using `gradlew.bat` or `./gradlew` commands.
Useful Gradle tasks and flags:

- `--continue`: when using this flag, errors will not stop the tasks from running.
- `--daemon`: thanks to this flag, Gradle daemon will be used to run chosen tasks.
- `--offline`: when using this flag, cached dependency archives will be used.
- `--refresh-dependencies`: this flag forces validation of all dependencies. Useful for snapshot versions.
- `build`: builds sources and archives of every project.
- `cleanEclipse`: removes Eclipse project data.
- `cleanIdea`: removes IntelliJ project data.
- `clean`: removes `build` folders, which store compiled classes and built archives.
- `eclipse`: generates Eclipse project data.
- `idea`: generates IntelliJ project data.
- `lwjgl3:jar`: builds application's runnable jar, which can be found at `lwjgl3/build/libs`.
- `lwjgl3:run`: starts the application.
- `test`: runs unit tests (if any).

Note that most tasks that are not specific to a single project can be run with `name:` prefix, where the `name` should be replaced with the ID of a specific project.
For example, `core:clean` removes `build` folder only from the `core` project.
