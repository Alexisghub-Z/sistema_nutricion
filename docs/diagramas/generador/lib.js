// Utilidades para dibujar SVG plano (UML) y armar páginas HTML estáticas.
'use strict';

const esc = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');

// ---------- primitivas ----------
function txt(x, y, s, o = {}) {
  const a = o.a || 'middle';
  const cls = ['t', o.cls || '', o.halo ? 'etq' : ''].join(' ').trim();
  const extra = o.rot ? ` transform="rotate(${o.rot} ${x} ${y})"` : '';
  return `<text x="${x}" y="${y}" text-anchor="${a}" class="${cls}"${extra}>${esc(s)}</text>`;
}
// varias líneas centradas verticalmente en cy
function lineas(x, cy, arr, o = {}) {
  const lh = o.lh || 14;
  const y0 = cy - ((arr.length - 1) * lh) / 2 + 4;
  return arr.map((s, i) => txt(x, y0 + i * lh, s, o)).join('');
}
function rect(x, y, w, h, o = {}) {
  const cls = o.cls || 'caja';
  return `<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="${o.rx || 0}" class="${cls}"${o.dash ? ' stroke-dasharray="5 4"' : ''}/>`;
}
function ruta(pts, o = {}) {
  const d = pts.map((p, i) => (i ? 'L' : 'M') + p[0] + ' ' + p[1]).join(' ');
  const fin = o.fin === undefined ? 'abierta' : o.fin;
  const m = fin ? ` marker-end="url(#${fin})"` : '';
  const mi = o.ini ? ` marker-start="url(#${o.ini})"` : '';
  return `<path d="${d}" class="${o.cls || 'linea'}"${o.dash ? ' stroke-dasharray="5 4"' : ''}${m}${mi}/>`;
}
function defs() {
  return `<defs>
<marker id="abierta" viewBox="0 0 12 12" refX="11" refY="6" markerWidth="11" markerHeight="11" orient="auto-start-reverse"><path d="M1 1 L11 6 L1 11" class="punta-abierta"/></marker>
<marker id="solida" viewBox="0 0 12 12" refX="11" refY="6" markerWidth="10" markerHeight="10" orient="auto-start-reverse"><path d="M1 1 L11 6 L1 11 Z" class="punta-solida"/></marker>
<marker id="hueca" viewBox="0 0 14 14" refX="13" refY="7" markerWidth="13" markerHeight="13" orient="auto-start-reverse"><path d="M1 1 L13 7 L1 13 Z" class="punta-hueca"/></marker>
</defs>`;
}
function svg(w, h, body, titulo) {
  return `<svg viewBox="0 0 ${w} ${h}" role="img" aria-label="${esc(titulo)}" style="min-width:${Math.min(w, 860)}px">${defs()}${body}</svg>`;
}

// ---------- nodos UML ----------
const estado = (x, y, w, h, l) => rect(x, y, w, h, { rx: 10 }) + lineas(x + w / 2, y + h / 2, l);
const accion = (x, y, w, h, l) => rect(x, y, w, h, { rx: 16 }) + lineas(x + w / 2, y + h / 2, l);
const inicial = (x, y) => `<circle cx="${x}" cy="${y}" r="7" class="relleno"/>`;
const final = (x, y) => `<circle cx="${x}" cy="${y}" r="11" class="caja"/><circle cx="${x}" cy="${y}" r="6.5" class="relleno"/>`;
const finalFlujo = (x, y) => `<circle cx="${x}" cy="${y}" r="10" class="caja"/><path d="M${x - 7} ${y - 7} L${x + 7} ${y + 7} M${x + 7} ${y - 7} L${x - 7} ${y + 7}" class="linea"/>`;
const rombo = (x, y, r = 16) => `<path d="M${x} ${y - r} L${x + r} ${y} L${x} ${y + r} L${x - r} ${y} Z" class="caja"/>`;
const barra = (x, y, w) => `<rect x="${x}" y="${y}" width="${w}" height="5" class="relleno"/>`;
// símbolo de rastrillo (acción que invoca otro diagrama) + referencia
const rastrillo = (x, y, ref) =>
  `<path d="M${x} ${y} L${x} ${y + 11} M${x - 6} ${y + 11} L${x - 6} ${y + 5} L${x + 6} ${y + 5} L${x + 6} ${y + 11}" class="linea"/>` +
  txt(x + 20, y + 10, ref, { a: 'start', cls: 'mono' });
