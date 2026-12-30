CREATE TABLE "Blok" (
    "index" INTEGER NOT NULL,
    "data" TEXT NOT NULL,
    "timestamp" BIGINT NOT NULL,
    "prevHash" VARCHAR(64) NOT NULL,
    "difficulty" INTEGER NOT NULL,
    "nonce" BIGINT NOT NULL,
    "hash" VARCHAR(64) NOT NULL,
    "dogodekId" TEXT,

    CONSTRAINT "Blok_pkey" PRIMARY KEY ("index")
);

CREATE UNIQUE INDEX "Blok_dogodekId_key" ON "Blok"("dogodekId");

ALTER TABLE "Blok" ADD CONSTRAINT "Blok_dogodekId_fkey"
    FOREIGN KEY ("dogodekId") REFERENCES "Dogodek"("id") ON DELETE SET NULL ON UPDATE CASCADE;
