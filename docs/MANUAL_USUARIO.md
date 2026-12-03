# Manual de usuario de NutriVida

Guía rápida por perfil para el consultorio. Describe lo que hoy está implementado y probado en local.
Lo que depende de cuentas externas (Google Calendar, correo y WhatsApp reales) y los módulos fuera del
alcance actual (asistente de WhatsApp con IA y planes con IA) se indican al final.

- Dirección local: `http://localhost:8080/sistema_nutricion-war/` (en el entorno portátil, puerto 8081).
- Perfiles: **Administración**, **Nutrición**, **Recepción** y **Paciente**.

| Módulo | Administración | Nutrición | Recepción | Paciente |
|---|:-:|:-:|:-:|:-:|
| Administración (consultorio y usuarios) | ✔ | — | — | — |
| Expediente, mediciones, notas, archivos | ✔ | ✔ | — | — |
| Cálculo dietético y plan alimenticio | ✔ | ✔ | — | — |
| Agenda | ✔ | ✔ | ✔ | Solo su cita |
| Horarios de atención | ✔ | ✔ | — | — |
| Pagos | ✔ | ✔ | ✔ | — |
| Panel de indicadores (Inicio) | ✔ | ✔ | — | — |
| Portal del paciente | — | — | — | ✔ con su código |

## 1. Primeros pasos: registrar el consultorio

1. En **Acceso**, pulsa **¿Tu consultorio aún no usa NutriVida? Regístralo** (página `registro.xhtml`).
2. Captura el nombre, teléfono, correo de contacto y dirección del consultorio. La dirección aparece en las
   confirmaciones de cita.
3. Captura el nombre, correo y contraseña (mínimo 6 caracteres) de la cuenta de administración y confírmala.
4. Al terminar, la pantalla muestra el enlace público de reservación del consultorio. Pulsa **Ir al acceso**.

Cada consultorio tiene su propio espacio de datos: pacientes, agenda, pagos y archivos de otro consultorio
no son visibles con estas credenciales. El servidor puede desactivar el registro público con la propiedad
`nutricion.registro.publico=false`; en ese caso, el alta se hace desde **Administración → Consultorio**.

## 2. Administración

**Iniciar sesión.** Escribe correo y contraseña en **Acceso**. Tras tres intentos fallidos la cuenta se
bloquea temporalmente. La sesión termina tras 30 minutos sin actividad. Si olvidaste la contraseña, usa
**¿Olvidaste tu contraseña?**: el enlace del correo dura 30 minutos y sirve una sola vez.

**Usuarios.** En **Administración → Usuarios y roles** crea cuentas de Nutrición o Recepción, edítalas, desactívalas
o desbloquéalas. Desactivar una cuenta cierra su sesión abierta.

**Consultorio.** En **Administración → Consultorio** edita los datos de tu consultorio. La lista
**Consultorios con reservación pública** muestra los enlaces de reserva de las sedes activas.

**Horarios.** En **Horarios** (Agenda → Horarios laborales):

- En la cuadrícula semanal, **arrastra** sobre un día para marcar un bloque de atención; un clic crea un
  bloque de una consulta. Un día admite varios bloques, por ejemplo 09:00–11:00, 13:00–14:00 y 16:00–18:00.
- Arrastra un bloque para moverlo o sus bordes para ajustarlo; la × lo quita. En el celular, mantén
  presionado antes de arrastrar.
- Para dejar un día sin atención, quita todos sus bloques. Cada bloque muestra cuántos turnos caben.
- Pulsa **Guardar configuración**; mientras tanto verás «Cambios sin guardar».
- En la fila superior define la duración de la consulta, la anticipación mínima para reservar, el
  recordatorio (5 a 1440 minutos antes) y el periodo de pacientes activos (7 a 365 días).

Los cambios se reflejan de inmediato en los horarios que ofrece la reservación pública.

**Google Calendar.** En Windows, si tienes el JSON del cliente configurado para NutriVida en **Descargas**, el **Run** de NetBeans prepara su dominio local de Payara. Después, desde **Horarios**, pulsa **Vincular Google Calendar** y autoriza tu Gmail. El temporizador importa los eventos ocupados y publica las citas como «Consulta NutriVida».

## 3. Nutrición

**Pacientes.** En **Pacientes** busca, registra, edita o elimina expedientes. Nombre, fecha de nacimiento,
correo y teléfono son obligatorios; correo y teléfono no se repiten dentro del consultorio. Al pulsar el
nombre se abre el **expediente**:

