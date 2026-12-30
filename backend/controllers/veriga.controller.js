import * as verigaService from "../services/veriga.service.js";

export async function getVeriga(req, res) {
  try {
    return res.json(await verigaService.getVeriga(req.user.userId));
  } catch (err) {
    if (err.status) return res.status(err.status).json({ error: err.message });
    console.error(err);
    return res.status(500).json({ error: "Verige ni bilo mogoče preveriti." });
  }
}
