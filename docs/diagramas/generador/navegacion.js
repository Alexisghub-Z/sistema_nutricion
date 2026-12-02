'use strict';
const L = require('./lib');
const { txt, ruta, svg, estado, inicial, final, region, nota } = L;

function estados() {
  const o = [];
  const e = (x, y, w, l) => o.push(estado(x, y, w, 40, l));
  const r = (pts, op) => o.push(ruta(pts, op));
  const t = (x, y, s, a = 'middle', cls = 'chico') => o.push(txt(x, y, s, { a, cls, halo: true }));

  // ---------- Sitio público ----------
  o.push(region(10, 30, 640, 410, 'Sitio público'));
  e(40, 80, 130, ['Inicio']);
  e(40, 190, 130, ['Registro de', 'consultorio']);
  e(40, 290, 130, ['Reservar cita']);
  e(40, 380, 130, ['Confirmación', 'de reserva']);
  e(250, 80, 140, ['Acceso']);
  e(500, 80, 140, ['Recuperar', 'contraseña']);
  e(500, 190, 140, ['Cuenta bloqueada']);

  o.push(inicial(105, 62)); r([[105, 69], [105, 79]]);
  r([[170, 100], [249, 100]]); t(210, 94, 'iniciar sesión');
  r([[105, 120], [105, 189]]); t(111, 160, 'nuevo consultorio', 'start');
  r([[170, 205], [225, 205], [225, 112], [249, 112]]); t(231, 160, 'registro', 'start'); t(231, 173, 'exitoso', 'start');
  r([[40, 110], [22, 110], [22, 310], [39, 310]]); t(28, 266, 'reservar cita', 'start');
  r([[170, 300], [192, 300], [192, 320], [171, 320]]); t(198, 314, '[horario ocupado]', 'start');
  r([[105, 330], [105, 379]]); t(111, 360, '[horario libre] / apartar', 'start');
  r([[170, 400], [205, 400]]); o.push(final(217, 400));
  // Acceso
  r([[290, 80], [290, 58], [350, 58], [350, 79]]); t(320, 52, 'credenciales inválidas [intentos < 3]');
  r([[390, 92], [499, 92]]); t(445, 86, 'olvidé mi contraseña');
  r([[500, 110], [391, 110]]); t(445, 128, 'contraseña'); t(445, 141, 'restablecida');
  r([[380, 120], [380, 200], [499, 200]]); t(440, 194, '[3 intentos fallidos]');
  r([[500, 222], [355, 222], [355, 121]]); t(428, 238, 'after(15 min)');

  // ---------- Portal ----------
  o.push(region(680, 30, 310, 410, 'Portal del paciente'));
  e(760, 100, 150, ['Acceso con código']);
  e(760, 210, 150, ['Inicio del portal']);
  o.push(inicial(712, 120)); r([[719, 120], [759, 120]]);
  r([[800, 100], [800, 78], [870, 78], [870, 99]]); t(835, 72, '[código inválido]');
  r([[815, 140], [815, 209]]); t(809, 180, '[código válido]', 'end');
  r([[865, 210], [865, 141]]); t(871, 180, 'salir', 'start');
  r([[800, 250], [800, 272], [870, 272], [870, 251]]); t(835, 290, 'confirmar / cancelar cita');
  o.push(txt(692, 425, 'Entrada directa: /portal/acceso.xhtml', { a: 'start', cls: 'mono' }));

  // ---------- Panel privado ----------
  o.push(region(10, 470, 980, 440, 'Panel privado [sesión activa y rol permitido]'));
  e(260, 530, 140, ['Panel (dashboard)']);
  e(560, 530, 140, ['Agenda']);
  e(820, 530, 140, ['Usuarios']);
  e(40, 630, 140, ['Lista de pacientes']);
  e(560, 630, 140, ['Configuración', 'de agenda']);
  e(820, 630, 140, ['Formulario', 'de usuario']);
  e(40, 730, 140, ['Expediente']);
  e(260, 730, 140, ['Captura de', 'consulta']);
  e(260, 820, 140, ['Cálculo', 'dietético']);
  e(480, 820, 140, ['Editor de plan']);

  // entrada y salida del panel
  r([[330, 120], [330, 529]]); t(336, 458, '[credenciales válidas]', 'start');
  r([[290, 470], [290, 121]]); t(284, 458, 'salir / sesión expirada', 'end');

  r([[260, 550], [110, 550], [110, 629]]); t(185, 530, 'pacientes'); t(185, 544, '[rol ≠ RECEPCION]');
  r([[180, 640], [202, 640], [202, 660], [181, 660]]); t(208, 654, 'buscar / alta', 'start');
  r([[110, 670], [110, 729]]); t(116, 705, 'seleccionar paciente', 'start');
  r([[180, 744], [259, 744]]); t(220, 738, 'nueva consulta');
  r([[260, 758], [181, 758]]); t(220, 784, 'cerrar consulta');
  r([[110, 770], [110, 840], [259, 840]]); t(185, 834, 'cálculo dietético');
  r([[400, 840], [479, 840]]); t(440, 834, 'generar plan');
  r([[520, 820], [520, 798], [580, 798], [580, 819]]); t(550, 792, 'ajuste en lenguaje natural');
  r([[550, 860], [550, 885], [70, 885], [70, 771]]); t(310, 879, 'aprobar plan');

  r([[400, 550], [559, 550]]); t(480, 544, 'agenda');
  r([[590, 570], [590, 592], [620, 592], [620, 571]]); t(584, 606, 'reprogramar / cancelar cita', 'end');
  r([[670, 570], [670, 629]]); t(676, 605, 'configurar horarios', 'start');
  r([[370, 530], [370, 505], [890, 505], [890, 529]]); t(630, 499, 'usuarios [rol = ADMIN]');
  r([[890, 570], [890, 629]]); t(896, 605, 'nuevo / editar', 'start');

  o.push(nota(700, 730, 270, 98, [
    'El menú lateral de plantillamenu.xhtml permite',
    'volver a Panel, Pacientes o Agenda desde',
    'cualquier estado del panel; esas transiciones',
    'no se dibujan para no saturar el diagrama.',
    'FiltroAcceso valida el rol en cada ruta.',
  ]));
  return svg(1000, 920, o.join(''), 'Diagrama de estados de navegación');
}

