'use strict';
const L = require('./lib');
const { txt, rect, ruta, svg, nota } = L;

// ---------- árbol de arquitectura de la información ----------
function caja3(x, y, w, h, [titulo, ruta_, fun], o = {}) {
  return rect(x, y, w, h, { cls: o.gris ? 'caja-gris' : 'caja', dash: o.dash }) +
    txt(x + 10, y + 18, titulo, { a: 'start', cls: 'negrita' }) +
    (ruta_ ? txt(x + 10, y + 33, ruta_, { a: 'start', cls: 'mono' }) : '') +
    (fun ? txt(x + 10, y + 48, fun, { a: 'start', cls: 'gris' }) : '');
}
function arbol({ raiz, comun, hijos, alto, titulo }) {
  const o = [];
  const rx = 385, rw = 230;
  o.push(caja3(rx, 20, rw, 58, raiz));
  // nota de información común (como en el pizarrón: flecha hacia Inicio)
  o.push(nota(660, 14, 320, 70, comun));
  o.push(ruta([[660, 49], [rx + rw + 2, 49]]));
  // bus
  o.push(ruta([[500, 78], [500, 104]], { fin: null }));
  o.push(ruta([[125, 104], [875, 104]], { fin: null }));
  hijos.forEach((h, i) => {
    const x = 20 + 250 * i, cxh = x + 105;
    o.push(ruta([[cxh, 104], [cxh, 128]]));
    o.push(caja3(x, 130, 210, 58, h.c, { gris: h.gris }));
    const k = h.hijos || [];
    if (k.length) {
      const ultimo = 206 + 70 * (k.length - 1) + 27;
      o.push(ruta([[x + 20, 188], [x + 20, ultimo]], { fin: null }));
      k.forEach((kk, j) => {
        const ky = 206 + 70 * j;
        o.push(ruta([[x + 20, ky + 27], [x + 38, ky + 27]], { fin: null }));
        o.push(caja3(x + 40, ky, 170, 54, kk.c || kk, { gris: kk.gris, dash: kk.dash }));
      });
    }
  });
  return svg(1000, alto, o.join(''), titulo);
}

const arbolPublico = arbol({
  titulo: 'Arquitectura de la información del sitio público',
  alto: 350,
  raiz: ['Inicio', 'index.xhtml', 'Fun: presentar consultorio y servicios'],
  comun: ['Información que aparece en todas las páginas', 'públicas (plantilla.xhtml): logo NutriVida, enlaces', 'Inicio y Acceso nutriólogo, mensajes (p:growl),', 'pie con horario del consultorio.'],
  hijos: [
    { c: ['Acceso nutriólogo', 'acceso.xhtml', 'Fun: iniciar sesión'], hijos: [
      ['Recuperar contraseña', 'recuperar.xhtml', 'Fun: enlace por correo'],
      { c: ['Panel privado', 'vistas/dashboard.xhtml', 'ver figura 2'], gris: true, dash: true },
    ] },
    { c: ['Registro de consultorio', 'registro.xhtml', 'Fun: crear tenant y admin'], hijos: [] },
    { c: ['Reservar cita', 'reservar.xhtml?c=slug', 'Fun: ver horarios, apartar'], hijos: [
      ['Confirmación de reserva', 'reservar.xhtml (paso 2)', 'Fun: fecha, hora, ubicación'],
    ] },
    { c: ['Portal del paciente', 'portal/acceso.xhtml', 'Fun: entrar con código único'], hijos: [
      ['Inicio del portal', 'portal/inicio.xhtml', 'Fun: próxima cita, peso'],
    ] },
  ],
});

