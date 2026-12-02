# Guía del código para la defensa

Mapa de lo que se agregó sobre la arquitectura base y por qué. Cada clase mencionada tiene ahora un comentario de cabecera con el mismo razonamiento.

## Idea central: la IA propone, Java valida

Ninguna salida de la IA llega al paciente ni al plan sin pasar por una validación en Java. Por eso la IA nunca decide la parte clínica.

| Qué | Quién lo decide | Dónde |
|---|---|---|
| Calorías, macros y equivalentes SMAE por tiempo | Java (determinista) | `GeneradorPlanes`, `PlanAlimenticioFacade.generar` |
| Qué alimentos concretos y medidas | La IA | `DietaIa.sistema/peticion` |
| ¿Cuadra lo que propuso? ¿Hay alérgenos? | Java | `DietaIa.interpretar`, `Platillos` |
| Aprobar el plan | Bloqueado si no cuadra | `PlanAlimenticioFacade.aprobar` |

## 1. Asistente de WhatsApp (HU-35, HU-36, HU-40)

Flujo: Meta → `WebhookWhatsapp` (verifica firma) → `AsistenteWhatsapp.procesar` (asíncrono) → `ConversacionFacade.registrarEntrante` → `DecisionAsistente.decidir` → `WhatsappClient.enviarTexto` → `registrarSaliente`.

- **Reglas antes que IA** (`DecisionAsistente`): pedir persona, tema clínico y gestión de citas se derivan siempre; saludo y preguntas frecuentes se contestan con datos reales; solo lo demás va a la IA.
- **Red de seguridad**: si la IA falla, responde con formato inválido o con confianza bajo el umbral, se deriva a una persona.
- **Silencio tras derivar** (24 h) para no competir con el nutriólogo (`ConversacionFacade`).
- **Idempotencia**: Meta reenvía webhooks; el id del mensaje evita duplicados.
- **Modo prueba** (`SimuladorBean`): misma decisión, sin guardar ni enviar.

## 2. Platillos y ajustes en lenguaje natural (HU-27)

- `PlatillosIa`: la IA redacta un platillo por tiempo usando **solo códigos de alimento** del plan. Java exige que el conjunto sea exactamente el esperado.
- `Platillos`: familias de sinónimos (leche = queso = yogur…) para bloquear alérgenos en el texto libre.
- Ajuste ("sin lácteos"): la IA lo convierte en JSON; si toca calorías o cantidades, se rechaza.

## 3. Dieta elegida por la IA (HU-25, HU-27)

`DietaIa.generar`: pide → valida → si no cuadra, reintenta una vez diciendo qué falló → si sigue sin cuadrar, muestra el borrador con alertas y **no se puede aprobar**. Las medidas de alimentos conocidos las calcula Java porque el modelo mezcla peso crudo y cocido.

## 4. Google Calendar (HU-16, HU-19) — en curso

- `GoogleCalendarServlet`: callback OAuth con `state` anti-CSRF de un solo uso; token cifrado (AES-GCM).
- `SincronizadorCalendario` (cada 5 min): eventos ajenos ocupados → `BloqueoCalendario` (la reserva pública no los ofrece); citas activas → eventos "Consulta NutriVida" sin datos del paciente.
- Nuestros eventos se reconocen por un id con prefijo y una marca privada; nunca se tocan eventos ajenos.
- Pendiente: registrar la URL de retorno en el cliente OAuth de Google y probar con una cuenta de prueba.

## Preguntas probables

- **¿Y si la IA inventa un alimento?** Se compara contra el catálogo; un código desconocido rechaza el ajuste o marca discrepancia.
- **¿Y si falla la IA?** Asistente: se deriva. Dieta y platillos: error claro y el borrador anterior se conserva.
- **¿Dónde está la API key?** En propiedades de JVM, fuera del repositorio y de los logs.
- **¿Qué limitaciones hay?** Las familias de alérgenos son manuales y deben revisarse con el nutriólogo; HU-30 a HU-34 (citas por WhatsApp) siguen pendientes.
