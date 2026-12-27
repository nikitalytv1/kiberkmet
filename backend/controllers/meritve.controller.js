import { prisma } from "../index.js";

const TYPES = ["battery", "light", "vibration"];

export async function createMeritev(req, res) {
  const { type, value, latitude, longitude, timestamp } = req.body ?? {};
  const measuredAt = new Date(timestamp);

  if (!TYPES.includes(type)) {
    return res.status(400).json({ error: "Neznana vrsta meritve." });
  }
  if (![value, latitude, longitude].every(Number.isFinite) || Number.isNaN(measuredAt.getTime())) {
    return res.status(400).json({ error: "Manjkajo ali so napačni podatki meritve." });
  }

  try {
    const meritev = await prisma.meritev.create({
      data: { type, value, latitude, longitude, measuredAt, userId: req.user.userId },
    });
    return res.status(201).json(meritev);
  } catch (err) {
    console.error(err);
    return res.status(500).json({ error: "Meritve ni bilo mogoče shraniti." });
  }
}

export async function getMeritve(req, res) {
  try {
    const meritve = await prisma.meritev.findMany({
      where: { userId: req.user.userId },
      orderBy: { measuredAt: "desc" },
      take: 100,
    });
    return res.json(meritve);
  } catch (err) {
    console.error(err);
    return res.status(500).json({ error: "Meritev ni bilo mogoče prebrati." });
  }
}