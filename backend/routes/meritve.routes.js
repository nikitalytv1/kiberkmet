import { Router } from "express";
import { createMeritev, getMeritve } from "../controllers/meritve.controller.js";
import { requireAuth } from "../middleware/auth.js";

const router = Router();

router.post("/", requireAuth, createMeritev);
router.get("/", requireAuth, getMeritve);

export default router;