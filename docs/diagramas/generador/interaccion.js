'use strict';
const L = require('./lib');
const { txt, rect, ruta, svg, actor, casoUso } = L;

const RX = 98;
function sistemaExt(x, y, w, nombre) {
  return rect(x, y, w, 46) + txt(x + w / 2, y + 17, '«sistema»', { cls: 'mono' }) + txt(x + w / 2, y + 34, nombre, { cls: 'negrita' });
}
function dep(o, p1, p2, tipo, f = 0.5, dx = 0) {
  o.push(ruta([p1, p2], { dash: true }));
  o.push(txt(p1[0] + (p2[0] - p1[0]) * f + dx, p1[1] + (p2[1] - p1[1]) * f - 4, tipo, { cls: 'mono', halo: true }));
}

function casosPersonal() {
  const o = [];
  o.push(rect(232, 18, 536, 664, { cls: 'region' }));
  o.push(txt(500, 36, 'Sistema NutriVida', { cls: 'negrita' }));
  const c1 = 380, c2 = 640;
  const u1 = {
    reg: [60, ['Registrar consultorio']], usu: [115, ['Gestionar usuarios']], ses: [185, ['Iniciar sesión']],
    exp: [245, ['Gestionar expediente']], cap: [300, ['Capturar consulta']], cal: [355, ['Calcular requerimiento']],
    pla: [410, ['Generar plan con IA']], ind: [465, ['Ver indicadores']], age: [535, ['Gestionar agenda']],
    pag: [590, ['Registrar pagos']], hor: [645, ['Configurar horarios']],
  };
  const u2 = {
    rec: [185, ['Recuperar contraseña']], adj: [245, ['Adjuntar archivos']], com: [300, ['Comparar con', 'consulta anterior']],
    val: [355, ['Validar plan', '(SMAE y alergias)']], gc: [535, ['Sincronizar con', 'Google Calendar']], rep: [600, ['Reprogramar o', 'cancelar cita']],
  };
  // asociaciones primero (quedan debajo de los óvalos)
  const A = [106, 52], N = [106, 352], R = [106, 582];
  ['reg', 'usu'].forEach(k => o.push(ruta([A, [c1 - RX, u1[k][0]]], { fin: null })));
  ['ses', 'exp', 'cap', 'cal', 'pla', 'ind', 'age', 'pag', 'hor'].forEach(k => o.push(ruta([N, [c1 - RX, u1[k][0]]], { fin: null })));
  ['ses', 'age', 'pag'].forEach(k => o.push(ruta([R, [c1 - RX, u1[k][0]]], { fin: null })));
  o.push(ruta([[850, 410], [c1 + RX, 410]], { fin: null }));
  o.push(ruta([[850, 535], [c2 + RX, 535]], { fin: null }));
  // generalización: el administrador también es nutriólogo
  o.push(ruta([[90, 118], [90, 316]], { fin: 'hueca' }));
  Object.values(u1).forEach(([y, l]) => o.push(casoUso(c1, y, l)));
  Object.values(u2).forEach(([y, l]) => o.push(casoUso(c2, y, l)));
  dep(o, [c2 - RX, 185], [c1 + RX + 2, 185], '«extend»');
  dep(o, [c2 - RX, 245], [c1 + RX + 2, 245], '«extend»');
  dep(o, [c1 + RX, 300], [c2 - RX - 2, 300], '«include»');
  dep(o, [c1 + 70, 395], [c2 - 72, 371], '«include»');
  dep(o, [c1 + RX, 535], [c2 - RX - 2, 535], '«include»');
  dep(o, [c2 - 80, 588], [c1 + 76, 550], '«extend»');
  o.push(actor(90, 26, 'Administrador'));
  o.push(actor(90, 326, 'Nutriólogo'));
  o.push(actor(90, 556, 'Recepción'));
  o.push(sistemaExt(850, 387, 130, 'Proveedor de IA'));
  o.push(sistemaExt(850, 512, 130, 'Google Calendar'));
  return svg(1000, 700, o.join(''), 'Casos de uso del personal del consultorio');
}

