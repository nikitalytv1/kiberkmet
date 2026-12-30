import * as meritevService from "../services/meritev.service.js";

export async function createMeritev(req, res) {
  try {
    return res.status(201).json(await meritevService.createMeritev(req.user.userId, req.body));
  } catch (err) {
    if (err.status) return res.status(err.status).json({ error: err.message });
    console.error(err);
    return res.status(500).json({ error: "Meritve ni bilo mogoče shraniti." });
  }
}

export async function getMeritve(req, res) {
  try {
    return res.json(await meritevService.listMeritve(req.user.userId));
  } catch (err) {
    console.error(err);
    return res.status(500).json({ error: "Meritev ni bilo mogoče prebrati." });
  }
}
