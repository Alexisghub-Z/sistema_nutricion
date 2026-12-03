# Sistema de Nutrición — Proyecto empresarial Java EE (Ant)

## Revisión y entrega de Unidad 4 (15-11-2026)

- [Continuidad para otro chat](CONTINUIDAD_UNIDAD_4.md): rutas, estado comprobado y cómo retomar.
- [Trabajo técnico y demostración](docs/UNIDAD_4_REVISION_Y_ENTREGA.md): modelo de datos, comportamiento,
  secuencias, trazabilidad de las 44 historias, validadores y guion de exposición.
- [Material del profesor e instalaciones](docs/MATERIALES_PROFESOR.md): los seis archivos de `../ARCHIVOS`,
  páginas de consulta y dependencias opcionales.
- [Guía de cuestionario](docs/GUIA_CUESTIONARIO.md): 35 preguntas con respuestas y un ejercicio.
- [Manual de usuario](docs/MANUAL_USUARIO.md): guía rápida para administración, nutrición, recepción y paciente.
- [Arquitectura e integraciones](docs/ARQUITECTURA.md): capas, aislamiento por consultorio, 17 tablas,
  temporizadores y servicios externos.

El punto de partida de esa revisión fue el sitio público, el login, el panel y el CRUD de pacientes en MySQL.
La continuidad del proyecto registra el avance de expediente, agenda, reservación, consultorios,
portal, recordatorios y confirmaciones de reserva. [Continuidad del proyecto](CONTINUIDAD_UNIDAD_4.md).

Para este equipo se dispone de
`scripts/desplegar-local.ps1` (compilación y despliegue expandido), `scripts/probar-validaciones.ps1`
y `tests/recorrido-pacientes.js`; sus alcances y evidencias se explican en el trabajo técnico.

Proyecto empresarial hecho con **Java - Ant** en NetBeans, del lado de **Java EE** (no Jakarta EE):

| Elemento     | Versión                          |
|--------------|----------------------------------|
| Plataforma   | Java EE 8                        |
| Servidor     | Payara Server 5.2022.3           |
| JDK          | 17                               |
| Interfaz     | JSF 2.3 + PrimeFaces 5.0         |
| Persistencia | JPA 2.2 (EclipseLink de Payara)  |

## Estructura: 3 módulos

```
sistema_nutricion/                 ← 1. Aplicación empresarial (EAR): el "índice" que une los módulos
├── build.xml
├── nbproject/                       project.xml, project.properties, build-impl.xml
├── src/conf/MANIFEST.MF
│
├── sistema_nutricion-ejb/         ← 2. Módulo EJB: lógica de negocio y datos
│   ├── nbproject/
│   └── src/
│       ├── conf/                    persistence.xml, beans.xml, MANIFEST.MF
│       └── java/com/nutricion/
│           ├── entidades/           Entidades JPA: Usuario, Paciente, Cita, Consulta + enums
│           ├── servicios/           Session beans @Stateless (fachadas) + InicioDatos (@Singleton @Startup)
│           └── util/                Cálculos (IMC, etc.), hash de contraseñas, excepciones
│
└── sistema_nutricion-war/         ← 3. Módulo Web (WAR): vistas JSF
    ├── nbproject/
    ├── lib/primefaces-5.0.jar
    ├── src/java/com/nutricion/web/
    │   ├── beans/                   Managed beans (@Named) que llaman a los EJB
    │   ├── filtros/                 Filtro que protege /vistas/*
    │   └── util/
    └── web/                         (Web Pages)
        ├── WEB-INF/                 web.xml, glassfish-web.xml, faces-config.xml, beans.xml
        ├── resources/               css, img, js
        ├── plantillas/              plantilla.xhtml (pública) y plantillamenu.xhtml (panel)
        ├── vistas/                  Páginas privadas del nutriólogo (requieren sesión)
        │   ├── dashboard.xhtml
        │   └── pacientes/lista.xhtml
        ├── index.xhtml              Página pública
        └── acceso.xhtml             Inicio de sesión
```

Cómo fluye una petición:

```
vista .xhtml  ──►  managed bean (WAR)  ──@EJB──►  session bean @Stateless (EJB)  ──►  EntityManager / entidad JPA  ──►  BD
```

### Plantillas

Las dos plantillas usan zonas `ui:insert` como en clase: `titulo`, `content` y `top`/`bottom` (pública); el panel (`plantillamenu.xhtml`) tiene `menu` lateral verde, cabecera con `titulo` y `content`, igual que paulnutriologo
(`plantillamenu.xhtml` también tiene `menu`). Cada página usa `ui:composition template="..."` y llena
las zonas con `ui:define`.

## Abrir y ejecutar en NetBeans

1. **File → Open Project** y elige la carpeta del repositorio (`sistema_nutricion`, la del triángulo).
   Comprueba que también aparezcan `sistema_nutricion-ejb` y `sistema_nutricion-war` como proyectos
   abiertos. Si solo aparece el EAR, expande **Java EE Modules**, haz clic derecho en cada módulo
   y selecciona **Open Project**.
2. Si pregunta por el servidor: **Resolve Missing Server Problem** → elige *Payara Server*
   (5.2022.3) en los tres proyectos, configurado con **JDK 17** (*Servers → Payara Server → Java →
   Java Platform*). Configura primero MySQL según la sección **Base de datos**.
3. Clic derecho sobre `sistema_nutricion` → **Clean and Build**, y luego **Run** (o **Deploy**).
4. Abre `http://localhost:8080/sistema_nutricion-war/`.

Si Run muestra **The Java EE server classpath is not correctly set up**, comprueba los pasos 1 y 2:
los módulos EJB y WAR también necesitan la asociación local a Payara. Ejecuta el EAR principal;
abrir únicamente el EAR no siempre inicializa la configuración de sus módulos en NetBeans.

Si aparece **Starting of server Payara Server is not supported. Please, start the server manually**,
revisa el registro del servidor en **Tools → Servers**. Payara debe estar registrado como servidor
**local**, con la carpeta `glassfish/domains` y el dominio `domain1`; un registro sin carpeta de
dominios se interpreta como remoto y no permite arrancarlo desde Run. Corrige el registro usando
la misma instalación y dominio existentes, sin borrar el dominio ni su configuración JDBC.
Después reinicia NetBeans y vuelve a ejecutar el EAR.

Si al iniciar Payara aparece **no se ha encontrado o cargado la clase principal LAP**, revisa
si la instalación está bajo una ruta con espacios (por ejemplo `MI LAP 2`). El lanzador del IDE
puede separar esa ruta al construir el comando Java. Configura el servidor con una ruta sin
espacios hacia la misma instalación y carpeta de dominios; conserva sus recursos JDBC.

**Usuario de prueba:** `admin@nutricion.com` / `admin123`. Se crea solo la primera vez que se despliega,
junto con algunos pacientes y citas de ejemplo.

### Arrancar el servidor Payara

**Desde NetBeans:** pestaña **Services → Servers → Payara Server** → clic derecho → **Start**.
Con **Run** sobre `sistema_nutricion` también se arranca solo y despliega la app.

**Desde la terminal** (Payara instalado en `~/payara5`, con JDK 17):

```bash
export AS_JAVA=/usr/lib/jvm/java-17-openjdk-amd64
~/payara5/bin/asadmin start-domain              # arranca el servidor
~/payara5/bin/asadmin deploy --force=true dist/sistema_nutricion.ear   # despliega
~/payara5/bin/asadmin stop-domain               # lo detiene
```

- Aplicación: http://localhost:8080/sistema_nutricion-war/
- Consola de administración de Payara: http://localhost:4848

### Base de datos

La aplicación utiliza MySQL por medio del recurso JNDI `jdbc/nutricion` configurado en Payara 5.
Las credenciales se configuran en el servidor, no en el código ni en Git. La base H2 anterior
no se migra automáticamente y sus datos permanecen separados.

**Configuración inicial en desarrollo:**

1. En MySQL, crea una base vacía exclusiva para el proyecto, por ejemplo con
   `CREATE DATABASE sistema_nutricion CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;`.
   Si ya existe una base con ese nombre, verifica su contenido antes de utilizarla: al desplegar,
   EclipseLink puede crear o extender tablas.