function casosPaciente() {
  const o = [];
  o.push(rect(232, 10, 536, 530, { cls: 'region' }));
  o.push(txt(500, 28, 'Sistema NutriVida', { cls: 'negrita' }));
  const c1 = 380, c2 = 640;
  const u1 = {
    res: [80, ['Reservar cita en línea']], wa: [150, ['Agendar por WhatsApp']], con: [220, ['Confirmar cita', '(dos pasos)']],
    rea: [290, ['Reagendar o', 'cancelar cita']], rec: [360, ['Recibir recordatorios']], por: [430, ['Acceder al portal', 'con código']],
    pro: [500, ['Consultar próxima cita']],
  };
  const u2 = {
    cnf: [55, ['Recibir confirmación']], hor: [125, ['Consultar horarios', 'disponibles']], der: [290, ['Derivar a humano']],
    pes: [465, ['Ver evolución de peso']],
  };
  const P = [106, 300];
  Object.keys(u1).forEach(k => o.push(ruta([P, [c1 - RX, u1[k][0]]], { fin: null })));
  o.push(ruta([[850, 190], [c1 + RX, 150]], { fin: null }));
  o.push(ruta([[850, 200], [c1 + RX, 220]], { fin: null }));
  o.push(ruta([[850, 210], [c1 + 88, 280]], { fin: null }));
  o.push(ruta([[850, 384], [c1 + RX, 360]], { fin: null }));
  Object.values(u1).forEach(([y, l]) => o.push(casoUso(c1, y, l)));
  Object.values(u2).forEach(([y, l]) => o.push(casoUso(c2, y, l)));
  dep(o, [c1 + 80, 68], [c2 - 82, 62], '«include»');
  dep(o, [c1 + 82, 92], [c2 - 84, 116], '«include»');
  dep(o, [c1 + 82, 140], [c2 - 86, 136], '«include»');
  dep(o, [c2 - 70, 274], [c1 + 60, 168], '«extend»', 0.35, 34);
  dep(o, [c2 - 80, 455], [c1 + 82, 440], '«extend»');
  o.push(actor(90, 274, 'Paciente'));
  o.push(sistemaExt(850, 177, 130, 'WhatsApp Business'));
  o.push(sistemaExt(850, 361, 130, 'Temporizador EJB'));
  return svg(1000, 550, o.join(''), 'Casos de uso del paciente');
}

const ssd1 = L.secuencia({
  titulo: 'Interacción: iniciar sesión',
  colW: 300, x0: 100,
  parts: [
    { id: 'u', nombre: 'Usuario del consultorio', actor: true },
    { id: 'v', nombre: 'acceso.xhtml', tipo: '«interfaz»' },
    { id: 's', nombre: 'NutriVida', tipo: '«sistema»' },
  ],
  pasos: [
    { de: 'u', a: 'v', t: 'escribe correo y contraseña' },
    { de: 'u', a: 'v', t: 'pulsa Entrar' },
    { de: 'v', a: 's', t: 'autenticar(correo, contraseña)' },
    { alt: [
      { g: 'credenciales válidas y cuenta activa', pasos: [
        { de: 's', a: 'v', t: 'sesión creada con rol y consultorio', r: true },
        { de: 'v', a: 'u', t: 'muestra el Panel según su rol', r: true },
      ] },
      { g: 'credenciales inválidas, intentos < 3', pasos: [
        { de: 's', a: 's', t: 'intentosFallidos + 1' },
        { de: 's', a: 'v', t: 'error de autenticación', r: true },
        { de: 'v', a: 'u', t: '"Correo o contraseña incorrectos"', r: true },
      ] },
      { g: 'tercer intento fallido', pasos: [
        { de: 's', a: 's', t: 'bloqueadoHasta = ahora + 15 min' },
        { de: 's', a: 'v', t: 'cuenta bloqueada', r: true },
        { de: 'v', a: 'u', t: '"Cuenta bloqueada temporalmente"', r: true },
      ] },
    ], de: 'u', a: 's', ext: 260 },
    { opt: 'inactividad mayor a session-timeout', de: 'u', a: 's', ext: 260, pasos: [
      { de: 's', a: 'v', t: 'sesión expirada', r: true },
      { de: 'v', a: 'u', t: 'regresa a Acceso con aviso', r: true },
    ] },
  ],
});

