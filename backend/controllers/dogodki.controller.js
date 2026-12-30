import { prisma } from "../index.js";

const TEME = ["toca", "pozeba", "susa", "poplava", "skodljivci", "drugo"];

export async function createDogodek(req, res) {
  const { tema, opis, latitude, longitude, timestamp } = req.body ?? {};
  const occurredAt = new Date(timestamp);

  if (!TEME.includes(tema)) {
    return res.status(400).json({ error: "Neznana tema dogodka." });
  }
  if (![latitude, longitude].every(Number.isFinite) || Number.isNaN(occurredAt.getTime())) {
    return res.status(400).json({ error: "Manjkata čas ali lokacija dogodka." });
  }
  if (opis !== undefined && (typeof opis !== "string" || opis.length > 500)) {
    return res.status(400).json({ error: "Opis je lahko dolg največ 500 znakov." });
  }

  try {
    const dogodek = await prisma.dogodek.create({
      data: { tema, opis, latitude, longitude, occurredAt, userId: req.user.userId },
    });
    return res.status(201).json(dogodek);
  } catch (err) {
    console.error(err);
    return res.status(500).json({ error: "Dogodka ni bilo mogoče shraniti." });
  }
}

export async function getDogodki(req, res) {
  try {
    const dogodki = await prisma.dogodek.findMany({
      where: { userId: req.user.userId },
      orderBy: { occurredAt: "desc" },
      take: 100,
    });
    return res.json(dogodki);
  } catch (err) {
    console.error(err);
    return res.status(500).json({ error: "Dogodkov ni bilo mogoče prebrati." });
  }
}
