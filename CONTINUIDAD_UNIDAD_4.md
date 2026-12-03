# Continuidad de sistema_nutricion / Unidad 4

## Informe de Word para futuras sesiones

El informe detallado y su resumen de exposición están en `C:\Users\yaxti_cm5rg3t\Downloads\NutriVida - Avance y resumen.docx`. Después de cada avance, actualizar ese mismo archivo con la fecha, el cambio y sus pruebas antes de «Resumen para exponer». Mantener el resumen al final con el estado vigente.

## Validación clínica del nutriólogo y ajustes del 3 de diciembre de 2026

El nutriólogo respondió la lista de validación. Se revisó cada afirmación contra el código antes de cambiar nada.

- **Confirmado sin cambio:** nombres y orden de los siete apartados; Mifflin-St Jeor por defecto; coeficientes de Harris-Benedict, Katch-McArdle, Cunningham y FAO/OMS; factores de actividad 1.2, 1.375, 1.55, 1.725 y 1.9; ajustes −500 / 0 / +300 kcal; reparto 25/25/50, 20/30/50 y 25/25/50; tolerancias de energía (5 %).
- **Corregido:** `PlanTratamientoFacade.guardar` exige ahora piso de 1500 kcal para hombres y 1200 para mujeres (sin sexo, 1200), con tope de 8000. Antes el piso era 500. `PlanAlimenticio.margenMacro` pasa de 10 % a 5 % (mínimo 2 g). `ConsultaFacade` ajusta los rangos de medidas para adultos: peso 20–300 kg, talla 1.00–2.30 m, grasa 3–60 %, masa muscular menor que el peso y ≤ 300 kg, grasa visceral 1–59, agua 40–75 %, cintura y cadera 40–200 cm. Chayote y flor de calabaza pasan a 1/2 taza cocida. Una alergia a «calabaza» excluye calabacita, chayote y flor de calabaza.
- **Derivación del asistente:** se agregan urgencias (dolor de pecho, no puedo respirar, desmayo, sangrado, fiebre), celiaquía, gastritis, reflujo, acidez, anemia, insulina, hipoglucemia, azúcar en la sangre, ayuno y adelgazar o bajar de peso rápido. La gestión de citas reconoce «adelantar mi cita» y «posponer». **«Estrenimiento» no estaba mal:** la normalización quita la ñ y el término ya coincide con «estreñimiento».
- **Ya existía:** la advertencia de restricciones sin alimento en el catálogo (gluten, mariscos, frutos secos) aparece en la revisión del catálogo SMAE (HU-26).
- **Nuevo, sin pantalla:** `CalculosNutricion.advertenciasMacros` devuelve los macros fuera de AMDR (proteína 10–35 %, lípidos 20–35 %, hidratos 45–65 %). Falta mostrar la advertencia en el plan.
- **Pruebas.** `probar-validaciones.ps1` (con `-ServletApi` de Payara): 22, 5, 22, 21 y 8 comprobaciones correctas. `probar-asistente-whatsapp.ps1`: 102. `probar-dieta-ia.ps1`: 66. `probar-platillos-ia.ps1`: 60. `GeneradorPlanesTest` cambió sus valores de margen de 10 % a 5 %, y sus nuevas comprobaciones son de calabaza y AMDR.
- **Pendiente con el nutriólogo:** medidas de nopal, brócoli, quelites y arroz (1/4 taza) contra la tabla IMSS; si el queso Oaxaca se libera para intolerancia a la lactosa; la lista de preparaciones regionales (todavía no hay recetario); respuesta de urgencia con «llame al 911» (hoy solo deriva a una persona); validación del cierre de consulta con los apartados obligatorios; ajustes adicionales en lenguaje natural.
- **Riesgos de este cambio:** los planes guardados con meta entre 500 y el nuevo piso ya no se pueden volver a guardar; las mediciones existentes fuera de los nuevos rangos se rechazan al editarse. Conviene revisarlos antes del despliegue.
- **Límites declarados por el nutriólogo:** rangos pensados para adultos. Niños requieren otros estándares.

## Pendientes de la validación clínica, segunda ronda (3 de diciembre de 2026)

- **Urgencias en el asistente.** `DetectorTemasClinicos.esUrgencia` y `DecisionAsistente.derivarUrgencia` responden primero con «llama al 911 o acude a urgencias» y luego derivan a una persona. La regla corre antes que cualquier otra, también en modo siempreIa, que antes nunca derivaba. Pruebas: dos comprobaciones nuevas en `AsistenteWhatsappTest` (modo normal y siempreIa).
- **Cierre de consulta.** `ConsultaFacade.guardar` no cierra una consulta sin motivo, diagnóstico, intervención y monitoreo; actividad física y signos pueden decir «sin datos». Se verificó por compilación, no con una prueba Java, porque requiere base; falta comprobarlo en navegador.
- **Aviso AMDR en el plan.** Al guardar el plan, `ExpedienteBean.guardarPlanTratamiento` muestra una advertencia por macro fuera de rango. Es una advertencia, no un bloqueo. Se agregó `Mensajes.advertencia` (severidad WARN).
- **Medidas SMAE (nopal, brócoli, quelites, arroz).** No cambiadas. Intenté leer la tabla del IMSS: el PDF de la Cartera supera el límite de descarga y la guía 225GRR redirige a una página de mantenimiento. No hay copia local. Falta la fuente o un archivo del consultorio para confirmarlas.
- **Queso Oaxaca para intolerancia a la lactosa.** Sin cambio. El nutriólogo propuso liberarlo caso por caso; no hay mecanismo por paciente. Pendiente de decisión suya.
- **Recetario de preparaciones regionales.** Sin cambio. Requiere contenido validado por el nutriólogo y un modelo nuevo; no se inventó contenido.
- **Despliegue local.** `desplegar-local.ps1` compiló, desplegó en Payara y verificó la página pública. Copia: `.cache/despliegues/20261203-080417-797`. No se hizo recorrido de navegador de la advertencia AMDR ni del cierre de consulta.
- **Pruebas.** Validaciones 22, 5, 22, 21 y 8 correctas. Asistente WhatsApp: 104. EJB y WAR compilados con JDK 17 sin errores.

## Plantillas de WhatsApp para recordatorios (HU-33) del 3 de diciembre de 2026

- **Cambio.** `AgendaWhatsapp.enviarRecordatorio` manda el recordatorio de 24 h y 1 h como texto libre si el paciente escribió en las últimas 24 h. Fuera de esa ventana usa una plantilla aprobada: `WhatsappClient.enviarPlantilla` (Meta, tipo `template` con idioma y una variable `{{1}}`) o `TwilioClient.enviarPlantilla` (ContentSid y ContentVariables). Nuevas claves: `nutricion.whatsapp.plantillaRecordatorio24`, `plantillaRecordatorio1` e `idiomaPlantilla` (por omisión `es_MX`).
- **Pruebas.** `scripts/probar-asistente-whatsapp.ps1`: 99 comprobaciones correctas, incluidas dos de plantilla contra servidores HTTP ficticios. `scripts/probar-agenda-whatsapp.ps1`: 26 comprobaciones del flujo de citas correctas. Compilación con JDK 17.
- **Pendiente.** Aprobar las dos plantillas en Meta o Twilio y probarlas con cuenta real. Mientras no existan, los recordatorios fuera de la ventana no llegan, como antes.

## Revisión de aislamiento (HU-05) del 3 de diciembre de 2026

- **Código.** Se revisaron las consultas y búsquedas por id de los servicios. Los métodos que la web expone reciben el consultorio o el paciente ya acotado (`ConversacionFacade.marcarAtendida` y `mensajes`, `PacienteFacade.eliminar`, `UsuarioFacade.desbloquear`). `PlanTratamientoFacade.eliminar` no tiene llamadas. No se encontró un camino sin filtro desde la interfaz.
- **Recorrido en navegador.** `alcance-20261129/recorrido.js` quedó desfasado: el enlace de registro ahora dice «Registra tu consultorio» y la tabla de horarios cambió. Con esos dos ajustes en una copia de prueba, pasaron 7 comprobaciones y se detuvo en «La tabla de horarios ofrece el segundo bloque». No se llegó a la prueba de aislamiento.
- **Limpieza.** Se retiraron por SQL solo los consultorios ficticios creados por las corridas (`QA Consultorio 1796304459974`, `QA Intrusion` ×2) con sus cuentas de administración. Antes se contaron sus filas: solo había cuentas. La base quedó con el consultorio principal. `FixtureNutricion` no está en el repositorio.
- **Prueba de intrusión.** Con un consultorio B ficticio registrado desde la interfaz, su administrador abrió `expediente.xhtml?id=1`, `?id=5`, `lista.xhtml` y `agenda.xhtml` en el puerto 8080. Las cuatro respondieron HTTP 200 sin datos del consultorio principal: la comparación del HTML completo con los nombres de esos pacientes dio `false`. El expediente queda vacío porque `ExpedienteBean` carga al paciente solo si pertenece al consultorio activo. Una lectura inicial marcó falsamente un fallo al comprobar un texto genérico; se corrigió con la comparación de datos.
- **Segunda corrida.** Mismo consultorio B ficticio, en el puerto 8080: `pagos/pendientes`, `conversaciones/lista`, `expediente?id=1&cita=1`, `expediente?id=5&cita=1` y `dashboard` respondieron HTTP 200 sin datos del consultorio principal. Después se borró el consultorio B con su cuenta.
- **Archivos adjuntos.** Con datos ficticios insertados por SQL (un adjunto por consultorio, en la carpeta de adjuntos del dominio), el administrador del consultorio B abrió `/archivo` de su propio adjunto (HTTP 200, `text/plain`) y recibió 404 por el del consultorio principal. Después se retiraron ambos adjuntos, sus archivos, el paciente, la cuenta y el consultorio ficticios. La base no tiene adjuntos.
- **Pendiente de HU-05.** Ninguno en código ni en QA local: las rutas de expediente, agenda, pagos, mensajes, dashboard y adjuntos quedaron verificadas en el puerto 8080.

## Rediseño de las cinco pantallas públicas del 3 de diciembre de 2026

- **Inicio** conserva el diseño aprobado, con los accesos a la reserva y a Mi cita, el recorrido en tres pasos y la fotografía optimizada en WebP. **Agendar cita** organiza la elección de horario, los datos y el código de reserva. **Portal del paciente** distingue su código del de la cita y presenta las acciones y la evolución. **Mi cita** reúne el código, el estado y sus acciones. **Acceso del nutriólogo** mantiene visibles la recuperación y el registro.
- **Confirmación en el portal.** La gráfica de una sola serie activaba una leyenda que el estilo ocultaba. jqPlot intentaba mover ese elemento y bloqueaba la cola AJAX de PrimeFaces. Se retiró la configuración de leyenda de esas gráficas en `PortalPacienteBean.java` y se conservaron sus datos y estilos.
- **Compilación y despliegue.** Ant compiló el EAR raíz con JDK 17 y Payara 5.2022.3 desplegó `.cache/despliegues/20261203-010502-275`. `NutricionMySQLPool` pasó el ping. Las siete suites sumaron 373 comprobaciones Java. La base del cambio es `d3390a3`, que ya incluye `300ea1b` con la corrección del sondeo de Mensajes, confirmaciones por Twilio y preferencias en dieta. Se conservaron las notas del equipo y de la auditoría.
- **Edge.** Pasaron 40 comprobaciones de Inicio y 11 de las otras cuatro vistas, con foco de teclado, navegación actual y anchos de 320 a 1440 px según la vista. El selector de `.cache/portada-publica-20261203/comparar.html` abrió las cinco opciones con capturas de 390 px (Samsung simulado) y 1440 px (escritorio), y cada enlace a Payara respondió HTTP 200.
- **Recorrido ficticio.** El registro de QA comprobó el acceso válido e inválido, la validación y el guardado de la reserva, los dos códigos, el peso e IMC en el portal, la confirmación con clic y Enter y el cierre del portal. El PDF de la prueba mostró las dos gráficas con sus títulos y ejes en una hoja A4. Mi cita rechazó un código inválido, mostró la cita confirmada y conservó su estado al rechazar la cancelación. Al aceptarla, guardó `CANCELADA` en MySQL. Se verificó la retirada de los datos ficticios. Los registros están en `edge-flujos-publicacion.log` y `edge-flujos-teclado.log` en la misma carpeta local del comparador.

## Simplificación del código, primera fase (limpieza segura) del 2 de diciembre de 2026

Pedido del usuario: simplificar el código sin perder funciones y que sea fácil de entender y explicar. Se eligió **limpieza segura**: no se cambian clases, nombres usados por las vistas EL, base de datos ni comportamiento.

- **Retirado (sin llamadas en código ni vistas):** `ConsultaFacade.ingresosDelMes`, `CatalogosBean.getTiposAlergia`, y `AbstractFacade.edit` y `findAll`.
- **Unificado en `PlatillosIa`:** la llamada a la IA con reintento (una sola sobrecarga), `tiempoDe` (antes duplicada en `DietaIa`) y `exigirAplicable` (el rechazo de ajustes repetido en `DietaIaService` y `PlatillosService`).
- **Se conserva:** el filtro de alérgenos (`Platillos`), la validación de la IA, los callbacks obligatorios (`ArchivoFacade`, `VersionEstilos`) y los nombres de las pruebas.
- **Pendiente:** `ExpedienteBean` (1 120 líneas), `DietaIa`, `AgendaWhatsapp`, `CitaFacade` y `ConsultaFacade`. La siguiente fase reorganiza esos archivos.

Verificación: compilación de los 125 archivos Java del EJB y el WAR con JDK 17, sin errores. Pasaron las siete suites: validaciones 93, dieta IA 66, platillos IA 60, Calendar 20, confirmaciones 9, asistente WhatsApp 83 y agenda WhatsApp 26 nuevas. No se desplegó ni se probó en navegador porque no cambian vistas ni base de datos. El informe de Word quedó actualizado en `C:\Users\Cristian Hernández\Downloads\NutriVida - Avance y resumen.docx`.

Línea base de pruebas (scripts con `-Jdk "C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot"`, `-Payara C:\Tools\sistema_nutricion-entorno\payara5` y `-ServletApi` con el JAR de Payara): `scripts/probar-validaciones.ps1`, `probar-dieta-ia.ps1`, `probar-platillos-ia.ps1`, `probar-calendario-google.ps1`, `probar-confirmaciones.ps1`, `probar-asistente-whatsapp.ps1` y `probar-agenda-whatsapp.ps1`.

## Auditoría de cumplimiento del 2 de diciembre de 2026

