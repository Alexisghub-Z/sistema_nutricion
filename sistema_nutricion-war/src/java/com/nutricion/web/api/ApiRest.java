package com.nutricion.web.api;

import javax.ws.rs.ApplicationPath;
import javax.ws.rs.core.Application;

/** Servicios REST del sistema bajo /api (webhooks de terceros). */
// Esta clase vacía activa JAX-RS en Payara: todo recurso REST del módulo queda
// publicado bajo el prefijo /api (por ejemplo, el webhook de WhatsApp en /api/whatsapp/webhook).
// No necesita código propio porque Application ya hace el trabajo de arranque.
@ApplicationPath("api")
public class ApiRest extends Application {
}