2. Descarga [MySQL Connector/J](https://dev.mysql.com/downloads/connector/j/) y coloca su archivo
   JAR en `glassfish/domains/domain1/lib/` del dominio de **Payara 5** que uses. Reinicia ese
   dominio para que el servidor cargue el controlador.
3. En la consola de administración de Payara (`http://localhost:4848`), abre **Resources →
   JDBC → JDBC Connection Pools → New**. Crea `NutricionMySQLPool`, tipo `javax.sql.DataSource`,
   con la clase `com.mysql.cj.jdbc.MysqlDataSource`. En las propiedades del pool configura
   `serverName=127.0.0.1`, `portNumber=3306`, `databaseName=sistema_nutricion`, `user` y
   `password` con los datos de tu servidor. Usa una cuenta de aplicación con permisos sobre esa
   base. Agrega también `sslMode=REQUIRED` y `fallbackToSystemKeyStore=false`: se exige cifrado
   y se evita que Connector/J presente los certificados propios de Payara como certificados
   de cliente de MySQL. Entra al pool y pulsa **Ping** para comprobar la conexión.
4. En **Resources → JDBC → JDBC Resources → New**, crea el recurso `jdbc/nutricion` y asígnale
   el pool `NutricionMySQLPool`.
5. Ejecuta **Clean and Build** y **Run** del proyecto empresarial. EclipseLink crea o amplía las tablas de
   `NutricionPU` al desplegar. Si la base está vacía de usuarios, se insertan datos de ejemplo.

No agregues contraseñas al README, archivos del proyecto ni comandos compartidos. El recurso y
su contraseña quedan en la configuración local del servidor, que debe mantenerse privada.

Si el Ping muestra **Communications link failure** pero MySQL responde desde Workbench, revisa
el registro de Payara. En este equipo el fallo de negociación TLS se resolvió con las propiedades
anteriores, sin desactivar SSL. Consulta la [documentación de seguridad de Connector/J](https://dev.mysql.com/doc/connector-j/en/connector-j-connp-props-security.html).

Para revisar las tablas en MySQL Workbench después del despliegue, actualiza **Schemas →
sistema_nutricion → Tables** o ejecuta:

```sql
USE sistema_nutricion;
SHOW TABLES;
```

#### Avance de conexión con tablas

La unidad `NutricionPU` registra los consultorios, usuarios y pacientes, el catálogo de alergias,
las citas, consultas, pagos, planes de tratamiento y alimenticios, horarios, configuración de agenda, adjuntos,
vínculos y bloqueos de Calendar, y recordatorios de consulta.
Las citas pertenecen a un paciente. Las consultas pertenecen a un paciente y pueden vincularse con una cita.
Las pantallas acceden a los datos mediante las fachadas EJB.

Para demostrarlo con datos de ejemplo en un dominio de desarrollo:

1. Ejecuta **Clean and Build** y **Run** sobre la aplicación empresarial. Revisa que Payara
   termine el despliegue sin errores de conexión o creación de tablas.
2. Inicia sesión con el usuario de prueba indicado arriba. El inicio de sesión consulta la tabla
   `usuarios`; el panel lee pacientes, citas y consultas.
3. En **Pacientes**, registra un paciente de prueba con correo y teléfono únicos. Comprueba que
   aparezca en la lista; vuelve a iniciar sesión y verifica que siga apareciendo. Puedes eliminar
   el registro de prueba desde la misma pantalla.

La carga de muestras se ejecuta solo cuando no hay usuarios en la base de ese dominio. Los datos de
ejemplo y la contraseña publicada son exclusivamente para desarrollo. Al desplegar, la migración de
contactos crea índices únicos por consultorio para el correo y el teléfono y retira los índices globales
de esos dos campos. El código del portal tiene su propio índice único global.

#### Probar adjuntos en el expediente

1. Abre [NutriVida local](http://localhost:8080/sistema_nutricion-war/) e inicia sesión con la cuenta de prueba.
2. En **Pacientes**, registra una persona ficticia y abre su expediente desde el nombre.
3. En **Archivos**, elige **Laboratorio**, carga un PDF de prueba y pulsa **Subir archivo**. El nombre del PDF en la tabla abre su descarga. El filtro **Laboratorio** muestra los archivos de esa categoría.
4. Carga un JPG y un PNG como **Fotografía de progreso** y asigna fechas distintas, ambas de hoy o anteriores. Selecciona las dos fotos y pulsa **Comparar fotos**.

El máximo por archivo es 10 MB (10 485 760 bytes). La fecha de una foto toma el día de carga cuando el campo queda vacío.
MySQL guarda los metadatos y Payara guarda los archivos en `data/nutricion-adjuntos` dentro del dominio.
La propiedad JVM `nutricion.adjuntos.dir` permite indicar otra ruta absoluta de almacenamiento privado fuera
del WAR. La carga y la descarga están disponibles a administración y nutrición dentro de su consultorio.

#### Comprobar las actualizaciones del expediente y la agenda

1. Abre la agenda y en otra pestaña cambia el nombre o teléfono de un paciente ficticio desde **Pacientes**. Al regresar, **Nueva cita** muestra sus datos actuales. **Actualizar agenda** vuelve a consultar la tabla y el calendario.
2. En **Agenda**, edita una cita de hoy y cambia su estado a **Completada**. Al volver al panel, o al pulsar **Actualizar panel**, baja el contador por atender y sube el de completadas. Las citas completadas salen de **Próximas citas**.
3. Abre el expediente y cierra una consulta ficticia con peso, talla y su cobro en **Pagado**. La cabecera actualiza sus mediciones. Con el portal del mismo paciente abierto, pulsa **Actualizar portal** para consultar sus mediciones y cita vigente.

El botón **Actualizar datos** del expediente vuelve a leer la ficha y recalcula los resultados dietéticos que dependen de ella. Los campos de los formularios clínicos conservan lo que estás capturando.

Desde **Agenda → Atender** se abre la consulta vinculada a esa cita. Si abres **Nueva consulta** en el expediente, el formulario propone la cita del día cuando es la única pendiente o confirmada y ya llegó su hora. Puedes elegir la cita correcta si hay varias o dejar **Sin cita** para una atención espontánea. Guardar un borrador conserva el estado de la cita. Al **Cerrar consulta** con el cobro registrado, la cita vinculada pasa a **Completada**.

#### Consultar el panel, el comparativo y los pagos

1. En **Horarios**, guarda **Periodo de pacientes activos** entre 7 y 365 días. El valor inicial es 60. **Inicio** cuenta una vez a cada paciente con una consulta cerrada o una cita ligada completada dentro de ese periodo. El panel visible actualiza los indicadores y citas cada 20 segundos.
2. En **Inicio**, compara los ingresos del mes actual y anterior. La variación se muestra cuando el mes anterior tiene ingresos. La tabla de asistencia usa citas pasadas **Completada** y **No asistió**. Un porcentaje inferior a 80 se resalta para seguimiento.
3. En **Pagos**, administración, nutrición y recepción pueden filtrar cobros pendientes de consultas en curso por nombre y fecha. Selecciona el método, pulsa **Liquidar** y confirma. El cobro sale de la lista y aparece en los ingresos del mes de liquidación.
4. En un expediente con dos consultas, abre **Evolución y gráficas**. El comparativo muestra los valores y cambios de los indicadores. El último objetivo guardado aplica el resaltado al peso para pérdida o mantenimiento y a la masa muscular para ganancia.

La consulta guarda el monto, método, estado y `fecha_pago`. Cada cobro liquidado queda además en la tabla `pagos`, una fila por consulta, y aparece en **Pagos → Pagos registrados** con su fecha de liquidación. Los ingresos del panel suman esos pagos. Al desplegar, `MigracionPagos` registra los cobros pagados anteriores a la tabla con la fecha de la consulta cuando falta la de liquidación. El cobro solo tiene dos estados, **Pendiente** y **Pagado**. Una consulta nueva inicia en **Pendiente**, así que un borrador no suma ingresos. Para cerrar la consulta el cobro debe estar **Pagado** con un monto mayor a cero: una consulta concluida siempre tiene su pago. **Pagos** lista los cobros pendientes de consultas en curso y permite liquidarlos; si el expediente seguía abierto, al guardarlo se conserva el cobro liquidado. Al desplegar, `MigracionPagos` convierte en **Pendiente** los cobros que quedaron como «Parcial».

#### Registrar un consultorio desde el sitio público (HU-01)

En **Acceso**, pulsa **¿Tu consultorio aún no usa NutriVida? Regístralo**. La página `registro.xhtml` pide los datos del consultorio y la cuenta de administración, y crea ambos en una sola transacción. Al terminar muestra el enlace de reservación del consultorio nuevo. Un correo de administración ya registrado se rechaza sin crear el consultorio.

La propiedad JVM `nutricion.registro.publico=false` desactiva el registro público; el alta sigue disponible en **Administración → Consultorio**. El formulario tiene un campo trampa oculto y admite un alta por minuto en cada sesión del navegador.

#### Configurar los horarios de atención (HU-15)

En **Horarios**, la cuadrícula semanal muestra los bloques de atención de cada día. Cada día admite varios bloques (hasta 12), por ejemplo de 09:00 a 11:00, de 13:00 a 14:00 y de 16:00 a 18:00. Un día sin bloques no recibe citas.

- **Arrastra** sobre un día para crear un bloque; un clic crea un bloque de una consulta.
- Arrastra un bloque para moverlo o sus bordes para cambiar el inicio o el fin. La × lo quita.
- En el celular, mantén presionado un momento antes de arrastrar.
- Con teclado: las flechas mueven el bloque enfocado, Mayúsculas y flechas cambian su fin y Suprimir lo quita.

Los bloques se ajustan a franjas de 30 minutos. Cada bloque indica cuántos turnos de la duración configurada caben. Los bloques encimados o contiguos se unen. **Guardar configuración** aplica los cambios; mientras no se guarden aparece «Cambios sin guardar». La reservación pública ofrece turnos solo dentro de los bloques y la agenda rechaza citas que no quepan completas en uno de ellos.

#### Recuperar contraseña (HU-04)

En **Acceso**, abre **¿Olvidaste tu contraseña?** y escribe el correo de la cuenta. El enlace del mensaje dura 30 minutos y permite un solo cambio. Tras cambiar la contraseña, vuelve a iniciar sesión. Las sesiones anteriores de esa cuenta pierden acceso.

Configura `nutricion.recuperacion.urlBase` con la URL de NutriVida, incluido su contexto web. El enlace usa HTTPS o HTTP para pruebas en `localhost` o `127.0.0.1`. El correo usa `mail/nutricion`. Si el dominio tiene un recurso de correo separado, indica su nombre JNDI en `nutricion.recuperacion.recursoCorreo`. [OWASP sobre recuperación de contraseña](https://cheatsheetseries.owasp.org/cheatsheets/Forgot_Password_Cheat_Sheet.html).

#### Comprobar la edición de macros

1. En un expediente ficticio, abre **Cálculo dietético** con una consulta cerrada que tenga peso, talla y porcentaje de grasa.
2. Cambia el objetivo y el ajuste calórico. La meta y los gramos se recalculan con la distribución que se muestra en el formulario.
3. Escribe o pega los porcentajes de proteínas, lípidos y carbohidratos. Cada campo requiere un entero de 0 a 100 y los tres deben sumar 100. Al salir del campo se actualizan los resultados. Guarda un plan válido y recarga el expediente para recuperar la meta y los gramos.

#### Probar el primer plan alimenticio SMAE

1. Inicia sesión como nutrición o como administrador del consultorio. Abre un expediente ficticio en **Pacientes** y guarda la meta y los macros en **Cálculo dietético**. En **Alergias e intolerancias**, guarda las restricciones que apliquen al ejemplo.
2. Abre **Plan alimenticio** y pulsa **Ver qué alimentos se excluyen por alergias** para consultar las medidas por equivalente y las restricciones guardadas. La tabla indica qué alimentos se excluyen y distingue las restricciones sin ingrediente coincidente de las pendientes de verificar.
3. Pulsa **Siguiente: calcular porciones**. Compara la meta guardada, el aporte diario y los márgenes que aplica el generador. Revisa los alimentos, cantidades y equivalentes de cada tiempo. Si alguna restricción queda pendiente de verificar o no hay una combinación compatible, la pantalla muestra el motivo. Todas las opciones del catálogo de alergias tienen regla (Fructosa quita manzana y mango; Sulfitos no excluye alimentos frescos y prohíbe a la IA vino, embutidos, fruta deshidratada y similares). En el texto libre se reconocen plurales («huevos», «nueces»), sinónimos («maní», «camarones»), alimentos fuera del catálogo («fresa», «chocolate»), que la IA no puede usar, y alergias que no son de comida («penicilina», «polen»). Si se guardan alergias con un borrador abierto, la pantalla avisa que hay que generar otro; al aprobar, Java vuelve a revisar las restricciones vigentes.
4. Confirma la revisión y pulsa **Aprobar plan**. Para compartirlo, pulsa **Entregar al portal**. Ambos pasos vuelven a leer el cálculo y las alergias. Si el cálculo cambió o una restricción impide usar una porción, genera otro borrador.
5. Abre el **Portal del paciente** con el código de ese expediente. **Tu plan alimenticio** muestra los alimentos y cantidades del plan entregado. Si guardas una restricción incompatible, la sección desaparece al pulsar **Actualizar portal** o al volver a entrar.

El borrador propone un día en cinco tiempos con medios equivalentes. Este primer cálculo usa 16 alimentos de ocho grupos y admite un desvío de hasta ±5% en energía y ±10% en cada macro, con un margen mínimo de 2 g para metas positivas. Una meta de 0 g exige 0 g. La revisión clínica cubre las porciones, el etiquetado y el contacto cruzado. Queda validar el alcance del catálogo y las tolerancias con el consultorio. [Aportes por equivalente del IMSS](https://www.imss.gob.mx/sites/all/statics/guiasclinicas/225GRR.pdf#page=9) · [Medidas caseras del IMSS](https://www.imss.gob.mx/sites/all/statics/salud/guias_salud/CARTERA_ALIMENTACION_2024_DIGITAL.pdf#page=9).

[Casos ficticios para revisar el catálogo, las restricciones y los márgenes con el consultorio](docs/UNIDAD_4_REVISION_Y_ENTREGA.md#revisión-con-el-consultorio).

`scripts/probar-validaciones.ps1` comprueba el rechazo de porcentajes negativos, mayores de 100 u omitidos, y de una suma distinta de 100. También verifica que la fachada guarde los valores válidos de los extremos del rango.

#### Platillos y ajustes en lenguaje natural con IA (HU-27)

En **Pacientes → Expediente → Plan alimenticio**, con un borrador SMAE generado, el bloque **Platillos y ajustes con IA** permite:

- **Proponer platillos.** La IA redacta un platillo por tiempo de comida (nombre, descripción corta) con los alimentos y las porciones que Java ya calculó. No cambia calorías, macros ni cantidades. Cada platillo debe usar **exactamente** los alimentos de su tiempo; Java rechaza cualquier respuesta que agregue o quite ingredientes, use un formato distinto, nombre un alimento restringido para el paciente (incluidos sus equivalentes: sin lácteos tampoco hay queso, yogur ni crema) o mencione un alimento del catálogo que no está en ese tiempo. Si la primera respuesta no sirve, se reintenta una vez diciéndole a la IA por qué.
- **Pedir ajustes en lenguaje natural**, por ejemplo «sin lácteos» o «más variedad en la cena». La IA solo interpreta la indicación en una de dos cosas: alimentos a quitar (Java **recalcula las porciones sin ellos** y conserva la meta guardada) o una indicación de estilo para los platillos. Se acumulan hasta 10 ajustes sobre el mismo borrador. Si la indicación pide cambiar calorías, macros o cantidades, se rechaza y se remite a Cálculo dietético. Si algo falla, el borrador queda como estaba.
- **Aprobar.** Los platillos y los ajustes pedidos se guardan con el plan aprobado (tablas `platillos_plan` y la columna `ajustes_solicitados`) y el paciente ve los platillos en el portal. Al aprobar, entregar y mostrar en el portal se vuelve a validar el texto contra las alergias vigentes: si se registra después una que un platillo nombra, el portal oculta el plan.

Requiere las propiedades `nutricion.ia.endpoint`, `nutricion.ia.apiKey` y `nutricion.ia.modelo` de la sección **Asistente de WhatsApp con IA**. Sin ellas, los botones aparecen deshabilitados y el borrador SMAE sigue funcionando. A la IA solo se le envían los códigos y las medidas de las porciones y el texto de los ajustes: **no escribas datos personales del paciente en un ajuste**. Los platillos son propuestas: el nutriólogo debe revisarlos antes de aprobar (HU-28), porque Java no puede comprobar ingredientes que no estén en el catálogo, como una salsa o un aderezo.

**Pruebas.** `scripts/probar-platillos-ia.ps1` (o `.sh` en Linux) ejecuta 60 comprobaciones con datos ficticios: validación estricta de la respuesta, alergias y equivalentes, reintento, ajustes y fallas de la IA. No usa cuentas reales. La cocina regional oaxaqueña (HU-29) no está incluida.

#### Dieta con alimentos elegidos por la IA (HU-25 y HU-27)

Es la forma de generar la dieta de `paulnutriologo`: en **Pacientes → Expediente → Plan alimenticio**, el botón **Generar dieta con IA** (junto a **Generar borrador SMAE**, que sigue funcionando sin IA) hace que la IA elija los **alimentos concretos y sus medidas caseras** de todo el SMAE, no solo de los 16 del catálogo.

- **Qué hace Java.** Calcula la meta, los macros y cuántos equivalentes de cada grupo van en cada tiempo de comida, con las restricciones del paciente. De ahí salen las kcal y los macros, así que la IA no puede moverlos.
- **Qué hace la IA.** Elige con qué alimentos y medidas se cumplen esos equivalentes. Recibe la tabla de porciones verificadas del equipo y los alimentos prohibidos para el paciente.
- **Qué valida Java.** La suma de equivalentes por grupo y tiempo debe cuadrar **exacta**; si no, se reintenta una vez diciéndole a la IA qué grupo falló. Si aun así no cuadra, el borrador se muestra con el aviso y **no se puede aprobar** (el botón se deshabilita y el servidor también lo rechaza). Un alimento que nombra algo restringido para el paciente (con sus equivalentes: sin lácteos tampoco queso ni yogur) siempre se rechaza. Cuando la IA nombra un alimento cuya medida Java conoce (los 16 del catálogo y algunos más, como pasta o pan de caja), **la medida la calcula Java a partir de los equivalentes**, porque el modelo ligero se equivocó en la prueba real (por ejemplo 60 g de atún para 1.5 equivalentes en lugar de 45 g). Para el resto de los alimentos, la medida de la IA se respeta y debe revisarla el nutriólogo.
- **Chat de ajustes.** El mismo cuadro **Pide un ajuste en lenguaje natural** (por ejemplo «sin lácteos» o «más variedad en la cena») regenera la dieta completa con todos los ajustes acumulados, hasta 10. Si pide quitar alimentos, Java recalcula los equivalentes sin ellos y conserva la meta; pedir cambiar calorías o macros se rechaza.
- **Aprobar.** Las porciones que eligió la IA se guardan como cualquier plan (código `LIBRE_<grupo>`). Al aprobar, entregar y mostrar en el portal se vuelve a validar el texto contra las alergias vigentes.

Requiere las propiedades `nutricion.ia.*` de la sección **Asistente de WhatsApp con IA**. A la IA se le envían la meta, los equivalentes, las indicaciones del ajuste y los **términos prohibidos** del paciente (por ejemplo «cacahuate»), nunca su nombre, teléfono ni correo. Con `gpt-4o-mini` cada llamada tardó entre 9 y 21 segundos.

**Cocina oaxaqueña (HU-29).** El catálogo incluye seis ingredientes regionales: quelites, chayote, flor de calabaza, mango, queso Oaxaca y chapulines. La casilla **Preferir cocina oaxaqueña**, junto a **Generar dieta con IA**, pide a la IA priorizarlos cuando el grupo de equivalentes lo permita; la preferencia se conserva en el chat de ajustes. Sus medidas son provisionales y deben validarse con el nutriólogo. El queso Oaxaca es lácteo: una restricción de lácteos o de lactosa lo excluye.

**No incluye** lo demás del módulo de Paul: recetario de varias opciones por tiempo, sustituciones por alimento, perfil de estilo del nutriólogo, historial y variedad entre dietas, edición manual de la dieta, versiones ni exportar a Word. El generador de equivalentes es el del equipo, con sus ocho grupos del SMAE.

**Pruebas.** `scripts/probar-dieta-ia.ps1` (o `.sh` en Linux) ejecuta 56 comprobaciones con datos ficticios: lo que Java pide, validación de la respuesta, medidas, alergias, reintento y fallas de la IA.

#### Ver consultorios con reservación pública

Abre **Administración → Consultorio**. La sección **Consultorios con reservación pública** muestra las sedes activas y sus enlaces de reserva, incluidas las que se dieron de alta antes. Tras crear una sede activa, aparece en la lista. **Actualizar lista** consulta las sedes sin recargar la página. La tabla de edición y las cuentas de usuario quedan ligadas al consultorio de la sesión.

#### Vincular Google Calendar

La agenda puede usar el calendario principal de una cuenta de Google por consultorio. El ciclo cada cinco minutos toma los próximos 90 días. Los eventos ocupados aparecen como bloques en la agenda y restan disponibilidad en la reservación. Las citas próximas se publican con el título **Consulta NutriVida** y sin los datos del paciente. NutriVida conserva el último conjunto de bloqueos cuando falla la lectura.

1. Habilita Calendar API en Google Cloud. Configura [Marca y Público](https://developers.google.com/workspace/guides/configure-oauth-consent) y, si está en pruebas, añade el correo que autorizará Calendar. En **Acceso a datos** agrega `https://www.googleapis.com/auth/calendar.events.owned`.
2. Crea un [cliente OAuth de tipo Aplicación web](https://developers.google.com/identity/protocols/oauth2/web-server). Registra `http://localhost:8080/sistema_nutricion-war/api/google/callback` en **URI de redireccionamiento autorizados**. Guarda el archivo `client_secret_….json` en **Descargas** con su nombre original, fuera del repositorio. Si el Payara local usa otro puerto, registra la URL con ese puerto.
3. En Windows, ejecuta **Run** sobre el EAR raíz `sistema_nutricion` en NetBeans. Antes de desplegar, el proyecto busca en Descargas el JSON que contiene el retorno del dominio local de Payara seleccionado. `scripts/desplegar-local.ps1` también lo busca. La primera ejecución crea `config/nutrivida-calendar.properties` con permisos privados de Windows. Las siguientes conservan el archivo y la clave. Si faltan datos o hay varios clientes compatibles, el mensaje de despliegue indica cómo continuar y la aplicación puede abrirse.
4. En **Agenda → Horarios laborales**, pulsa **Vincular Google Calendar** y autoriza el Gmail registrado como usuario de prueba. Comprueba la hora de sincronización y que una reserva ficticia aparezca como **Consulta NutriVida**. **Desvincular** retira la autorización almacenada por NutriVida y los bloqueos importados.

Para elegir un JSON de otra carpeta o actualizar el secreto del mismo cliente, usa PowerShell con la cuenta de Windows que ejecuta Payara:

```powershell
.\scripts\configurar-calendario-google.ps1 -ArchivoOAuth "$env:USERPROFILE\Downloads\client_secret_NOMBRE_DEL_ARCHIVO.json"
```

Para otro entorno indica `-Payara`, `-Dominio` o `-UrlRetorno`. Las instalaciones que ya usan `nutricion.google.*` como propiedades JVM conservan su configuración.

Se usa el alcance `calendar.events.owned`. `scripts/probar-calendario-google.ps1` verifica el protocolo con un proveedor ficticio. El recorrido con un consultorio vinculado se documenta en [Continuidad](CONTINUIDAD_UNIDAD_4.md). [Alcances de Calendar](https://developers.google.com/workspace/calendar/api/auth) y [referencia de eventos](https://developers.google.com/workspace/calendar/api/v3/reference/events/list).

Desde **Reserva** y **Mi cita**, el botón **Agregar a mi Google Calendar** abre un evento con el título, el horario y la dirección del consultorio. El código para consultar o cancelar la cita queda en NutriVida.

#### Probar los recordatorios de consulta (HU-18)

1. Inicia sesión con una cuenta de administración o nutrición. Abre **Agenda → Horarios laborales**. Ajusta **Recordatorio de consulta (minutos antes)** y guarda. El valor inicial es 30 y el rango es de 5 a 1440 minutos por consultorio. [NutriVida local](http://localhost:8080/sistema_nutricion-war/).
2. Agenda una cita ficticia pendiente o confirmada con inicio dentro del margen. Deja abierta una vista del panel. **Recordatorios de consulta** muestra la fecha, la hora, el paciente y el motivo.
3. Cancela la cita o muévela a una hora fuera del margen. Comprueba que el aviso deja de aparecer en la siguiente actualización.

Payara ejecuta el temporizador EJB cada minuto. Las vistas clínicas visibles consultan los avisos cada 30 segundos. MySQL guarda una publicación por cita y tipo. Los avisos están disponibles dentro de NutriVida para administración y nutrición del mismo consultorio. Los mensajes para pacientes corresponden a HU-21 y HU-33. [Referencia de `@Schedule`](https://docs.oracle.com/javaee/7/api/javax/ejb/Schedule.html).

`scripts/probar-validaciones.ps1` incluye pruebas del filtro de sesión que simulan los 30 minutos de inactividad mientras hay sondeos automáticos. Usa `-ServletApi` si el JAR de Servlet 4 de Payara está en otra ruta.

#### Confirmaciones de reserva (HU-21)

Al reservar desde el sitio público, la confirmación se intenta después de guardar la cita. Incluye fecha, hora, nombre y dirección del consultorio y código de cita. La pantalla conserva el código aunque el canal no esté configurado, falte la dirección del consultorio o el proveedor rechace el envío.

- **Correo electrónico.** Configura en Payara una sesión JavaMail con el nombre JNDI `mail/nutricion`, remitente y host SMTP. Usa los parámetros de autenticación y TLS de tu proveedor y configura tiempos de conexión, lectura y escritura acordes con el entorno. La reserva toma el correo de la ficha asociada a los datos ingresados. [JavaMail en Payara 5](https://docs.payara.fish/community/docs/5.181/documentation/payara-server/javamail.html).
- **WhatsApp.** La opción aparece si el dominio de Payara tiene las propiedades privadas `nutricion.whatsapp.version`, `nutricion.whatsapp.numeroId`, `nutricion.whatsapp.token`, `nutricion.whatsapp.plantilla` y `nutricion.whatsapp.idioma`. Usa una plantilla aprobada con cuatro parámetros de texto en este orden: fecha, hora, ubicación y código de cita. El paciente elige este canal en la reserva y escribe un teléfono con `+` y código de país. [WhatsApp Cloud API](https://developers.facebook.com/documentation/business-messaging/whatsapp/overview/).

`scripts/probar-confirmaciones.ps1` comprueba el contenido del correo, el número internacional, el cuerpo de la plantilla y las respuestas de un proveedor de WhatsApp ficticio. La configuración real de ambos canales se valida con cuentas autorizadas. Los secretos quedan en el dominio de Payara.

#### Asistente de WhatsApp con IA (HU-35, HU-36 y HU-40)

El asistente contesta por WhatsApp lo que sí puede responder con datos del consultorio y **pasa a una persona** todo lo demás. Cada mensaje sigue este orden: ¿pide hablar con alguien?, ¿es una pregunta clínica o de su plan?, ¿quiere cambiar o cancelar una cita?, ¿es un saludo o una pregunta frecuente (horario, dirección, contacto, reservar)? y, solo si nada aplica, se consulta a la IA. Si la IA falla, devuelve un formato inválido o tiene una confianza menor al umbral, la conversación también se deriva. Después de derivar, el asistente guarda silencio durante 24 h o hasta que alguien marque la conversación como atendida.

- **Panel.** El aviso **WhatsApp por atender** aparece en las páginas del panel de administración y nutrición, y la bandeja **Conversaciones** muestra primero la conversación que lleva más tiempo esperando. Contesta desde tu WhatsApp Business y marca **Atendida** para retirarla. Si pulsas **Avisarme en este navegador** y lo permites, el navegador muestra una notificación cuando llega una conversación nueva, mientras el panel esté abierto (no es Web Push con la pestaña cerrada).
- **Modo prueba.** **Probar asistente** (menú del panel, o desde Conversaciones) permite chatear como si fueras un paciente y ver qué respondería el asistente y por qué: saludo, pregunta frecuente, regla de derivación o IA. Usa las mismas reglas y la misma IA que el servicio real, pero no envía nada por WhatsApp, no guarda nada ni aparece en la bandeja. Funciona sin cuentas ni llaves: sin IA configurada, lo que no sea saludo, pregunta frecuente o regla se deriva. Incluye ejemplos y **Reiniciar**.
- **Privacidad.** A la IA solo se le envían los mensajes recientes de esa conversación y los datos públicos del consultorio: ni el teléfono ni el nombre del paciente. Los temas clínicos no se envían a la IA.
- **Alcance de esta entrega.** No agenda, reagenda ni cancela por WhatsApp, ni envía recordatorios a pacientes (HU-30 a HU-34).

**Configuración en Payara** (propiedades JVM del dominio; los valores no van en Git ni en este archivo):

| Propiedad `nutricion.…` | Uso |
|---|---|
| `whatsapp.version`, `whatsapp.numeroId`, `whatsapp.token` | Envío por WhatsApp Cloud API. Son las mismas de las confirmaciones de reserva. |
| `whatsapp.verifyToken` | Texto que tú eliges y escribes en Meta al registrar el webhook. |
| `whatsapp.appSecret` | Secreto de la app de Meta (**Configuración de la app → Básica**). Firma de los mensajes entrantes. |
| `whatsapp.consultorio` | Opcional. Slug del consultorio que atiende este número; por omisión, el primero activo. |
| `ia.endpoint`, `ia.apiKey`, `ia.modelo` | Endpoint completo de chat compatible con OpenAI (por ejemplo `https://api.openai.com/v1/chat/completions`), su llave y el modelo. |
| `ia.umbral` | Opcional. Confianza mínima de 0 a 1 para responder sin una persona. Por omisión 0.7. |
| `publicUrl` | Opcional. URL pública del sitio; permite dar el enlace de reservación. |

Se agregan en la consola de Payara (**server-config → JVM Settings → JVM Options**) como `-Dnutricion.ia.modelo=…` y requieren reiniciar el dominio. Para no dejar llaves en claro puede usarse un alias de contraseña de Payara (`asadmin create-password-alias`) y escribir `${ALIAS=nombre}` como valor. `whatsapp.baseUrl` existe solo para pruebas locales y únicamente admite `https` o `http` hacia la misma máquina.

**Alternativa con Twilio (como `paulnutriologo`).** Con `nutricion.whatsapp.proveedor=twilio` los mensajes salen por la API de Twilio y entran por `POST /api/whatsapp/twilio`, que valida la firma `X-Twilio-Signature` y entrega el mensaje al mismo asistente (reglas, IA, agenda por WhatsApp y bandeja). Propiedades: `whatsapp.twilioSid`, `whatsapp.twilioToken`, `whatsapp.twilioNumero` (por ejemplo el del Sandbox, `whatsapp:+14155238886`) y `whatsapp.webhookUrl`, la URL pública exacta registrada en Twilio, porque la firma se calcula sobre ella. En la consola de Twilio, **Messaging → Try it out → Send a WhatsApp message → Sandbox settings**, se escribe esa URL en *When a message comes in* (POST). Cada teléfono de prueba debe unirse antes al Sandbox enviando `join <palabra>` al número. Sin la propiedad `proveedor`, todo sigue usando Meta.

**Opciones para demostraciones.** `whatsapp.modoDemo=true` guarda la respuesta del asistente aunque el proveedor no la entregue (se marca «no entregado por WhatsApp») y no deriva la conversación por falla técnica. `whatsapp.siempreIa=true` hace que el asistente nunca derive a una persona: responde saludos y preguntas frecuentes con reglas y todo lo demás con la IA, con orientación general en temas clínicos y sin recetar. Sin estas propiedades se conserva el comportamiento de HU-35 y HU-40. En **Mensajes**, administración y nutrición pueden activar o desactivar la derivación en caliente con el botón del encabezado; el valor vive en memoria y al reiniciar Payara vuelve a la propiedad. Con Twilio, la confirmación de la reserva web (HU-21) se envía como texto libre, sin plantilla, y queda en la conversación del paciente; WhatsApp solo lo entrega si el paciente escribió en las últimas 24 h. La dieta con IA recibe como indicaciones las preferencias y los disgustos del expediente (por ejemplo, vegetariano).

**Registrar el webhook en Meta.** En la app de Meta, **WhatsApp → Configuración**, usa como URL de devolución de llamada `https://<tu dominio público>/sistema_nutricion-war/api/whatsapp/webhook`, el `verifyToken` configurado y suscríbete al campo `messages`. Meta exige HTTPS accesible desde internet, así que en desarrollo hace falta un túnel. El webhook responde 403 mientras falte `verifyToken` o `appSecret` y rechaza cualquier petición sin firma válida (HMAC-SHA256).

**Pruebas.** `scripts/probar-asistente-whatsapp.ps1` (o `.sh` en Linux) compila el módulo EJB y ejecuta 80 comprobaciones con datos ficticios y servidores HTTP locales: palabras clave, firma, lectura del webhook, formato de la IA, decisiones y los clientes de WhatsApp e IA. No usa cuentas reales. La validación de punta a punta con Meta y el proveedor de IA reales sigue pendiente.

#### Agendar, cambiar y cancelar por WhatsApp (HU-30 a HU-34)

Un paciente ya registrado puede escribir al número del consultorio:

- **«Agendar»:** el asistente ofrece hasta cinco días con horario libre y luego hasta seis horas del día elegido. Responde con el número. La cita queda **apartada** con el plazo de `minutosExpiracionApartado`; responde **SÍ** para confirmarla o **NO** para cancelarla. Si no responde a tiempo, el apartado vence y el horario se libera.
- **«Cambiar» o «reagendar»:** mismo menú de días y horas, y la cita se mueve solo si el horario sigue libre.
- **«Cancelar»:** pide confirmación sobre la próxima cita. El horario queda libre al confirmar.
- **Recordatorios:** 24 h antes el asistente pregunta si confirma (SÍ) o cancela (NO); 1 h antes avisa solo si la cita sigue confirmada. Cada aviso se envía una vez.

Lo clínico y las peticiones de hablar con una persona nunca entran a este flujo. Un número sin paciente registrado se deriva a una persona como antes.

**Limitaciones.** WhatsApp solo entrega texto libre dentro de las 24 h posteriores al último mensaje del paciente; fuera de ese plazo el recordatorio debe enviarse como plantilla aprobada. Los números de respuesta y los horarios se validan con las mismas reglas de la agenda interna. La prueba con Meta y con la base de datos aún no se ha hecho: `scripts/probar-agenda-whatsapp.ps1` cubre solo las reglas de intención y respuesta.

## Compilar sin el IDE (opcional)

Con el Ant que trae NetBeans:

```bash
NB=/ruta/a/netbeans
$NB/extide/ant/bin/ant \
  -Dj2ee.platform.classpath=$NB/enterprise/modules/ext/javaee-api-8.0.jar \
  -Dlibs.CopyLibs.classpath=$NB/java/ant/extra/org-netbeans-modules-java-j2seproject-copylibstask.jar \
  clean dist
```

Genera `dist/sistema_nutricion.ear`.

---

# Especificación funcional del sistema (guía para desarrollar)

> **Para el agente de IA / desarrollador:** esta sección es la fuente de verdad de *qué* construir.
> Se adaptó del anteproyecto *"Especificación de Características, Épicas e Historias de Usuario, con
> Cronograma"* (TecNM campus Oaxaca, consultorio **OSMO**) al stack **real** de este repositorio.
> **Todo se implementa con NetBeans + Ant + Java EE 8** como se describe abajo.
> No introducir Spring, Maven/Gradle, Node, React, frameworks JS ni otro servidor.

## 0. Reglas de implementación (obligatorias)

| Tema | Regla |
|------|-------|
| IDE / build | NetBeans + **Ant** (`build.xml` / `nbproject/`). No migrar a Maven ni Gradle. Los `.jar` extra van en `sistema_nutricion-war/lib/` (o `-ejb/lib/`) y se registran en `nbproject/project.properties`. |
| Plataforma | **Java EE 8** con paquetes `javax.*` (equivalente a Jakarta EE 8). **No** usar `jakarta.*`: Payara 5 no lo soporta. JDK 17, Payara Server 5.2022.3. |
| Capas | Vista `.xhtml` (JSF 2.3 + PrimeFaces 5.0) → managed bean `@Named` (WAR) → `@EJB` session bean `@Stateless` (EJB) → entidad JPA → BD. Las vistas y los managed beans **nunca** usan `EntityManager`. |
| Persistencia | JPA 2.2 / EclipseLink, unidad `NutricionPU`. Cada entidad nueva se agrega como `<class>` en `persistence.xml` (`exclude-unlisted-classes=true`). |
| Fachadas | Un `XxxFacade extends AbstractFacade<Xxx>` por entidad, en `com.nutricion.servicios`. Las reglas de negocio lanzan `ReglaNegocioException`. |
| Tareas programadas | Recordatorios, liberación de horarios apartados y sincronización con Google Calendar usan **EJB Timer Service** (`@Schedule` en un `@Singleton`). |
| Servicios REST externos | **Cliente JAX-RS** (`javax.ws.rs.client.ClientBuilder`) + **JSON-B / JSON-P** (incluidos en Payara). Evitar SDKs pesados si basta HTTP. |
| Webhooks entrantes | Endpoints **JAX-RS** (`@Path`, `@ApplicationPath("api")`) en el WAR, p. ej. `/api/whatsapp/webhook`. |
| Correo | **JavaMail** con un recurso `mail/nutricion` configurado en Payara. Las confirmaciones consultan el recurso al enviar para que la reserva siga disponible en dominios sin SMTP. |
| Archivos | Upload con `p:fileUpload` de PrimeFaces; guardar en disco bajo una ruta configurable (fuera del WAR) y la metadata en BD. |
| Gráficas | Gráficas de **PrimeFaces 5.0** (`p:chart` con `LineChartModel`). Sin librerías JS externas. |
| Configuración / secretos | Claves de API (IA, WhatsApp, Google) **no** se versionan: van como *System Properties* / *JNDI custom resources* de Payara o variables de entorno, leídas por un bean `Configuracion`. |
| Seguridad | Contraseñas con `util.Seguridad` (hash). Acceso a `/vistas/*` por `FiltroAcceso`; validar además el **rol** en beans y fachadas. |
| Multiconsultorio | Toda entidad de negocio lleva `consultorio` (FK) y **toda** consulta JPQL filtra por el consultorio del usuario en sesión (ver HU-05). |
| Idioma | Código, paquetes, vistas y mensajes en **español**, igual que el código existente. |
| Plantillas | Páginas privadas usan `plantillas/plantillamenu.xhtml`; públicas (`index`, `acceso`, reservación, portal del paciente) usan `plantillas/plantilla.xhtml`. |

## 1. Contexto del producto

Sistema **SaaS** de gestión integral para consultorios de nutrición con asistencia de inteligencia
artificial, para el consultorio **OSMO** (Oaxaca de Juárez), como Residencia Profesional del TecNM campus
Oaxaca. Metodología **Scrum** (fases de inicio y cierre adaptadas de RUP), priorización **MoSCoW**
(Debe / Debería / Podría) y estimación en puntos Fibonacci.

Periodo: **31-ago-2026 al 4-dic-2026** (14 semanas, 640 h por residente).

## 2. Actores y roles

| Actor | Descripción | Rol en el sistema (`enum Rol`) |
|-------|-------------|------|
| Administrador del consultorio | Control total: da de alta el consultorio, crea usuarios y asigna permisos (recae en el nutriólogo titular). | `ADMIN` (ya existe) |
| Nutriólogo(a) titular | Responsable clínico y administrativo. Valoración, cálculo dietético y seguimiento. | `NUTRIOLOGO` (agregar) |
| Recepción | Agendado, confirmación de citas y control de pagos. **Sin** acceso a expediente clínico ni planes. | `RECEPCION` (agregar) |
| Paciente | Usuario externo: reserva citas, usa el asistente de WhatsApp y el portal con código único. | No es `Usuario`; accede por páginas públicas / código. |

**Matriz de permisos**

| Módulo | ADMIN | NUTRIOLOGO | RECEPCION | Paciente |
|--------|:-----:|:----------:|:---------:|:--------:|
| Usuarios y consultorio | ✔ | — | — | — |
| Expediente, mediciones, notas, adjuntos | ✔ | ✔ | ✘ | ✘ |
| Cálculo dietético y planes con IA | ✔ | ✔ | ✘ | ✘ |
| Agenda (ver/modificar) | ✔ | ✔ | ✔ | Solo su cita |
| Pagos | ✔ | ✔ | ✔ | — |
| Panel de indicadores | ✔ | ✔ | — | — |
| Portal del paciente | — | — | — | ✔ (código único) |

## 3. Estado actual del código vs. objetivo

El avance local incluye administración por consultorio, roles, bloqueo temporal, expediente clínico con
adjuntos, agenda, recordatorios, reservación pública con confirmación configurable, cálculo dietético y portal.
Calendar cuenta con pruebas Java y un recorrido bidireccional con Google Calendar en el entorno local. Se verificaron con datos ficticios la publicación de una cita, el bloqueo en la agenda y la reserva pública, y la recuperación del turno al retirar el evento.
La [matriz de historias](docs/UNIDAD_4_REVISION_Y_ENTREGA.md#7-trazabilidad-de-historias-y-pendientes)
indica qué se probó y qué criterios siguen pendientes. Conserva los requisitos de las siguientes secciones
al ampliar el sistema.

## 4. Modelo de datos objetivo (paquete `com.nutricion.entidades`)

Entidades nuevas o modificadas. Las marcadas con 🏢 llevan `@ManyToOne Consultorio consultorio`.

| Entidad | Campos clave | Historias |
|---------|--------------|-----------|
| `Consultorio` | nombre, teléfono, email, dirección (para confirmaciones), slug público, activo, fechaRegistro | HU-01, HU-05 |
| `Usuario` 🏢 | + `rol` (ADMIN / NUTRIOLOGO / RECEPCION), `activo`, `intentosFallidos`, `bloqueadoHasta` | HU-02, HU-03 |
| `TokenRecuperacion` | usuario, token aleatorio, expira, usado | HU-04 |
| `Paciente` 🏢 | + antecedentes heredofamiliares y personales, `codigoAcceso` único, `whatsapp`, `List<Alergia>` + `alergiasOtras` (texto libre) | HU-06, HU-07, HU-42 |
| `Alergia` | catálogo: nombre, tipo (ALERGIA / INTOLERANCIA), grupo de alimento | HU-07, HU-26 |
| `Consulta` 🏢 | + `grasaVisceral`, `cerrada` (boolean), relación 1:1 con `NotaClinica` | HU-08, HU-10 |
| `NotaClinica` | los **7 apartados** como columnas `@Lob` independientes (confirmar nombres con el nutriólogo; propuesta: motivo, historia dietética, actividad física, signos y síntomas, diagnóstico nutricio, intervención, monitoreo). Solo lectura si `consulta.cerrada` | HU-10 |
| `ArchivoAdjunto` 🏢 | paciente, categoría (`LABORATORIO`, `ESTUDIO`, `FOTO_PROGRESO`), nombreOriginal, rutaDisco, mimeType, tamaño, fechaCarga, fechaFoto para fotografías de progreso | HU-12 – HU-14 |
| `HorarioLaboral` 🏢 | díaSemana y lista de `BloqueHorario` (inicio, fin) en la tabla `bloques_horario`, varios bloques por día | HU-15 |
| `ConfiguracionAgenda` 🏢 | duracionConsultaMin, anticipacionMinimaHoras, minutosRecordatorioNutriologo, minutosExpiracionApartado, diasPacienteActivo | HU-15, HU-18, HU-31, HU-37 |
| `VinculoGoogleCalendar` 🏢 | vínculo por consultorio, marca de sus eventos, token cifrado, fecha y estado de sincronización | HU-16 |
| `BloqueoCalendario` 🏢 | inicio y fin del evento ocupado importado | HU-16 |
| `Cita` 🏢 | + `origen` (PANEL / PORTAL / WHATSAPP), `expiraApartado`; agregar `APARTADA` y `CONFIRMADA` a `EstadoCita` | HU-17, HU-20, HU-31, HU-32 |
| `Pago` 🏢 | paciente, consulta (una por pago), monto, método, estado, fecha de liquidación (complementa los campos de pago de `Consulta`; implementada en la tabla `pagos`) | HU-38, HU-39 |
| `PlanTratamiento` | paciente, objetivo (`PERDIDA`, `MANTENIMIENTO`, `GANANCIA`), fórmula, factorActividad, GEB, GET, metaKcal, % y gramos de proteínas / lípidos / HC, fecha | HU-22 – HU-24 |
| `GrupoEquivalente` / `AlimentoSmae` | catálogo **SMAE**: grupo (verduras, frutas, cereales sin/con grasa, leguminosas, AOA muy bajo/bajo/moderado/alto aporte de grasa, leche, aceites y grasas, azúcares…), kcal/prot/líp/HC por equivalente, alimento, porción, unidad, `regionalOaxaca`, alérgenos | HU-25, HU-26, HU-29 |
| `PlanAlimenticio` | plan de tratamiento y consultorio por el paciente, metas y totales aprobados, responsable, fecha de aprobación y fecha de entrega al portal. El borrador vive en la vista del expediente. | HU-25 – HU-28 |
| `TiempoComida` / `PorcionPlan` | tiempo (desayuno, colación, comida, colación, cena) → porciones en equivalentes SMAE y alimentos sugeridos | HU-25 |
| `ConversacionWhatsapp` 🏢 | paciente (o teléfono si aún no existe), estado (`BOT`, `REQUIERE_HUMANO`, `ATENDIDA`), motivoDerivacion, fechas del último mensaje entrante/saliente | HU-30 – HU-36, HU-40 |
| `MensajeWhatsapp` | conversación, dirección (ENTRANTE / SALIENTE), texto, fecha, waMessageId | HU-30 |
| `Recordatorio` | cita, tipo y programadoPara. La fila `NUTRIOLOGO` registra un aviso publicado. `H24`, `H1` y el estado de envío corresponden a HU-33. | HU-18, HU-33 |

## 5. Componentes por épica (cómo implementarlo en este stack)

| Épica | EJB (`com.nutricion.servicios`) | WAR (beans / vistas / REST) |
|-------|-------------------------------|-------------------------------|
| E1 Autenticación y multiconsultorio | `ConsultorioFacade`, `UsuarioFacade` (bloqueo, recuperación); las fachadas reciben el consultorio de la sesión y filtran por él | `registro.xhtml` (público), `recuperar.xhtml`, `vistas/usuarios/*.xhtml`; `FiltroAcceso` valida rol por ruta; `<session-timeout>` en `web.xml` |
| E2 Expediente | `PacienteFacade`, `ConsultaFacade`, `AlergiaFacade`; `CalculosNutricion` (IMC, rangos fisiológicos) | `vistas/pacientes/expediente.xhtml` (`p:tabView`: datos, antecedentes, alergias, consultas, gráficas), `vistas/consultas/captura.xhtml` |
| E3 Adjuntos | `ArchivoFacade`, `AlmacenArchivos` (ruta en disco configurable) | Pestaña "Archivos" con `p:fileUpload` (PDF/JPG/PNG, tamaño máximo), filtro por categoría, línea de tiempo de fotos y comparación lado a lado; servlet `/archivo` que valida consultorio antes de servir |
| E4 Agenda + Google Calendar | `DisponibilidadService` (horarios y huecos), `GoogleCalendarClient` (JAX-RS + OAuth2), `SincronizadorCalendario` (cada 5 min), `ProgramadorRecordatorios` (cada minuto) y `RecordatorioFacade` | `vistas/agenda/agenda.xhtml` con `p:schedule`, margen en `vistas/agenda/configuracion.xhtml`, avisos en el panel clínico y callback OAuth `/api/google/callback` |
| E5 Reservación en línea | Reutiliza `DisponibilidadService`; `ReservaService` (bloqueo inmediato verificando disponibilidad dentro de la misma transacción, `@Version` en `Cita`); `NotificacionService` (JavaMail / WhatsApp) | `reservar.xhtml` público sin cuenta, por consultorio: `/reservar.xhtml?c=<slug>` |
| E6 Cálculo dietético | `CalculosNutricion`: 5 fórmulas, factor de actividad, ajuste por objetivo, distribución de macros; `PlanTratamientoFacade` | `vistas/pacientes/calculo.xhtml`; resultados inmediatos con `p:ajax` |
| E7 Planes con IA (SMAE) | `CatalogoSmae` (carga inicial en `InicioDatos`), `IaClient` (JAX-RS al proveedor de LLM configurado), `GeneradorPlanes` (arma el prompt con meta kcal, macros, equivalentes, alergias y preferencia regional; **valida** la respuesta contra SMAE y alergias antes de mostrarla) | `vistas/planes/editor.xhtml`: generar, caja de "ajuste en lenguaje natural", aprobar |
| E8 WhatsApp con IA | `WhatsappClient` (WhatsApp Business Cloud API vía JAX-RS), `AsistenteWhatsapp` (intenciones: agendar, reagendar, cancelar, confirmar, clínico), `DetectorTemasClinicos` (palabras clave + clasificación IA), `ProgramadorRecordatorios` (`@Schedule` cada minuto: 24 h, 1 h, liberar apartados vencidos) | `WebhookWhatsapp` JAX-RS `GET/POST /api/whatsapp/webhook` (verificación de token y firma) |
| E9 Panel de indicadores | `IndicadoresService` (consultas agregadas JPQL por consultorio) | `vistas/dashboard.xhtml` ampliado: citas del día, pacientes activos, ingresos mes vs. anterior, pagos pendientes, conversaciones sin responder, adherencia; "tiempo real" con `p:poll` |
| E10 Portal del paciente | `PortalPacienteService` (busca por `codigoAcceso`, solo datos propios) | `portal/acceso.xhtml` (código, sin contraseña), `portal/inicio.xhtml` (próxima cita: confirmar/cancelar; gráfica de peso). **Nunca** mostrar notas clínicas. Filtro propio `FiltroPortal` para `/portal/*` |

## 6. Historias de usuario y criterios de aceptación

Formato: *Como rol, quiero funcionalidad, para beneficio.* Prioridad MoSCoW y puntos.

### E1 — Autenticación, perfiles y aislamiento multiconsultorio (Fase 2)

| ID | Historia | Criterios de aceptación | Prio | Pts |
|----|----------|-------------------------|------|-----|
| HU-01 | Como administrador, quiero registrar la cuenta de OSMO en la plataforma, para operar aislado de otros consultorios. | Solicita nombre del consultorio, datos de contacto y credenciales del administrador. · Al finalizar se crea un espacio de datos exclusivo (tenant). · No es posible acceder a información de otro consultorio con esas credenciales. | Debe | 5 |
| HU-02 | Como nutriólogo, quiero iniciar sesión con correo y contraseña, para acceder de forma segura. | Rechaza credenciales inválidas con mensaje claro. · Tras **3 intentos fallidos**, bloqueo temporal de la cuenta. · La sesión expira tras un periodo de inactividad. | Debe | 3 |
| HU-03 | Como administrador, quiero crear cuentas de recepción con permisos limitados, para delegar el agendado. | Crear, editar y desactivar cuentas de recepción. · Recepción **no** accede al expediente ni a los planes. · Recepción **sí** ve y modifica la agenda. | Debe | 5 |
| HU-04 | Como usuario, quiero recuperar mi contraseña mediante un enlace enviado a mi correo. | El enlace expira tras un tiempo limitado. · La nueva contraseña cumple la política mínima de seguridad. | Debería | 3 |
| HU-05 | Como administrador, quiero que la información de mi consultorio esté aislada de otros consultorios. | **Toda** consulta a BD se filtra por el identificador del consultorio. · Una prueba de intrusión básica confirma que no se accede a datos de otro consultorio manipulando identificadores (p. ej. `?id=` en la URL). | Debe | 8 |

### E2 — Expediente clínico digital y composición corporal (Sprints 1–2)

| ID | Historia | Criterios de aceptación | Prio | Pts |
|----|----------|-------------------------|------|-----|
| HU-06 | Como nutriólogo, quiero registrar datos personales y antecedentes heredofamiliares y personales de un paciente nuevo. | Valida obligatorios (nombre, fecha de nacimiento, contacto). · Los antecedentes se guardan asociados permanentemente al expediente. | Debe | 5 |
| HU-07 | Como nutriólogo, quiero registrar alergias e intolerancias, para que se respeten al generar planes. | Se seleccionan de un **catálogo** y admiten texto libre. · El módulo de planes (E7) puede consultarlas. | Debe | 3 |
| HU-08 | Como nutriólogo, quiero capturar en cada consulta peso, talla, IMC, % grasa, masa muscular, grasa visceral y % agua. | IMC automático a partir de peso y talla. · Cada medición queda fechada y asociada a una consulta. · No se guardan valores fuera de rangos fisiológicamente posibles. | Debe | 8 |
| HU-09 | Como nutriólogo, quiero ver la evolución del paciente en gráficas por indicador. | Una gráfica por indicador (peso, IMC, % grasa, masa muscular, etc.). · Filtro por rango de fechas. | Debe | 5 |
| HU-10 | Como nutriólogo, quiero notas clínicas en los **siete apartados** definidos por el consultorio. | Los 7 apartados son secciones independientes. · Asociadas a la consulta y de **solo lectura** una vez cerrada. | Debe | 5 |
| HU-11 | Como nutriólogo, quiero comparar automáticamente la consulta actual contra la anterior. | Diferencia numérica y % de cambio por indicador. · Resaltado visual si el cambio va a favor o en contra del objetivo. | Debería | 3 |

### E3 — Gestión de archivos adjuntos (Sprint 2)

| ID | Historia | Criterios de aceptación | Prio | Pts |
|----|----------|-------------------------|------|-----|
| HU-12 | Como nutriólogo, quiero subir estudios de laboratorio en PDF o imagen al expediente. | Acepta PDF, JPG y PNG hasta un tamaño máximo definido. · Vinculado al expediente y a la fecha de carga. | Debe | 3 |
| HU-13 | Como nutriólogo, quiero clasificar adjuntos por categoría (laboratorios, estudios, fotografías de progreso). | Categoría asignada al subir. · El expediente filtra por categoría. | Debería | 3 |
| HU-14 | Como nutriólogo, quiero ver en una línea de tiempo las fotografías de progreso. | Orden cronológico. · Comparar dos fotografías de fechas distintas lado a lado. | Podría | 3 |

### E4 — Agenda y sincronización con Google Calendar (Sprint 1)

| ID | Historia | Criterios de aceptación | Prio | Pts |
|----|----------|-------------------------|------|-----|
| HU-15 | Como nutriólogo, quiero configurar días laborales, horario, duración de consulta y anticipación mínima. | Horarios distintos por día de la semana. · El cambio se refleja de inmediato en los horarios ofrecidos al paciente. | Debe | 5 |
| HU-16 | Como nutriólogo, quiero sincronizar la agenda con mi Google Calendar de forma bidireccional. | Un evento de Google bloquea ese horario en el sistema. · Una cita del sistema aparece como evento en Google. · Sin intervención manual (timer). | Debe | 8 |
| HU-17 | Como recepción, quiero ver y modificar la agenda del día, para reprogramar o cancelar citas. | Muestra citas del día con estatus (confirmada, pendiente, cancelada). · Reprogramar valida que el nuevo horario esté disponible. | Debe | 5 |
| HU-18 | Como nutriólogo, quiero un recordatorio antes de cada consulta. | Margen configurable antes de la cita. · Incluye nombre del paciente y motivo de consulta. | Debería | 2 |

### E5 — Reservación en línea, portal público (Sprint 2)

| ID | Historia | Criterios de aceptación | Prio | Pts |
|----|----------|-------------------------|------|-----|
| HU-19 | Como paciente, quiero consultar los horarios disponibles desde un enlace público. | Solo horarios realmente libres (considera Google Calendar). · No requiere crear cuenta. | Debe | 5 |
| HU-20 | Como paciente, quiero reservar una cita en línea eligiendo día y hora. | Al confirmar, el horario queda bloqueado de inmediato para otros. · El paciente da nombre y datos de contacto mínimos. | Debe | 5 |
| HU-21 | Como paciente, quiero recibir la confirmación de mi cita. | Por correo o WhatsApp según el dato proporcionado. · Incluye fecha, hora y ubicación del consultorio. | Debe | 2 |

### E6 — Cálculo dietético (Sprint 3)

| ID | Historia | Criterios de aceptación | Prio | Pts |
|----|----------|-------------------------|------|-----|
| HU-22 | Como nutriólogo, quiero calcular el gasto energético basal y total con Harris-Benedict, Mifflin-St Jeor, Katch-McArdle, Cunningham y FAO/OMS. | Se elige la fórmula y el resultado es inmediato. · Usa los datos antropométricos del expediente (E2). | Debe | 8 |
| HU-23 | Como nutriólogo, quiero definir la meta calórica y el objetivo (pérdida, mantenimiento o ganancia de peso). | Sugiere un ajuste calórico por objetivo, editable. · La meta queda registrada en el plan de tratamiento. | Debe | 5 |
| HU-24 | Como nutriólogo, quiero la distribución automática de macronutrientes según el objetivo. | En gramos y en % del total calórico. · Ajustable manualmente. | Debe | 5 |

Referencia de fórmulas para `CalculosNutricion` (P = peso kg, T = talla cm, E = edad años, MLG = masa libre de grasa kg):

- **Harris-Benedict:** hombre 66.47 + 13.75·P + 5.003·T − 6.755·E · mujer 655.1 + 9.563·P + 1.850·T − 4.676·E
- **Mifflin-St Jeor:** 10·P + 6.25·T − 5·E + 5 (hombre) / − 161 (mujer)
- **Katch-McArdle:** 370 + 21.6·MLG, con MLG = P·(1 − %grasa/100)
- **Cunningham:** 500 + 22·MLG
- **FAO/OMS:** 18–30 años: H 15.3·P + 679, M 14.7·P + 496 · 30–60: H 11.6·P + 879, M 8.7·P + 829 · >60: H 13.5·P + 487, M 10.5·P + 596
- **GET = GEB × factor de actividad** (sedentario 1.2, ligero 1.375, moderado 1.55, intenso 1.725, muy intenso 1.9).
- Katch-McArdle y Cunningham requieren % de grasa; si falta, deshabilitarlas con un mensaje.
- Verificar coeficientes y factores con el nutriólogo antes de cerrar la historia.

### E7 — Planes alimenticios con IA sobre SMAE (Sprints 3–4)

| ID | Historia | Criterios de aceptación | Prio | Pts |
|----|----------|-------------------------|------|-----|
| HU-25 | Como nutriólogo, quiero generar un plan por tiempo de comida basado en el **Sistema Mexicano de Alimentos Equivalentes**. | Respeta meta calórica y macros (E6). · Cada tiempo de comida especifica porciones exactas en equivalentes SMAE. · Se genera en **menos de un minuto**. | Debe | 13 |
| HU-26 | Como nutriólogo, quiero que el plan respete alergias e intolerancias del paciente. | Ningún alimento pertenece al catálogo de alergias/intolerancias del paciente. · Si no hay alternativa suficiente en el SMAE, se avisa al nutriólogo. | Debe | 5 |
| HU-27 | Como nutriólogo, quiero pedir ajustes en lenguaje natural ("sin lácteos", "más variedad en la cena"). | El ajuste mantiene la meta calórica original. · Se pueden pedir varios ajustes sucesivos sobre el mismo borrador. | Debe | 8 |
| HU-28 | Como nutriólogo, quiero revisar y aprobar el plan antes de entregarlo al paciente. | No se entrega sin estatus "aprobado por el nutriólogo". · El borrador se conserva solo durante la edición, sin historial de versiones intermedias. | Debe | 3 |
| HU-29 | Como nutriólogo, quiero que el plan considere platillos e ingredientes de la cocina regional oaxaqueña. | El catálogo incluye ingredientes y preparaciones regionales. · Se puede indicar preferencia por cocina regional al generar. | Debería | 5 |

**Regla de diseño de IA:** el LLM solo *propone*; el sistema calcula las porciones con SMAE y **valida en
Java** (kcal dentro de tolerancia, macros, alérgenos) antes de mostrar el borrador. La llamada al LLM se
hace con cliente JAX-RS a un endpoint configurable (`ia.endpoint`, `ia.apiKey`, `ia.modelo`), pidiendo
respuesta en JSON y parseándola con JSON-B.

### E8 — Asistente de WhatsApp con IA (Sprints 2–4)

| ID | Historia | Criterios de aceptación | Prio | Pts |
|----|----------|-------------------------|------|-----|
| HU-30 | Como paciente, quiero escribir por WhatsApp para agendar una cita. | Reconoce la intención de agendar en lenguaje natural. · Consulta la disponibilidad real antes de ofrecer horarios. | Debe | 8 |
| HU-31 | Como paciente, quiero que solo me ofrezca horarios realmente disponibles. | Consulta la agenda (E4) en tiempo real. · Un horario ofrecido y no confirmado en un lapso determinado se libera automáticamente. | Debe | 5 |
| HU-32 | Como paciente, quiero confirmar mi cita en **dos pasos**, para evitar agendados accidentales. | La cita queda "pendiente" hasta la segunda confirmación. · Si no confirma en el plazo, el horario se libera. | Debe | 3 |
| HU-33 | Como paciente, quiero recordatorios automáticos 24 h y 1 h antes de mi cita. | El de 24 h permite confirmar o cancelar desde WhatsApp. · El de 1 h se envía solo si la cita sigue confirmada. | Debe | 3 |
| HU-34 | Como paciente, quiero reagendar o cancelar mi cita por WhatsApp. | Ofrece nuevos horarios disponibles al reagendar. · La cancelación libera el horario de inmediato. | Debería | 5 |
| HU-35 | Como nutriólogo, quiero que el asistente derive a un humano cualquier consulta clínica o asunto delicado. | Identifica palabras clave y patrones clínicos o delicados. · Informa al paciente que el consultorio lo contactará y notifica al nutriólogo. | Debe | 5 |
| HU-36 | Como nutriólogo, quiero un aviso cuando una conversación requiera mi atención. | Se muestra en el panel (E9) y opcionalmente por notificación push. · Indica el paciente y el motivo de derivación. | Debería | 3 |

### E9 — Panel de indicadores del consultorio (Sprints 3–4)

| ID | Historia | Criterios de aceptación | Prio | Pts |
|----|----------|-------------------------|------|-----|
| HU-37 | Como nutriólogo, quiero ver las citas del día y los pacientes activos. | Se actualiza en tiempo real conforme cambian las citas. · "Paciente activo" = tuvo consulta dentro de un periodo configurable. | Debe | 3 |
| HU-38 | Como nutriólogo, quiero ver los ingresos del mes y su comparativo contra el anterior. | Variación porcentual respecto al mes anterior. · Se calculan a partir de los pagos registrados. | Debe | 5 |
| HU-39 | Como nutriólogo, quiero ver los pagos pendientes por paciente. | Filtro por paciente y por rango de fechas. · Un pago liquidado desaparece del listado. | Debería | 3 |
| HU-40 | Como nutriólogo, quiero ver las conversaciones de WhatsApp sin responder. | Ordenadas por tiempo de espera (más antiguas primero). · Al atenderla se retira del listado. | Debería | 3 |
| HU-41 | Como nutriólogo, quiero un resumen de adherencia al tratamiento por paciente. | Se estima por asistencia a consultas y cumplimiento de citas de seguimiento. · Los pacientes con baja adherencia se resaltan. | Podría | 5 |

### E10 — Portal del paciente (Sprint 4)

| ID | Historia | Criterios de aceptación | Prio | Pts |
|----|----------|-------------------------|------|-----|
| HU-42 | Como paciente, quiero acceder a un portal con un **código único** sin contraseña. | El código se entrega al registrarse en el consultorio. · Da acceso únicamente a la información del propio paciente. | Debe | 5 |
| HU-43 | Como paciente, quiero consultar mi próxima cita para confirmarla o cancelarla. | Muestra fecha, hora y ubicación. · Confirmar o cancelar actualiza la agenda del consultorio de inmediato. | Debe | 3 |
| HU-44 | Como paciente, quiero ver la evolución de mi peso y mis medidas. | Gráfica simplificada de peso. · **No** muestra información clínica sensible (notas clínicas). | Debería | 3 |

## 7. Historias técnicas

| ID | Fase | Historia | Criterios de aceptación | Pts |
|----|------|----------|-------------------------|-----|
| HT-01 | 1 | Entrevistas y observación directa del proceso de atención de OSMO. | Se documentan los 5 procesos sustantivos. · Hallazgos validados con el nutriólogo titular. | 5 |
| HT-02 | 1 | Redactar y priorizar la lista maestra de historias de usuario. | Cada HU con criterios de aceptación y prioridad MoSCoW. · Backlog validado con el asesor externo. | 5 |
| HT-03 | 2 | Arquitectura y modelo de BD con aislamiento por consultorio. | Identificador de consultorio en las entidades relevantes. · Se documentan los servicios externos (IA, WhatsApp Business, Google Calendar). | 8 |
| HT-04 | 2 | Prototipos navegables de las pantallas principales. | Cubren expediente, agenda y panel. · Se documentan los ajustes pedidos por el usuario. | 5 |
| HT-05 | 2 | Repositorio, entorno de desarrollo y proceso de despliegue. | Control de versiones con ramas definidas. · Entorno de pruebas accesible. | 5 |
| HT-06 | 4 | Pruebas funcionales, de integración y de aceptación con el nutriólogo. | Casos de prueba y defectos documentados. · El nutriólogo valida expediente, agenda y planes. | 8 |
| HT-07 | 4 | Despliegue en el servidor de producción. | Respaldo inicial de la BD. · Integraciones externas verificadas en producción. | 5 |
| HT-08 | 4 | Documentación técnica y manual de usuario. | Manual para los 4 perfiles (administrador, nutriólogo, recepción, paciente). · Documentación de arquitectura, modelo de datos e integraciones. | 5 |
| HT-09 | 4 | Capacitación al nutriólogo y a recepción. | Cubre los flujos más frecuentes de cada perfil. · Se entrega una guía rápida. | 3 |

## 8. Plan de sprints (orden de construcción)

| Fase / Sprint | Semanas | Fechas | Historias | Pts |
|---------------|---------|--------|-----------|-----|
| Fase 1. Inicio y requerimientos | S1–S2 | 31-ago → 11-sep-2026 | HT-01, HT-02 | 10 |
| Fase 2. Arquitectura y autenticación | S3–S4 | 14-sep → 25-sep-2026 | HT-03, HT-04, HT-05, HU-01 … HU-05 | 42 |
| Sprint 1. Expediente y agenda | S5–S6 | 28-sep → 09-oct-2026 | HU-06, 07, 08, 10, 15, 16, 17, 18 | 41 |
| Sprint 2. Seguimiento y reservación | S7–S8 | 12-oct → 23-oct-2026 | HU-09, 11, 12, 13, 14, 19, 20, 21, 30 | 37 |
| Sprint 3. Cálculo dietético e IA conversacional | S9–S10 | 26-oct → 06-nov-2026 | HU-22 … HU-25, HU-31 … HU-38 | 63 |
| Sprint 4. Personalización, panel y portal | S11–S12 | 09-nov → 20-nov-2026 | HU-26 … HU-29, HU-39 … HU-44 | 43 |
| Fase 4. Pruebas, documentación, capacitación y despliegue | S13–S14 | 23-nov → 04-dic-2026 | HT-06 … HT-09 | 21 |

**Pistas de trabajo:** Residente 1 — núcleo clínico (expediente, gráficas, adjuntos, cálculo dietético).
Residente 2 — agenda, Google Calendar, reservación en línea y panel. Residente 3 — IA (planes y WhatsApp)
y portal del paciente.

**Resumen MoSCoW:** Debe 32 HU / 167 pts (73 %) · Debería 10 HU / 33 pts (23 %) · Podría 2 HU / 8 pts (5 %).

## 9. Definición de terminado (por historia)

1. Cumple **todos** sus criterios de aceptación.
2. Respeta las reglas de la sección 0 (capas, `javax.*`, Ant, español, filtrado por consultorio).
3. Entidades nuevas registradas en `persistence.xml`; datos de ejemplo en `InicioDatos` cuando aplique.
4. **Clean and Build** de `sistema_nutricion` sin errores y despliegue correcto en Payara.
5. Probada manualmente con los roles afectados (ADMIN, NUTRIOLOGO, RECEPCION, paciente).
6. Ningún secreto ni clave de API en el repositorio.

## 10. Supuestos y riesgos

- Depende de terceros (proveedor de IA, WhatsApp Business API, Google Calendar): demoras en cuentas o
  aprobaciones pueden afectar los sprints 2–4. Cada cliente externo se debe poder desarrollar y probar sin
  credenciales. En el código actual esto se resuelve con proveedores HTTP ficticios en `scripts/` y con un
  modo degradado cuando falta la configuración, en lugar de clases `*Simulado`
  ([arquitectura](docs/ARQUITECTURA.md#5-servicios-externos)).
- **Todo plan generado por IA requiere aprobación del nutriólogo** antes de llegar al paciente.
- El asistente de WhatsApp **no** responde temas clínicos: los deriva a un humano (HU-35).
- Los sprints 3 y 4 concentran la mayor incertidumbre técnica (LLM y asistente conversacional).
