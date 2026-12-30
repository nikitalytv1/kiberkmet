import { prisma } from "../index.js";
import { createError } from "../utils/errors.js";

const TYPES = ["battery", "light", "vibration"];

/** Preveri podatke meritve in vrne zapis za bazo. */
export function preveriMeritev(userId, body) {
  const { type, value, latitude, longitude, timestamp } = body ?? {};
  const measuredAt = new Date(timestamp);

  if (!TYPES.includes(type)) throw createError("Neznana vrsta meritve.", 400);
  if (![value, latitude, longitude].every(Number.isFinite) || Number.isNaN(measuredAt.getTime())) {
    throw createError("Manjkajo ali so napačni podatki meritve.", 400);
  }
  return { type, value, latitude, longitude, measuredAt, userId };
}

export async function createMeritev(userId, body) {
  return prisma.meritev.create({ data: preveriMeritev(userId, body) });
}

export async function listMeritve(userId) {
  return prisma.meritev.findMany({
    where: { userId },
    orderBy: { measuredAt: "desc" },
    take: 100,
  });
}
