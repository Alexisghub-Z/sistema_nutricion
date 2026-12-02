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