function nota(x, y, w, h, arr, o = {}) {
  const f = 10;
  return `<path d="M${x} ${y} L${x + w - f} ${y} L${x + w} ${y + f} L${x + w} ${y + h} L${x} ${y + h} Z" class="caja-nota"/>` +
    `<path d="M${x + w - f} ${y} L${x + w - f} ${y + f} L${x + w} ${y + f}" class="linea"/>` +
    arr.map((s, i) => txt(x + 10, y + 18 + i * 14, s, { a: 'start', cls: o.cls || 'chico' })).join('');
}
function region(x, y, w, h, titulo) {
  const tw = titulo.length * 6.9 + 22;
  return rect(x, y, w, h, { rx: 14, cls: 'region' }) +
    `<path d="M${x} ${y + 26} L${x + tw} ${y + 26} L${x + tw + 10} ${y + 16} L${x + tw + 10} ${y}" class="linea"/>` +
    txt(x + 12, y + 18, titulo, { a: 'start', cls: 'negrita' });
}
function actor(x, y, nombre) {
  return `<circle cx="${x}" cy="${y}" r="8" class="caja"/>` +
    `<path d="M${x} ${y + 8} L${x} ${y + 30} M${x - 14} ${y + 16} L${x + 14} ${y + 16} M${x} ${y + 30} L${x - 11} ${y + 46} M${x} ${y + 30} L${x + 11} ${y + 46}" class="linea"/>` +
    (Array.isArray(nombre) ? nombre : [nombre]).map((s, i) => txt(x, y + 62 + i * 14, s, { cls: 'negrita' })).join('');
}
const casoUso = (x, y, l, rx = 98, ry = 21) =>
  `<ellipse cx="${x}" cy="${y}" rx="${rx}" ry="${ry}" class="caja"/>` + lineas(x, y, l);

// ---------- diagrama de secuencia ----------
function secuencia(cfg) {
  const { parts, pasos, ancho = 1000, colW, x0, titulo } = cfg;
  const cx = {};
  parts.forEach((p, i) => (cx[p.id] = x0 + i * colW));
  const out = [];
  let y = 118;

  function msg(s) {
    const x1 = cx[s.de], x2 = cx[s.a];
    const et = Array.isArray(s.t) ? s.t : [s.t];
    if (s.de === s.a) {
      out.push(ruta([[x1, y], [x1 + 34, y], [x1 + 34, y + 18], [x1 + 2, y + 18]], { fin: 'solida' }));
      et.forEach((l, i) => out.push(txt(x1 + 40, y + 6 + i * 13, l, { a: 'start', halo: true, cls: 'chico' })));
      y += 18 + 34 + (et.length - 1) * 8;
      return;
    }
    const extra = (et.length - 1) * 13;
    y += extra;
    const dir = x2 > x1 ? 1 : -1;
    out.push(ruta([[x1, y], [x2 - dir * 1, y]], { fin: s.r ? 'abierta' : 'solida', dash: !!s.r }));
    const mx = (x1 + x2) / 2;
    et.forEach((l, i) => out.push(txt(mx, y - 7 - (et.length - 1 - i) * 13, l, { halo: true, cls: 'chico' })));
    if (s.n) out.push(txt(Math.min(x1, x2) + 4, y + 13, s.n, { a: 'start', cls: 'mono' }));
    y += 34;
  }
  function marco(tipo, secciones, de, a, ext = 70) {
    const fx = cx[de] - 62, fw = Math.min(cx[a] + ext, ancho - 6) - fx;
    y += 2;
    const top = y;
    const tagW = tipo.length * 8 + 20;
    out.push(`<path d="M${fx} ${top + 20} L${fx + tagW - 8} ${top + 20} L${fx + tagW} ${top + 12} L${fx + tagW} ${top}" class="linea"/>`);
    out.push(txt(fx + 8, top + 15, tipo, { a: 'start', cls: 'negrita' }));
    secciones.forEach((sec, i) => {
      if (i === 0) {
        out.push(txt(fx + tagW + 8, top + 15, `[${sec.g}]`, { a: 'start', cls: 'guarda' }));
        y = top + 44;
      } else {
        y += 2;
        out.push(ruta([[fx, y], [fx + fw, y]], { fin: null, dash: true }));
        out.push(txt(fx + 8, y + 15, `[${sec.g}]`, { a: 'start', cls: 'guarda' }));
        y += 40;
      }
      run(sec.pasos);
      y -= 14;
    });
    y += 6;
    out.push(rect(fx, top, fw, y - top, { cls: 'marco' }));
    y += 26;
  }
  function run(pasos) {
    for (const s of pasos) {
      if (s.alt) marco('alt', s.alt, s.de, s.a, s.ext);
      else if (s.loop) marco('loop', [{ g: s.loop, pasos: s.pasos }], s.de, s.a, s.ext);
      else if (s.opt) marco('opt', [{ g: s.opt, pasos: s.pasos }], s.de, s.a, s.ext);
      else if (s.nota) {
        const nx = cx[s.de] - 50, nw = Math.min(cx[s.a] + 50, ancho - 6) - nx;
        const lns = Array.isArray(s.nota) ? s.nota : [s.nota];
        const h = 12 + lns.length * 14;
        out.push(nota(nx, y - 16, nw, h, lns));
        y += h + 14;
      } else msg(s);
    }
  }
  run(pasos);
  const fin = y;
  const cab = [];
  parts.forEach(p => {
    const x = cx[p.id];
    if (p.actor) {
      cab.push(actor(x, 18, p.nombre));
      cab.push(ruta([[x, 96], [x, fin]], { fin: null, cls: 'vida' }));
    } else {
      const w = Math.max(110, Math.min(colW - 10, p.nombre.length * 7 + 20));
      cab.push(rect(x - w / 2, 34, w, 36) + txt(x, 57, p.nombre, { cls: 'negrita' }));
      if (p.tipo) cab.push(txt(x, 28, p.tipo, { cls: 'mono' }));
      cab.push(ruta([[x, 70], [x, fin]], { fin: null, cls: 'vida' }));
    }
  });
  return svg(ancho, fin + 16, cab.join('') + out.join(''), titulo);
}

