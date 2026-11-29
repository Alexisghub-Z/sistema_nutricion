'use strict';
const L = require('./lib');
const { txt, rect, ruta, svg, accion, inicial, final, finalFlujo, rombo, barra, rastrillo } = L;

function actividades() {
  const o = [];
  const P = 170, S = 495, N = 825, W = 200;
  const a = (cx, y, l, ref) => {
    o.push(accion(cx - W / 2, y, W, 40, l));
    if (ref) o.push(rastrillo(cx + W / 2 - 14, y + 24, ref));
  };
  const r = (pts, op) => o.push(ruta(pts, op));
  const g = (x, y, s, al = 'middle') => o.push(txt(x, y, s, { a: al, cls: 'guarda', halo: true }));
  const H = 1320;

  // carriles
  o.push(rect(10, 10, 980, H - 20, { cls: 'carril' }));
  [['Paciente', P], ['Sistema NutriVida', S], ['Nutriólogo', N]].forEach(([n, x], i) => {
    o.push(rect(10 + i * 326.67, 10, 326.67, 34, { cls: 'caja-gris' }));
    o.push(txt(x, 32, n, { cls: 'negrita' }));
  });
  r([[336.67, 10], [336.67, H - 10]], { fin: null, cls: 'carril' });
  r([[663.33, 10], [663.33, H - 10]], { fin: null, cls: 'carril' });

  o.push(inicial(P, 70));
  r([[P, 77], [P, 99]]);
  a(P, 100, ['Solicitar cita', '(portal web o WhatsApp)']);
  r([[P, 140], [P, 155], [S, 155], [S, 169]]);
  a(S, 170, ['Calcular horarios', 'disponibles'], 'DS-1');
  r([[S, 210], [S, 225], [P, 225], [P, 239]]);
  a(P, 240, ['Elegir día y hora']);
  r([[P, 280], [P, 295], [S, 295], [S, 309]]);
  a(S, 310, ['Apartar horario', '(estado APARTADA)'], 'DS-1');
  r([[S, 350], [S, 378]]);
  o.push(rombo(S, 395, 17));
  o.push(txt(S - 26, 399, '¿confirmó en el plazo?', { a: 'end', cls: 'chico' }));
  r([[S + 17, 395], [564, 395]]);
  o.push(rect(565, 377, 88, 36, { rx: 14 }) + txt(609, 399, 'Liberar horario', { cls: 'chico' }));
  g(609, 371, '[plazo vencido]');
  r([[609, 413], [609, 433]]);
  o.push(finalFlujo(609, 444));
  r([[S, 412], [S, 439]]);
  g(S - 6, 430, '[sí]', 'end');
  a(S, 440, ['Confirmar cita (CONFIRMADA)', 'y enviar confirmación'], 'DS-1');
  r([[S, 480], [S, 499]]);
  o.push(barra(375, 500, 240));
  r([[413, 505], [413, 524]]);
  r([[577, 505], [577, 524]]);
  o.push(rect(343, 525, 140, 40, { rx: 16 }) + L.lineas(413, 545, ['Crear evento en', 'Google Calendar']));
  o.push(rect(507, 525, 140, 40, { rx: 16 }) + L.lineas(577, 545, ['Programar recordatorios', '24 h y 1 h']));
  r([[413, 565], [413, 584]]);
  r([[577, 565], [577, 584]]);
  o.push(barra(375, 585, 240));
  r([[S, 590], [S, 605], [P, 605], [P, 619]]);
  a(P, 620, ['Asistir a la consulta']);
  r([[P, 660], [P, 675], [N, 675], [N, 689]]);
  a(N, 690, ['Capturar mediciones', 'y notas clínicas'], 'DS-2');
  r([[N, 730], [N, 752]]);
  o.push(rombo(N, 770, 17));
  o.push(txt(N - 26, 774, '¿en rango fisiológico?', { a: 'end', cls: 'chico' }));
  r([[N + 17, 770], [978, 770], [978, 710], [N + W / 2 + 1, 710]]);
  g(900, 764, '[no]');
  r([[N, 787], [N, 819]]);
  g(N - 6, 808, '[sí]', 'end');
  a(N, 820, ['Cerrar consulta', '(notas de solo lectura)']);
  r([[N, 860], [N, 889]]);
  a(N, 890, ['Calcular GEB, GET', 'y distribución de macros']);
  r([[N, 930], [N, 945], [S, 945], [S, 959]]);
  a(S, 960, ['Generar plan con IA y validar', 'contra SMAE y alergias'], 'DS-3');
  r([[S + W / 2, 980], [N, 980], [N, 1029]]);
  a(N, 1030, ['Revisar borrador']);
  r([[N, 1070], [N, 1092]]);
  o.push(rombo(N, 1110, 17));
  o.push(txt(N + 26, 1114, '¿aprobado?', { a: 'start', cls: 'chico' }));
  r([[N - 17, 1110], [S, 1110], [S, 1001]]);
  g(650, 1104, '[requiere ajustes]');
  o.push(txt(650, 1126, 'ajuste en lenguaje natural', { cls: 'chico', halo: true }));
  r([[N, 1127], [N, 1149]]);
  g(N - 6, 1140, '[sí]', 'end');
  a(N, 1150, ['Aprobar plan', '(estado APROBADO)']);
  r([[N, 1190], [N, 1205], [P, 1205], [P, 1219]]);
  a(P, 1220, ['Recibir plan alimenticio']);
  r([[P, 1260], [P, 1276]]);
  o.push(final(P, 1288));
  return svg(1000, H, o.join(''), 'Diagrama de actividades: de la cita al plan aprobado');
}