const arbolPrivado = arbol({
  titulo: 'Arquitectura de la información del panel privado',
  alto: 430,
  raiz: ['Panel (Inicio)', 'vistas/dashboard.xhtml', 'Fun: indicadores del consultorio'],
  comun: ['Información que aparece en todas las páginas', 'del panel (plantillamenu.xhtml): barra con logo,', 'usuario en sesión y botón Salir; menú lateral;', 'mensajes (p:growl) y pie de página.'],
  hijos: [
    { c: ['Pacientes', 'roles: ADMIN, NUTRIOLOGO', 'Fun: alta, búsqueda, expediente'], hijos: [
      ['Lista de pacientes', 'pacientes/lista.xhtml', 'Fun: buscar, dar de alta'],
      ['Expediente', 'pacientes/expediente.xhtml', 'Fun: 6 pestañas (p:tabView)'],
      ['Captura de consulta', 'consultas/captura.xhtml', 'Fun: mediciones y notas'],
    ] },
    { c: ['Agenda', 'roles: todos', 'Fun: citas y horarios'], hijos: [
      ['Agenda', 'agenda/agenda.xhtml', 'Fun: p:schedule, reprogramar'],
      ['Configuración', 'agenda/configuracion.xhtml', 'Fun: horario, duración'],
    ] },
    { c: ['Nutrición', 'roles: ADMIN, NUTRIOLOGO', 'Fun: cálculo y planes con IA'], hijos: [
      ['Cálculo dietético', 'pacientes/calculo.xhtml', 'Fun: GEB, GET y macros'],
      ['Editor de plan', 'planes/editor.xhtml', 'Fun: generar, ajustar, aprobar'],
    ] },
    { c: ['Administración', 'roles: ADMIN', 'Fun: usuarios del consultorio'], hijos: [
      ['Usuarios', 'usuarios/lista.xhtml', 'Fun: activar, desactivar'],
      ['Formulario de usuario', 'usuarios/formulario.xhtml', 'Fun: datos y rol'],
    ] },
  ],
});

// ---------- plantillas (distribución) ----------
function zona(x, y, w, h, nombre, desc, gris) {
  return rect(x, y, w, h, { cls: gris ? 'caja-gris' : 'caja' }) +
    txt(x + 8, y + 15, nombre, { a: 'start', cls: 'mono' }) +
    (desc || []).map((d, i) => txt(x + w / 2, (h < 60 ? y + h / 2 + 10 : y + h / 2 + 4) + (i - (desc.length - 1) / 2) * 14, d, { cls: 'chico' })).join('');
}
function plantillas() {
  const o = [];
  // plantilla.xhtml
  o.push(txt(30, 22, 'plantilla.xhtml  (páginas públicas)', { a: 'start', cls: 'negrita' }));
  o.push(rect(30, 32, 440, 290));
  o.push(zona(30, 32, 440, 52, 'ui:insert name="top"', ['logo NutriVida  ·  Inicio  ·  Acceso nutriólogo'], true));
  o.push(zona(30, 84, 440, 194, 'ui:insert name="content"', ['p:growl (mensajes)', 'contenido propio de cada página', '(ui:define name="content")']));
  o.push(zona(30, 278, 440, 44, 'ui:insert name="bottom"', ['NutriVida · horario del consultorio'], true));
  // plantillamenu.xhtml
  o.push(txt(530, 22, 'plantillamenu.xhtml  (panel privado)', { a: 'start', cls: 'negrita' }));
  o.push(rect(530, 32, 440, 290));
  o.push(zona(530, 32, 440, 52, 'ui:insert name="top"', ['logo  ·  usuario en sesión  ·  Salir'], true));
  o.push(zona(530, 84, 120, 194, 'name="menu"', ['Inicio', 'Pacientes', 'Agenda', 'Planes', 'Usuarios*'], true));
  o.push(zona(650, 84, 320, 194, 'ui:insert name="content"', ['p:growl + p:confirmDialog', 'contenido propio de cada página', '(ui:define name="content")']));
  o.push(zona(530, 278, 440, 44, 'ui:insert name="bottom"', ['NutriVida · Java EE 8 · Payara 5 · PrimeFaces 5.0'], true));
  o.push(txt(530, 342, '* Usuarios solo se muestra al rol ADMIN; Pacientes y Planes se ocultan a RECEPCION.', { a: 'start', cls: 'gris' }));
  return svg(1000, 352, o.join(''), 'Distribución de las plantillas');
}

