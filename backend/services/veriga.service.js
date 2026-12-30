import { spawn } from "child_process";
import os from "os";
import { prisma } from "../index.js";
import { createError } from "../utils/errors.js";

const PONOVITEV_MS = 60_000;
const NAJVEC_BLOKOV = 100;

/** Zažene program iz mape pipr in vrne njegov izpis. */
function rudar(argumenti, vhod) {
  return new Promise((resolve, reject) => {
    const proces = spawn(process.env.VERIGA_PROGRAM, argumenti);
    try {
      os.setPriority(proces.pid, os.constants.priority.PRIORITY_LOW); // strežnik ima prednost
    } catch {
      // program se ni zagnal ali je že končal
    }
    let izpis = "";
    let napaka = "";
    proces.stdout.setEncoding("utf8").on("data", (del) => { izpis += del; });
    proces.stderr.setEncoding("utf8").on("data", (del) => { napaka += del; });
    proces.stdin.on("error", () => {}); // program se je končal pred koncem vhoda; razlog pove close
    proces.on("error", reject);
    proces.on("close", (koda) => {
      if (koda === 0) resolve(izpis.trim());
      else reject(new Error(napaka.trim() || `Rudar se je končal s kodo ${koda}.`));
    });
    proces.stdin.end(vhod);
  });
}

const vVrstico = (b) =>
  [b.index, b.timestamp, b.prevHash, b.difficulty, b.nonce, b.hash, b.data].join("\t");

function izVrstice(vrstica) {
  const [index, timestamp, prevHash, difficulty, nonce, hash, data] = vrstica.trim().split("\t");
  return {
    index: Number(index), timestamp: BigInt(timestamp), prevHash,
    difficulty: Number(difficulty), nonce: BigInt(nonce), hash, data,
  };
}

/** Podatek v bloku. Uporabnika ne vsebuje, ker ga iz verige ni več mogoče izbrisati. */
const podatek = ({ id, tema, opis, latitude, longitude, occurredAt }) =>
  JSON.stringify({ id, tema, opis, latitude, longitude, cas: occurredAt.toISOString() });

// Vsakič preberemo celo verigo, da rudar nikoli ne nadaljuje spremenjene. Za nekaj tisoč dogodkov
// je to dovolj hitro.
const preberiVerigo = () => prisma.blok.findMany({ orderBy: { index: "asc" } });

async function dodajBlok(dogodek) {
  const veriga = await preberiVerigo();
  const vhod = [podatek(dogodek), ...veriga.map(vVrstico)].join("\n") + "\n";
  // Privzeto dve niti, da rudarjenje ne ustavi strežnika
  const izpis = await rudar(["nov", process.env.VERIGA_NITI || "2"], vhod);
  const bloki = izpis.split("\n").map(izVrstice);
  bloki.at(-1).dogodekId = dogodek.id; // pri prvem dogodku je pred njim še genesis
  await prisma.blok.createMany({ data: bloki });
}

let tece = false;
let znova = false;
let ponovitev;

/**
 * V ozadju zapiše v verigo vse dogodke, ki bloka še nimajo. Kliči po shranjenem dogodku in ob
 * zagonu; rudarjenje naenkrat teče samo enkrat, da bloki dobijo zaporedne indekse.
 */
export async function zapisiDogodke() {
  if (!process.env.VERIGA_PROGRAM) return;
  if (tece) {
    znova = true;
    return;
  }
  tece = true;
  clearTimeout(ponovitev);
  try {
    do {
      znova = false;
      let dogodek;
      while ((dogodek = await prisma.dogodek.findFirst({ where: { blok: null }, orderBy: { createdAt: "asc" } }))) {
        await dodajBlok(dogodek);
      }
    } while (znova);
  } catch (err) {
    console.error("[veriga] Dogodka ni bilo mogoče zapisati, poskusim znova:", err.message);
    ponovitev = setTimeout(zapisiDogodke, PONOVITEV_MS);
  } finally {
    tece = false;
  }
}

/** Ponovno preveri celo verigo in vrne zadnje bloke; vsebino vidi samo lastnik dogodka. */
export async function getVeriga(userId) {
  if (!process.env.VERIGA_PROGRAM) throw createError("Veriga blokov ni vklopljena.", 503);

  const veriga = await prisma.blok.findMany({ orderBy: { index: "asc" }, include: { dogodek: true } });
  const izid = await rudar(["preveri"], veriga.map((b) => vVrstico(b) + "\n").join(""));
  const bloki = veriga.slice(-NAJVEC_BLOKOV).reverse().map(({ data, dogodek, dogodekId, timestamp, ...blok }) => {
    const moj = dogodek?.userId === userId;
    return {
      ...blok,
      timestamp: Number(timestamp),
      dogodekId: moj ? dogodekId : null,
      data: moj ? data : null,
      dogodekUstreza: moj ? podatek(dogodek) === data : null,
    };
  });
  return {
    veljavna: izid === "OK",
    prviNeveljaven: izid === "OK" ? null : Number(izid),
    steviloBlokov: veriga.length,
    bloki,
  };
}