const ssd2 = L.secuencia({
  titulo: 'Interacción: agendar por WhatsApp con confirmación en dos pasos',
  colW: 262, x0: 90,
  parts: [
    { id: 'p', nombre: 'Paciente', actor: true },
    { id: 'w', nombre: 'WhatsApp Business', tipo: '«sistema externo»' },
    { id: 'a', nombre: 'Asistente NutriVida', tipo: '«sistema»' },
    { id: 'n', nombre: 'Nutriólogo', actor: true },
  ],
  pasos: [
    { de: 'p', a: 'w', t: '"Quiero una cita el jueves"' },
    { de: 'w', a: 'a', t: 'POST /api/whatsapp/webhook' },
    { de: 'a', a: 'a', t: ['detecta intención: agendar;', 'consulta disponibilidad real'] },
    { de: 'a', a: 'w', t: '"Jueves: 10:00, 11:30 o 17:00"', r: true },
    { de: 'w', a: 'p', t: 'mensaje', r: true },
    { de: 'p', a: 'w', t: '"11:30"' },
    { de: 'w', a: 'a', t: 'webhook' },
    { de: 'a', a: 'a', t: ['aparta horario (APARTADA)', 'con expiración'] },
    { de: 'a', a: 'w', t: '"¿Confirmas jueves 11:30? Responde SÍ"', r: true },
    { de: 'w', a: 'p', t: 'mensaje', r: true },
    { alt: [
      { g: 'responde SÍ dentro del plazo', pasos: [
        { de: 'p', a: 'w', t: '"SÍ"' },
        { de: 'w', a: 'a', t: 'webhook' },
        { de: 'a', a: 'a', t: 'cita CONFIRMADA' },
        { de: 'a', a: 'p', t: '"Cita confirmada: jueves 11:30, dirección del consultorio"', r: true },
      ] },
      { g: 'no responde en el plazo', pasos: [
        { de: 'a', a: 'a', t: ['@Schedule libera el', 'horario apartado'] },
        { de: 'a', a: 'p', t: '"El horario se liberó; escríbenos para buscar otro"', r: true },
      ] },
    ], de: 'p', a: 'a', ext: 200 },
    { opt: 'el mensaje trata un tema clínico o delicado', de: 'p', a: 'n', ext: 60, pasos: [
      { de: 'a', a: 'n', t: 'aviso en el panel: paciente y motivo' },
      { de: 'a', a: 'p', t: '"El consultorio te contactará en breve"', r: true },
    ] },
  ],
});