// ---------- jerarquía del contenido de páginas clave ----------
function num(x, y, n) {
  return `<rect x="${x}" y="${y}" width="17" height="17" class="relleno"/>` + txt(x + 8.5, y + 12.5, String(n), { cls: 'blanco' });
}
function bloque(x, y, w, h, n, l) {
  return rect(x, y, w, h) + num(x, y, n) +
    l.map((s, i) => txt(x + w / 2, y + h / 2 + 4 + (i - (l.length - 1) / 2) * 13, s, { cls: 'chico' })).join('');
}
function marcoPagina(x, y, titulo, archivo, privada) {
  const o = [];
  o.push(txt(x, y - 10, titulo, { a: 'start', cls: 'negrita' }));
  o.push(txt(x + 460, y - 10, archivo, { a: 'end', cls: 'mono' }));
  o.push(rect(x, y, 460, 330));
  o.push(rect(x, y, 460, 26, { cls: 'caja-gris' }) + txt(x + 8, y + 17, 'top', { a: 'start', cls: 'mono' }));
  o.push(rect(x, y + 306, 460, 24, { cls: 'caja-gris' }) + txt(x + 8, y + 322, 'bottom', { a: 'start', cls: 'mono' }));
  if (privada) o.push(rect(x, y + 26, 80, 280, { cls: 'caja-gris' }) + txt(x + 8, y + 43, 'menu', { a: 'start', cls: 'mono' }));
  return o.join('');
}
function jerarquia() {
  const o = [];
  // Dashboard
  let X = 20, Y = 30;
  o.push(marcoPagina(X, Y, 'Panel (dashboard)', 'vistas/dashboard.xhtml', true));
  let cx = X + 92, cw = 356;
  o.push(bloque(cx, Y + 36, cw, 28, 1, ['Saludo: "Hola, {nombre}"  ·  fecha']));
  const iw = (cw - 24) / 4;
  [['Citas', 'de hoy'], ['Pacientes', 'activos'], ['Ingresos', 'vs. mes ant.'], ['Pagos', 'pendientes']].forEach((l, i) =>
    o.push(bloque(cx + i * (iw + 8), Y + 74, iw, 52, 2, l)));
  o.push(bloque(cx, Y + 136, 174, 84, 3, ['Próximas citas', '(p:dataTable)', 'fecha · paciente · motivo']));
  o.push(bloque(cx + 182, Y + 136, 174, 84, 4, ['Conversaciones de', 'WhatsApp sin responder', '(más antiguas primero)']));
  o.push(bloque(cx, Y + 230, cw, 66, 5, ['Adherencia por paciente', 'baja adherencia resaltada  ·  p:poll actualiza el panel']));

  // Expediente
  X = 520;
  o.push(marcoPagina(X, Y, 'Expediente del paciente', 'pacientes/expediente.xhtml', true));
  cx = X + 92;
  o.push(bloque(cx, Y + 36, cw, 40, 1, ['Encabezado: nombre, edad, IMC actual,', 'código de acceso al portal']));
  // pestañas
  o.push(num(cx, Y + 86, 2));
  const tabs = ['Datos', 'Anteced.', 'Alergias', 'Consultas', 'Gráficas', 'Archivos'];
  const tw = (cw - 22) / 6;
  tabs.forEach((t, i) => o.push(rect(cx + 22 + i * tw, Y + 86, tw, 22, { cls: i === 3 ? 'caja-gris' : 'caja' }) + txt(cx + 22 + i * tw + tw / 2, Y + 101, t, { cls: 'chico' })));
  o.push(bloque(cx, Y + 116, cw, 120, 3, ['Contenido de la pestaña activa (Consultas):', 'tabla de consultas por fecha', 'comparativo contra la consulta anterior', '(diferencia y % de cambio, resaltado a favor / en contra)']));
  o.push(bloque(cx, Y + 246, cw, 50, 4, ['Acciones: Nueva consulta  ·  Cálculo dietético', '·  Plan alimenticio']));

  // Reservar
  X = 20; Y = 420;
  o.push(marcoPagina(X, Y, 'Reservar cita (público)', 'reservar.xhtml?c=slug', false));
  cx = X + 14; cw = 432;
  o.push(bloque(cx, Y + 36, cw, 34, 1, ['Consultorio: nombre, dirección y teléfono']));
  o.push(bloque(cx, Y + 80, 210, 112, 2, ['Elegir día', '(p:calendar, solo días', 'laborales)']));
  o.push(bloque(cx + 222, Y + 80, 210, 112, 3, ['Horarios libres del día', 'botones 9:00 · 9:45 · 10:30 …', '(se recalculan con p:ajax)']));
  o.push(bloque(cx, Y + 202, cw, 52, 4, ['Datos de contacto: nombre, WhatsApp o correo']));
  o.push(bloque(cx + 272, Y + 264, 160, 32, 5, ['Botón Reservar']));

  // Portal
  X = 520;
  o.push(marcoPagina(X, Y, 'Inicio del portal del paciente', 'portal/inicio.xhtml', false));
  cx = X + 14;
  o.push(bloque(cx, Y + 36, cw, 34, 1, ['Saludo con nombre del paciente  ·  Salir']));
  o.push(bloque(cx, Y + 80, cw, 74, 2, ['Próxima cita: fecha, hora y ubicación', '[ Confirmar ]   [ Cancelar ]']));
  o.push(bloque(cx, Y + 164, cw, 132, 3, ['Evolución de peso', '(p:chart, LineChartModel simplificado)', '', 'sin notas clínicas ni datos sensibles']));
  return svg(1000, 770, o.join(''), 'Jerarquía del contenido de páginas clave');
}

