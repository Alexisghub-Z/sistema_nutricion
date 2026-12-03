/* Utilidades de interfaz compartidas por las vistas del panel. */
// Espacio de nombres global NutriVida para no contaminar window con funciones sueltas.
var NutriVida = window.NutriVida || {};

/**
 * Copia el texto de data-texto del botón y confirma en el propio botón.
 * Usa el portapapeles moderno y, en conexiones HTTP sin contexto seguro, una selección temporal.
 */
NutriVida.copiar = function (boton) {
    var texto = boton.getAttribute('data-texto') || '';
    var original = boton.getAttribute('data-original') || boton.textContent;
    boton.setAttribute('data-original', original);

    // Cambia el texto del botón a Copiado o al error y lo restaura después de 1.8 s.
    function confirmar(exito) {
        boton.textContent = exito ? 'Copiado' : 'No se pudo copiar';
        boton.classList.toggle('copiado', exito);
        clearTimeout(boton._tCopia);
        boton._tCopia = setTimeout(function () {
            boton.textContent = original;
            boton.classList.remove('copiado');
        }, 1800);
    }

    // Plan B para navegadores sin API de portapapeles: selecciona un textarea invisible y usa execCommand('copy').
    function alternativa() {
        var area = document.createElement('textarea');
        area.value = texto;
        area.setAttribute('readonly', '');
        area.style.position = 'fixed';
        area.style.opacity = '0';
        document.body.appendChild(area);
        area.select();
        var exito = false;
        try { exito = document.execCommand('copy'); } catch (e) { exito = false; }
        document.body.removeChild(area);
        boton.focus();
        confirmar(exito);
    }

    // La API moderna solo funciona en contexto seguro (HTTPS o localhost); si falla, se usa la alternativa.
    if (navigator.clipboard && window.isSecureContext) {
        navigator.clipboard.writeText(texto).then(function () { confirmar(true); }, alternativa);
    } else {
        alternativa();
    }
};

// HU-36: aviso en el navegador cuando llegan conversaciones de WhatsApp sin atender. Es una notificación del navegador
// mientras el panel está abierto (no es Web Push con la pestaña cerrada). El sondeo de recordatorios llama a revisar().
NutriVida.avisosWhatsapp = {
    // Número de conversaciones pendientes en la revisión anterior (null hasta la primera revisión).
    ultimo: null,

    // Compara el número de conversaciones pendientes con el de la revisión anterior y avisa solo si aumentó.
    revisar: function () {
        var marca = document.getElementById('conteoWhatsapp');
        if (!marca) { return; }
        var actual = parseInt(marca.getAttribute('data-conteo'), 10) || 0;
        var previo = this.ultimo;
        this.ultimo = actual;
        if (previo !== null && actual > previo && this.permitido()) {
            var texto = actual === 1 ? 'Una conversación de WhatsApp espera a una persona.'
                                     : actual + ' conversaciones de WhatsApp esperan a una persona.';
            try { new Notification('NutriVida', { body: texto, tag: 'whatsapp-por-atender' }); } catch (e) { /* sin soporte */ }
        }
    },

    // true si el navegador soporta notificaciones y el usuario ya las permitió.
    permitido: function () {
        return 'Notification' in window && Notification.permission === 'granted';
    },

    // Pide permiso al usuario; debe llamarse desde un clic para que el navegador lo acepte.
    activar: function (boton) {
        if (!('Notification' in window)) { return; }
        Notification.requestPermission().then(function (estado) {
            if (boton) { boton.style.display = estado === 'granted' ? 'none' : ''; }
        });
    },

    // Muestra el botón solo si el navegador lo soporta y todavía no se decidió el permiso.
    mostrarBoton: function (boton) {
        if (boton && 'Notification' in window && Notification.permission === 'default') { boton.style.display = ''; }
    }
};