- `main` y GitHub coincidieron en `0d0595e1da3a5e36ba1d4bfa207b439226ef512d`. Ant `clean dist` con JDK 17 compiló el EAR y pasaron 366 comprobaciones Java. Payara ya servía el despliegue `.cache/despliegues/20261202-232145-693` en 8080. Siete rutas públicas respondieron 200, las vistas privadas comprobadas redirigieron al acceso sin sesión y el pool JDBC pasó el ping. La consulta de metadatos de MySQL, de solo lectura, contó 21 tablas. El despliegue se conservó durante la auditoría.
- La matriz publicada registra 28 HU probadas en local y 16 parciales. La inspección de `FiltroAcceso` y la vista **Mensajes** detectó una regresión que reabre HU-02: el sondeo cada cuatro segundos cuenta como actividad y puede impedir la caducidad por inactividad. Una prueba focalizada con sesión ficticia reprodujo la actualización indebida. Las pruebas vigentes cubren los sondeos de Inicio y recordatorios. Balance de la auditoría: 27 probadas en local y 17 abiertas si se incluye esa regresión. El recorrido previo de Edge comprobó Mensajes, su filtro y el sondeo con un consultorio ficticio (`.cache/revision-continuacion/sync-0d0595e-20261202-232002/edge-mensajes.log`).
- WhatsApp: quedan plantillas aprobadas para los avisos de 24 h y 1 h fuera de la ventana de conversación, y el recorrido del webhook hasta MySQL con un canal autorizado. Hay que validar primeros contactos, concurrencia del apartado, vencimiento, confirmación, reprogramación, cancelación, avisos y derivación. El temporizador omite al paciente sin conversación anterior y conserva las marcas de aviso al mover una cita. La confirmación pública por WhatsApp sigue usando Meta aunque el asistente se configure con Twilio.
- Cierre funcional: verificar el aislamiento de las funciones nuevas (HU-05), acreditar la entrega real de la confirmación (HU-21), validar notas y fórmulas con OSMO (HU-10 y HU-22) y completar la revisión de SMAE, restricciones, tolerancias, ajustes sucesivos y preparaciones oaxaqueñas (HU-25 a HU-27 y HU-29).
- Cierre académico y operativo: actualizar el modelo y el diccionario a las 21 tablas, sincronizar los diagramas, el manual y la documentación de integraciones con el código, y reunir las evidencias de HT-01 a HT-09. El anteproyecto de OSMO incluye el **acta de entrega** en las páginas 16 y 21. Queda acreditar la aceptación por OSMO, el despliegue de producción con respaldo, las integraciones en ese ambiente y la capacitación. El arranque de producción debe impedir la creación automática de la cuenta y los datos de demostración.

## Evolución y gráficas completas del expediente del 2 de diciembre de 2026 (HU-09)

- **Cambios locales en el expediente.** `ExpedienteBean.java` y `vistas/pacientes/expediente.xhtml` agregan **Talla (m)**, **Grasa visceral** y **Agua corporal (%)** a las cuatro gráficas existentes (**Evolución de Peso (kg)**, **Evolución de IMC**, **% Grasa Corporal** y **Masa Muscular (kg)**). Las siete usan el mismo filtro por fechas, numeran dos consultas del mismo día (`dd/MM/yy (2)`), omiten mediciones vacías sin introducir ceros y muestran el aviso «Sin datos de … en este rango.» cuando faltan mediciones en el intervalo.
- **Compilación y despliegue.** Ant compiló el EAR raíz con JDK 17 sobre el corte `1ff32bf` y los cambios locales del panel y NetBeans. Payara 5.2022.3 desplegó `.cache/despliegues/20261202-205344-147` (`sistema_nutricion` activo, 5,035 ms). La portada e `index.xhtml` respondieron HTTP 200, `NutricionMySQLPool` pasó el ping y se conservó `config/nutrivida-calendar.properties`.
- **Pruebas.** `scripts/probar-validaciones.ps1` pasó 93 comprobaciones Java (22 de pacientes, 5 de macros, 20 de plan alimenticio, 21 de horarios por bloque, 19 de defectos de QA y 6 de actividad de sesión). En Edge, `.cache/revision-continuacion/evolucion-graficas/verificar.py --despues` pasó 8/8: siete gráficas en escritorio y Samsung simulado de 390 px sin desborde horizontal, valores guardados en las tres series nuevas, omisión de mediciones vacías, dos consultas del mismo día, intervalo de un solo día, historial previo con avisos sin ceros en las tres series nuevas, rango sin consultas con siete avisos, recuperación completa con **Limpiar** y retiro del consultorio, expediente y cuatro consultas ficticias. La comparación lado a lado de antes y después en Samsung simulado quedó en `.cache/revision-continuacion/evolucion-graficas/comparar.html`.
- **Matriz de entrega.** HU-09 pasa a **Probada en local**. El recuento queda en **28 historias probadas en local, 10 parciales y 6 pendientes** (`docs/UNIDAD_4_REVISION_Y_ENTREGA.md`).

## Arranque de Calendar y cierre de citas del 2 de diciembre de 2026

- **Arranque en Windows.** **Run** del EAR raíz en NetBeans y `scripts/desplegar-local.ps1` ejecutan el instalador antes de desplegar. El instalador busca en Descargas un `client_secret_….json` que coincida con la URL del dominio local. Si hay una configuración previa, conserva el archivo y la clave. Cuando el IDE apunta al puerto de un Payara ya iniciado, se usa el dominio de ese proceso. Al compañero le queda autorizar su Gmail en **Horarios**. Pasaron 11 comprobaciones del instalador y su paso de Ant con archivos ficticios. El despliegue local conservó el archivo privado byte por byte. La primera comprobación visual de **Run** en NetBeans se detuvo con Esc antes de pulsar el botón.
- **Cierre de consulta.** **Agenda → Atender** abre el expediente con la cita elegida. Desde el expediente se propone una cita del día si es la única activa y ya pasó su hora. Si hay varias, se puede elegir una o dejar la consulta sin cita. Guardar un borrador conserva el estado. Cerrar con el cobro registrado marca como **Completada** la cita vinculada en la misma transacción. La prueba original reprodujo **Confirmada** después del cierre. En Edge, con la corrección, se verificaron el rechazo sin cobro, la conservación al guardar el borrador, ambos accesos al cierre, la selección ambigua y que la cita futura quede confirmada. Se retiraron los registros ficticios.
- **Matriz de entrega.** HU-16 y HU-19 quedan probadas en local con el recorrido real de Calendar. HU-09 queda parcial hasta confirmar con OSMO el alcance de las gráficas. El recuento es de 27 historias probadas en local, 11 parciales y 6 pendientes.

## Enlace del paciente y vínculo real de Calendar del 2 de diciembre de 2026

El enlace **Agregar a mi Google Calendar** conserva el título, el horario y la dirección del consultorio. El código de gestión queda en NutriVida y sirve para consultar o cancelar la cita en **Mi cita**.

- Ant compiló el EAR raíz con JDK 17. Payara 5.2022.3 desplegó `20261202-195244-324`, la portada respondió HTTP 200 y `NutricionMySQLPool` pasó el ping. Pasaron 20 comprobaciones Java de Calendar. En Edge, **Reserva** y **Mi cita** generaron el mismo evento sin el código de gestión. Se retiraron el consultorio, el paciente y la cita ficticios de ese recorrido.
- El titular confirmó que Calendar funciona en su cuenta. Payara registró el vínculo y un ciclo automático sin errores. Una reserva ficticia de NutriVida se publicó en el calendario principal como **Consulta NutriVida**, con visibilidad privada y en el horario elegido.
- Un evento ocupado ficticio de Google se importó por el temporizador de Payara. Se comprobó que el mismo turno desapareció de la reserva pública. En una repetición con Edge se comprobó también el bloque **Ocupado · Google Calendar** en la agenda y su intervalo exacto. Se retiraron los eventos y los registros de ambos recorridos. En cada uno se comprobó que el bloqueo desapareció y el turno volvió a ofrecerse.

## Configuración local de Google Calendar del 2 de diciembre de 2026

`scripts/configurar-calendario-google.ps1` toma el JSON de un cliente OAuth web guardado fuera del repositorio. Comprueba que contiene el retorno exacto y prepara `config/nutrivida-calendar.properties` en el dominio de Payara con permisos privados de Windows. Genera la clave de 32 bytes la primera vez y la conserva al actualizar el secreto del mismo cliente. Las instalaciones con propiedades JVM mantienen su configuración. La aplicación lee el archivo al abrir Horarios y al sincronizar, así que cargarlo después de desplegar esta versión no requiere reiniciar Payara.

- **Pruebas.** El script pasó comprobaciones de permisos, idempotencia, conservación de la clave y rechazo de un retorno ausente, otro cliente o configuración JVM previa. Java leyó el archivo que generó PowerShell. Pasaron 19 comprobaciones de Calendar con credenciales y proveedor ficticios. Ant compiló el EAR y Payara desplegó `20261202-193431-187`; la portada respondió HTTP 200.
- **Cliente personal configurado.** El usuario indicó el JSON de su proyecto de Google Cloud. El script lo aplicó al dominio local con retorno `http://localhost:8080/sistema_nutricion-war/api/google/callback`. Se comprobaron los permisos privados y que **Vincular Google Calendar** aparece en Horarios. El vínculo posterior queda documentado arriba.

## Corrección de Inicio y del menú del 2 de diciembre de 2026

Con el CSS anterior, Edge reprodujo el logo sobredimensionado y el nombre del usuario pegado al rol. Las plantillas pública y privada ahora usan una URL cuya versión se calcula con el contenido de la hoja de estilos al desplegar. El panel usa **Inicio**, limita el logo a 34 px, alinea los iconos a 20 px, conserva el nombre y el rol en líneas separadas en escritorio y móvil, y distingue «1 expediente registrado». La tarjeta explica qué significa «Pacientes activos».

- **Comprobación.** Ant compiló el EAR con JDK 17. Payara desplegó la copia expandida `20261202-191045-778`, la portada respondió HTTP 200 y el pool de MySQL pasó el ping. Hubo 21 comprobaciones de Edge en escritorio y Samsung simulado de 390 px. Se verificó la coincidencia entre la versión de la URL y el CSS servido, el nombre y el rol visibles, el tamaño de iconos, el singular y la navegación entre Inicio, Pacientes, Citas y Horarios. El consultorio ficticio y su paciente se retiraron al terminar. La comparación está en `.cache/ui-panel/comparar.html`.
- La corrección del panel quedó desplegada en local sobre `6cb41bc`. El enlace del paciente y el vínculo del consultorio se verificaron en el avance posterior.

## Sincronización de main y revisión de cierre del 2 de diciembre de 2026

Git avanzó `main` de `743f921` a `6cb41bc661bda5e077f705c6f64a0d11b0ec2ea2` con cinco commits y confirmó el mismo SHA en `origin/main`. Se conservaron las ediciones preexistentes en continuidad y en la configuración local del WAR. El corte incorpora un menú privado renovado, el botón para agregar la cita al calendario del paciente, la sincronización asíncrona al reservar o cancelar, la cuenta y el estado de Calendar visibles en Configuración de agenda, comentarios en español y las guías `docs/GUIA_EXPOSICION.pdf` y `docs/ESTRUCTURA_Y_ARCHIVOS.pdf`.

- **Comprobación local.** En una copia del commit, Ant construyó el EAR raíz con JDK 17 y pasaron 316 comprobaciones Java: 93 de validaciones, 15 de Calendar, 9 de confirmaciones, 83 del asistente, 56 de dieta con IA y 60 de platillos con IA. Las pruebas de integración usaron proveedores ficticios. El nuevo EAR quedó compilado; su despliegue y la prueba de los enlaces nuevos en navegador con una cuenta real siguen pendientes.
- **Alcance.** Quedan 25 historias probadas en local, 13 parciales y 6 pendientes al aplicar el criterio de gráficas de la HU-09. Faltan el repertorio oaxaqueño (HU-29) y el flujo completo de citas y recordatorios dentro de WhatsApp (HU-30 a HU-34). Siguen pendientes la validación de Calendar, correo y WhatsApp con cuentas autorizadas, la revisión clínica y de aceptación con OSMO, la capacitación y el despliegue con respaldo de producción.
- **Privacidad en Calendar.** La revisión encontró que `EnlaceCalendario` incluía el código de gestión en la descripción del evento. La corrección y sus pruebas se documentan al principio de este archivo.
- **Prueba reportada por el usuario.** El botón para agregar la cita al Google Calendar del paciente funcionó en su recorrido.
- **Configuración de Calendar del consultorio.** En esta primera revisión de **Horarios** faltaba configurar el cliente OAuth. El avance local posterior dejó el cliente configurado con el retorno `http://localhost:8080/sistema_nutricion-war/api/google/callback`.

## Revisión del alcance y las 44 historias del 2 de diciembre de 2026

Se contrastaron los criterios de aceptación del README, la matriz de entrega y el código de `main`. GitHub respondió con el mismo commit `743f9218fdfd78088abde1e590e9b41182b933cc`. La matriz publicada registra **26 probadas en local, 12 parciales y 6 pendientes**. Al contar como parcial la HU-09 por su criterio de una gráfica por indicador, el resultado de esta revisión es **25 probadas en local, 13 parciales y 6 pendientes**. El expediente grafica peso, IMC, grasa corporal y masa muscular con filtro por fechas. Talla, grasa visceral y agua se capturan en la consulta y carecen de gráfica propia en Evolución. Confirmar con OSMO si las cuatro gráficas cubren el alcance acordado.

- **Funciones pendientes.** HU-29 requiere repertorio oaxaqueño y una preferencia regional al generar. HU-30 a HU-34 requieren consultar disponibilidad y agendar dentro de WhatsApp, crear apartados y confirmarlos en dos pasos, enviar recordatorios de 24 h y 1 h, y reprogramar o cancelar dentro del chat. La agenda ya libera apartados vencidos. El asistente actual orienta, comparte el enlace de reserva y deriva cambios o cancelaciones a una persona.
- **Funciones parciales.** HU-05 requiere verificar el aislamiento de las funciones nuevas. HU-10 y HU-22 requieren validar las notas y fórmulas con OSMO. HU-16, HU-19 y HU-21 requieren cuentas autorizadas de Calendar y de los canales de confirmación. HU-25 a HU-27 requieren validar catálogo, tolerancias, restricciones y ajustes con el consultorio. HU-35, HU-36 y HU-40 requieren comprobar webhook, panel y bandeja con una cuenta autorizada de WhatsApp y repetir su recorrido en navegador. La notificación push de HU-36 es opcional. Existe una prueba previa de dieta con una IA real en desarrollo.
- **Diferencias de alcance y documentación.** El manual conserva el acuerdo anterior que dejaba fuera el asistente y los ajustes por texto. El código actual ya incluye la derivación, la bandeja, el simulador y los ajustes con IA. La arquitectura también describe la IA como prevista. La portada promete planes según preferencias como el vegetarianismo. El expediente guarda preferencias y alimentos que disgustan, pero el generador todavía no usa esos campos automáticamente. Para el cierre técnico quedan por comprobar la aceptación con OSMO, el despliegue y respaldo de producción, las integraciones reales y la capacitación.
- **Comprobación en Windows.** Pasaron 316 comprobaciones Java: 93 de validaciones, 15 de Calendar, 9 de confirmaciones, 83 del asistente, 56 de dieta con IA y 60 de platillos con IA. Payara respondió HTTP 200 en portada, acceso, registro, reserva, Mi cita, portal y recuperación. El panel respondió HTTP 302 sin sesión y `NutricionMySQLPool` pasó el ping. Se verificó que el HTML de la reserva omite `role="status"` en el resumen. Se usaron proveedores ficticios donde correspondía y no se crearon registros en la comprobación HTTP.

## HU-30 a HU-34 del 2 de diciembre de 2026 (agendar, cambiar y cancelar por WhatsApp)