// ---------- página ----------
const CSS = `
:root{--tinta:#1f1f1d;--gris:#66655f;--linea:#cfcdc6;--papel:#ffffff;--fondo:#f3f2ee;--sombra:#e9e7e1}
*{box-sizing:border-box}
body{margin:0;background:var(--fondo);color:var(--tinta);font:15px/1.55 "Segoe UI",Helvetica,Arial,sans-serif}
.cab{border-bottom:1px solid var(--linea);background:var(--papel)}
.cab .in,main,footer{max-width:1120px;margin:0 auto;padding:0 16px}
.cab .in{padding-top:22px;padding-bottom:14px}
.ruta{font:12px/1.4 Consolas,"Courier New",monospace;color:var(--gris);margin:0 0 6px}
h1{font-size:26px;line-height:1.2;margin:0 0 6px;font-weight:600}
.cab p{margin:0;color:var(--gris);max-width:760px}
nav.modelos{display:flex;flex-wrap:wrap;gap:0;margin-top:16px;border:1px solid var(--tinta);width:max-content;max-width:100%}
nav.modelos a{padding:6px 12px;color:var(--tinta);text-decoration:none;font-size:13px;border-right:1px solid var(--tinta)}
nav.modelos a:last-child{border-right:0}
nav.modelos a[aria-current]{background:var(--tinta);color:var(--papel)}
nav.modelos a:hover:not([aria-current]){background:var(--sombra)}
main{padding-top:8px;padding-bottom:40px}
section{margin-top:30px}
h2{font-size:19px;margin:0 0 4px;font-weight:600}
h2 small{font-weight:400;color:var(--gris);font-size:13px;margin-left:6px;font-family:Consolas,monospace}
section>p{margin:0 0 12px;max-width:820px}
figure{margin:0;background:var(--papel);border:1px solid var(--linea);padding:14px;overflow-x:auto}
figcaption{font-size:13px;color:var(--gris);margin-top:10px;border-top:1px solid var(--linea);padding-top:8px}
svg{display:block;width:100%;height:auto}
.t{font-family:"Segoe UI",Helvetica,Arial,sans-serif;font-size:12px;fill:#1f1f1d}
.t.chico{font-size:11px}
.t.negrita{font-weight:600}
.t.mono{font-family:Consolas,"Courier New",monospace;font-size:10.5px;fill:#55544f}
.t.gris{fill:#66655f;font-size:11px}
.t.guarda{font-size:11px;font-style:italic}
.t.blanco{fill:#fff;font-size:10.5px;font-weight:700}
.t.etq{paint-order:stroke;stroke:#fff;stroke-width:4px;stroke-linejoin:round}
.caja{fill:#fff;stroke:#1f1f1d;stroke-width:1.3}
.caja-gris{fill:#ecebe6;stroke:#1f1f1d;stroke-width:1.3}
.caja-nota{fill:#fbfaf6;stroke:#1f1f1d;stroke-width:1}
.region{fill:none;stroke:#1f1f1d;stroke-width:1.3}
.marco{fill:none;stroke:#1f1f1d;stroke-width:1}
.carril{fill:none;stroke:#1f1f1d;stroke-width:1.3}
.relleno{fill:#1f1f1d;stroke:none}
.linea{fill:none;stroke:#1f1f1d;stroke-width:1.2}
.vida{fill:none;stroke:#8a8983;stroke-width:1;stroke-dasharray:4 4}
.punta-abierta{fill:none;stroke:#1f1f1d;stroke-width:1.4}
.punta-solida{fill:#1f1f1d;stroke:#1f1f1d;stroke-width:1}
.punta-hueca{fill:#fff;stroke:#1f1f1d;stroke-width:1.3}
table{border-collapse:collapse;width:100%;background:var(--papel);font-size:13.5px}
.tabla{overflow-x:auto;border:1px solid var(--linea)}
th,td{border-bottom:1px solid var(--linea);padding:7px 10px;text-align:left;vertical-align:top}
th{background:var(--sombra);font-weight:600}
td code,p code,li code{font:12.5px Consolas,monospace;background:var(--fondo);padding:0 3px}
.leyenda{display:flex;flex-wrap:wrap;gap:6px 22px;font-size:13px;color:var(--gris);margin:10px 0 0;padding:0;list-style:none}
footer{color:var(--gris);font-size:12.5px;padding-bottom:28px;border-top:1px solid var(--linea);padding-top:12px;margin-top:10px}
@media print{body{background:#fff}nav.modelos{display:none}figure{border:0;padding:0;page-break-inside:avoid}}
`;

