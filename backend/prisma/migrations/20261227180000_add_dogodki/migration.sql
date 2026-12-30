CREATE TABLE "Dogodek" (
    "id" TEXT NOT NULL,
    "tema" VARCHAR(30) NOT NULL,
    "opis" VARCHAR(500),
    "latitude" DOUBLE PRECISION NOT NULL,
    "longitude" DOUBLE PRECISION NOT NULL,
    "occurredAt" TIMESTAMP(3) NOT NULL,
    "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "userId" TEXT NOT NULL,

    CONSTRAINT "Dogodek_pkey" PRIMARY KEY ("id")
);

ALTER TABLE "Dogodek" ADD CONSTRAINT "Dogodek_userId_fkey"
    FOREIGN KEY ("userId") REFERENCES "User"("id") ON DELETE CASCADE ON UPDATE CASCADE;
