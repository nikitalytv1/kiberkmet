# Rudar iz mape pipr; kontekst "pipr" določi docker-compose.yml oziroma --build-context pipr=./pipr
FROM alpine:3.22 AS rudar
RUN apk add --no-cache g++
COPY --from=pipr src /src
RUN g++ -std=c++17 -O3 -static -pthread /src/rudar.cpp -o /rudar

FROM node:22-alpine
WORKDIR /app
COPY package*.json ./
COPY prisma ./prisma
COPY prisma.config.ts ./
RUN npm install
RUN npx prisma generate
COPY --from=rudar /rudar /usr/local/bin/rudar
ENV VERIGA_PROGRAM=/usr/local/bin/rudar
COPY . .
EXPOSE 5000
CMD ["node", "index.js"]
