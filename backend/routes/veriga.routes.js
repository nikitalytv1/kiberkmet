import { Router } from "express";
import { getVeriga } from "../controllers/veriga.controller.js";
import { requireAuth } from "../middleware/auth.js";

const router = Router();

router.get("/", requireAuth, getVeriga);

export default router;
