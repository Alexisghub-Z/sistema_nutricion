// Actualización automática al volver a la pestaña.
// Busca en la página un botón con la clase js-actualizar-al-volver (dashboard, agenda, portal) y lo pulsa
// cuando la pestaña vuelve a ser visible, recupera el foco o se restaura desde la caché del navegador.
// Así los datos no se quedan desactualizados si el usuario dejó la página abierta.
(function () {
    // Marca de tiempo de la última actualización; evita disparar dos veces seguidas (focus y visibilitychange llegan juntos).
    var ultimaSolicitud = 0;

    // Pulsa el botón solo si existe, la pestaña está visible y pasaron más de 500 ms desde la última vez.
    function actualizar() {
        var boton = document.querySelector('.js-actualizar-al-volver');
        if (boton && !document.hidden && Date.now() - ultimaSolicitud > 500) {
            ultimaSolicitud = Date.now();
            boton.click();
        }
    }

    // Eventos que disparan la actualización. pageshow con persisted indica que la página vino de la caché (botón Atrás).
    document.addEventListener('visibilitychange', actualizar);
    window.addEventListener('focus', actualizar);
    window.addEventListener('pageshow', function (event) {
        if (event.persisted) {
            actualizar();
        }
    });
}());
