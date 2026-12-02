package com.nutricion.asistente;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.json.Json;
import javax.json.JsonArray;
import javax.json.JsonException;
import javax.json.JsonObject;
import javax.json.JsonReader;
import javax.json.JsonValue;

/**
 * Extrae los mensajes de texto del cuerpo que envía WhatsApp Cloud API al webhook.
 * El JSON de Meta es anidado: object > entry[] > changes[] > value > messages[]. Aquí se recorre y se
 * descarta todo lo que no sea un mensaje de texto bien formado. Es entrada NO confiable: se valida cada campo.
 */
public final class ParserWebhook {

    /** Tope de caracteres que aceptamos de un mensaje (evita textos enormes hacia la IA). */
    public static final int LONGITUD_MAXIMA_TEXTO = 1000;

    // Solo métodos estáticos: no se instancia.
    private ParserWebhook() {
    }

    /**
     * Devuelve solo los mensajes de tipo texto. Estados de entrega, imágenes, audios y demás se ignoran.
     * Un cuerpo ilegible devuelve una lista vacía.
     */
    public static List<MensajeEntrante> parsear(String cuerpo) {
        List<MensajeEntrante> mensajes = new ArrayList<>();
        try (JsonReader lector = Json.createReader(new StringReader(cuerpo))) {
            JsonObject raiz = lector.readObject();
            // Descartar cuerpos que no vienen de WhatsApp Business.
            if (!"whatsapp_business_account".equals(raiz.getString("object", ""))) {
                return mensajes;
            }
            for (JsonObject entrada : objetos(raiz.getJsonArray("entry"))) {
                for (JsonObject cambio : objetos(entrada.getJsonArray("changes"))) {
                    JsonObject valor = cambio.getJsonObject("value");
                    if (valor == null) {
                        continue;
                    }
                    JsonObject metadatos = valor.getJsonObject("metadata");
                    // Id del número de negocio que recibió el mensaje, y mapa teléfono a nombre de perfil.
                    String numeroId = metadatos == null ? "" : metadatos.getString("phone_number_id", "");
                    Map<String, String> nombres = nombres(valor.getJsonArray("contacts"));
                    for (JsonObject m : objetos(valor.getJsonArray("messages"))) {
                        // Imágenes, audios, reacciones y estados de entrega se ignoran.
                        if (!"text".equals(m.getString("type", ""))) {
                            continue;
                        }
                        JsonObject texto = m.getJsonObject("text");
                        String cuerpoTexto = texto == null ? "" : texto.getString("body", "").trim();
                        String desde = m.getString("from", "");
                        String id = m.getString("id", "");
                        // Descartar mensajes vacíos, sin id (no se podrían deduplicar) o con teléfono que no sea de 7 a 15 dígitos.
                        if (cuerpoTexto.isEmpty() || !desde.matches("[0-9]{7,15}") || id.isEmpty()) {
                            continue;
                        }
                        if (cuerpoTexto.length() > LONGITUD_MAXIMA_TEXTO) {
                            cuerpoTexto = cuerpoTexto.substring(0, LONGITUD_MAXIMA_TEXTO);
                        }
                        mensajes.add(new MensajeEntrante(numeroId, desde, nombres.get(desde), id, cuerpoTexto));
                    }
                }
            }
        } catch (JsonException | ClassCastException | IllegalStateException e) {
            // JSON ilegible: no se rompe el webhook, simplemente no hay mensajes que procesar.
            return new ArrayList<>();
        }
        return mensajes;
    }

    /** Teléfono a nombre del perfil de WhatsApp (recortado), para mostrarlo en la bandeja. */
    private static Map<String, String> nombres(JsonArray contactos) {
        Map<String, String> nombres = new HashMap<>();
        for (JsonObject c : objetos(contactos)) {
            JsonObject perfil = c.getJsonObject("profile");
            String waId = c.getString("wa_id", "");
            String nombre = perfil == null ? "" : perfil.getString("name", "").trim();
            if (!waId.isEmpty() && !nombre.isEmpty()) {
                // El nombre del perfil también es entrada externa: se limita a 120 caracteres.
                nombres.put(waId, nombre.length() > 120 ? nombre.substring(0, 120) : nombre);
            }
        }
        return nombres;
    }

    /** Convierte un arreglo JSON en lista de objetos, tolerando null y elementos que no sean objetos. */
    private static List<JsonObject> objetos(JsonArray arreglo) {
        List<JsonObject> lista = new ArrayList<>();
        if (arreglo != null) {
            for (JsonValue v : arreglo) {
                if (v.getValueType() == JsonValue.ValueType.OBJECT) {
                    lista.add(v.asJsonObject());
                }
            }
        }
        return lista;
    }
}