- **Flujo.** `AgendaWhatsapp` (EJB) atiende los mensajes de un paciente registrado antes de la decisión habitual del asistente. «Agendar» ofrece días y horas numeradas; la cita nace APARTADA con el plazo del consultorio y se confirma con SÍ (HU-30 a HU-32). «Cambiar» mueve la cita con `CitaFacade.guardar` y «cancelar» pide confirmación (HU-34). El paso del flujo vive en `ConversacionWhatsapp` (`etapa_cita`, `cita_en_curso`, `opciones_cita`, `expira_etapa`).
- **Recordatorios (HU-33).** `ProgramadorRecordatorios` llama a `AgendaWhatsapp.recordatorios` cada minuto. 24 h antes pide SÍ/NO; 1 h antes avisa si la cita sigue confirmada. Las marcas `Cita.avisoWa24` y `Cita.avisoWa1` evitan envíos repetidos.
- **Reglas puras.** `asistente/FlujoCitasWa` decide intención (reagendar > cancelar > agendar), SÍ/NO y opción numerada. Lo clínico y «hablar con alguien» se revisan antes, como antes.
- **Decisiones.** El estado previo a la confirmación es APARTADA (no PENDIENTE, porque el plazo solo existe para apartadas). Un número sin paciente registrado sigue derivándose a una persona.

Verificación: `scripts/probar-agenda-whatsapp.ps1` compila el EJB completo, pasa 26 comprobaciones nuevas de intención y respuestas y las 83 del asistente. Ant `BUILD SUCCESSFUL` y `scripts/desplegar-local.ps1` desplegó en `.cache\despliegues61202-221645-218` con «successfully deployed» (sin errores de consultas con nombre). **No se probó de punta a punta** con la base de datos ni con Meta; los avisos «Duplicate foreign key» del log ya eran conocidos. Queda por hacer: prueba con MySQL y un webhook simulado, y plantilla aprobada para los recordatorios fuera de la ventana de 24 h. La matriz registra **28 probadas, 16 parciales y 0 pendientes**.

## HU-29 y HU-36 del 2 de diciembre de 2026

- **HU-29 (cocina oaxaqueña, parcial).** `CatalogoSmae.Alimento` suma seis ingredientes regionales (quelites, chayote, flor de calabaza, mango, queso Oaxaca y chapulines) marcados con `regional()`. El queso Oaxaca se excluye con «lácteos», «leche», «lactosa» o «queso». En el paso de dieta, la casilla **Preferir cocina oaxaqueña** (`ExpedienteBean.preferirRegional`) fija el estilo `AjustesPlan.ESTILO_REGIONAL`, que la IA recibe en la petición y que se conserva en el chat de ajustes. No cambia equivalentes, kcal ni medidas. **Las medidas de los seis ingredientes son provisionales** y deben validarse con el nutriólogo.
- **HU-36 (aviso en el navegador, parcial).** `recordatorios.xhtml` publica el contador de conversaciones pendientes en cada sondeo de 30 s. `NutriVida.avisosWhatsapp` (en `utilidades.js`) muestra una notificación del navegador cuando el número sube, si el usuario concedió el permiso con el botón «Avisarme en este navegador». Solo funciona con el panel abierto: no es Web Push con la pestaña cerrada.

Verificación: `scripts/probar-dieta-ia.ps1` 66 correctas (56 anteriores y 10 nuevas de HU-29); `scripts/probar-platillos-ia.ps1` 60; `scripts/probar-asistente-whatsapp.ps1` 83; `scripts/probar-validaciones.ps1` con `-ServletApi` pasó hasta su última suite. Ant `BUILD SUCCESSFUL` y `scripts/desplegar-local.ps1` desplegó en `.cache\despliegues\20261202-215950-396` con el portable de Payara en 8081 (HTTP 200). **No se probó en navegador** ni la notificación ni la casilla: queda pendiente. La matriz registra **28 probadas en local, 11 parciales y 5 pendientes**.

## Corrección de los defectos de QA pendientes del 2 de diciembre de 2026

Se corrigieron los cinco hallazgos de la revisión de código del 29-11 que seguían abiertos (ver «Revisión integral de QA»). Antes se bajaron de `origin/main` los commits del equipo hasta `60df810`, con el asistente de WhatsApp, los platillos y la dieta con IA.

- **Citas apartadas que nunca vencían.** Al guardar o cambiar una cita a **Apartada**, `CitaFacade` fija `expiraApartado` con `minutosExpiracionApartado` del consultorio (15 por omisión); editar una cita que sigue apartada no reinicia el plazo y cualquier otro estado lo retira. `ProgramadorRecordatorios`, cada minuto, llama a `liberarApartadosVencidos`, que cancela las apartadas vencidas y libera el turno. Las apartadas anteriores sin plazo vencen a partir de su `fechaRegistro`. La consulta del temporizador lee de la base (`eclipselink.refresh`) para no usar un plazo viejo de la caché. Es la base que necesitarán HU-31 y HU-32; esas historias siguen pendientes por el flujo de WhatsApp.
- **Borrador que completaba la cita.** `ConsultaFacade.guardar` solo marca la cita **Completada** al cerrar la consulta. Rechaza registrar una consulta sobre una cita cancelada o con ausencia, o sobre una cita que ya tiene otra consulta. La interfaz actual no liga consultas con citas (solo los datos de muestra), así que este caso se verificó con pruebas Java y revisión de código, no en Edge.
- **Eliminar un paciente borraba sus pagos.** `Pago.paciente` y `Pago.consulta` son opcionales y `pagos` ganó `fecha_consulta`. Al eliminar el expediente, `PagoFacade.desvincularDelPaciente` conserva el cobro sin paciente ni consulta, así que los ingresos pasados no cambian. **Pagos registrados** lo muestra como «Paciente eliminado», sin datos personales. `MigracionPagos` quita el `NOT NULL` de las dos columnas al desplegar (EclipseLink no lo hace) y copia la fecha de consulta en los pagos existentes.
- **La reserva revelaba si un correo ya era paciente.** El correo o teléfono de un paciente con el otro dato distinto, y la segunda reserva con cita próxima, responden con el mismo mensaje (`ContactoReservaException`). Tras 3 rechazos por contacto en 10 minutos, la sesión debe esperar (`LimiteIntentos`). Es una mitigación elegida por el usuario: rechazar sigue siendo distinto de aceptar y el límite es por sesión. Eliminarlo del todo requiere confirmar la reserva por correo.
- **`PROJECT_STAGE`** quedó en `Production` en `web.xml`.

Verificación: Ant `BUILD SUCCESSFUL` y despliegue en `C:\Tools\sistema_nutricion-entorno\despliegues\20261202-105933` (HTTP 200 en 8081 y ping de `NutricionMySQLPool`). `server.log` registró la migración de `pagos` y «Se copió la fecha de consulta en 4 pagos»; MySQL mostró `paciente_id`, `consulta_id` y `fecha_consulta` nulables y 21 tablas. En Java pasaron 93 validaciones (19 nuevas de `DefectosQaTest`), 83 del asistente, 60 de platillos y 56 de dieta con IA; los scripts del equipo requieren `-Payara C:\Tools\sistema_nutricion-entorno\payara5`. En Edge pasaron 18/18 (`defectos-qa-20261202/verificar.js`): pago conservado e ingresos de $350 sin cambio al eliminar al paciente, apartado con plazo de 15 minutos que oculta el turno, liberado por el temporizador en menos de 90 s, mensaje neutro, bloqueo al cuarto intento y reserva correcta en otra sesión. La regresión de cobro al cerrar pasó 10/10. El primer intento falló porque la prueba venció el plazo con SQL directo y el temporizador leía la caché; se corrigió con la lectura desde la base. Se limpiaron los consultorios ficticios y la base volvió a 1 consultorio, 5 pacientes, 10 citas, 4 consultas y 4 pagos ($1450). Evidencia en `.cache/revision-continuacion/defectos-qa-20261202/`.

## Cobro obligatorio al cerrar la consulta del 29 de noviembre de 2026

El usuario decidió que el pago parcial no corresponde a la práctica del consultorio: el paciente puede no regresar. Regla nueva: el cobro solo es **Pendiente** mientras la consulta está en curso, y una consulta concluida siempre tiene su pago.

- `EstadoPago` quedó con `PAGADO` y `PENDIENTE`. Al desplegar, `MigracionPagos` llama a `PagoFacade.retirarEstadoParcial`, que convierte cualquier `PARCIAL` en `PENDIENTE` con SQL nativo antes de leer entidades.
- `ConsultaFacade.guardar` rechaza **Cerrar consulta** si el cobro no está **Pagado** con monto mayor a cero.
- **Pagos → Cobros por liquidar** lista los cobros pendientes de consultas en curso (ya no exige `cerrada = true`), y `liquidarPago` los liquida.
- Si el cobro se liquidó en Pagos mientras el expediente seguía abierto, guardar o cerrar desde ese expediente conserva el pago: la copia sin `fechaPago` toma los datos del cobro registrado.
- El diálogo de cierre, la ayuda de Pagos, el README y el manual describen la regla.

Verificación: Ant `BUILD SUCCESSFUL` y despliegue en `C:\Tools\sistema_nutricion-entorno\despliegues\20261129-134035`, con HTTP 200. Pasaron 74 validaciones Java y 10/10 comprobaciones en Edge (`cobro-al-cerrar-20261129/verificar.js`): solo dos estados, rechazo al cerrar pendiente o sin monto, cobro en curso liquidado desde Pagos con el expediente abierto, e ingresos de $400 y $900. Para la migración, un borrador ficticio se marcó `PARCIAL` en MySQL; al redesplegar, `server.log` registró «1 cobros parciales pasaron a pendientes» y la fila quedó `PENDIENTE`. Se limpiaron dos consultorios ficticios y la base volvió a 1 consultorio, 5 pacientes, 10 citas, 4 consultas y 4 pagos. Evidencia en `.cache/revision-continuacion/cobro-al-cerrar-20261129/`.

## Corrección de los cinco defectos de QA del 29 de noviembre de 2026

- **Cobro por omisión.** `Consulta.estadoPago` inicia en `PENDIENTE`. Un borrador con monto ya no crea un `Pago` ni suma ingresos. Al cerrarlo aparece en **Pagos** y suma al liquidarse.
- **Pestaña del expediente.** Cada formulario de las pestañas registra `<f:event type="preValidate" listener="#{expedienteBean.recordarPestana}">`. El método localiza el `Tab` que contiene el formulario y fija `tabActivo` antes de validar, así que un error de validación se muestra en su pestaña (consulta, cálculo, archivos, etc.).
- **Historial de planes de tratamiento.** `PlanTratamientoFacade.guardar` siempre agrega un registro (`id` y `fecha` en nulo antes de `persist`). Ya no reemplaza la meta de la que dependen los planes alimenticios aprobados.
- **Una cita próxima por paciente en la reserva pública.** `CitaFacade.agendarPublica` rechaza otra reserva si el paciente identificado por correo y teléfono ya tiene una cita futura pendiente, confirmada o apartada. La agenda interna no tiene ese límite.
- **Reserva sin `?c=`.** Solo preselecciona el consultorio cuando hay uno activo; con varios pide elegirlo y muestra «Elige un consultorio para ver sus horarios libres».

Verificación: Ant `BUILD SUCCESSFUL` y despliegue en `C:\Tools\sistema_nutricion-entorno\despliegues\20261129-132721` (HTTP 200 en 8081). En Java pasaron 98 validaciones, 15 de Calendar y 9 de confirmaciones. En Edge pasaron 15/15 (`verificar.js`). MySQL guardó dos planes de tratamiento (2204 y 2004 kcal), la consulta cerrada con su pago de $333 y la cita cancelada junto a la nueva. Se limpió el consultorio ficticio y la base quedó con 1 consultorio, 5 pacientes, 10 citas y 4 pagos. El mensaje de rango del peso sigue siendo el genérico de JSF. Evidencia en `.cache/revision-continuacion/correcciones-qa-20261129/`.

## Revisión integral de QA del 29 de noviembre de 2026 (sin cambios de código)

Se probó el despliegue `20261129-122452`, igual al código local. En Java pasaron 98 validaciones, 15 de Calendar y 9 de confirmaciones; los dos últimos scripts requieren `-Payara C:\Tools\sistema_nutricion-entorno\payara5` en este equipo. En Edge pasaron rutas protegidas, roles de recepción, aislamiento entre consultorios (expediente y `/archivo`), validaciones de paciente, XSS en lista, expediente, agenda, panel y pagos, reserva simultánea del mismo turno y cancelación en Mi cita. El recorrido de `horario-semanal-20261129/recorrido.js` quedó desfasado: busca «Vaciar», que ya no existe en la cuadrícula.

Defectos confirmados en vivo (corregidos en la sección anterior):

- **Borrador cobrado.** Una consulta nueva toma por omisión `PAGADO`/`EFECTIVO`; al guardar el borrador con monto, `PagoFacade.sincronizar` crea el pago y los ingresos del panel suben (de $0 a $333 en la prueba).
- **Error oculto en la consulta.** Con peso 500, «Guardar borrador» regresa a «Historial» y el mensaje queda en la pestaña oculta (`expediente.xhtml`, `activeIndex` sin listener).
- **Plan de tratamiento sobrescrito.** Guardar dos veces en «Cálculo dietético» deja una sola fila: el segundo guardado hace `merge` sobre el primero.
- **Reservas sin límite.** Un mismo correo reservó cuatro turnos del mismo día desde la reserva pública.
- **Reserva sin `?c=`.** Preselecciona el primer consultorio activo por nombre; con el registro público abierto, cualquiera puede quedar como opción por defecto.

Hallazgos por revisión de código, sin reproducir en navegador (corregidos el 2-12-2026, salvo `PARCIAL`, que se retiró el 29-11): las citas `APARTADA` nunca expiran (`minutosExpiracionApartado` no se usa), `PARCIAL` no registra el abono, guardar un borrador ya marca la cita `COMPLETADA` sin revisar su estado, eliminar un paciente borra sus pagos y cambia ingresos pasados, la reserva revela si un correo ya es paciente y `PROJECT_STAGE` sigue en `Development`. Se limpió el consultorio ficticio 29 con sus cuentas, pacientes, citas, consultas y pagos. Evidencia en `.cache/revision-continuacion/qa-integral-20261129/`.

## Agenda y selector de fecha del 29 de noviembre de 2026

- **Diálogo de cita.**
  - La fecha y la hora se capturan por separado: un `p:calendar` de solo fecha (`showOn="both"`) y un `p:selectOneMenu` con horas de 06:00 a 21:45 cada 15 minutos.
  - `AgendaBean` agrega `fechaCita`, `horaCita` y `horasCita`, que combinan ambas partes en `citaActual.fechaHora`.
  - Se eligió así porque PrimeFaces 5.0 no admite otro control de hora que los deslizadores.
- **Selector de fechas emergente.** Tiene panel con sombra, flechas como botones, días de 36 px, hoy marcado y el día elegido en verde. Los deslizadores de hora que aún pudieran aparecer en otras vistas también quedaron con estilo.
- **Agenda (`p:schedule`, FullCalendar 1.6).**
  - Un script en `agenda.xhtml` intercepta `PrimeFaces.cw` para definir `titleFormat`, `columnFormat` y `weekMode`, y un `aspectRatio` alto en pantallas angostas. El script evita `&&` y `<` para no depender del escape de Facelets.
  - Atributos: `allDaySlot="false"`, `minTime="6"`, `maxTime="22"` y `firstHour="8"`.
  - La clase `agenda-nutrivida` cambia la barra de botones, la cuadrícula, el día de hoy, las citas y la columna de horas.
  - Se neutralizó el `.fc-icon-wrap` que bajaba las flechas.
