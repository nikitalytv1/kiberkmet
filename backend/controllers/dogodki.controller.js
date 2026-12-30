import * as dogodekService from "../services/dogodek.service.js";

export async function createDogodek(req, res) {
  try {
    return res.status(201).json(await dogodekService.createDogodek(req.user.userId, req.body));
  } catch (err) {
    if (err.status) return res.status(err.status).json({ error: err.message });
    console.error(err);
    return res.status(500).json({ error: "Dogodka ni bilo mogoče shraniti." });
  }
}

export async function getDogodki(req, res) {
  try {
    return res.json(await dogodekService.listDogodki(req.user.userId));
  } catch (err) {
    console.error(err);
    return res.status(500).json({ error: "Dogodkov ni bilo mogoče prebrati." });
  }
}
