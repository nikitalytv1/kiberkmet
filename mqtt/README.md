# MQTT: meritve in dogodki s telefona

Telefon objavi sporočilo na posredniku (Mosquitto), zaledje (`backend/mqtt.js`) posluša teme in podatke shrani v isti tabeli kot `POST /api/meritve` in `POST /api/dogodki`. Pot prek HTTP deluje naprej.

## Teme

| Tema | Zadnji del | Polja poleg skupnih |
| --- | --- | --- |
| `kiberkmet/meritve/<vrsta>` | `battery`, `light`, `vibration` | `value` (število) |
| `kiberkmet/dogodki/<tema>` | `toca`, `pozeba`, `susa`, `poplava`, `skodljivci`, `drugo` | `opis` (neobvezno, do 500 znakov) |

Skupna polja so `token`, `latitude`, `longitude` in `timestamp` (milisekunde). Vsebina je JSON v UTF-8, največ 10 kB:

```json
{ "token": "<accessToken>", "value": 312.5, "latitude": 46.05, "longitude": 14.5, "timestamp": 1798650000000 }
```

- **`token`** je dostopni žeton iz `/api/users/login`. Iz njega zaledje določi lastnika podatkov. Ker sporočilo lahko čaka na posredniku, zaledje sprejme še 24 ur po poteku žetona.
- **QoS 1**, brez `retain`. Zaledje prejem potrdi šele po shranjevanju, ponovljeno sporočilo pa shrani samo enkrat.
- Napačno sporočilo zaledje zavrže in razlog zapiše v dnevnik. Telefon odgovora ne dobi.

## Zagon

1. V korensko `.env` dodaj `MQTT_BACKEND_PASSWORD` in `MQTT_APP_PASSWORD`.
2. V `backend/.env` dodaj `MQTT_URL=mqtt://mqtt:1883`, `MQTT_USERNAME=backend` in `MQTT_PASSWORD` (enako kot `MQTT_BACKEND_PASSWORD`).
3. Zaženi `docker compose --profile mqtt up -d --build`.

V dnevniku (`docker compose logs backend`) se izpiše `[mqtt] Poslušam ...`. Brez `MQTT_URL` zaledje tem ne posluša, vse ostalo deluje enako. Hkrati naj teče eno zaledje na posrednik; drugo potrebuje svoj `MQTT_CLIENT_ID`.

Preizkus, `<žeton>` je `accessToken` iz prijave:

```
docker compose --profile mqtt exec mqtt mosquitto_pub -u app -P <MQTT_APP_PASSWORD> -q 1 -t kiberkmet/meritve/light -m '{"token":"<žeton>","value":100,"latitude":46.05,"longitude":14.5,"timestamp":1798650000000}'
```

## Varnost

Uporabnik `app` (telefoni) lahko samo piše, `backend` samo bere, brez gesla dostopa ni. Povezava na vratih 1883 **ni šifrirana**: žeton in geslo sta v omrežju vidna, zato je ta nastavitev za razvoj. Na strežniku je treba dodati TLS (vrata 8883, `mqtts://`).