- **Horarios.** La etiqueta pasó a «Pacientes activos (días)» para que la fila de parámetros quede en una línea.

Verificación: despliegue en `20261129-122452`. En Edge pasaron 13/13 del diálogo de cita (crear, mostrar a la hora elegida, conservar al editar y reprogramar sin perder el día, y en celular más de 8 horas visibles en la vista de día), 24/24 del recorrido y 14/14 de la cabecera. Se limpiaron 4 consultorios ficticios con sus pacientes y citas. Evidencia en `.cache/revision-continuacion/agenda-fecha-20261129/`.

## Estilo uniforme de controles del 29 de noviembre de 2026

A pedido del usuario se unificaron los componentes que seguían sin estilo, sin cambiar la identidad verde. Se agregaron dos bloques al final de `estilos.css`:

- **Desplegables de PrimeFaces:** la etiqueta interna hereda la clase de campo; se le quitó el borde para eliminar el doble borde.
- **Calendarios emergentes:** el contenedor no tiene clase en PrimeFaces 5 y se reconoce con `span:has(> .ui-datepicker-trigger)`. El botón queda al lado del campo.
- **Casillas:** cuadradas de 18 px y verdes al marcarse. El catálogo de alergias muestra cada opción como una tarjeta.
- **Controles nativos:** selectores con flecha SVG, casillas con `accent-color` y carga de archivos con el botón estilizado.
- **Tablas y acordeones:** `details`/`summary` con su indicador, y la tabla `tabla-simple` del catálogo SMAE con el mismo estilo que las demás. Sus estados se muestran como insignias y el texto «Sin coincidencia registrada» se conservó.

También se quitaron de los títulos visibles las referencias «(HU-08)», «(HU-10)», «(HU-22)», «(HU-23)» y «(HU-24)».

Verificación: despliegue en `20261129-121157`. El detector de `impeccable` salió sin hallazgos y en Edge pasaron 24/24 del recorrido, 30/30 de la cuadrícula y 14/14 de la cabecera. Se limpiaron los datos ficticios. Evidencia en `.cache/revision-continuacion/componentes-20261129/` (`form-antes/` y `form-final/`).

## Cabecera del expediente del 29 de noviembre de 2026

El usuario pidió mejorar la cabecera del expediente «como con los usuarios». No había un rediseño previo de usuarios en el repositorio ni en GitHub, así que se le presentó una propuesta compacta y la aprobó.

- **Fila superior:** avatar, nombre, edad y sexo, con «Actualizar datos» y «Nueva consulta» a la derecha.
- **Contacto:** correo (`mailto:`) y teléfono (`tel:`) etiquetados, y el código del portal con botón **Copiar**. La copia la hace `resources/js/utilidades.js`, `NutriVida.copiar`, con una alternativa para HTTP sin contexto seguro.
- **Alergias e intolerancias:** una franja de alerta. Si no hay ninguna, se muestra «Sin alergias ni intolerancias registradas».
- **Métricas:** cuatro en una fila (último peso, IMC con su clasificación, última consulta y próxima cita con estado o el enlace «Agendar»). `ExpedienteBean` carga la próxima cita con `CitaFacade.siguienteDePaciente`.
- **Defecto corregido:** un `h:panelGroup` sin `id` ni clase no genera contenedor, lo que desalineaba el código del portal.

Verificación: despliegue en `20261129-120454`, 14 comprobaciones de la cabecera en Edge en escritorio y 390 px (incluido el portapapeles) y recorrido completo 24 de 24. Se limpiaron los datos ficticios. Evidencia en `.cache/revision-continuacion/cabecera-expediente-20261129/`.

## Cuadrícula semanal de horarios del 29 de noviembre de 2026 (HU-15)

**Ajuste posterior a pedido del usuario.** Se quitaron la lista por día bajo la cuadrícula, con «Copiar a lun–vie», «Vaciar» y la captura de horas exactas, y el párrafo explicativo de la sección. La cuadrícula es la única forma de editar bloques, con franjas de 30 minutos. Los cuatro parámetros de agenda quedaron en una sola fila (`rejilla-cuatro fila-configuracion`) y la etiqueta pasó a «Recordatorio (minutos antes)». Las pruebas se adaptaron a la cuadrícula: Edge pasó 30 de 30 en la cuadrícula y 24 de 24 en el recorrido completo. El despliegue quedó en `20261129-120018`, con el menú desplegable a 40 px como los campos, y se limpiaron los consultorios ficticios.

El usuario pidió reemplazar la tabla de horarios por una cuadrícula con arrastre y admitir varios bloques por día, por ejemplo lunes de 13:00 a 14:00 y de 16:00 a 18:00.

- **Modelo.** `HorarioLaboral` tiene una colección `@ElementCollection` de `BloqueHorario` (`@Embeddable`) en la tabla `bloques_horario`, con FK `horario_id`. MySQL quedó con 18 tablas.
  - Las columnas anteriores (`hora_inicio`, `hora_fin`, `hora_inicio2`, `hora_fin2`) se leen cuando un día todavía no tiene bloques, sin migración manual.
  - Al guardar, `hora_inicio` y `hora_fin` conservan el primer inicio y el último fin.
  - Un día sin bloques es no laboral.
- **Servidor.** `DisponibilidadService.normalizarBloques` ordena los bloques, une los contiguos y rechaza los encimados, los mal formados y más de 12 por día. `BloquesSemana` convierte el texto `1=09:00-11:00,13:00-14:00;2=;…` que intercambian la vista y el bean.
- **Vista.** `resources/js/horario-semanal.js` dibuja la cuadrícula de 7 días en franjas de 30 minutos.
  - Con ratón: arrastrar crea, mueve o redimensiona; un clic crea un bloque de una consulta y la × lo quita.
  - En pantallas táctiles: presión larga de 320 ms antes de arrastrar, así no se pierde el desplazamiento de la página.
  - Con teclado: flechas, Mayúsculas y flechas, y Suprimir.
  - Debajo hay una lista por día con campos de hora exacta, «Copiar a lun–vie» y «Vaciar», y cada bloque muestra cuántos turnos caben.
  - El aviso «Cambios sin guardar» se compara contra lo guardado en el servidor y la página advierte al salir sin guardar.
- **Defecto encontrado y corregido.** En pantallas táctiles, el clic sintético que sigue a un toque caía sobre la × del bloque recién creado y lo borraba. Ahora la × solo actúa si la presión empezó sobre ella.

**Verificación.** Ant `BUILD SUCCESSFUL` y despliegue en `C:\Tools\sistema_nutricion-entorno\despliegues\20261129-114209`. En Java pasaron 98 comprobaciones, 21 de ellas de bloques. En Edge pasaron 28 comprobaciones de la cuadrícula, incluidos el toque y la presión larga por CDP en 390 px, y la reserva ofreció solo 09:00, 10:00, 13:00, 16:00 y 17:00. El recorrido funcional, adaptado a la nueva vista, pasó 24 de 24. Se eliminaron 7 consultorios ficticios con sus bloques. `principal` no tenía filas de horario propias y no se modificó. Evidencia en `.cache/revision-continuacion/horario-semanal-20261129/`.

## Pulido de UX del 29 de noviembre de 2026

El usuario pidió una interfaz más intuitiva y eligió **pulir y conservar** la identidad visual (verde, logo y plantillas) en lugar de rediseñarla. Se usó la skill `impeccable` (auditoría y pulido). La revisión inicial con capturas de escritorio y 390 px encontró:

- iconos de Aristo invisibles en botones verdes y rojos, que dejaban las acciones de las tablas sin significado;
- en móvil, el menú cortado en «Pagos», el botón «Salir» fuera de pantalla y tablas recortadas (Pacientes ocultaba el nombre);
- degradados de Aristo, el día de hoy en gris oscuro, horas como «5p» y gráficas en crema;
- etiquetas decorativas sobre los títulos, un horario fijo en el pie que contradecía la configuración, y una reserva que no confirmaba la fecha y hora elegidas.

**Cambios.** En `estilos.css` se agregó una capa sobre PrimeFaces 5 que cubre botones, iconos blancos en botones de color, campos con foco verde, tablas planas, pestañas, diálogos, mensajes, calendarios, agenda y un pie fijo abajo. Las columnas secundarias de las tablas se ocultan en pantallas angostas (`col-sec`, `col-sec-movil`). Las plantillas cambiaron los caracteres Unicode del menú por iconos SVG, agregaron `aria-current` y un menú móvil visible completo, y compactaron la cabecera de sesión. Además:

- **Agenda:** horas en 24 h, leyenda de colores, instrucciones y vista del día en móvil.
- **Reserva:** muestra la fecha de los horarios libres y un resumen «Tu cita: lunes 30 de noviembre a las 09:00» junto al botón de confirmar.
- **Gráficas:** `js/graficas.js` las pasa a fondo blanco, sin leyenda redundante y con colores de la marca.
- **Estados:** el mapeo de estado de cita a insignia de color pasó a `CatalogosBean.badgeEstado`. En el historial, los borradores usan insignia ámbar.
- **Confirmaciones:** el «Sí» del diálogo dejó de ser rojo.

**Verificación.** Ant `BUILD SUCCESSFUL` y despliegue en `C:\Tools\sistema_nutricion-entorno\despliegues\20261129-104924`. Hubo dos rondas de capturas en escritorio y móvil y el detector de `impeccable` salió sin hallazgos. El recorrido funcional pasó 24/24 en Edge, el resumen de reserva 3/3 y las pruebas Java 65/65. Se limpió el consultorio ficticio (id 6). Evidencia en `.cache/revision-continuacion/ux-20261129/` (`antes/`, `final/`, `recorrido-regresion.txt`, `reserva-resumen-390.png`, `limpieza-ux.txt`).

## Continuación del 29 de noviembre de 2026 (equipo de Cristian, entorno portátil)

Se completó lo que quedaba dentro del alcance acordado. Quedan fuera, por decisión del equipo, el asistente de WhatsApp con IA (HU-30 a HU-36, HU-40), los ajustes en lenguaje natural (HU-27) y el repertorio oaxaqueño (HU-29).

- **HU-15, horario partido.** Cada día admite un segundo bloque opcional (`horarios_laborales.hora_inicio2` y `hora_fin2`). `DisponibilidadService` ofrece turnos solo dentro de los bloques y exige que la cita quepa completa en uno. El segundo bloque debe iniciar al terminar el primero o después. Se eligió un segundo bloque en la misma fila para conservar el índice único `(consultorio_id, dia_semana)`.
- **Tabla `pagos` (HU-38 y HU-39).** La entidad `Pago` registra un pago por consulta liquidada, con consultorio, paciente, monto, método, estado y fecha de liquidación. `PagoFacade.sincronizar` se ejecuta al guardar la consulta y al liquidar el cobro. Los ingresos del panel suman `pagos`. `MigracionPagos` registró al desplegar los 4 cobros existentes ($1450), igual que la suma de consultas pagadas. **Pagos** muestra además el historial **Pagos registrados**. La eliminación del paciente retira primero sus pagos.
- **Registro público (HU-01 y E1).** `registro.xhtml` crea el consultorio y su cuenta de administración en una transacción y muestra el enlace de reserva. Tiene campo trampa, una espera de un minuto por sesión y la propiedad `nutricion.registro.publico=false` para desactivarlo. Se enlaza desde **Acceso**.
- **Documentación (HT-03 y HT-08).** Se agregaron `docs/ARQUITECTURA.md` y `docs/MANUAL_USUARIO.md`. Se decidió no reescribir los clientes de Calendar y correo como `*Simulado`: ya funcionan sin credenciales y sus protocolos se prueban con proveedores HTTP ficticios en `scripts/`. El README lo registra en riesgos.
- **Cambios locales del 26-11** (Mi cita, aviso del portal, acceso sin cuenta de prueba): verificados por primera vez en Edge dentro del recorrido.

**Entorno.** Al retomar, MySQL y Payara estaban detenidos. Se arrancaron `mysqld --defaults-file=my.ini` y `domain1` del entorno portátil (`C:\Tools\sistema_nutricion-entorno`, puerto 8081). Ant de NetBeans-25 compiló el EAR con JDK 17 (`BUILD SUCCESSFUL`). El EAR expandido se desplegó en `C:\Tools\sistema_nutricion-entorno\despliegues\20261127-194641` (ruta en `ultimo-despliegue.txt`). `NutricionMySQLPool` pasó el ping. Portada, acceso, registro, reserva, Mi cita, portal y recuperación respondieron HTTP 200, y una vista privada sin sesión respondió 302. MySQL 8.0.41 mostró 17 tablas, `pagos` con su clave única y 3 FK, y las columnas nuevas de horario. Los avisos `Duplicate foreign key constraint name` del log son de EclipseLink al ampliar tablas existentes y ya aparecían 82 veces en el log anterior.

**Pruebas.** En Java pasaron 89 comprobaciones: 22 de pacientes, 5 de macros, 20 del plan, 12 nuevas de horario por bloques, 6 de sesión, 15 de Calendar y 9 de confirmaciones. En Edge pasaron 24 comprobaciones de registro, horario partido, reserva, Mi cita, portal, cobro, pagos registrados, ingresos y aislamiento. Un primer intento se detuvo en el diálogo de confirmación por un selector de la prueba. Los dos pacientes ficticios se eliminaron desde la interfaz sin error de FK. Después se retiraron por SQL solo los dos consultorios ficticios, sus cuentas, horarios y configuración. Quedó únicamente el consultorio `principal` y los 4 pagos históricos.

| Comprobación | Evidencia en `.cache/revision-continuacion/alcance-20261129/` |
|---|---|
| Recorrido Edge y capturas | `evidencia-1795968596432/recorrido.txt`, `registro-390.png`, `registro-exito-390.png`, `horario-partido.png`, `pagos-registrados.png`; primer intento en `intento-1-1795968533244.txt` |
| Esquema y limpieza | `mysql-esquema.txt`, `mysql-limpieza.txt`, `eliminar.js` |
| Pruebas Java | `java-validaciones.txt`, `java-calendario.txt`, `java-confirmaciones.txt` |

La matriz sigue con **26 historias probadas en local, 12 parciales y 6 pendientes**. Las parciales dependen de la validación con el consultorio (HU-10, HU-22, HU-25 y HU-26) o de cuentas reales (HU-16, HU-19 y HU-21). HU-05 queda parcial solo por los módulos fuera de alcance. El informe de Word indicado arriba está en otro equipo. En este equipo se creó `C:\Users\Cristian Hernández\Downloads\NutriVida - Avance y resumen.docx` con este avance, para integrarlo al original.

## Continuación del 29 de noviembre de 2026

### Asistente de WhatsApp con IA: base y derivación a una persona (HU-35, HU-36 y HU-40)

