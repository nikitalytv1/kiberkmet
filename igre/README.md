# Kiberkmet

## Pridobivanje uporabnikovih podatkov

`BackendData` ob zagonu igre izvede prijavo v obstojeci spletni API in pridobi
celoten seznam parcel prijavljenega uporabnika:

```text
POST /api/users/login       { "email": "...", "password": "..." }
GET  /api/parcele           Authorization: Bearer <accessToken>
```

Backend sam doloci uporabnika iz JWT in v bazi uporabi `WHERE "userId" = ...`.
Igra ne posilja poljubnega ID-ja uporabnika. Za zamenjavo racuna uporabi drug
email in geslo; metoda `login(email, password)` prej pocisti podatke prejsnje seje.

Za preizkus najprej zazeni backend in njegovo podatkovno bazo. Pri uporabi Dockerja
iz korenske mape `kiberkmet` uporabi `docker compose up -d db backend`.
Nato v PowerShellu iz mape `igre` nastavi racun, ki ga ze uporabljas na spletu:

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

Pridobivanje tece v ozadju. Podatki se za zdaj ne izrisujejo in ne shranjujejo
na disk. V pomnilniku so na voljo prek `backendData.getUser()` in
`backendData.getParcels()`. Ohranjen je celoten odgovor `/api/parcele`, vkljucno z
GeoJSON geometrijo, imenom, barvo, rabo tal, povrsino, `analysis`, `cropPlans`
in ostalimi polji, ki jih vrne backend. Getterja vrneta kopijo podatkov.

V konzoli se izpise samo stanje in stevilo pridobljenih parcel. `F5` ponovno
pridobi podatke istega racuna. Ob poteku dostopnega zetona klient uporabi
`POST /api/users/refresh` in zahtevo ponovi enkrat. Ob neveljavni seji pocisti
podatke uporabnika. Geslo in zetoni se ne zapisujejo v datoteke ali dnevnik.
Ce prijavnih spremenljivk ni, igra deluje naprej brez pridobivanja parcel.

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
