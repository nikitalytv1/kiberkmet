import mqtt from "mqtt";
import jwt from "jsonwebtoken";
import { prisma } from "./index.js";
import { preveriMeritev } from "./services/meritev.service.js";
import { preveriDogodek } from "./services/dogodek.service.js";
import { zapisiDogodke } from "./services/veriga.service.js";
import { createError } from "./utils/errors.js";

// Zadnji del teme je vrsta meritve oziroma tema dogodka, npr. kiberkmet/meritve/light.
const TEME = ["kiberkmet/meritve/+", "kiberkmet/dogodki/+"];
const NAJVEC_BAJTOV = 10_000;
// Posrednik sporočila hrani, dokler zaledje ne teče, zato žeton medtem lahko poteče.
const TOLERANCA_ZETONA_S = 24 * 60 * 60;
const PONOVITEV_MS = 5000;

const pocakaj = (ms) => new Promise((resolve) => { setTimeout(resolve, ms); });

function uporabnik(token) {
  try {
    return jwt.verify(token, process.env.JWT_ACCESS_SECRET, { clockTolerance: TOLERANCA_ZETONA_S }).userId;
  } catch {
    throw createError("Neveljaven ali potekel token.", 401);
  }
}

/** Iz teme in vsebine sporočila naredi zapis za bazo; pri napačnem sporočilu vrže napako s statusom. */
function preberi(tema, vsebina) {
  if (vsebina.length > NAJVEC_BAJTOV) throw createError("Sporočilo je preveliko.", 400);
  let podatki;
  try {
    podatki = JSON.parse(vsebina.toString("utf8"));
  } catch {
    throw createError("Vsebina ni veljaven JSON.", 400);
  }
  const userId = uporabnik(podatki?.token);
  const [, zbirka, vrsta] = tema.split("/");
  return zbirka === "meritve"
    ? { model: "meritev", data: preveriMeritev(userId, { ...podatki, type: vrsta }) }
    : { model: "dogodek", data: preveriDogodek(userId, { ...podatki, tema: vrsta }) };
}

/** QoS 1 lahko isto sporočilo dostavi večkrat, zato enakega zapisa ne shranimo znova. */
async function shrani({ model, data }) {
  const obstaja = await prisma[model].findFirst({ where: data, select: { id: true } });
  if (!obstaja) await prisma[model].create({ data });
  if (model === "dogodek") zapisiDogodke();
}

async function bazaDela() {
  try {
    await prisma.$queryRaw`SELECT 1`;
    return true;
  } catch {
    return false;
  }
}

async function obdelaj(tema, vsebina) {
  let zapis;
  try {
    zapis = preberi(tema, vsebina);
  } catch (err) {
    console.warn(`[mqtt] Zavrnjeno sporočilo na ${tema}: ${err.message}`);
    return;
  }
  let zavrnitve = 0;
  for (;;) {
    try {
      await shrani(zapis);
      return;
    } catch (err) {
      // Če baza dela, je krivo sporočilo (npr. uporabnik je izbrisan). Prvič vseeno poskusimo
      // znova, ker se je baza lahko vrnila šele med preverjanjem.
      if (await bazaDela() && ++zavrnitve > 1) {
        console.error(`[mqtt] Sporočila na ${tema} ni bilo mogoče shraniti:`, err.code || err.message);
        return;
      }
      console.error("[mqtt] Shranjevanje ni uspelo, poskusim znova.");
      await pocakaj(PONOVITEV_MS);
    }
  }
}

/** Posluša teme na posredniku iz MQTT_URL. Brez te nastavitve zaledje deluje kot doslej. */
export function initMqtt() {
  if (!process.env.MQTT_URL) {
    console.log("[mqtt] MQTT_URL ni nastavljen, poslušanje tem je izklopljeno.");
    return;
  }

  const client = mqtt.connect(process.env.MQTT_URL, {
    clientId: process.env.MQTT_CLIENT_ID || "kiberkmet-backend",
    username: process.env.MQTT_USERNAME,
    password: process.env.MQTT_PASSWORD,
    clean: false, // posrednik hrani sporočila, tudi ko zaledje ne teče
  });

  // Prejem potrdimo šele po shranjevanju. Vrsta prepreči hkratno obdelavo iste ponovljene dostave.
  let vrsta = Promise.resolve();
  client.handleMessage = (paket, potrdi) => {
    vrsta = vrsta.then(() => obdelaj(paket.topic, paket.payload)).then(() => potrdi(), potrdi);
  };

  client.on("connect", () => {
    console.log("[mqtt] Povezan s posrednikom.");
    client.subscribe(TEME, { qos: 1 }, (err, odobrene) => {
      const zavrnjene = (odobrene ?? []).filter((t) => t.qos > 2).map((t) => t.topic);
      if (err || zavrnjene.length) console.error("[mqtt] Naročanje ni uspelo:", err?.message ?? zavrnjene.join(", "));
      else console.log(`[mqtt] Poslušam ${TEME.join(", ")}`);
    });
  });
  client.on("error", (err) => console.error("[mqtt] Napaka:", err.message || err.code));
  client.on("offline", () => console.warn("[mqtt] Ni povezave s posrednikom, poskušam znova."));
}
