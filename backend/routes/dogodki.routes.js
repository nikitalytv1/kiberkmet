import { Router } from "express";
import { createDogodek, getDogodki } from "../controllers/dogodki.controller.js";
import { requireAuth } from "../middleware/auth.js";

const router = Router();

router.post("/", requireAuth, createDogodek);
router.get("/", requireAuth, getDogodki);

export default router;
