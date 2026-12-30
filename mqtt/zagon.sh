#!/bin/sh
# Gesli prideta iz okolja, zato ju ni v Gitu; mosquitto potrebuje datoteko z zgoščenimi gesli.
set -e
: "${MQTT_BACKEND_PASSWORD:?nastavi v .env}" "${MQTT_APP_PASSWORD:?nastavi v .env}"
rm -f /mosquitto/gesla
mosquitto_passwd -b -c /mosquitto/gesla backend "$MQTT_BACKEND_PASSWORD"
mosquitto_passwd -b /mosquitto/gesla app "$MQTT_APP_PASSWORD"
cp /kiberkmet/pravice.acl /mosquitto/pravice
chown mosquitto:mosquitto /mosquitto/gesla /mosquitto/pravice /mosquitto/data
chmod 600 /mosquitto/gesla /mosquitto/pravice
exec mosquitto -c /kiberkmet/mosquitto.conf