- **HU-35.** `POST /api/whatsapp/webhook` recibe los mensajes de WhatsApp Cloud API. `GET` verifica el token y `POST` exige la firma HMAC-SHA256 de la app; sin `verifyToken` o `appSecret` configurados responde 403. `AsistenteWhatsapp` atiende cada mensaje en segundo plano: deriva a una persona las peticiones de hablar con alguien, los temas clínicos y los cambios o cancelaciones de cita; contesta saludos y preguntas frecuentes con los datos reales del consultorio (horario, dirección, contacto, enlace de reserva); y consulta a la IA solo si nada de lo anterior aplica. Una IA que falla, que no responde en el formato JSON esperado o cuya confianza queda bajo el umbral deriva la conversación, y su texto nunca se envía al paciente. Tras derivar, el asistente guarda silencio 24 h o hasta que se atienda la conversación.
- **HU-36 y HU-40.** El aviso «WhatsApp por atender» usa el sondeo de 30 s de los recordatorios. La bandeja **Conversaciones** (`vistas/conversaciones/lista.xhtml`) ordena por tiempo de espera, muestra los mensajes y marca la conversación como atendida. Recepción no entra: el filtro solo le permite Agenda y Pagos.
- **Modo prueba.** `vistas/conversaciones/simulador.xhtml` (`SimuladorBean`) simula una conversación con las mismas reglas y la misma IA del asistente real, sin enviar por WhatsApp ni guardar nada. Edge no se usó: se comprobó con una sesión real y peticiones ajax de JSF (14 comprobaciones, más el caso de Reiniciar dentro de la misma vista) y MySQL confirmó 0 conversaciones creadas.
- **Modelo.** Dos tablas nuevas, `conversaciones_whatsapp` (única por consultorio y teléfono, con estado, motivo y fechas) y `mensajes_whatsapp` (con `wa_message_id` único para no procesar dos veces los reenvíos de Meta). Se vincula al paciente solo si hay exactamente uno con esos 10 últimos dígitos. Al eliminar un paciente sus conversaciones se conservan sin vínculo.
- **Configuración.** Propiedades JVM `nutricion.whatsapp.*` y `nutricion.ia.*` en el dominio de Payara; no se versionan. A la IA no se le envía teléfono ni nombre del paciente. Detalle en el README.
- **Referencia.** Se adaptó la lógica de derivación, el silencio de 24 h y los motivos de `paulnutriologo`, que usa OpenAI y Twilio. Aquí se usa un endpoint configurable tipo OpenAI y la Cloud API de Meta, como pide el README.

Ant compiló el EAR raíz con JDK 17 y Payara 5.2022.3 sirvió una copia expandida de ambos módulos en `.cache/despliegues/`. MySQL 8.0.46 mostró 18 tablas. La ejecución fue en Linux con la base en Docker, no en el entorno Windows de las revisiones anteriores.

| Comprobación | Resultado |
|---|---|
| Pruebas Java nuevas (`scripts/probar-asistente-whatsapp.ps1` o `.sh`) | 80 correctas |
| Pruebas Java anteriores (pacientes, planes, macros, confirmaciones, calendario y sesión) | 22, 20, 5, 9, 15 y 6 correctas, sin cambios |
| Webhook y asistente contra Payara y MySQL, con Meta e IA simulados por un servidor local | 41 correctas: verificación y firma, número ajeno, saludo y horario sin IA, IA con llave, derivación clínica, silencio, reenvío sin duplicar, formato inválido, confianza baja y cancelación |
| Panel con sesión real por HTTP | Bandeja con tres filas ordenadas, aviso de 3 y luego 2, «Atendida» persistida y retomada del asistente tras un mensaje nuevo |

La prueba de punta a punta encontró un error propio: con claves autogeneradas, la conversación recién creada no tenía `id` hasta insertarse y el primer mensaje de cada conversación quedaba sin respuesta. Se corrigió con un `flush` y las 41 comprobaciones se repitieron completas. Se retiraron los registros ficticios de las dos tablas nuevas; los pacientes y el usuario existentes no se tocaron.

**No se verificó:** ninguna cuenta real de Meta ni del proveedor de IA, la lista de palabras clínicas con el nutriólogo, el recorrido en Edge, la verificación del webhook desde Meta con una URL pública, ni la actualización del informe de Word (la ruta de este documento es de Windows). HU-35, HU-36 y HU-40 quedan **parciales**. La matriz registra **26 probadas, 11 parciales y 7 pendientes**. Siguen pendientes agendar, reagendar, apartados y recordatorios a pacientes (HU-30 a HU-34).

### Dieta con alimentos elegidos por la IA, como en paulnutriologo (HU-25 y HU-27)

- **Qué hace.** Segundo modo de generar el plan, junto al borrador SMAE (que no cambia y funciona sin IA): **Generar dieta con IA**. Java calcula meta, macros y los equivalentes por grupo y tiempo (`GeneradorPlanes`); la IA elige los alimentos concretos y las medidas caseras de todo el SMAE (`DietaIa`, `DietaIaService`) y Java valida. Se adaptó del módulo de dietas de `paulnutriologo` (prompt, tabla de porciones, reintento y validación de equivalentes por grupo y tiempo).
- **Decisiones de diseño.** (1) Las kcal y los macros salen de los equivalentes, no de la IA. (2) La suma por grupo y tiempo debe cuadrar exacta; tras un reintento, lo que no cuadre se muestra pero **bloquea la aprobación**, en la pantalla y en `PlanAlimenticioFacade.aprobar`. (3) Un alimento que nombra algo restringido siempre se rechaza, a diferencia de Paul, que solo lo pone en el prompt. (4) Para los alimentos cuya medida Java conoce, **la medida la calcula Java**: la prueba con `gpt-4o-mini` real mostró medidas que no correspondían a los equivalentes. (5) El chat de ajustes regenera la dieta completa con los ajustes acumulados.
- **Modelo.** Sin tablas nuevas: las porciones de la IA son `PorcionPlan` con código `LIBRE_<grupo>`, el alimento y la medida como texto. `GeneradorPlanes.validar` las comprueba contra la meta y contra la disponibilidad del grupo; aprobar, entregar y el portal revalidan el texto contra las alergias vigentes.
- **Rama.** `feature/dieta-ia`, encima de `feature/platillos-ia`, que a su vez va encima de `feature/asistente-whatsapp-ia`.

| Comprobación | Resultado |
|---|---|
| Pruebas Java nuevas (`scripts/probar-dieta-ia.ps1` o `.sh`) | 56 correctas; las de platillos (60), asistente (83) y las anteriores del equipo, sin cambios |
| Contra Payara y MySQL con IA simulada, sesión real y paciente ficticio | 42 correctas, repetidas: dieta que cuadra, kcal en la meta, ajustes acumulados, rechazo de cambiar calorías, reintento, equivalentes que no cuadran (aviso, botón deshabilitado y nada aprobado), aprobar y guardar `LIBRE_*`, portal, alergia registrada después, alérgeno rechazado tras un reintento y eliminación del paciente |
| `gpt-4o-mini` real con una llave de desarrollo | Java aceptó la dieta a la primera (1,810 kcal para una meta de 1,800); tardó de 9 a 21 s. Se detectaron y corrigieron medidas que no correspondían a los equivalentes |

**No se verificó:** el estilo y la coherencia gastronómica con el nutriólogo (por ejemplo, el reparto de grasas del generador de equivalentes pone aguacate o aceite en varios tiempos), medidas de alimentos que Java no conoce, el recorrido en Edge ni la actualización del informe de Word (ruta de Windows). No se trajeron el recetario, las sustituciones, el perfil de estilo, el historial, la edición manual, las versiones ni el Word.

### Platillos con IA y ajustes en lenguaje natural (HU-27)

- **Qué hace.** Con un borrador SMAE generado, la IA redacta un platillo por tiempo de comida con los alimentos que Java ya asignó (`PlatillosIa`, `PlatillosService`), y el nutriólogo puede pedir ajustes («sin lácteos», «más variedad en la cena») sobre el mismo borrador. Regla de diseño del README: la IA solo propone y Java valida. Cada platillo debe usar exactamente los alimentos de su tiempo; se rechaza el formato inválido, los ingredientes de más o de menos, los alimentos restringidos (con sus equivalentes) y los del catálogo ajenos al tiempo. Se reintenta una vez. Un ajuste que quita alimentos hace que Java recalcule las porciones y conserve la meta; uno que pide cambiar calorías o macros se rechaza.
- **Modelo.** `PlatilloPlan` (tabla `platillos_plan`) y `planes_alimenticios.ajustes_solicitados`. Aprobar, entregar y mostrar en el portal revalidan estructura y texto de los platillos contra las alergias vigentes.
- **IA.** Reutiliza el cliente y las propiedades `nutricion.ia.*` del asistente de WhatsApp. Sin IA configurada los botones se deshabilitan. A la IA no se le envían datos del paciente, solo códigos y medidas y el texto del ajuste.
- **Rama.** `feature/platillos-ia`, encima de `feature/asistente-whatsapp-ia` (reutiliza su cliente de IA): debe fusionarse después de ella.

| Comprobación | Resultado |
|---|---|
| Pruebas Java nuevas (`scripts/probar-platillos-ia.ps1` o `.sh`) | 60 correctas, más 3 del cliente de IA ampliado (83 en total en las del asistente) |
| Pruebas Java anteriores | 22, 20, 5, 9, 15 y 6 correctas, sin cambios |
| Platillos y ajustes contra Payara y MySQL, con una IA simulada, sesión real y paciente ficticio | 45 correctas, repetidas dos veces: platillos, ajustes acumulados, meta de 1800 kcal ±5%, rechazos, reintento, aprobación, guardado en MySQL, portal con el código del paciente, alergia registrada después y eliminación del paciente con sus planes |
| Sin IA configurada | 7 correctas: borrador SMAE disponible, aviso en pantalla, botones deshabilitados y ninguna llamada |

La prueba de punta a punta usó un paciente ficticio propio (`QA Platillos`) que se eliminó desde la lista de la app; la base quedó con las 3 muestras originales. Edge no se usó: se comprobó con peticiones ajax reales de JSF.

**No se verificó:** el proveedor de IA real (calidad y estilo de los platillos, y cuántas veces responde con un formato inválido), la validación de los ajustes y los platillos con el nutriólogo, el recorrido en Edge ni la actualización del informe de Word (su ruta es de Windows). HU-27 queda **parcial**. HU-29 (cocina regional oaxaqueña) sigue pendiente: el catálogo de 16 alimentos no se amplió.

## Continuación del 26 de noviembre de 2026

### Consulta del catálogo SMAE y los márgenes del borrador

