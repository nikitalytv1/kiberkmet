import { readFileSync } from "node:fs";

const crops = JSON.parse(readFileSync(new URL("../data/crops.json", import.meta.url), "utf8"));

/** Povprečje lastnosti tal; analiza je shranjena v več oblikah. */
function mean(source, key) {
  if (!source) return NaN;
  const value = source[key]?.mean
    ?? (typeof source[key] === "number" ? source[key] : undefined)
    ?? source.properties?.layers?.find((layer) => layer.name === key)?.depths?.[0]?.values?.mean;
  return value ?? NaN;
}

/** 100 znotraj razpona, zunaj pada z oddaljenostjo; brez podatka 72. */
function score(value, [min, max]) {
  if (!Number.isFinite(value)) return 72;
  if (value >= min && value <= max) return 100;
  const distance = Math.max(min - value, value - max);
  return Math.max(45, Math.min(79, Math.round(100 - (distance * 55) / ((max - min) * 0.75))));
}

/** Priporočeni pridelki z oceno in primernost parcele za načrtovani pridelek. */
export function priporocila(parcela) {
  const chemical = parcela.analysis?.chemicalProperties;
  const ph = mean(chemical, "phh2o") / 10;
  const clay = mean(parcela.analysis?.physicalSoil, "clay") / 10;
  const nitrogen = mean(chemical, "nitrogen") / 100;
  if (![ph, clay, nitrogen].some(Number.isFinite)) return { priporocila: [], primernost: null };

  const rate = (crop) => ({
    name: crop.name,
    score: Math.round((score(ph, crop.ph) + score(clay, crop.clay) + score(nitrogen, crop.nitrogen) + 72) / 4),
  });
  const best = crops
    .filter((crop) => crop.uses.includes(parcela.typeOfUse))
    .map(rate)
    .sort((a, b) => b.score - a.score)
    .slice(0, 5);

  const planned = crops.find((crop) => crop.name === (parcela.cropPlans?.[0]?.cropName ?? parcela.plannedCropName));
  return { priporocila: best, primernost: planned ? rate(planned).score : (best[0]?.score ?? null) };
}