const ds1 = L.secuencia({
  titulo: 'DS-1 Reservar cita en línea',
  colW: 140, x0: 70,
  parts: [
    { id: 'p', nombre: 'Paciente', actor: true },
    { id: 'v', nombre: 'reservar.xhtml', tipo: '«vista»' },
    { id: 'b', nombre: 'ReservaBean', tipo: '«@Named»' },
    { id: 'd', nombre: 'DisponibilidadService', tipo: '«@Stateless»' },
    { id: 'r', nombre: 'ReservaService', tipo: '«@Stateless»' },
    { id: 'c', nombre: 'CitaFacade', tipo: '«@Stateless»' },
    { id: 'n', nombre: 'NotificacionService', tipo: '«@Stateless»' },
  ],
  pasos: [
    { de: 'p', a: 'v', t: 'elige día' },
    { de: 'v', a: 'b', t: 'cargarHorarios()', n: 'p:ajax' },
    { de: 'b', a: 'd', t: 'huecosLibres(consultorio, fecha)' },
    { de: 'd', a: 'c', t: ['citasDelDia(consultorio, fecha)'] },
    { de: 'c', a: 'd', t: 'List<Cita>', r: true },
    { de: 'd', a: 'd', t: ['horario laboral − citas', '− bloqueos − anticipación'] },
    { de: 'd', a: 'b', t: 'List<LocalTime>', r: true },
    { de: 'b', a: 'v', t: 'actualiza horarios', r: true },
    { de: 'p', a: 'v', t: ['elige hora, captura', 'datos y pulsa Reservar'] },
    { de: 'v', a: 'b', t: 'reservar()' },
    { de: 'b', a: 'r', t: 'reservar(datos, fecha, hora)' },
    { de: 'r', a: 'd', t: 'estaLibre(fecha, hora)' },
    { de: 'd', a: 'r', t: 'boolean', r: true },
    { alt: [
      { g: 'horario libre', pasos: [
        { de: 'r', a: 'c', t: 'create(cita APARTADA)' },
        { de: 'r', a: 'n', t: ['enviarConfirmacion(cita)'] },
        { de: 'r', a: 'b', t: 'cita', r: true },
        { de: 'b', a: 'v', t: 'muestra confirmación', r: true },
      ] },
      { g: 'horario ocupado', pasos: [
        { de: 'r', a: 'b', t: 'ReglaNegocioException', r: true },
        { de: 'b', a: 'v', t: 'horario no disponible', r: true },
      ] },
    ], de: 'v', a: 'n', ext: 66 },
    { nota: ['La verificación y el create ocurren en la misma transacción JTA; @Version en Cita evita', 'que dos pacientes aparten el mismo horario al mismo tiempo.'], de: 'd', a: 'n' },
  ],
});