| Pestaña | Uso |
|---|---|
| Nueva consulta / Editar consulta | Peso, talla (IMC automático), % grasa, masa muscular, grasa visceral, % agua, cintura y cadera; monto y estado de pago (inicia en **Pendiente**; para **Cerrar consulta** debe estar en **Pagado** con un monto mayor a cero); nota clínica en siete apartados. **Guardar borrador** permite seguir editando; **Cerrar consulta** la deja en solo lectura. |
| Historial de consultas | Consultas anteriores; las cerradas se abren en solo lectura. |
| Antecedentes clínicos | Heredofamiliares, personales patológicos y no patológicos. |
| Alergias e intolerancias | Catálogo y texto libre. El plan alimenticio las respeta. |
| Evolución y gráficas | Una gráfica por indicador, filtro por fechas y comparativo contra la consulta anterior, resaltado según el objetivo. |
| Cálculo dietético | Cinco fórmulas de gasto energético, factor de actividad, objetivo, ajuste calórico editable y distribución de macronutrientes (cada porcentaje de 0 a 100, suma 100). |
| Archivos | PDF, JPG o PNG hasta 10 MB, por categoría (Laboratorio, Estudio, Fotografía de progreso); comparación de dos fotografías. |
| Plan alimenticio | **Revisar catálogo SMAE**, **Generar borrador SMAE** de cinco tiempos, confirmar revisión, **Aprobar plan** y **Entregar al portal**. |

El código del portal del paciente aparece en la cabecera del expediente; entrégalo al paciente.

Para atender una cita programada, pulsa **Atender** en su fila de **Agenda**. Desde el expediente también puedes seleccionar **Cita de esta consulta**. Guardar el borrador conserva el estado de la cita. Al cerrar la consulta, la cita vinculada cambia a **Completada**.

**Inicio (panel).** Citas de hoy, pacientes activos, ingresos del mes contra el anterior, asistencia por
paciente y recordatorios de consulta. Se actualiza solo mientras está visible.

## 4. Recepción

Recepción entra directamente a la **Agenda** y solo ve Agenda y Pagos.

- **Agenda.** Calendario mensual y tabla de citas con estados Pendiente, Confirmada, Cancelada, Completada y No asistió. Una cita guardada como **Apartada** reserva el turno solo 15 minutos; si no se confirma antes, se cancela sola y el turno vuelve a quedar libre.
  **Nueva cita** agenda a un paciente; al editar una cita puedes reprogramarla (el sistema rechaza horarios
  ocupados o fuera del horario de atención) o cancelarla, lo que libera el turno.
- **Pagos.** **Cobros por liquidar** lista las consultas en curso con cobro pendiente. Filtra por
  paciente y fecha, elige el método y pulsa **Liquidar**. El cobro pasa a **Pagos registrados**, que muestra
  la fecha de pago, la consulta, el monto y el método. Los ingresos del panel suman esos pagos. Si se
  elimina el expediente, sus cobros se conservan como «Paciente eliminado» y los ingresos no cambian.

Recepción no puede abrir expedientes, cálculos ni planes.

## 5. Paciente

- **Agendar cita** (`reservar.xhtml?c=<consultorio>`): elige día y hora libres, escribe tus datos y confirma.
  Sin el enlace de un consultorio, primero lo eliges de la lista. Cada paciente puede tener una cita próxima
  reservada en línea; para cambiarla, cancélala en **Mi cita** y reserva otra. Si los datos de contacto no
  coinciden con los registrados o ya tienes una cita próxima, verás un aviso general; tras tres avisos
  seguidos hay que esperar 10 minutos o comunicarse con el consultorio.
  Recibes un **código de cita**; si el consultorio configuró correo o WhatsApp, también un aviso.
- **Mi cita**: con el código de cita consulta fecha, hora y ubicación, o cancela.
- **Portal paciente**: con el **código de acceso** que te da el consultorio, consulta tu próxima cita
  (confirmar o cancelar), la evolución de peso e IMC, tus mediciones y el plan alimenticio entregado.
  **Imprimir resumen** genera una hoja de una página. El portal no muestra notas clínicas.

## 6. Pendientes y fuera del alcance actual

- Validar con cuentas reales Google Calendar, el correo SMTP y la plantilla de WhatsApp de confirmación.
- Validar con el consultorio los siete apartados de la nota, los coeficientes del cálculo y el catálogo SMAE.
- Fuera del alcance acordado: asistente de WhatsApp con IA (HU-30 a HU-36, HU-40), ajustes del plan en
  lenguaje natural (HU-27) y repertorio regional oaxaqueño (HU-29).