const html = L.pagina({
  archivo: 'modelo-presentacion.html',
  titulo: 'Modelo de presentación',
  sub: 'Arquitectura de la información (qué páginas existen y cómo se agrupan) y jerarquía del contenido de cada página (cómo se distribuye la información dentro de la plantilla).',
  secciones: [
    L.seccion('arquitectura-publica', '1. Arquitectura de la información: sitio público', 'plantilla.xhtml',
      'Árbol de páginas accesibles sin sesión. Cada nodo indica la página, su archivo <code>.xhtml</code> y su función principal. La nota a la derecha agrupa la información que se repite en todas las páginas y que, por eso, vive en la plantilla y no en cada vista.',
      arbolPublico, 'Figura 1. Árbol del sitio público. El nodo gris punteado es la entrada al panel privado (figura 2).'),
    L.seccion('arquitectura-privada', '2. Arquitectura de la información: panel privado', 'plantillamenu.xhtml',
      'Páginas bajo <code>/vistas/*</code>, protegidas por <code>FiltroAcceso</code>. El segundo renglón de cada sección indica qué roles pueden verla según la matriz de permisos.',
      arbolPrivado, 'Figura 2. Árbol del panel privado. Las rutas son relativas a /vistas/.'),
    L.seccion('distribucion', '3. Distribución en cada página: plantillas', 'ui:insert',
      'Todas las páginas se componen con <code>ui:composition template="…"</code> y llenan las zonas con <code>ui:define</code>. Las zonas grises son comunes y se definen una sola vez en la plantilla.',
      plantillas(), 'Figura 3. Zonas de las dos plantillas Facelets del proyecto.'),
    L.seccion('jerarquia', '4. Jerarquía del contenido de cada página', '',
      'Los números indican el orden de importancia visual dentro de la zona <code>content</code>: 1 es lo primero que el usuario debe leer. Se muestran las cuatro páginas con más información.',
      jerarquia(), 'Figura 4. Wireframes de baja fidelidad. Gris = zona de la plantilla; blanco = contenido propio de la página.',
      L.tabla(['Página', 'Contenido principal (1)', 'Contenido secundario', 'Componentes PrimeFaces'], [
        ['Panel', 'Indicadores del día y del mes', 'Próximas citas, conversaciones pendientes, adherencia', '<code>p:dataTable</code>, <code>p:poll</code>'],
        ['Expediente', 'Identificación del paciente e IMC actual', 'Pestañas de datos, antecedentes, alergias, consultas, gráficas y archivos', '<code>p:tabView</code>, <code>p:chart</code>, <code>p:fileUpload</code>'],
        ['Reservar cita', 'Día y horarios libres', 'Datos de contacto y confirmación', '<code>p:calendar</code>, <code>p:ajax</code>'],
        ['Portal del paciente', 'Próxima cita con confirmar / cancelar', 'Gráfica de peso (sin notas clínicas)', '<code>p:chart</code>'],
      ])),
  ],
});
module.exports = html;