const ds2 = L.secuencia({
  titulo: 'DS-2 Capturar consulta',
  colW: 170, x0: 60,
  parts: [
    { id: 'u', nombre: 'Nutriólogo', actor: true },
    { id: 'v', nombre: 'captura.xhtml', tipo: '«vista»' },
    { id: 'b', nombre: 'ConsultaBean', tipo: '«@Named»' },
    { id: 'f', nombre: 'ConsultaFacade', tipo: '«@Stateless»' },
    { id: 'k', nombre: 'CalculosNutricion', tipo: '«util»' },
    { id: 'e', nombre: 'EntityManager', tipo: '«JPA»' },
  ],
  pasos: [
    { de: 'u', a: 'v', t: 'captura peso y talla' },
    { de: 'v', a: 'b', t: 'calcularImc()', n: 'p:ajax' },
    { de: 'b', a: 'k', t: 'imc(peso, talla)' },
    { de: 'k', a: 'b', t: 'imc', r: true },
    { de: 'b', a: 'v', t: 'muestra IMC', r: true },
    { de: 'u', a: 'v', t: ['% grasa, masa muscular,', 'grasa visceral, % agua'] },
    { de: 'u', a: 'v', t: ['notas en 7 apartados;', 'Guardar y cerrar'] },
    { de: 'v', a: 'b', t: 'guardar()' },
    { de: 'b', a: 'f', t: 'registrar(consulta, nota)' },
    { de: 'f', a: 'k', t: 'validarRangos(mediciones)' },
    { de: 'k', a: 'f', t: 'resultado', r: true },
    { alt: [
      { g: 'valores en rango', pasos: [
        { de: 'f', a: 'f', t: 'setCerrada(true)' },
        { de: 'f', a: 'e', t: 'persist(consulta)' },
        { de: 'f', a: 'b', t: 'consulta', r: true },
        { de: 'b', a: 'v', t: 'notas en solo lectura', r: true },
      ] },
      { g: 'fuera de rango fisiológico', pasos: [
        { de: 'f', a: 'b', t: 'ReglaNegocioException', r: true },
        { de: 'b', a: 'v', t: 'mensaje en el campo', r: true },
      ] },
    ], de: 'v', a: 'e', ext: 66 },
  ],
});