const secuenciaNav = L.secuencia({
  titulo: 'Secuencia de navegación: el nutriólogo atiende una consulta',
  colW: 118, x0: 52,
  parts: [
    { id: 'u', nombre: 'Nutriólogo', actor: true },
    { id: 'acc', nombre: 'acceso', tipo: '«página»' },
    { id: 'dash', nombre: 'dashboard', tipo: '«página»' },
    { id: 'lis', nombre: 'lista', tipo: '«página»' },
    { id: 'exp', nombre: 'expediente', tipo: '«página»' },
    { id: 'cap', nombre: 'captura', tipo: '«página»' },
    { id: 'cal', nombre: 'calculo', tipo: '«página»' },
    { id: 'edi', nombre: 'editor', tipo: '«página»' },
  ],
  pasos: [
    { de: 'u', a: 'acc', t: 'GET /acceso.xhtml' },
    { de: 'acc', a: 'acc', t: ['credenciales', 'inválidas'] },
    { de: 'acc', a: 'dash', t: 'Entrar [válidas]', n: 'redirect' },
    { de: 'dash', a: 'lis', t: 'menú: Pacientes' },
    { de: 'lis', a: 'exp', t: 'Ver expediente', n: '?id=paciente' },
    { de: 'exp', a: 'cap', t: 'Nueva consulta' },
    { de: 'cap', a: 'exp', t: 'Guardar y cerrar', r: true },
    { de: 'exp', a: 'cal', t: ['Cálculo', 'dietético'] },
    { de: 'cal', a: 'edi', t: 'Generar plan' },
    { loop: 'el nutriólogo pide ajustes', de: 'cal', a: 'edi', ext: 130, pasos: [
      { de: 'edi', a: 'edi', t: ['ajuste en', 'lenguaje natural'] },
    ] },
    { de: 'edi', a: 'exp', t: 'Aprobar plan', r: true },
    { de: 'exp', a: 'acc', t: 'Salir (barra superior)', r: true },
  ],
});

const html = L.pagina({
  archivo: 'modelo-navegacion.html',
  titulo: 'Modelo de navegación',
  sub: 'Secuencia e interrelación entre páginas. Se expresa con un diagrama de estados (cada estado es una página) y con un diagrama de secuencia (un recorrido concreto entre páginas).',
  secciones: [
    L.seccion('estados', '1. Diagrama de estados de navegación', 'UML state machine',
      'Cada estado es una página <code>.xhtml</code>; cada transición es un enlace, un botón o una redirección. Las guardas entre corchetes son las condiciones que el sistema evalúa (credenciales, rol, código del portal). Los estados compuestos agrupan las páginas por plantilla y por mecanismo de acceso.',
      estados(), 'Figura 1. Estados de navegación de NutriVida. ● estado inicial · ◉ estado final · [guarda] condición · evento / acción.'),
    L.seccion('secuencia', '2. Diagrama de secuencia de navegación', 'escenario principal',
      'Recorrido típico del nutriólogo durante una consulta. Las líneas de vida son páginas; las flechas sólidas avanzan a otra página y las punteadas regresan a una página ya visitada.',
      secuenciaNav, 'Figura 2. Secuencia de páginas para atender una consulta y entregar el plan alimenticio.'),
    L.seccion('tabla', '3. Páginas y acceso por rol', '',
      'Resumen de los estados del diagrama con su archivo y quién puede llegar a ellos.',
      '', '',
      L.tabla(['Página (estado)', 'Archivo', 'ADMIN', 'NUTRIOLOGO', 'RECEPCION', 'Paciente'], [
        ['Inicio, Acceso, Registro, Recuperar', '<code>index</code>, <code>acceso</code>, <code>registro</code>, <code>recuperar</code>', '✔', '✔', '✔', '✔'],
        ['Reservar cita', '<code>reservar.xhtml?c=slug</code>', '—', '—', '—', '✔'],
        ['Portal del paciente', '<code>portal/acceso</code>, <code>portal/inicio</code>', '—', '—', '—', '✔ (código)'],
        ['Panel', '<code>vistas/dashboard</code>', '✔', '✔', 'solo agenda del día', '—'],
        ['Pacientes, expediente, captura', '<code>vistas/pacientes/*</code>, <code>vistas/consultas/*</code>', '✔', '✔', '✘', '—'],
        ['Cálculo dietético, editor de plan', '<code>vistas/pacientes/calculo</code>, <code>vistas/planes/editor</code>', '✔', '✔', '✘', '—'],
        ['Agenda y configuración', '<code>vistas/agenda/*</code>', '✔', '✔', '✔ (sin configuración)', '—'],
        ['Usuarios', '<code>vistas/usuarios/*</code>', '✔', '—', '—', '—'],
      ])),
  ],
});
module.exports = html;
