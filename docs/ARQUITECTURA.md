# Arquitectura, modelo de datos e integraciones de NutriVida

Documento técnico de HT-03 y HT-08. Describe el sistema tal como está implementado; los requisitos
objetivo están en el [README](../README.md#especificación-funcional-del-sistema-guía-para-desarrollar).
Actualizado el 29-11-2026.

## 1. Plataforma y módulos

| Elemento | Versión |
|---|---|
| Plataforma | Java EE 8 (`javax.*`) |
| Servidor | Payara Server 5.2022.3 con JDK 17 |
| Interfaz | JSF 2.3 + PrimeFaces 5.0 |
| Persistencia | JPA 2.2 / EclipseLink, unidad `NutricionPU`, recurso `jdbc/nutricion` (MySQL 8.0) |
| Construcción | NetBeans + Ant |

La aplicación empresarial `sistema_nutricion` (EAR) reúne dos módulos:

- **EJB** (`sistema_nutricion-ejb`): entidades JPA (`com.nutricion.entidades`), fachadas y servicios
  `@Stateless` / `@Singleton` (`com.nutricion.servicios`) y utilidades (`com.nutricion.util`).
- **WAR** (`sistema_nutricion-war`): vistas Facelets, managed beans `@Named`, el filtro `FiltroAcceso`,
  el servlet de descarga de archivos y el callback OAuth de Google.

```
vista .xhtml ──► managed bean @Named (WAR) ──@EJB──► fachada/servicio (EJB) ──► EntityManager ──► MySQL
```

Las vistas y los beans no usan `EntityManager`. Las reglas de negocio lanzan `ReglaNegocioException`
(`@ApplicationException(rollback = true)`), que revierte la transacción y llega como mensaje a la vista.

## 2. Aislamiento por consultorio (HU-01, HU-05)

- Cada cuenta de `usuarios` pertenece a un consultorio; el consultorio de la sesión determina todas las
  consultas JPQL de pacientes, citas, consultas, pagos, archivos, horarios, avisos y planes.
- `pacientes`, `usuarios`, `pagos`, `horarios_laborales`, `configuracion_agenda`, `archivos_adjuntos`,
  `vinculos_google_calendar` y `bloqueos_calendario` tienen la FK `consultorio_id`. Citas, consultas y planes
  se aíslan a través del paciente.
- Correo y teléfono del paciente son únicos por consultorio (`MigracionContactosPacientes`).
- El alta de un consultorio crea su cuenta de administración en la misma transacción, desde
  **Administración** o desde el registro público `registro.xhtml` (desactivable con
  `nutricion.registro.publico=false`; tiene campo trampa y espera de un minuto por sesión).
- `FiltroAcceso` protege `/vistas/*`, valida sesión, inactividad de 30 minutos y revisión de credencial, y
  limita a Recepción a Agenda y Pagos y a Administración la ruta `/vistas/admin`.

## 3. Modelo de datos (18 tablas)

| Tabla | Entidad | Contenido | HU |
|---|---|---|---|
| `consultorios` | `Consultorio` | Nombre, contacto, dirección, slug público, activo | HU-01, HU-05 |
| `usuarios` | `Usuario` | Rol ADMIN/NUTRIOLOGO/RECEPCION, bloqueo, recuperación de contraseña | HU-02 a HU-04 |
| `pacientes` | `Paciente` | Datos personales, antecedentes, código de portal | HU-06, HU-42 |
| `alergias`, `paciente_alergias` | `Alergia` | Catálogo de alergias e intolerancias y su relación con el paciente | HU-07, HU-26 |
| `consultas` | `Consulta` | Mediciones, nota clínica en siete apartados, cierre, monto y estado de cobro | HU-08, HU-10 |
| `pagos` | `Pago` | Cobro liquidado: consultorio, paciente, consulta (única), monto, método, estado y fecha de liquidación | HU-38, HU-39 |
| `archivos_adjuntos` | `ArchivoAdjunto` | Metadatos de PDF/JPG/PNG; el archivo vive fuera del WAR | HU-12 a HU-14 |
| `horarios_laborales`, `bloques_horario` | `HorarioLaboral`, `BloqueHorario` (`@Embeddable`) | Un registro por día y sus bloques de atención (hasta 12 por día) | HU-15 |
| `configuracion_agenda` | `ConfiguracionAgenda` | Duración, anticipación, aviso, periodo de pacientes activos | HU-15, HU-18, HU-37 |
| `citas` | `Cita` | Fecha, estado, origen, código público, versión optimista | HU-17, HU-20, HU-43 |
| `recordatorios` | `Recordatorio` | Aviso publicado por cita y tipo | HU-18 |
| `vinculos_google_calendar`, `bloqueos_calendario` | `VinculoGoogleCalendar`, `BloqueoCalendario` | Token cifrado y ocupaciones importadas | HU-16, HU-19 |
| `planes_tratamiento` | `PlanTratamiento` | Fórmula, GEB, GET, meta y macronutrientes | HU-22 a HU-24 |
| `planes_alimenticios`, `porciones_plan` | `PlanAlimenticio`, `PorcionPlan` | Plan SMAE aprobado y sus porciones por tiempo | HU-25, HU-26, HU-28 |

**Pagos.** La consulta conserva el monto acordado y el estado de cobro; `PagoFacade.sincronizar` mantiene
un pago por consulta cuando el cobro está liquidado. Al liquidar desde **Pagos** se registra la fecha de
liquidación. `MigracionPagos` registra al arrancar los cobros anteriores a la tabla (con la fecha de la
consulta si faltaba la de liquidación). Los ingresos del panel suman `pagos.monto` por fecha de liquidación.
Al eliminar un paciente se retiran primero sus pagos, avisos y archivos.

**Bloques de atención.** `DisponibilidadService.normalizarBloques` ordena los bloques del día, une los
contiguos y rechaza los encimados, los mal formados y más de 12 por día. Los turnos se generan dentro de cada
bloque y una cita debe caber completa en uno. Los días guardados antes de `bloques_horario` se leen desde sus
columnas `hora_inicio`/`hora_fin` (y `hora_inicio2`/`hora_fin2`) hasta que se vuelven a guardar. La vista
`configuracion.xhtml` usa `resources/js/horario-semanal.js` (cuadrícula con arrastre por puntero, toque largo y
teclado) e intercambia los bloques con el servidor por el texto de `BloquesSemana`.

EclipseLink crea o amplía las tablas al desplegar (`create-or-extend-tables`). Al hacerlo intenta volver a
crear FK existentes y registra avisos `Duplicate foreign key constraint name`; son esperados y no afectan
el despliegue.

## 4. Tareas programadas

| Temporizador | Frecuencia | Función |
|---|---|---|
| `ProgramadorRecordatorios` | Cada minuto | Publica avisos de consulta dentro del margen configurado |
| `SincronizadorCalendario` | Cada 5 minutos | Importa ocupaciones y publica citas en Google Calendar |

Arranque: `InicioDatos` (consultorio principal, catálogo y muestras), `MigracionContactosPacientes` (índices
por consultorio) y `MigracionPagos` (cobros históricos).

## 5. Servicios externos

| Servicio | Componente | Configuración (propiedades JVM de Payara) | Sin configuración |
|---|---|---|---|
| Google Calendar (OAuth 2.0 + API v3) | `GoogleCalendarClient`, `SincronizadorCalendario` | `nutricion.google.clientId`, `clientSecret`, `redirectUri`, `clave` | La agenda funciona sin bloqueos externos y la pantalla indica que falta configuración |
| Correo (JavaMail) | `NotificacionService`, `RecuperacionCorreo` | Recurso `mail/nutricion`; `nutricion.recuperacion.urlBase` | La reserva conserva el código y avisa que no se envió el correo |
| WhatsApp Cloud API (confirmación) | `NotificacionService` | `nutricion.whatsapp.version`, `numeroId`, `token`, `plantilla`, `idioma` | La opción no aparece en la reserva |
| Proveedor de IA | — | `ia.endpoint`, `ia.apiKey`, `ia.modelo` (previsto) | Fuera del alcance actual; el plan SMAE usa reglas en Java |

Los secretos no se versionan. En lugar de clases `*Simulado` dentro de la aplicación, los protocolos se
prueban sin credenciales con proveedores HTTP ficticios: `scripts/probar-calendario-google.ps1` (15
comprobaciones) y `scripts/probar-confirmaciones.ps1` (9). La aplicación degrada cada integración como se
indica en la tabla cuando falta su configuración.

## 6. Despliegue

`scripts/desplegar-local.ps1` compila el EAR con Ant, lo expande (EJB y WAR) en `.cache/despliegues/<fecha>` y
lo despliega con `asadmin`; el EAR empaquetado provocaba `ClassNotFoundException` en este dominio. Las
pruebas Java sin servidor están en `scripts/probar-validaciones.ps1`. Ver la
[continuidad](../CONTINUIDAD_UNIDAD_4.md) para el estado y la evidencia de cada corte.