const ds3 = L.secuencia({
  titulo: 'DS-3 Generar plan con IA',
  colW: 140, x0: 70,
  parts: [
    { id: 'u', nombre: 'Nutriólogo', actor: true },
    { id: 'v', nombre: 'editor.xhtml', tipo: '«vista»' },
    { id: 'b', nombre: 'PlanBean', tipo: '«@Named»' },
    { id: 'g', nombre: 'GeneradorPlanes', tipo: '«@Stateless»' },
    { id: 's', nombre: 'CatalogoSmae', tipo: '«@Singleton»' },
    { id: 'i', nombre: 'IaClient', tipo: '«JAX-RS client»' },
    { id: 'f', nombre: 'PlanAlimenticioFacade', tipo: '«@Stateless»' },
  ],
  pasos: [
    { de: 'u', a: 'v', t: 'Generar plan' },
    { de: 'v', a: 'b', t: 'generar()' },
    { de: 'b', a: 'g', t: ['generar(planTratamiento,', 'alergias, regional)'] },
    { de: 'g', a: 's', t: 'equivalentesPermitidos(alergias)' },
    { de: 's', a: 'g', t: 'grupos SMAE', r: true },
    { de: 'g', a: 'i', t: 'proponer(prompt)' },
    { de: 'i', a: 'g', t: 'propuesta JSON (JSON-B)', r: true },
    { de: 'g', a: 'g', t: ['calcula porciones y valida', 'kcal, macros y alérgenos'] },
    { alt: [
      { g: 'propuesta válida', pasos: [
        { de: 'g', a: 'f', t: 'guardar(plan BORRADOR)' },
        { de: 'g', a: 'b', t: 'plan', r: true },
        { de: 'b', a: 'v', t: 'muestra borrador', r: true },
      ] },
      { g: 'sin alternativa suficiente en SMAE', pasos: [
        { de: 'g', a: 'b', t: 'aviso al nutriólogo', r: true },
      ] },
    ], de: 'v', a: 'f', ext: 66 },
    { loop: 'ajustes sucesivos', de: 'u', a: 'i', ext: 70, pasos: [
      { de: 'u', a: 'v', t: '"sin lácteos"' },
      { de: 'v', a: 'b', t: 'ajustar(texto)' },
      { de: 'b', a: 'g', t: ['ajustar(borrador, texto)'] },
      { de: 'g', a: 'i', t: 'proponer(misma meta kcal)' },
      { de: 'i', a: 'g', t: 'propuesta', r: true },
      { de: 'g', a: 'b', t: 'borrador validado', r: true },
    ] },
    { de: 'u', a: 'v', t: 'Aprobar' },
    { de: 'v', a: 'b', t: 'aprobar()' },
    { de: 'b', a: 'f', t: 'aprobar(plan) → APROBADO' },
  ],
});

const html = L.pagina({
  archivo: 'modelo-comportamiento.html',
  titulo: 'Modelo del comportamiento',
  sub: 'Utiliza dos diagramas: el diagrama de actividades describe el proceso completo y cada actividad compleja se detalla con un diagrama de secuencia entre las capas de la aplicación.',
  secciones: [
    L.seccion('actividades', '1. Diagrama de actividades', 'proceso: de la cita al plan aprobado',
      'Proceso principal del consultorio dividido en carriles por responsable. Las acciones marcadas con el símbolo de rastrillo y una referencia (DS-1, DS-2, DS-3) se detallan en los diagramas de secuencia de la sección 2.',
      actividades(), 'Figura 1. ● inicio · ◉ fin de la actividad · ⊗ fin de flujo · ◇ decisión con guardas · barras negras = bifurcación y unión (acciones en paralelo).'),
    L.seccion('ds1', '2.1 Diagrama de secuencia DS-1: reservar cita en línea', 'HU-19, HU-20, HU-21',
      'Detalla las acciones «Calcular horarios disponibles», «Apartar horario» y «Confirmar cita». Sigue la ruta de capas del proyecto: vista → managed bean → session bean → fachada.',
      ds1, 'Figura 2. Flecha sólida = llamada síncrona · flecha punteada = respuesta · alt = alternativas excluyentes.'),
    L.seccion('ds2', '2.2 Diagrama de secuencia DS-2: capturar consulta', 'HU-08, HU-10',
      'Detalla «Capturar mediciones y notas clínicas». El IMC se calcula al momento con <code>p:ajax</code> y los rangos fisiológicos se validan en el EJB antes de persistir.',
      ds2, 'Figura 3. La consulta cerrada deja las notas clínicas en solo lectura.'),
    L.seccion('ds3', '2.3 Diagrama de secuencia DS-3: generar plan con IA', 'HU-25 a HU-28',
      'Detalla «Generar plan con IA y validar». El LLM solo propone; <code>GeneradorPlanes</code> calcula porciones con el SMAE y valida en Java antes de mostrar el borrador. Ningún plan llega al paciente sin aprobación.',
      ds3, 'Figura 4. loop = se repite mientras el nutriólogo pida ajustes sobre el mismo borrador.'),
  ],
});
module.exports = html;