- **HU-25.** En **Pacientes → Expediente → Plan alimenticio → Revisar catálogo SMAE** se pueden consultar los 16 alimentos y su medida por equivalente antes de guardar una meta. Se cotejaron las cantidades con la Cartera de Alimentación del IMSS. El borrador y el plan aprobado muestran los márgenes calculados a partir de su propia meta. La búsqueda y la validación usan la misma regla. [Cartera de Alimentación, pp. 9–11](https://www.imss.gob.mx/sites/all/statics/salud/guias_salud/CARTERA_ALIMENTACION_2024_DIGITAL.pdf#page=9).
- **HU-26.** La consulta identifica el motivo de exclusión de un alimento y distingue las restricciones sin ingrediente coincidente de las que requieren verificación. Edge comprobó que la revisión vuelve a leer las restricciones guardadas, muestra la exclusión por lactosa y señala fructosa y sulfitos como pendientes. Al guardar cambios en la misma vista se retira la consulta anterior. El paciente continúa viendo las porciones del plan entregado.

Ant compiló el EAR raíz con JDK 17. Payara 5.2022.3 sirve `.cache/despliegues/20261126-235250-067`. La portada respondió HTTP 200, el pool `NutricionMySQLPool` pasó el ping y MySQL 8.0.41 mostró 16 tablas. [NutriVida local](http://localhost:8080/sistema_nutricion-war/).

Pasaron 41 comprobaciones de Plan alimenticio, 28 de cálculo y 40 de agenda, expediente y portal en Edge. Se revisó la tabla a 390 px y en escritorio. Pasaron 53 comprobaciones Java, incluidas 20 de planes. MySQL confirmó dos planes aprobados de prueba, uno entregado, y cero después de retirar los registros ficticios.

| Comprobación | Evidencia en `.cache/revision-continuacion/revision-smae-20261126/` |
|---|---|
| Plan alimenticio y catálogo en Edge | `5758852116/recorrido.txt`, `5758852116/catalogo-390.png` y `5758852116/catalogo-restricciones.png` |
| Cálculo, agenda, expediente y portal | `calculo-criterios-limite-superior-5758921585.txt` y `regresion-portal-5758941175.txt` |
| Persistencia y limpieza | `persistencia-5758852116.txt`, `limpieza-5758852116.txt` y `persistencia-tras-limpieza-5758852116.txt` |
| Build, despliegue, JDBC y pruebas Java | `despliegue-final.txt`, `ear-activo-final.txt`, `ping-jdbc-final.txt`, `mysql.txt` y `java.txt` |

El primer flujo SMAE se publicó en `main` como `875f856`. La matriz registra **26 historias probadas en local, 12 parciales y 6 pendientes**. Queda confirmar con el consultorio los subgrupos de alimentos, la cobertura de restricciones y las tolerancias de HU-25 y HU-26. HU-27 y HU-29 siguen pendientes. [Casos ficticios de revisión](docs/UNIDAD_4_REVISION_Y_ENTREGA.md#revisión-con-el-consultorio).

### Primer flujo de plan alimenticio SMAE

- **HU-07, HU-25, HU-26 y HU-28.** En **Pacientes → Expediente → Plan alimenticio**, nutrición genera un borrador de cinco tiempos con la última meta y los macros guardados. El catálogo inicial contiene 16 alimentos de ocho grupos. La pantalla muestra las medidas caseras, los equivalentes y el aporte estimado frente a la meta.
- La generación excluye alimentos identificados en las alergias de catálogo y los campos de texto. Avisa cuando falta una combinación compatible o no puede verificar una restricción. El borrador se pierde al recargar o descartar. La aprobación exige confirmar la revisión. Aprobar y entregar vuelven a comprobar el cálculo y las alergias vigentes.
- MySQL conservó dos planes aprobados del paciente ficticio, con cinco tiempos en cada uno. Solo el segundo tuvo fecha de entrega. El portal mostró los alimentos y las cantidades al paciente correcto y retiró el plan al registrar una alergia incompatible. Recepción y otra sede quedaron fuera del expediente. Al eliminar el paciente ficticio desde la lista se retiraron sus planes.

Ant compiló el EAR raíz con JDK 17. Payara 5.2022.3 sirve `.cache/despliegues/20261126-203140-371`. La portada respondió HTTP 200 y `NutricionMySQLPool` pasó el ping. MySQL 8.0.41 presentó 16 tablas con `planes_alimenticios` y `porciones_plan`. [NutriVida local](http://localhost:8080/sistema_nutricion-war/).

Pasaron 30 comprobaciones del flujo nuevo, 28 de cálculo y 40 de agenda, expediente y portal en Edge. El mayor tiempo de generación observado fue de 2,14 segundos. Pasaron 47 comprobaciones Java, incluidas 14 del generador y las restricciones. Se limpiaron las sedes y los datos ficticios de las pruebas.

| Comprobación | Evidencia en `.cache/revision-continuacion/plan-alimenticio-20261126/` |
|---|---|
| Generación, aprobación, entrega y vista a 390 px | `5746701020/recorrido.txt`, `5746701020/borrador-390.png` y `5746701020/portal-390.png` |
| Persistencia y eliminación del paciente | `5746701020/persistencia.txt`, `5746701020/eliminacion-edge.txt` y `5746701020/persistencia-tras-eliminar.txt` |
| Regresiones Edge | `calculo-criterios-limite-superior-5746701022.txt` y `regresion-portal-5746701021.txt` |
| Build, MySQL, JDBC y pruebas Java | `despliegue-final.txt`, `mysql.txt`, `ping-jdbc-final.txt` y `java-final.txt` |

La matriz de 44 historias registra **26 probadas en local, 8 parciales y 10 pendientes**. HU-25 y HU-26 quedan parciales hasta revisar el catálogo, las tolerancias y la cobertura con el consultorio. Siguen pendientes el proveedor de IA, los ajustes en lenguaje natural y el repertorio oaxaqueño. El corte parte de `8a3c092`. [Matriz de historias](docs/UNIDAD_4_REVISION_Y_ENTREGA.md#7-trazabilidad-de-historias-y-pendientes).

### Panel, pagos, comparativo y recuperación de contraseña

- **HU-37 y HU-41.** Inicio muestra las citas de hoy y cuenta pacientes distintos con consulta atendida en el periodo configurado en **Horarios**. Los indicadores y citas se actualizan cada 20 segundos mientras se ve el panel. El sondeo conserva la última actividad de sesión. La asistencia se calcula con citas pasadas completadas y ausencias registradas. El panel resalta los porcentajes inferiores a 80.
- **HU-38 y HU-39.** El panel compara ingresos del mes actual y anterior. Administración, nutrición y recepción pueden consultar cobros de consultas cerradas y liquidarlos desde **Pagos**. Se registra un cobro por consulta con método, estado y fecha de liquidación en `consultas.fecha_pago`. Los cobros históricos que ya estaban pagados conservan la fecha de consulta como referencia cuando falta la fecha de liquidación.
- **HU-11.** Evolución compara nueve indicadores. El último objetivo guardado resalta el cambio de peso en pérdida o mantenimiento y de masa muscular en ganancia. Edge probó los tres objetivos.
- **HU-04.** Acceso enlaza a recuperación por correo. MySQL guarda una huella del código, su vencimiento y la revisión de credencial. El enlace dura 30 minutos y se consume al cambiar la contraseña. El cambio revoca sesiones anteriores y conserva el reingreso por Acceso. La entrega se comprobó en SMTP ficticio y se retiró la configuración temporal.

Ant compiló el EAR raíz con JDK 17. Payara 5.2022.3 sirve `.cache/despliegues/20261126-195010-351`. La portada devolvió HTTP 200, el ping de `NutricionMySQLPool` pasó y MySQL 8.0.41 mostró las 14 tablas y las columnas nuevas. [NutriVida local](http://localhost:8080/sistema_nutricion-war/).

Pasaron 27 comprobaciones de panel, pagos y comparativo, 15 de recuperación en Edge y 40 de regresión de agenda, expediente y portal. La prueba de recuperación adelantó el vencimiento de un enlace ficticio en la base local. En Java pasaron 22 comprobaciones de pacientes, 5 de macros y 6 de sesión. Los recorridos retiraron sus propios registros ficticios.

| Comprobación | Evidencia en `.cache/revision-continuacion/` |
|---|---|
| Panel, pagos y comparativo a 390 px y en escritorio | `indicadores-pagos-20261126/recorrido-final.txt`, `pagos-390.png`, `pagos-escritorio.png` y `panel-escritorio.png` en esa carpeta |
| Recuperación y regresión del portal | `recuperacion-20261126/recorrido-final.txt` y `regresion-portal.txt` en esa carpeta |
| Build, servicios y publicación | `recuperacion-20261126/despliegue-final.txt`, `ping-jdbc.txt`, `mysql-final.txt` y `publicacion.txt` en esa carpeta |

La matriz de 44 historias registra **24 probadas en local, 7 parciales y 13 pendientes**. Siguen pendientes la validación con el consultorio de HU-10 y HU-22, el catálogo SMAE y el proveedor para planes, y las cuentas autorizadas para conectar Calendar, correo y WhatsApp. [Matriz y revisión con el consultorio](docs/UNIDAD_4_REVISION_Y_ENTREGA.md#7-trazabilidad-de-historias-y-pendientes).

### Caducidad real de sesión y validación de macronutrientes

- **HU-02.** En el EAR de `70496e8`, Edge recibió 59 sondeos automáticos durante la espera sin acciones manuales. Volvió a `/acceso.xhtml` a los 1800,20 segundos. La solicitud posterior a la vista privada devolvió HTTP 302 y la misma cuenta ficticia pudo iniciar sesión de nuevo. El ensayo terminó antes del redespliegue y se eliminó su consultorio ficticio.
- **HU-24.** En el EAR corregido, Edge verificó la distribución de porcentajes y gramos para los tres objetivos, el ajuste manual de la meta y el recálculo de gramos al pegar valores y salir del campo. Rechazó porcentajes negativos, mayores de 100, omitidos y distribuciones con suma distinta de 100. Al recargar reaparecieron la meta y los gramos del único plan válido.
- **Regresión.** Pasaron 28 comprobaciones del cálculo y 40 de agenda, expediente y portal en Edge. Cada recorrido usó su propia marca. Se retiraron un consultorio ficticio del cálculo y dos de la regresión del portal.

**Entorno del cierre.** Ant compiló el EAR raíz con JDK 17. Payara 5.2022.3 quedó sirviendo `.cache/despliegues/20261126-144514-239` y la portada devolvió HTTP 200. El pool `NutricionMySQLPool` pasó el ping. MySQL 8.0.41 mostró las 14 tablas esperadas. [NutriVida local](http://localhost:8080/sistema_nutricion-war/).

En Java pasaron 22 pruebas de pacientes, cinco de macros y cuatro de sesión con tiempo simulado. También pasaron 15 de Calendar y nueve de confirmaciones con proveedores ficticios.

La matriz queda con **18 historias probadas en local, 10 parciales y 16 pendientes**. HU-10 sigue parcial hasta confirmar los siete apartados con el consultorio. HU-22 sigue parcial hasta validar los coeficientes, factores y rangos con el nutriólogo. Calendar y la entrega real de avisos requieren cuentas autorizadas. [Matriz de historias](docs/UNIDAD_4_REVISION_Y_ENTREGA.md#7-trazabilidad-de-historias-y-pendientes).

Evidencia local en `.cache/revision-continuacion/criterios-20261126/`.

| Verificación | Archivos |
|---|---|
| Caducidad real y limpieza | `sesion-5717680423.jsonl`, `limpieza-sesion-5717680423.txt` |
| Cálculo y regresión en Edge | `calculo-criterios-final-edge.txt`, `calculo-criterios-limite-superior-edge.txt`, `regresion-portal-edge.txt` |
| Compilación, HTTP y MySQL | `despliegue-macros-final.txt`, `servicios-macros-final.txt`, `mysql-metadatos-macros.txt` |
| Pruebas Java | `probar-validaciones-publicacion.txt`, `probar-calendario-google-verificado.txt`, `probar-confirmaciones-verificado.txt` |
| Publicación y comparación de SHA | `git-publicacion-macros.txt` |

### Recepción, expediente y cálculo dietético

El lote de confirmaciones, impresión y administración se publicó en `main` como `70496e80bdeee13277498303cd90f2d3be2a62d8`. Antes de las pruebas se verificó el mismo SHA en GitHub. Ant recompiló esa revisión y se compararon 53 clases del EJB y 34 clases y vistas del WAR con el EAR activo en `.cache/despliegues/20261126-103113-060`.

- **HU-03 y HU-17.** Pasaron 17 comprobaciones de recepción con Edge, Payara y MySQL. Administración editó y desactivó una cuenta ficticia. Recepción recibió HTTP 302 al abrir el expediente con el cálculo dietético. En la agenda vio los tres estados, rechazó un empalme, reprogramó a una hora libre y liberó el turno al cancelar.
- **HU-06, HU-08 y HU-10.** Pasaron 38 comprobaciones del expediente. Nutrición registró una ficha ficticia y recuperó los tres antecedentes en una nueva sesión. Se rechazaron los valores fuera de ambos extremos del rango para los seis campos de medición. El IMC se actualizó al cambiar el peso. La consulta fechada conservó las mediciones y sus siete apartados quedaron en solo lectura tras el cierre. Queda confirmar el contenido de los apartados con el consultorio.
- **HU-22 y HU-23.** El cálculo recuperó peso, talla y grasa de la última consulta. En Edge coincidieron los resultados esperados de las cinco fórmulas para el paciente ficticio y se verificaron el factor de actividad, los tres objetivos y el ajuste editable. Katch-McArdle y Cunningham mostraron su aviso al faltar grasa. Queda validar los coeficientes y factores con el nutriólogo.
- **HU-24.** El ensayo reprodujo que un valor negativo podía guardarse si los tres porcentajes sumaban 100. La fachada y el formulario requieren ahora un entero entre 0 y 100 en cada campo y se conserva la comprobación de la suma. En Java pasaron cinco comprobaciones de los rangos y la persistencia.

Evidencia en `.cache/revision-continuacion/criterios-20261126/`. Los recorridos iniciales y su limpieza están en `recepcion-agenda-5717302873.txt`, `limpieza-recepcion-5717302873.txt`, `expediente-criterios-v3.txt` y `calculo-criterios-v3.txt`. Los resultados Java están en `macros-despues.txt`, `probar-calendario-google-final.txt` y `probar-confirmaciones-final.txt`.

### Confirmaciones de reserva, impresión y administración

- **HU-21.** Después de guardar una reserva, NutriVida intenta confirmar por correo con JavaMail. WhatsApp está disponible si se configura una plantilla y el paciente elige recibirla en su teléfono internacional. Los avisos contienen fecha, hora, ubicación y código de cita. En Edge se comprobó que ante un rechazo SMTP la cita conserva el código y se puede consultar. Dos solicitudes simultáneas produjeron una cita y un correo capturado por el servidor ficticio.
- **HU-44.** El primer PDF partía la gráfica de IMC entre páginas. El portal ya aplica un formato de impresión que oculta controles y navegación. Edge produjo un PDF de una página con las mediciones y las dos gráficas. Se verificaron tanto el contenido como la imagen del PDF.
- **HU-01 y HU-05.** El listado de edición en Administración usaba solo el consultorio de la sesión. Se añadió **Administración → Consultorio → Consultorios con reservación pública**, con los nombres y enlaces que corresponden a las sedes activas. La lista se actualiza al guardar y con **Actualizar lista**. El acceso a edición y usuarios sigue ligado a la sede de la cuenta.

La prueba de Administración reprodujo la omisión en la versión anterior. La versión corregida pasó 10 comprobaciones en Edge con dos sedes ficticias, incluida la recarga de la página con HTTP 200. En el redespliegue controlado apareció HTTP 404 entre las 10:31:14 y las 10:31:19. Una vez cargado el EAR, el recorrido de alta y recarga quedó sin 404 ni 500. La captura del usuario corresponde a un 404 de Payara y su causa exacta no se pudo confirmar a partir de la imagen.

En ese corte, el EAR estaba en `.cache/despliegues/20261126-103113-060`. Ant compiló y Payara sirvió HTTP 200. El ping JDBC y el esquema de 14 tablas de MySQL 8.0.41 fueron verificados. Los cambios partieron de `e5a4b45475837660afad9f28ab9e150f5ea08370` y se publicaron en `70496e8`.

Pasaron 9 comprobaciones de confirmaciones en Java, 11 del flujo SMTP en Edge y 40 del recorrido de agenda, expediente y portal. También pasaron 22 de pacientes, 4 de sesión con tiempo simulado y 15 de Calendar con proveedor ficticio. La evidencia está en `.cache/revision-continuacion/hu21-5709482589`, incluidos `edge-confirmaciones.txt`, `verificacion-smtp.txt`, `portal-regresion-final.txt`, `portal-impresion-visual.png`, `admin-5710610342.txt`, `admin-5710704599.txt` y `http-durante-despliegue.txt`. Se retiró el SMTP temporal y se limpiaron los consultorios ficticios de cada prueba.

En el corte de confirmaciones, la matriz registraba **11 historias probadas en local, 17 parciales y 16 pendientes**.

Se reprodujeron cuatro problemas de actualización en el despliegue del 25 de noviembre. Si se guardaba una ficha de paciente abierta antes de escribir un antecedente, el antecedente podía desaparecer. La agenda retenía el nombre y teléfono anteriores en el selector. El panel y el portal abiertos podían seguir mostrando una cita después de completarla. Al cerrar una consulta, la cabecera del expediente conservaba el peso anterior. Evidencia en `.cache/revision-continuacion/agenda-5670239286.txt`.

- La ficha general, los antecedentes y las alergias escriben sus propios campos. La edición del paciente conserva los datos clínicos recién guardados y el expediente actualiza la cabecera al cerrar la consulta. **Actualizar datos** vuelve a leer la ficha sin volver a renderizar los formularios clínicos.
- La agenda relee el selector al abrir una cita. Al seleccionar un evento, el calendario y la tabla muestran la misma fecha. La agenda puede actualizarse conservando el rango visible y la edición de duración se hace en el diálogo de cita.
- El panel distingue citas por atender hoy y completadas. La agenda, el panel y el portal se actualizan con su botón o al volver a la vista. En Edge se comprobó el manejador de foco y se probó que un Ajax con la sesión revocada devuelve al acceso.

### Google Calendar (HU-16)

Se añadió la vinculación por consultorio, el cliente de Calendar y una tarea EJB cada cinco minutos. El ciclo cubre los próximos 90 días del calendario principal. Los bloqueos se guardan en `bloqueos_calendario` y afectan tanto el calendario de la agenda como la confirmación de una reserva. La aplicación publica citas con el título **Consulta NutriVida**. El token se guarda cifrado en `vinculos_google_calendar`.

Se comprobó con un proveedor HTTP ficticio la autorización, importación paginada, creación, reprogramación y cancelación de citas, conservación de bloqueos ante una caída y recuperación de un evento borrado. En Edge, un bloqueo de 09:00 a 10:00 dejó libre el turno siguiente, rechazó una reserva que ya se había seleccionado y afectó solo al consultorio indicado. A las 08:45 Payara registró una ejecución automática correcta del temporizador local. Evidencia en `.cache/revision-continuacion/calendario-timer.txt`. La validación de OAuth y de la sincronización con una cuenta real queda pendiente. La [sección de Calendar](README.md#vincular-google-calendar) indica las propiedades del dominio y cómo probar el flujo.

### Corte de Calendar antes de la publicación

En ese corte, el EAR estaba en `.cache/despliegues/20261126-083353-223`. Ant reportó `BUILD SUCCESSFUL`, la portada respondió HTTP 200 y `NutricionMySQLPool` pasó el ping. La inspección de MySQL 8.0.41 confirmó 13 tablas y `historia_dietetica` como `LONGTEXT`. El trabajo seguía local sobre `main` en `53ad585342762ca74131e5ee723d30e6a5e94c17`.

| Verificación | Comprobaciones | Evidencia en `.cache/revision-continuacion/` |
|---|---:|---|
| Java y validaciones de pacientes | 22 | `scripts/probar-validaciones.ps1` |
| Calendar con proveedor ficticio | 15 | `calendario-protocolo-final.txt` |
| Cambios de paciente, agenda, panel y portal | 14 | `agenda-5703812745.txt` |
| Bloqueos de Calendar en Edge y MySQL | 7 | `calendar-final-5703711699.txt` |
| Agenda, expediente, portal y recepción | 38 | `agenda-5703717729.txt` |
| Adjuntos | 24 | `agenda-5703813769.txt` |
| Contactos entre consultorios | 10 | `agenda-5703813123.txt` |
| CRUD de pacientes | 17 | `crud-26-noviembre.txt` |

Se limpiaron los registros ficticios de cada ejecución. En ese corte quedaban por verificar la cuenta real de Calendar, la expiración por inactividad y la impresión del portal. El siguiente módulo de agenda era recordatorios (HU-18).

### Revisión para publicación

Se recompiló y desplegó el EAR sobre la base `53ad585` en `.cache/despliegues/20261126-085842-885`. Payara 5.2022.3 respondió HTTP 200 y pasó el ping de `NutricionMySQLPool`. Volvieron a pasar las 22 pruebas Java de pacientes, las 15 de Calendar con proveedor ficticio y las 110 comprobaciones en Edge. Las pruebas crearon y limpiaron sus consultorios y pacientes ficticios. La evidencia de esta repetición está en `.cache/revision-continuacion/revision-git-despliegue.txt`, `revision-git-crud.txt`, `agenda-5705163907.txt`, `agenda-5705189135.txt`, `agenda-5705221107.txt`, `agenda-5705233588.txt` y `calendar-final-5705160321.txt`.

Se publicó ese lote como `24cd4c9902329e9b13d336ff9ef9fc94a9eaf2e0` en `main` con la identidad Git configurada. GitHub devolvió el mismo SHA.

### Recordatorios de consulta (HU-18)

En **Agenda → Horarios laborales** se puede guardar el margen de 5 a 1440 minutos por consultorio. Las configuraciones nuevas y las filas anteriores con margen nulo usan 30 minutos. El temporizador de Payara activa cada minuto los avisos de citas pendientes y confirmadas. Las vistas clínicas visibles consultan las publicaciones cada 30 segundos y muestran fecha, hora, paciente y motivo a administración y nutrición del mismo consultorio.

El aviso se oculta al cancelar, completar, vencer o mover la cita fuera del margen. Si la cita reprogramada vuelve a quedar dentro del margen, el temporizador actualiza la hora programada en la misma fila. La llave única de MySQL conserva una fila por cita y tipo. El filtro de acceso conserva el instante de la última actividad de la sesión cuando llegan sondeos automáticos.

El EAR activo quedó en `.cache/despliegues/20261126-090802-016` con compilación Ant, HTTP 200 y ping correcto del pool. MySQL 8.0.41 mostró las 14 tablas, la nueva columna de configuración y la FK e índice único de `recordatorios`.

| Verificación | Comprobaciones | Evidencia en `.cache/revision-continuacion/` |
|---|---:|---|
| Recordatorios en Edge y Payara con MySQL | 21 | `recordatorios-verificar-5706249175.txt`, `recordatorios-jdbc-5706249175.txt` y `recordatorios-390.png` |
| Agenda, expediente, portal, adjuntos, contactos y bloqueos de Calendar | 93 | `agenda-5706090285.txt`, `agenda-5706122951.txt`, `agenda-5706155317.txt`, `agenda-5706167607.txt` y `calendar-final-5706086864.txt` |
| CRUD de pacientes en Edge | 17 | `recordatorios-crud.txt` |
| Validación Java de pacientes y filtro con tiempo simulado | 22 + 4 | `recordatorios-validaciones.txt` |

También pasaron las 15 pruebas de Calendar con el proveedor ficticio. Se limpiaron los consultorios, usuarios, citas y pacientes de las pruebas. Quedan la autorización y sincronización real de Calendar (HU-16), la espera real de expiración de sesión y la impresión del portal. La siguiente historia de reserva pendiente es el envío de confirmaciones (HU-21). [Guion de recordatorios](README.md#probar-los-recordatorios-de-consulta-hu-18) y [matriz de historias](docs/UNIDAD_4_REVISION_Y_ENTREGA.md#7-trazabilidad-de-historias-y-pendientes).

### Corte de publicación de los recordatorios

`main`, `origin/main` y `main` en GitHub coincidieron en `e5a4b45475837660afad9f28ab9e150f5ea08370`, que incluye HU-18. Payara 5.2022.3 sirvió `.cache/despliegues/20261126-090802-016` con JDK 17. La portada, el acceso, la reserva y `portal.xhtml` respondieron HTTP 200. Sin sesión, las vistas privadas redirigieron al acceso. `NutricionMySQLPool` pasó el ping y una consulta de metadatos confirmó las 14 tablas esperadas de MySQL 8.0.41.

Se repitieron 22 pruebas de pacientes, cuatro de sesión con tiempo simulado y 15 de Calendar con proveedor ficticio. Las 131 comprobaciones en Edge corresponden a los recorridos registrados en la sección de HU-18. La matriz cuenta 10 historias probadas en local, 17 parciales y 17 pendientes. El diagrama de cuatro tablas y el guion de CRUD del documento de entrega corresponden al primer avance de noviembre.

## Continuación del 25 de noviembre de 2026

Se ejecutó `git fetch --prune origin` y `git pull --ff-only`. `main` y `origin/main` están en `53ad585342762ca74131e5ee723d30e6a5e94c17`. Al retomar había 24 archivos modificados y 26 nuevos en el árbol local. Ese trabajo y las correcciones de esta sesión siguen en el árbol de trabajo.

- El alta de un consultorio crea su primera cuenta de administración en la misma transacción. El consultorio de la cuenta determina los accesos, las búsquedas y los cambios de agenda. Recepción abre la agenda al entrar.
- Los horarios y la duración se guardan juntos por consultorio. La disponibilidad pública y el guardado consultan las mismas citas activas. La reserva comprueba el horario dentro de una transacción que bloquea la fila del consultorio.
- La reserva muestra el código de cita. El nutriólogo encuentra el código del portal en el expediente. El portal presenta la próxima cita con confirmación y cancelación, y la evolución de mediciones de consultas cerradas o históricas completadas.
- El historial del expediente consulta las filas persistidas de MySQL. Antes podía conservar vacía una colección de consultas que ya se había cargado y ocultar una consulta recién guardada.
- Se vinculó la configuración antigua de agenda al consultorio principal y se inicializó la versión de las citas antiguas. La estructura se conserva con la ampliación de tablas de EclipseLink. MySQL devuelve `historia_dietetica` como `LONGTEXT`.

La aplicación se ejecuta en [NutriVida local](http://localhost:8080/sistema_nutricion-war/). Usar JDK 17, Payara 5.2022.3 y el EAR raíz. Para repetir la verificación, ejecutar `scripts/probar-validaciones.ps1` y luego `scripts/desplegar-local.ps1`. El acceso de demostración se describe en el README. Los recorridos de pacientes, agenda y consultorio usan registros ficticios que se eliminan al terminar.

El despliegue activo al pedir el traspaso es `.cache/despliegues/20261125-211908-023`. Ant compiló ese EAR y la página respondió HTTP 200. El pool pasó el ping y se verificaron diez tablas en MySQL. Las 22 pruebas Java pasaron antes del último ajuste XHTML. El recorrido de 17 comprobaciones de pacientes pasó en un despliegue previo de esta sesión.

El recorrido en `.cache/revision-continuacion/flujo-agenda.js` confirmó el aislamiento de dos consultorios, reservas simultáneas, reprogramación por recepción, confirmación y cancelación desde el portal, persistencia de los siete apartados y reapertura en solo lectura. Encontró las seis pestañas como paneles independientes después de cambiar el selector de alergias a `pageDirection`. Después venció la espera del mensaje de guardado de antecedentes. La prueba aislada `.cache/revision-continuacion/diagnostico-antecedentes.js` sí guardó y mostró el mensaje. El diagnóstico de evolución mostró las cuatro gráficas. Queda repetir el recorrido integral y confirmar catálogo, filtro de fechas, cálculo, portal con mediciones y bloqueo/desactivación. Se eliminaron los dos consultorios de la ejecución y sus registros ficticios con `FixtureNutricion`.

Al recibir ese traspaso quedaban pendientes los adjuntos del expediente (HU-12 a HU-14) y la unicidad de correo y teléfono de pacientes por consultorio. La [matriz vigente](docs/UNIDAD_4_REVISION_Y_ENTREGA.md#7-trazabilidad-de-historias-y-pendientes) recoge la evidencia de ambos avances.

### Recorrido integral retomado

El guardado de una consulta procesaba otra vez el parámetro JSF `id` y podía dejar el expediente sin paciente para las peticiones siguientes. Se fija el identificador al abrir el expediente y el guardado procesa el formulario de la consulta. La pestaña cambia a solo lectura en la respuesta Ajax y luego se pueden guardar antecedentes en la misma página.

El campo libre de alergias desplazaba el botón Guardar al redimensionarse al perder el foco. Se desactivó ese redimensionamiento en los tres campos de la pestaña. En el portal, las gráficas se redibujan al cambiar el ancho de la ventana.

- Ant compiló y Payara sirvió HTTP 200 desde `.cache/despliegues/20261125-223958-837`. El ping de `NutricionMySQLPool` y las 22 pruebas Java de validación pasaron.
- Edge ejecutó 38 comprobaciones con dos consultorios ficticios. Además de agenda, portal de citas y notas clínicas, guardó y volvió a leer antecedentes y alergias, filtró las cuatro gráficas, comprobó el plan dietético tras recargar, mostró las mediciones cerradas en el portal a 390 px y verificó el bloqueo, desbloqueo y revocación de la sesión de recepción.
- El recorrido quedó en `.cache/revision-continuacion/flujo-agenda-base.js`, el resultado en `.cache/revision-continuacion/agenda-5668168864.txt` y la captura ficticia del portal en `.cache/revision-continuacion/portal-390.png`. `FixtureNutricion` eliminó los dos consultorios creados para esa ejecución.

### Adjuntos y contactos por consultorio

- HU-12 a HU-14. La pestaña **Archivos** carga PDF, JPG y PNG de hasta 10 MB, filtra por Laboratorio, Estudio y Fotografía de progreso, y compara dos fotos de fechas distintas. Se eligió almacenar los archivos en `data/nutricion-adjuntos` del dominio de Payara por defecto y la metadata en `archivos_adjuntos`. La fecha de foto toma el día de carga cuando se deja vacía.
- La descarga requiere una cuenta clínica del mismo consultorio. En Edge se comprobó carga, recarga, descarga, filtro, comparación y denegación con recepción, otra sede y sin sesión. Al borrar el expediente ficticio, su descarga empezó a devolver 404 y el almacenamiento volvió a su conteo anterior.
- Correo y teléfono se validan en el consultorio desde el panel y la reserva pública. `MigracionContactosPacientes` cambia los índices únicos globales de esos campos a `(consultorio_id, email)` y `(consultorio_id, telefono)` al arrancar. MySQL confirmó que `codigo_acceso` conserva el índice único global. Se probó el mismo contacto en dos sedes, rechazo de duplicados dentro de una sede y reutilización del expediente local al volver a reservar.

### Estado entregado

`main`, `origin/main` y la rama `main` del remoto coinciden en `53ad585342762ca74131e5ee723d30e6a5e94c17`. Los cambios anteriores y los de esta continuación están en el árbol local. El EAR activo es `.cache/despliegues/20261125-225514-900`. Ant reportó `BUILD SUCCESSFUL`, la portada respondió HTTP 200, el pool `NutricionMySQLPool` pasó el ping y volvieron a pasar las 22 pruebas Java.

La corrida final utilizó Edge, Payara y MySQL locales. Los siguientes resultados quedan en `.cache/revision-continuacion/`.

| Recorrido | Comprobaciones | Resultado |
|---|---:|---|
| Agenda, expediente, portal y recepción | 38 | `agenda-5669014772.txt` |
| Adjuntos | 24 | `agenda-5669018664.txt` y `archivos-comparacion.png` |
| Contactos entre consultorios | 10 | `agenda-5669043806.txt` |
| CRUD de pacientes | 17 | `crud-final.txt` |

Se limpiaron los dos consultorios ficticios de cada recorrido integral y el paciente ficticio del CRUD. MySQL 8.0.41 mostró 11 tablas, los dos índices compuestos y `historia_dietetica` como `LONGTEXT`. El esquema coincidió al redesplegar. Metadatos en `esquema-antes-contactos.txt` y `esquema-final.txt`. El README tiene un guion manual de adjuntos y los archivos de prueba están en `.cache/revision-continuacion/adjuntos-qa/`.

Quedan por verificar la expiración real de sesión a 30 minutos, la impresión del resumen del portal y los criterios parciales de la matriz. El siguiente módulo pendiente en el orden del README es sincronización de agenda con Google Calendar (HU-16).

## Revisión de referencia del 15 de noviembre de 2026

**Leer este archivo al iniciar otro chat.** Revisión realizada el 15 de noviembre de 2026, a petición de revisar la explicación del profesor, todo `ARCHIVOS`, instalaciones necesarias, modelos e implementación.

El 16-11-2026 se agregó `AGENTS.md` en la raíz para indicar a futuros chats de este proyecto que lean esta guía y el README, y consulten los materiales pertinentes sin pedir al usuario que repita sus rutas. Abrir la conversación en esta misma carpeta; esto conserva instrucciones y contexto en archivos, no una garantía de recordar íntegramente conversaciones anteriores.

## Rutas y orden de lectura

Raíz del proyecto:

```text
C:\Users\yaxti_cm5rg3t\Documents\MI LAP 2\ESCUELA\NOVENO SEMESTRE\ENFOQUE AGIL\UNIDAD 4\sistema_nutricion
```

Material original del profesor:

```text
C:\Users\yaxti_cm5rg3t\Documents\MI LAP 2\ESCUELA\NOVENO SEMESTRE\ENFOQUE AGIL\UNIDAD 4\ARCHIVOS
```

1. `README.md`: contrato de stack, especificación objetivo y 44 HU. Mantener Java EE 8 `javax.*`, Ant/NetBeans, JDK 17, Payara 5.2022.3, JSF 2.3 y PrimeFaces 5.0. No migrar tecnologías para resolver tareas de clase.
2. `docs/MATERIALES_PROFESOR.md`: índice de todos los archivos del profesor, páginas concretas, herramientas mencionadas y qué ya está instalado.
3. `docs/UNIDAD_4_REVISION_Y_ENTREGA.md`: modelo actual de cuatro tablas, diccionario, comportamiento, estados, navegación, secuencias, validaciones, matriz de las 44 HU y guion demostrable.
4. `docs/GUIA_CUESTIONARIO.md`: 35 preguntas con respuestas y un ejercicio para el lunes.
5. `docs/consultas-demostracion.sql`: consultas de solo lectura de estructura, FK e integridad, y búsqueda de datos ficticios.

## Qué pidió el profesor y qué permanece incierto

Mostrar para el martes modelo de datos implementado con BD, plantillas/Facelets, comportamiento, secuencias y funcionamiento; al final relacionarlo con historias, modelos y validadores. La revisión del programa se basará en la documentación. El lunes habrá cuestionario de esos fundamentos.

Las fechas 16/17-11-2026 son inferidas como lunes/martes siguientes, no una fecha expresamente dicha por el profesor. «Fanpages» se interpreta provisionalmente como **Facelets**: el estudiante respondió que no se le escuchaba bien y supone que era eso. No hay autorización o evidencia para crear una página de Facebook. No hay rúbrica separada en la carpeta revisada; confirmar formato final y alcance si el profesor lo precisa.

## Material disponible y búsqueda rápida

Son **6 archivos**: Head First Web Design (553 p.), configuración del servidor (3 p.), manual PrimeFaces 5.0 (573 p.), selección Web Engineering (72 p.), `itext-2.1.7.jar` y `poi-3.16.jar`.

La revisión inventarió todos y consultó las secciones pertinentes. No fue una inspección visual exhaustiva de las 1201 páginas ni una auditoría integral de dependencias. En particular:

- Ingeniería es un PDF de imágenes. Se hizo OCR **local** de sus 72 páginas con Windows y se guardó cada página PNG. El idioma instalado es `es-MX`; revisar visualmente diagramas/citas porque el texto del libro es inglés.
- PrimeFaces tiene extracción inicial con letras separadas: para búsquedas normalizar espacios o extraer `extraction_mode="layout"`. Ya hay extractos legibles de páginas importantes.
- Caché persistente local: `.cache/materiales-profesor/` (ignorada por Git). `inventario.json` contiene nombres, tamaños y SHA-256; `*.json` contiene texto por página; `web-engineering-ocr/ocr.json` y `pagina-NNN.png` contienen OCR e imágenes.
- Buscar con `python scripts/buscar-materiales.py 'sequence'` o `'DataExporter'`; no volver a extraer todos los libros para cada consulta.
- Web Engineering PDF p. 15: casos de uso/actividades; 16-17: clases y estados; 18-21: navegación; 22-23: presentación; 24-25: secuencias. Es selección de páginas impresas discontinuas.
- PrimeFaces p. 12: dependencias opcionales; 128-130: exportación; 365-366: resetInput. Las referencias son páginas PDF desde 1.

**No se encontró instalación adicional obligatoria para este avance.** MySQL, Connector/J, NetBeans/Ant, JDK 17, Payara y PrimeFaces ya estaban. iText/POI son JAR opcionales para PDF/XLS, no programas instalables con doble clic. Se conservaron en ARCHIVOS sin incorporarlos. Las herramientas de modelado/diseño citadas por los libros son ejemplos, no órdenes de instalación. POI 3.16 está fuera del soporte actual de Apache; no introducirlo por mera presencia en la carpeta.

## Estado real del proyecto

Base al comenzar la revisión: `main`, commit `cb632b1`, árbol limpio. El 16-11-2026 el usuario autorizó subir el trabajo a Git. Se comprobó mediante fetch que `origin/main` seguía en esa base y se preparó la publicación de correcciones, pruebas, scripts y documentos con la identidad Git configurada. Consultar `git log -1`, `git status` y el SHA remoto para verificar el resultado actual de la publicación.

Se excluyó de la publicación el ajuste local de `nbproject/project.properties` que deja `j2ee.platform.classpath` vacío. Se conservó en el árbol de trabajo sin sobrescribirlo; no forma parte de las correcciones de esta revisión. Los PDF originales, la caché/OCR, las capturas, las configuraciones privadas de NetBeans y las credenciales tampoco se publican.

Hay cuatro entidades/tablas: Usuario/usuarios, Paciente/pacientes, Cita/citas y Consulta/consultas. Se verificaron sus columnas, FK y UNIQUE en **MySQL 8.0.41**, con el pool `NutricionMySQLPool`, recurso `jdbc/nutricion` y unidad `NutricionPU`. Se leyeron solo metadatos, sin imprimir credenciales.

El recorrido demostrado cubre sitio público, acceso, panel y CRUD **básico** de pacientes. El documento de entrega distingue cada HU parcial/pendiente. Faltan, entre otros, Consultorio y aislamiento, roles NUTRIOLOGO/RECEPCION, antecedentes completos, catálogo, agenda/consultas con interfaces, gráficas, adjuntos, portal e integraciones. No declarar que el sistema completo o HU-06 está terminado.

### Cambios implementados

- `PacienteFacade.guardar/validar`: nulos, nombre recortado, correo básico/longitud, normalización con Locale.ROOT, teléfono sin letras/10-15 dígitos, nacimiento requerido/no futuro y longitudes de textos; conservar las comprobaciones de duplicados.
- `vistas/pacientes/lista.xhtml`: validadores JSF y longitudes; `p:resetInput` en Nuevo/Editar para descartar valores inválidos cancelados. El fallo se reprodujo antes de corregir.
- `plantillas/plantillamenu.xhtml`: formulario alrededor de los botones de confirmación para quitar avisos JSF de componentes sin formulario.
- `src/conf/application.xml`: declaración explícita EAR/EJB/WAR y contexto web para el despliegue expandido.
- Scripts, pruebas y documentación enlazados desde el README. `.cache` y `.playwright-cli` excluidos de Git.

### Verificación obtenida

- Ant con JDK 17: **BUILD SUCCESSFUL**. Persisten avisos de source 8 sin bootstrap classpath; no se cambió el contrato de compilación.
- Java sin servidor/BD, EntityManager simulado: **22/22 pruebas** de validación y persist/merge. Comando `scripts/probar-validaciones.ps1`.
- Pool real: Ping correcto; cuatro tablas, FK y UNIQUE inspeccionadas por JDBC con `scripts/InspeccionarBase.java` (solo lectura).
- Edge/Playwright contra Payara y MySQL reales: **17 comprobaciones** de autenticación, campos requeridos, formatos, reglas, duplicados, reinicio de diálogo, CRUD, persistencia con recarga/nueva sesión y logout. Archivo `tests/recorrido-pacientes.js`.
- Se usó un paciente ficticio propio por ejecución con correo `u4.qa.*@example.invalid` y se eliminó al finalizar. No se modificaron las tres muestras existentes. La prueba automatizada escribe en la BD de desarrollo; no correrla en producción.
- Capturas locales en `.cache/evidencias-u4/`. No son evidencia de agenda, consulta clínica completa, roles, IA, producción, concurrencia o aceptación externa.
- No hay medición de cobertura global ni CI verificada. La sesión de 30 min está configurada; no se probó expiración mediante una espera real.

## Entorno y ejecución actual

```text
NetBeans: C:\Program Files\NetBeans-25\netbeans
JDK 17: C:\Users\yaxti_cm5rg3t\AppData\Local\Programs\EclipseAdoptium\jdk-17.0.21+9
Payara: C:\Users\yaxti_cm5rg3t\payara5-nutricion
Dominio: glassfish/domains/domain1
MySQL: servicio MySQL80, puerto 3306
Connector/J: glassfish/domains/domain1/lib/mysql-connector-j-8.3.0.jar
Aplicación: http://localhost:8080/sistema_nutricion-war/
Consola: http://localhost:4848/
```

`java` del PATH es JDK 23. Para este proyecto elegir JDK 17 explícitamente. La ruta abreviada de Payara apunta a la instalación existente; no borrar dominio ni recursos. Al cerrar esta revisión se dejó el servidor local activo con la aplicación desplegada; comprobar puertos/procesos en el próximo chat, sin asumir que siguen activos.

### Incidencia de despliegue y solución comprobada

`asadmin deploy dist/sistema_nutricion.ear` informó éxito, pero produjo HTTP 404 y ClassNotFoundException de clases web que sí estaban en el archivo. Repetir despliegue, reiniciar y agregar solamente application.xml no resolvieron el EAR empaquetado en este dominio. Desplegar un directorio con **ambos módulos EJB y WAR expandidos**, más el descriptor explícito, sí funcionó.

`scripts/desplegar-local.ps1` compila y prepara esa copia en `.cache/despliegues/<fecha>/`, despliega **solo** `sistema_nutricion`, y verifica la página pública HTTP 200. La ruta activa al completar las correcciones del formulario fue `.cache/despliegues/20261115-221932-138`; consultar la configuración local de Payara antes de cualquier limpieza o redeploy. Una ejecución posterior cambia esa ruta.

No borrar la copia activa. El script conserva copias anteriores para evitar eliminar una que el servidor tenga abierta. Si se decide limpiarlas, comprobar primero ubicación activa y bloqueos. Los intentos diagnósticos anteriores en `.cache/despliegue/` y `.cache/despliegue-u4-explicito/` no son fuentes del proyecto.

El primer `clean dist` encontró un JAR bloqueado en `dist/gfdeploy` del despliegue anterior: se retiró solo esta aplicación y se compiló de nuevo. No se desinstaló ni borró Payara. El nivel de log de classloading se aumentó temporalmente y se devolvió a INFO. El OCR de ingeniería terminó sus 72 páginas, pero PowerShell terminó con error al liberar WinRT; la caché quedó completa. No usar su código de salida como prueba de que falten páginas. El renderizado experimental de PrimeFaces se detuvo al quedarse esperando; la extracción textual sí se obtuvo.

El auxiliar experimental de OCR se conservó únicamente en `.cache/herramientas/leer-pdf-ocr.ps1`, fuera de los scripts entregados/versionables, por ese fallo de liberación de WinRT. Para continuar leyendo se dispone de las 72 imágenes y el OCR completo; no es necesario ejecutarlo de nuevo.

### Comandos útiles

```powershell
git status --short
git log -1 --oneline
Get-NetTCPConnection -State Listen -LocalPort 8080,4848,3306 -ErrorAction SilentlyContinue
.\scripts\probar-validaciones.ps1
.\scripts\desplegar-local.ps1
python scripts\buscar-materiales.py 'Sequence'
```

Para inspeccionar la base, compilar `scripts/InspeccionarBase.java` **en `.cache/revision-base`**, añadir Connector/J al classpath y pasar el `domain.xml` local como argumento. No mostrar el XML completo: contiene secretos. No poner resultados de análisis dentro de `build/`, porque el empaquetado raíz incluye esa carpeta en el EAR.

## Entrega de avance (23-11-2026, equipo de Cristian)

Se preparó la entrega pedida por el profesor (PDF con portada, modelos de presentación/navegación/datos, secuencias, interacción y capturas de pruebas; script de tablas; proyecto en zip; txt con enlace) en `C:\Users\Cristian Hernández\Downloads\Entrega_U4_sistema_nutricion\`. Los diagramas nuevos (HTML + PNG) representan **solo** la funcionalidad implementada; los de `docs/diagramas/` (no versionados) modelan el sistema objetivo (WhatsApp, IA, citas en línea) y no se usaron como «funcionalidad realizada».

Evidencia obtenida en esa máquina con un entorno portátil en `C:\Tools\sistema_nutricion-entorno` (JDK 17.0.21.1, Payara 5.2022.3 en **puerto 8081** porque 8080 lo ocupa otro proceso, MySQL 8.0.41 sin servicio de Windows, Connector/J 8.3.0; credenciales locales fuera del repositorio). Sin NetBeans/Ant allí: compilación con `javac --release 8` y despliegue del EAR expandido. Resultados: compilación correcta (26 clases), ping al pool `NutricionMySQLPool`, 4 tablas y 3 FK generadas por JPA, **22/22** pruebas de `PacienteFacadeTest` y **17/17** comprobaciones del recorrido en Edge, con paciente ficticio `u4.qa.*@example.invalid` eliminado al final. El script SQL se exportó con `mysqldump --no-data` de esa base. Falta pegar en `enlace_proyecto.txt` el enlace compartido del zip.

### Arranque para presentación (26-11-2026, equipo de Cristian)

`git pull --ff-only` llevó `main` a `e5a4b45` (recordatorios HU-18). En el entorno portátil: MySQL con `mysqld --defaults-file=my.ini`, `asadmin start-domain`, ping de `NutricionMySQLPool` correcto, Ant (NetBeans-25 + `descargas/javaee-api-8.0.jar`) `BUILD SUCCESSFUL`, EAR expandido desplegado en `C:\Tools\sistema_nutricion-entorno\despliegues\` (ruta en `ultimo-despliegue.txt`). MySQL mostró 14 tablas; consultorio `principal`. Prueba HTTP: portada, acceso, reservar y portal 200; login de admin y las cinco vistas privadas renderizan. URL: `http://localhost:8081/sistema_nutricion-war/`. No se repitieron los recorridos de Edge en esta máquina.

Ajustes de UX pedidos ese día (sin commit): se quitó de `acceso.xhtml` la nota con la cuenta de prueba. La consulta/cancelación por código de cita salió del final de `reservar.xhtml` a una página propia `mi-cita.xhtml` (`MiCitaBean`, acepta `?codigo=`), enlazada en el menú público, en la cabecera de Reservar, en la confirmación de reserva («Ver mi cita») y en el portal. El portal ahora avisa si se escribe un código de cita en lugar del código de acceso. Ant correcto, redespliegue y prueba HTTP: detalle con código válido, mensaje con código inexistente y aviso en el portal.

Arranque del 27-11-2026: `git pull --ff-only` llevó `main` a `a84bcda` (SMAE, pagos, recuperación); los ajustes locales anteriores se reaplicaron y en `acceso.xhtml` se conservó el enlace de recuperación sin la nota de cuenta de prueba. MySQL y `domain1` arrancados, ping de `NutricionMySQLPool` correcto, Ant `BUILD SUCCESSFUL` y EAR expandido redesplegado (ruta en `ultimo-despliegue.txt`). MySQL mostró 16 tablas, incluidas `planes_alimenticios` y `porciones_plan`, y la columna `consultas.fecha_pago`. HTTP 200 en portada, acceso, recuperar, mi-cita, reservar y portal. No se repitieron recorridos en Edge.

## Próximo paso académico

Ensayar el guion y el cuestionario, comprobar qué formato de entrega pide el profesor y retomar los criterios pendientes de la matriz de historias antes de ampliar funcionalidades.

## Prompt listo para otro chat

> Continúa NutriVida en este repositorio de Windows. Lee AGENTS.md, CONTINUIDAD_UNIDAD_4.md, README.md y la matriz de Unidad 4. Verifica HEAD, GitHub, cambios locales, Payara y MySQL. El 3 de diciembre se cerró el rediseño de Inicio, Agendar cita, Portal del paciente, Mi cita y Acceso del nutriólogo sobre `d3390a3`. Se corrigió la confirmación del portal y se comprobaron la impresión, el cierre y la cancelación con datos ficticios ya retirados. Payara sirve el EAR en 8080 y el pool JDBC pasó el ping. La comparación está en `.cache/portada-publica-20261203/comparar.html`. Mantén Java EE 8 con `javax.*`, NetBeans/Ant, JDK 17, Payara 5.2022.3, JSF 2.3 y PrimeFaces 5.0.
>
> Retoma la auditoría de cumplimiento con el código vigente. Coteja la caducidad, Twilio y dieta con los nuevos commits antes de actualizar la matriz. Queda acreditar el recorrido real de citas y los avisos de WhatsApp, verificar el aislamiento entre consultorios y obtener la validación clínica y la aceptación de OSMO. Alinea los modelos y el manual, y conserva la evidencia de pruebas, producción con respaldo, capacitación y acta. Usa datos ficticios en QA y actualiza el mismo informe de Word en Descargas con los avances antes de «Resumen para exponer».
