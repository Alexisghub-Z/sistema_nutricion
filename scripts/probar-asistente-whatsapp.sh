#!/usr/bin/env bash
# Pruebas del asistente de WhatsApp (Linux). Variables: JAVAEE_API (obligatoria), JDK y PAYARA (opcionales).
set -euo pipefail
RAIZ="$(cd "$(dirname "$0")/.." && pwd)"
JDK="${JDK:-/usr/lib/jvm/java-17-openjdk-amd64}"
PAYARA="${PAYARA:-$HOME/payara5}"
JAVAEE_API="${JAVAEE_API:?Indica la ruta de javaee-api-8.0.jar (carpeta enterprise/modules/ext de NetBeans)}"
SALIDA="$RAIZ/.cache/pruebas-asistente-whatsapp"
mkdir -p "$SALIDA"
# Con -print0 y mapfile funcionan las rutas con espacios.
mapfile -d '' FUENTES < <(find "$RAIZ/sistema_nutricion-ejb/src/java" -name '*.java' -print0)
FUENTES+=("$RAIZ/tests/java/com/nutricion/asistente/AsistenteWhatsappTest.java")
"$JDK/bin/javac" -encoding UTF-8 -cp "$JAVAEE_API" -d "$SALIDA" "${FUENTES[@]}"
"$JDK/bin/java" -cp "$SALIDA:$PAYARA/glassfish/modules/*:$JAVAEE_API" com.nutricion.asistente.AsistenteWhatsappTest
