import { prisma } from "../index.js";
import { createError } from "../utils/errors.js";
import { zapisiDogodke } from "./veriga.service.js";

const TEME = ["toca", "pozeba", "susa", "poplava", "skodljivci", "drugo"];

/** Preveri podatke dogodka in vrne zapis za bazo. */
export function preveriDogodek(userId, body) {
  const { tema, opis, latitude, longitude, timestamp } = body ?? {};
  const occurredAt = new Date(timestamp);

  if (!TEME.includes(tema)) throw createError("Neznana tema dogodka.", 400);
  if (![latitude, longitude].every(Number.isFinite) || Number.isNaN(occurredAt.getTime())) {
    throw createError("Manjkata čas ali lokacija dogodka.", 400);
  }
  if (opis !== undefined && (typeof opis !== "string" || opis.length > 500)) {
    throw createError("Opis je lahko dolg največ 500 znakov.", 400);
  }
  return { tema, opis, latitude, longitude, occurredAt, userId };
}

export async function createDogodek(userId, body) {
  const dogodek = await prisma.dogodek.create({ data: preveriDogodek(userId, body) });
  zapisiDogodke();
  return dogodek;
}

export async function listDogodki(userId) {
  return prisma.dogodek.findMany({
    where: { userId },
    orderBy: { occurredAt: "desc" },
    take: 100,
    include: { blok: { select: { index: true, hash: true } } },
  });
}