const MODELOS = [
  ['modelo-presentacion.html', 'Presentación'],
  ['modelo-navegacion.html', 'Navegación'],
  ['modelo-comportamiento.html', 'Comportamiento'],
  ['modelo-interaccion.html', 'Interacción'],
];

function pagina({ archivo, titulo, sub, secciones }) {
  const nav = MODELOS.map(([f, n]) => `<a href="${f}"${f === archivo ? ' aria-current="page"' : ''}>Modelo de ${n.toLowerCase()}</a>`).join('');
  return `<!doctype html>
<html lang="es">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${esc(titulo)} · NutriVida</title>
<style>${CSS}</style>
</head>
<body>
<header class="cab"><div class="in">
<p class="ruta">sistema_nutricion / docs / diagramas / ${archivo}</p>
<h1>${esc(titulo)}</h1>
<p>${sub}</p>
<nav class="modelos" aria-label="Modelos">${nav}</nav>
</div></header>
<main>
${secciones.join('\n')}
</main>
<footer>Sistema de Nutrición NutriVida (consultorio OSMO) · Java EE 8 · JSF 2.3 + PrimeFaces 5.0 · Payara 5. Diagramas derivados de la especificación funcional del <code>README.md</code>.</footer>
</body>
</html>
`;
}
function seccion(id, titulo, etiqueta, texto, figura, pie, extra = '') {
  return `<section id="${id}">
<h2>${esc(titulo)}${etiqueta ? ` <small>${esc(etiqueta)}</small>` : ''}</h2>
${texto ? `<p>${texto}</p>` : ''}
${figura ? `<figure>${figura}${pie ? `<figcaption>${pie}</figcaption>` : ''}</figure>` : ''}
${extra}
</section>`;
}
function tabla(cab, filas) {
  return `<div class="tabla"><table><thead><tr>${cab.map(c => `<th>${c}</th>`).join('')}</tr></thead><tbody>${filas
    .map(f => `<tr>${f.map(c => `<td>${c}</td>`).join('')}</tr>`).join('')}</tbody></table></div>`;
}

module.exports = { esc, txt, lineas, rect, ruta, svg, estado, accion, inicial, final, finalFlujo, rombo, barra, rastrillo, nota, region, actor, casoUso, secuencia, pagina, seccion, tabla };
