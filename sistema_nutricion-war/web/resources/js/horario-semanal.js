/*
 * Cuadrícula semanal de horarios laborales (HU-15); la única forma de editar los bloques.
 * - Arrastrar sobre un día crea un bloque; un toque o clic crea un bloque de la duración de consulta.
 * - Arrastrar un bloque lo mueve; arrastrar sus bordes cambia su inicio o su fin.
 * - En pantallas táctiles se mantiene presionado un momento para empezar a arrastrar,
 *   así el desplazamiento normal de la página sigue funcionando.
 * - Con teclado: flechas mueven el bloque, Mayúsculas + flechas cambian su fin, Supr lo quita.
 * El estado se guarda en un campo oculto con el formato 1=09:00-11:00,13:00-14:00;2=;...;7=
 */
(function (global) {
    'use strict';

    var DIAS = ['Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado', 'Domingo'];
    var CORTOS = ['Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb', 'Dom'];
    var PASO = 30;            // minutos por fila de la cuadrícula
    var ALTO_PASO = 22;       // píxeles por fila
    var ESPERA_TACTIL = 320;  // ms para activar el arrastre con el dedo
    var TOLERANCIA = 8;       // px de movimiento que todavía se considera toque
    // Icono X que se dibuja en el botón para quitar un bloque.
    var SVG_X = '<svg viewBox="0 0 16 16" width="12" height="12" aria-hidden="true" focusable="false">' +
        '<path d="M4 4l8 8M12 4l-8 8" stroke="currentColor" stroke-width="2" stroke-linecap="round"/></svg>';
    // Estado compartido por la página: si hay cambios sin guardar y si el usuario ya pulsó Guardar
    // (lo usa el aviso beforeunload del final).
    var hayCambiosGlobal = false;
    var guardando = false;

    // Convierte "HH:mm" a minutos desde medianoche; devuelve -1 si el texto no es una hora válida (permite 24:00).
    function aMin(t) {
        var m = /^(\d{1,2}):(\d{2})$/.exec((t || '').trim());
        if (!m) { return -1; }
        var h = +m[1], mi = +m[2];
        return h > 24 || mi > 59 || (h === 24 && mi > 0) ? -1 : h * 60 + mi;
    }
    // Convierte minutos a "HH:mm" con ceros a la izquierda.
    function aTexto(min) {
        var h = Math.floor(min / 60), m = min % 60;
        return (h < 10 ? '0' : '') + h + ':' + (m < 10 ? '0' : '') + m;
    }
    // Redondea al múltiplo de PASO más cercano para que los bloques encajen en las filas de 30 min.
    function ajustar(min) { return Math.round(min / PASO) * PASO; }
    function limitar(v, a, b) { return Math.max(a, Math.min(b, v)); }

    // Lee el texto del campo oculto (1=09:00-11:00,13:00-14:00;2=;...) y devuelve un objeto
    // {1: [{ini, fin}], ..., 7: [...]}. Ignora días o bloques mal formados.
    function leer(texto) {
        var dias = {};
        for (var d = 1; d <= 7; d++) { dias[d] = []; }
        (texto || '').split(';').forEach(function (parte) {
            var kv = parte.split('=');
            var d = parseInt(kv[0], 10);
            if (!(d >= 1 && d <= 7) || kv.length !== 2) { return; }
            kv[1].split(',').forEach(function (b) {
                var lim = b.split('-');
                var ini = aMin(lim[0]), fin = aMin(lim[1]);
                if (lim.length === 2 && ini >= 0 && fin > ini) { dias[d].push({ ini: ini, fin: fin }); }
            });
        });
        return dias;
    }
    // Operación inversa de leer: serializa los bloques al formato que entiende configAgendaBean.
    function escribir(dias) {
        var partes = [];
        for (var d = 1; d <= 7; d++) {
            partes.push(d + '=' + dias[d].map(function (b) { return aTexto(b.ini) + '-' + aTexto(b.fin); }).join(','));
        }
        return partes.join(';');
    }
    /** Ordena y une bloques encimados o contiguos. */
    function normalizar(lista) {
        var ord = lista.filter(function (b) { return b.fin > b.ini; })
            .sort(function (a, b) { return a.ini - b.ini; });
        var res = [];
        ord.forEach(function (b) {
            var ult = res[res.length - 1];
            if (ult && b.ini <= ult.fin) { ult.fin = Math.max(ult.fin, b.fin); }
            else { res.push({ ini: b.ini, fin: b.fin }); }
        });
        return res;
    }
    // Texto legible para el total de horas de un día, por ejemplo "3 h 30 min".
    function duracionTexto(min) {
        var h = Math.floor(min / 60), m = min % 60;
        return (h ? h + ' h' : '') + (h && m ? ' ' : '') + (m ? m + ' min' : '') || '0 min';
    }

    // Constructor del editor. raiz es el div.horario-semanal; de sus atributos data-* obtiene el id del campo oculto,
    // el id del select de duración, la duración por defecto y lo que ya está guardado en el servidor.
    function Horario(raiz) {
        this.raiz = raiz;
        this.campo = document.getElementById(raiz.getAttribute('data-campo'));
        this.selectDuracion = document.getElementById(raiz.getAttribute('data-duracion-select'));
        this.duracionBase = parseInt(raiz.getAttribute('data-duracion'), 10) || 60;
        this.dias = leer(this.campo ? this.campo.value : '');
        // Lo guardado en el servidor; si el guardado falla, los cambios siguen marcados como pendientes.
        this.textoInicial = escribir(leer(raiz.getAttribute('data-guardado') || (this.campo ? this.campo.value : '')));
        this.arrastre = null;
        this.foco = null;
        this.construir();
        this.dibujar();
    }

    // Duración de consulta vigente: la del select de la página (si cambió sin guardar) o la guardada.
    Horario.prototype.duracion = function () {
        var v = this.selectDuracion ? parseInt(this.selectDuracion.value, 10) : NaN;
        return v > 0 ? v : this.duracionBase;
    };

    // Rango de horas visible: de 7:00 a 21:00 como mínimo, ampliado si algún bloque se sale de ese horario.
    Horario.prototype.rango = function () {
        var desde = 7 * 60, hasta = 21 * 60;
        for (var d = 1; d <= 7; d++) {
            this.dias[d].forEach(function (b) {
                desde = Math.min(desde, Math.floor(b.ini / 60) * 60);
                hasta = Math.max(hasta, Math.ceil(b.fin / 60) * 60);
            });
        }
        return { desde: Math.max(0, desde), hasta: Math.min(24 * 60, hasta) };
    };

    // Crea una sola vez la ayuda, la zona de estado (aria-live) y el contenedor de la rejilla, y registra
    // los eventos por delegación en la rejilla, para que sigan funcionando cuando dibujar() reemplaza su HTML.
    Horario.prototype.construir = function () {
        var self = this;
        this.raiz.innerHTML =
            '<div class="hs-ayuda">' +
            '<p><strong>Arrastra</strong> sobre un día para marcar un bloque de atención; un clic crea un bloque de una consulta. ' +
            'Arrastra un bloque para moverlo o sus bordes para ajustarlo, y usa <span class="hs-x-ejemplo">' + SVG_X + '</span> para quitarlo. ' +
            '<span class="hs-solo-tactil">En el celular, mantén presionado un momento antes de arrastrar.</span></p>' +
            '<span class="hs-estado" role="status" aria-live="polite"></span></div>' +
            '<div class="hs-desplazable"><div class="hs-rejilla"></div></div>';
        this.rejilla = this.raiz.querySelector('.hs-rejilla');
        this.estado = this.raiz.querySelector('.hs-estado');

        this.rejilla.addEventListener('pointerdown', function (e) { self.alPresionar(e); });
        this.rejilla.addEventListener('pointermove', function (e) { self.alMover(e); });
        this.rejilla.addEventListener('pointerup', function (e) { self.alSoltar(e); });
        this.rejilla.addEventListener('pointercancel', function () { self.cancelar(); });
        // Mientras se arrastra con el dedo, la página no se desplaza.
        this.rejilla.addEventListener('touchmove', function (e) {
            if (self.arrastre && self.arrastre.activo) { e.preventDefault(); }
        }, { passive: false });
        this.rejilla.addEventListener('keydown', function (e) { self.alTeclear(e); });
        // Mantener presionado no abre el menú contextual del navegador.
        this.rejilla.addEventListener('contextmenu', function (e) { e.preventDefault(); });
        // La × solo actúa si la presión empezó sobre ella: tras un toque que crea un bloque,
        // el clic sintético del navegador puede caer sobre la × del bloque recién dibujado.
        this.rejilla.addEventListener('click', function (e) {
            var boton = e.target.closest('.hs-quitar');
            if (boton && boton === self.presionEnQuitar) {
                self.quitar(+boton.getAttribute('data-dia'), +boton.getAttribute('data-i'));
            }
            self.presionEnQuitar = null;
        });
        if (this.selectDuracion) {
            $(this.selectDuracion).on('change.horario', function () { self.dibujar(); });
        }
    };

    // Vuelve a generar todo el HTML de la rejilla: esquina, encabezados de día con el total de horas,
    // columna de horas y una columna por día con sus bloques posicionados en píxeles.
    // Cada bloque muestra cuántos turnos de consulta caben y tiene asas para cambiar inicio y fin.
    Horario.prototype.dibujar = function () {
        var r = this.rango(), filas = (r.hasta - r.desde) / PASO, dur = this.duracion();
        this.desde = r.desde;
        this.hasta = r.hasta;
        var html = '<div class="hs-esquina"></div>';
        for (var d = 1; d <= 7; d++) {
            var total = this.dias[d].reduce(function (s, b) { return s + b.fin - b.ini; }, 0);
            html += '<div class="hs-encabezado"><span class="hs-dia-largo">' + DIAS[d - 1] + '</span>' +
                '<span class="hs-dia-corto" aria-hidden="true">' + CORTOS[d - 1] + '</span>' +
                '<small>' + (total ? duracionTexto(total) : 'No laboral') + '</small></div>';
        }
        html += '<div class="hs-horas" style="height:' + filas * ALTO_PASO + 'px">';
        for (var m = r.desde; m < r.hasta; m += 60) {
            html += '<span style="top:' + (m - r.desde) / PASO * ALTO_PASO + 'px">' + aTexto(m) + '</span>';
        }
        html += '</div>';
        for (d = 1; d <= 7; d++) {
            html += '<div class="hs-columna" data-dia="' + d + '" aria-label="' + DIAS[d - 1] + '" style="height:' +
                filas * ALTO_PASO + 'px; background-size: 100% ' + ALTO_PASO * 2 + 'px">';
            this.dias[d].forEach(function (b, i) {
                var turnos = Math.floor((b.fin - b.ini) / dur);
                var corto = turnos === 0;
                html += '<div class="hs-bloque' + (corto ? ' hs-corto' : '') + '" tabindex="0" role="button" data-dia="' + d +
                    '" data-i="' + i + '" style="top:' + (b.ini - r.desde) / PASO * ALTO_PASO + 'px;height:' +
                    (b.fin - b.ini) / PASO * ALTO_PASO + 'px" aria-label="' + DIAS[d - 1] + ' de ' + aTexto(b.ini) +
                    ' a ' + aTexto(b.fin) + '. Flechas para mover, Mayúsculas y flechas para cambiar la hora de fin, Suprimir para quitar.">' +
                    '<span class="hs-asa hs-asa-arriba" data-modo="arriba" aria-hidden="true"></span>' +
                    '<span class="hs-horario">' + aTexto(b.ini) + '–' + aTexto(b.fin) + '</span>' +
                    '<span class="hs-turnos">' + (corto ? 'Menor que una consulta' : turnos + (turnos === 1 ? ' turno' : ' turnos')) + '</span>' +
                    '<button type="button" class="hs-quitar" data-dia="' + d + '" data-i="' + i + '" aria-label="Quitar bloque de ' +
                    DIAS[d - 1] + ' ' + aTexto(b.ini) + '–' + aTexto(b.fin) + '" tabindex="-1">' + SVG_X + '</button>' +
                    '<span class="hs-asa hs-asa-abajo" data-modo="abajo" aria-hidden="true"></span></div>';
            });
            html += '</div>';
        }
        this.rejilla.innerHTML = html;
        this.sincronizar();
        if (this.foco) {
            var el = this.rejilla.querySelector('.hs-bloque[data-dia="' + this.foco.dia + '"][data-i="' + this.foco.i + '"]');
            if (el) { el.focus(); }
            this.foco = null;
        }
    };

    // Copia el estado al campo oculto que viaja al servidor y marca si hay cambios respecto a lo guardado.
    Horario.prototype.sincronizar = function () {
        var texto = escribir(this.dias);
        if (this.campo) { this.campo.value = texto; }
        var cambios = texto !== this.textoInicial;
        hayCambiosGlobal = cambios;
        this.raiz.classList.toggle('hs-con-cambios', cambios);
        this.estado.textContent = cambios ? 'Cambios sin guardar' : '';
    };

    // Sustituye los bloques de un día (normalizados) y redibuja; foco indica qué bloque debe quedar enfocado.
    Horario.prototype.aplicar = function (dia, lista, foco) {
        this.dias[dia] = normalizar(lista);
        if (foco) {
            var idx = -1;
            this.dias[dia].forEach(function (b, i) { if (b.ini <= foco.ini && b.fin >= foco.fin) { idx = i; } });
            this.foco = idx >= 0 ? { dia: dia, i: idx } : null;
        }
        this.dibujar();
    };

    Horario.prototype.quitar = function (dia, i) {
        var lista = this.dias[dia].slice();
        lista.splice(i, 1);
        this.aplicar(dia, lista);
        this.anunciar('Bloque quitado del ' + DIAS[dia - 1].toLowerCase() + '.');
    };

    // Mensaje temporal para lectores de pantalla; a los 2.2 s vuelve a mostrar el estado de cambios.
    Horario.prototype.anunciar = function (texto) {
        var self = this;
        this.estado.textContent = texto;
        clearTimeout(this.tAnuncio);
        this.tAnuncio = setTimeout(function () { self.sincronizar(); }, 2200);
    };

    /* ---------- Arrastre con puntero ---------- */
    // Convierte la coordenada vertical del puntero en minutos del día dentro de la columna.
    Horario.prototype.minutoEn = function (columna, clientY) {
        var rect = columna.getBoundingClientRect();
        return this.desde + (clientY - rect.top) / ALTO_PASO * PASO;
    };

    // Inicio de un arrastre. Decide el modo: crear (sobre espacio vacío), mover (sobre un bloque)
    // o arriba/abajo (sobre un asa). Con ratón se activa al instante; con el dedo, tras ESPERA_TACTIL.
    Horario.prototype.alPresionar = function (e) {
        this.presionEnQuitar = e.target.closest('.hs-quitar');
        if (e.button > 0 || this.presionEnQuitar) { return; }
        var columna = e.target.closest('.hs-columna');
        if (!columna) { return; }
        var dia = +columna.getAttribute('data-dia');
        var bloqueEl = e.target.closest('.hs-bloque');
        var minuto = this.minutoEn(columna, e.clientY);
        var a = { dia: dia, columna: columna, x: e.clientX, y: e.clientY, id: e.pointerId, activo: false, movido: false };
        if (bloqueEl) {
            var i = +bloqueEl.getAttribute('data-i');
            var b = this.dias[dia][i];
            a.modo = e.target.getAttribute('data-modo') || 'mover';
            a.i = i;
            a.original = { ini: b.ini, fin: b.fin };
            a.desfase = minuto - b.ini;
        } else {
            a.modo = 'crear';
            a.ancla = limitar(Math.floor(minuto / PASO) * PASO, this.desde, this.hasta - PASO);
        }
        this.arrastre = a;
        var self = this;
        if (e.pointerType === 'touch') {
            a.espera = setTimeout(function () { self.activar(e.pointerId); }, ESPERA_TACTIL);
        } else {
            e.preventDefault();
            this.activar(e.pointerId);
        }
    };

    // Activa el arrastre: captura el puntero y crea la vista previa (o resalta el bloque que se mueve).
    Horario.prototype.activar = function (pointerId) {
        var a = this.arrastre;
        if (!a) { return; }
        a.activo = true;
        try { a.columna.setPointerCapture(pointerId); } catch (err) { /* el puntero ya se soltó */ }
        this.raiz.classList.add('hs-arrastrando');
        if (a.modo === 'crear') {
            a.vista = document.createElement('div');
            a.vista.className = 'hs-bloque hs-vista';
            a.columna.appendChild(a.vista);
            this.vistaPrevia(a.ancla, a.ancla + PASO);
        } else {
            var el = a.columna.querySelector('.hs-bloque[data-i="' + a.i + '"]');
            if (el) { el.classList.add('hs-activo'); a.el = el; }
        }
        if (navigator.vibrate && a.espera !== undefined) { navigator.vibrate(12); }
    };

    // Coloca la vista previa en ini-fin y actualiza su etiqueta de horario mientras se arrastra.
    Horario.prototype.vistaPrevia = function (ini, fin) {
        var a = this.arrastre, el = a.vista || a.el;
        a.ini = ini;
        a.fin = fin;
        el.style.top = (ini - this.desde) / PASO * ALTO_PASO + 'px';
        el.style.height = (fin - ini) / PASO * ALTO_PASO + 'px';
        var etiqueta = el.querySelector('.hs-horario');
        if (!etiqueta) {
            etiqueta = document.createElement('span');
            etiqueta.className = 'hs-horario';
            el.appendChild(etiqueta);
        }
        etiqueta.textContent = aTexto(ini) + '–' + aTexto(fin);
    };

    // Durante el arrastre recalcula la vista previa según el modo. Si el dedo se mueve antes de activarse,
    // se interpreta como desplazamiento de la página y se cancela.
    Horario.prototype.alMover = function (e) {
        var a = this.arrastre;
        if (!a || e.pointerId !== a.id) { return; }
        if (!a.activo) {
            if (Math.abs(e.clientX - a.x) > TOLERANCIA || Math.abs(e.clientY - a.y) > TOLERANCIA) {
                clearTimeout(a.espera); // el dedo está desplazando la página
                this.arrastre = null;
            }
            return;
        }
        a.movido = a.movido || Math.abs(e.clientY - a.y) > 3;
        var m = this.minutoEn(a.columna, e.clientY), d = this.desde, h = this.hasta;
        if (a.modo === 'crear') {
            var p = limitar(ajustar(m), d, h);
            var ini = Math.min(a.ancla, p), fin = Math.max(a.ancla + PASO, p);
            if (p <= a.ancla) { ini = p; fin = a.ancla + PASO; }
            this.vistaPrevia(limitar(ini, d, h - PASO), limitar(fin, d + PASO, h));
        } else if (a.modo === 'mover') {
            var largo = a.original.fin - a.original.ini;
            var nuevoIni = limitar(ajustar(m - a.desfase), d, h - largo);
            this.vistaPrevia(nuevoIni, nuevoIni + largo);
        } else if (a.modo === 'arriba') {
            this.vistaPrevia(limitar(ajustar(m), d, a.original.fin - PASO), a.original.fin);
        } else {
            this.vistaPrevia(a.original.ini, limitar(ajustar(m), a.original.ini + PASO, h));
        }
    };

    // Fin del arrastre: confirma el bloque creado, movido o redimensionado. Un clic sin arrastrar crea un bloque
    // del tamaño de una consulta.
    Horario.prototype.alSoltar = function (e) {
        var a = this.arrastre;
        if (!a || e.pointerId !== a.id) { return; }
        clearTimeout(a.espera);
        this.arrastre = null;
        this.raiz.classList.remove('hs-arrastrando');
        var lista = this.dias[a.dia].slice();
        if (!a.activo) {
            // Toque breve: crea un bloque de una consulta o enfoca el bloque tocado.
            if (a.modo === 'crear') {
                var dur = Math.max(PASO, Math.ceil(this.duracion() / PASO) * PASO);
                var fin = Math.min(a.ancla + dur, 24 * 60);
                lista.push({ ini: a.ancla, fin: fin });
                this.aplicar(a.dia, lista, { ini: a.ancla, fin: fin });
            } else {
                var el = a.columna.querySelector('.hs-bloque[data-i="' + a.i + '"]');
                if (el) { el.focus(); }
            }
            return;
        }
        if (a.modo === 'crear') {
            if (!a.movido) {
                var durC = Math.max(PASO, Math.ceil(this.duracion() / PASO) * PASO);
                a.fin = Math.min(a.ancla + durC, 24 * 60);
                a.ini = a.ancla;
            }
            lista.push({ ini: a.ini, fin: a.fin });
        } else if (a.movido) {
            lista[a.i] = { ini: a.ini, fin: a.fin };
        } else {
            this.dibujar();
            this.foco = null;
            var bl = this.rejilla.querySelector('.hs-bloque[data-dia="' + a.dia + '"][data-i="' + a.i + '"]');
            if (bl) { bl.focus(); }
            return;
        }
        this.aplicar(a.dia, lista, { ini: a.ini, fin: a.fin });
    };

    // El navegador canceló el puntero (por ejemplo, por un gesto del sistema): se descarta la vista previa.
    Horario.prototype.cancelar = function () {
        var a = this.arrastre;
        if (!a) { return; }
        clearTimeout(a.espera);
        this.arrastre = null;
        this.raiz.classList.remove('hs-arrastrando');
        if (a.activo) { this.dibujar(); }
    };

    /* ---------- Teclado ---------- */
    // Accesibilidad con teclado sobre un bloque enfocado: flechas mueven, Mayúsculas + flechas cambian el fin,
    // Supr o Retroceso quitan el bloque.
    Horario.prototype.alTeclear = function (e) {
        var el = e.target.closest('.hs-bloque');
        if (!el || el.classList.contains('hs-vista')) { return; }
        var dia = +el.getAttribute('data-dia'), i = +el.getAttribute('data-i');
        var b = this.dias[dia][i], lista = this.dias[dia].slice(), nuevo = null;
        if (e.key === 'Delete' || e.key === 'Backspace') {
            e.preventDefault();
            this.quitar(dia, i);
            return;
        }
        if (e.key !== 'ArrowUp' && e.key !== 'ArrowDown') { return; }
        e.preventDefault();
        var delta = e.key === 'ArrowUp' ? -PASO : PASO;
        if (e.shiftKey) {
            nuevo = { ini: b.ini, fin: limitar(b.fin + delta, b.ini + PASO, 24 * 60) };
        } else {
            var largo = b.fin - b.ini;
            var ini = limitar(b.ini + delta, 0, 24 * 60 - largo);
            nuevo = { ini: ini, fin: ini + largo };
        }
        lista[i] = nuevo;
        this.aplicar(dia, lista, nuevo);
    };

    // API pública que usa configuracion.xhtml: iniciarTodos() crea un editor por cada div.horario-semanal
    // (se vuelve a llamar cuando el ajax redibuja el formulario) y marcarGuardado() evita el aviso al enviar.
    global.HorarioSemanal = {
        iniciarTodos: function () {
            var raices = document.querySelectorAll('.horario-semanal[data-campo]');
            for (var i = 0; i < raices.length; i++) { new Horario(raices[i]); }
            hayCambiosGlobal = false;
            guardando = false;
        },
        marcarGuardado: function () { guardando = true; }
    };

    // Si hay cambios sin guardar y no se está guardando, el navegador pide confirmación antes de salir.
    window.addEventListener('beforeunload', function (e) {
        if (hayCambiosGlobal && !guardando) {
            e.preventDefault();
            e.returnValue = '';
        }
    });
})(window);