const html = L.pagina({
  archivo: 'modelo-interaccion.html',
  titulo: 'Modelo de interacción',
  sub: 'Cómo interactúan los usuarios con la aplicación: qué pueden hacer (casos de uso), el diálogo usuario–sistema en los escenarios críticos (diagramas de secuencia del sistema) y la respuesta de la interfaz a cada acción.',
  secciones: [
    L.seccion('cu-personal', '1. Casos de uso del personal del consultorio', 'ADMIN · NUTRIOLOGO · RECEPCION',
      'El administrador hereda todos los casos del nutriólogo (flecha de generalización) y además administra el consultorio y sus usuarios. Recepción solo inicia sesión, gestiona la agenda y registra pagos.',
      casosPersonal(), 'Figura 1. «include» = siempre se ejecuta como parte del caso base · «extend» = comportamiento opcional que amplía el caso base.'),
    L.seccion('cu-paciente', '2. Casos de uso del paciente', 'sin cuenta de usuario',
      'El paciente no es un <code>Usuario</code> del sistema: interactúa por la página pública de reservación, por WhatsApp y por el portal con código único.',
      casosPaciente(), 'Figura 2. El Temporizador EJB (<code>@Schedule</code>) es quien dispara los recordatorios de 24 h y 1 h.'),
    L.seccion('ssd-sesion', '3. Diagrama de secuencia del sistema: iniciar sesión', 'HU-02',
      'El sistema se trata como caja negra: solo se muestra el diálogo entre el usuario, la interfaz y el sistema, incluidas las respuestas visibles en pantalla.',
      ssd1, 'Figura 3. Tres respuestas posibles al pulsar Entrar y la expiración por inactividad.'),
    L.seccion('ssd-whatsapp', '4. Diagrama de secuencia del sistema: agendar por WhatsApp', 'HU-30 a HU-32, HU-35',
      'Diálogo conversacional con confirmación en dos pasos. El asistente nunca responde temas clínicos: los deriva al nutriólogo.',
      ssd2, 'Figura 4. alt = alternativas · opt = fragmento que ocurre solo si se cumple la guarda.'),
    L.seccion('tabla', '5. Tabla de interacción por pantalla', '',
      'Respuesta de la interfaz ante cada acción del usuario, con el componente PrimeFaces que la implementa.',
      '', '',
      L.tabla(['Pantalla', 'Acción del usuario', 'Componente', 'Respuesta del sistema'], [
        ['Acceso', 'Pulsa Entrar', '<code>p:commandButton</code>', 'Redirige al Panel o muestra error en <code>p:growl</code>; al 3.er intento bloquea la cuenta.'],
        ['Lista de pacientes', 'Escribe en el buscador', '<code>p:inputText</code> + <code>p:ajax keyup</code>', 'Filtra la tabla sin recargar la página.'],
        ['Expediente', 'Cambia de pestaña', '<code>p:tabView</code>', 'Carga la pestaña con datos del consultorio en sesión.'],
        ['Captura de consulta', 'Escribe peso y talla', '<code>p:ajax blur</code>', 'Calcula y muestra el IMC; marca en rojo valores fuera de rango.'],
        ['Captura de consulta', 'Pulsa Guardar y cerrar', '<code>p:confirmDialog</code>', 'Pide confirmación; después las notas quedan en solo lectura.'],
        ['Archivos', 'Sube un PDF o imagen', '<code>p:fileUpload</code>', 'Valida tipo y tamaño; agrega el archivo a la categoría elegida.'],
        ['Cálculo dietético', 'Elige fórmula y factor de actividad', '<code>p:selectOneMenu</code> + <code>p:ajax</code>', 'Recalcula GEB, GET y macros al instante; deshabilita Katch-McArdle y Cunningham si falta % de grasa.'],
        ['Editor de plan', 'Pide un ajuste en lenguaje natural', '<code>p:inputTextarea</code> + <code>p:commandButton</code>', 'Muestra estado de carga y reemplaza el borrador validado.'],
        ['Agenda', 'Arrastra una cita a otro horario', '<code>p:schedule</code> (eventMove)', 'Verifica disponibilidad; si está ocupado, revierte y avisa.'],
        ['Panel', 'Permanece en la página', '<code>p:poll</code>', 'Actualiza indicadores y conversaciones pendientes cada cierto tiempo.'],
        ['Reservar cita', 'Elige día', '<code>p:calendar</code> + <code>p:ajax</code>', 'Muestra solo horarios libres del día.'],
        ['Portal del paciente', 'Pulsa Confirmar o Cancelar', '<code>p:commandButton</code>', 'Actualiza la cita en la agenda del consultorio de inmediato.'],
      ])),
  ],
});
module.exports = html;
