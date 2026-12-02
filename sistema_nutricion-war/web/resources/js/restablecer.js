// Prepara el formulario de restablecer contraseña.
// El enlace del correo trae el código en el fragmento (#codigo=...), que el navegador no envía al servidor
// ni guarda en registros. Este script lo copia al campo oculto frmRestablecer:codigo y luego lo quita
// de la barra de direcciones con replaceState.
(function () {
    var codigo = document.getElementById('frmRestablecer:codigo');
    var token = new URLSearchParams(window.location.hash.slice(1)).get('codigo');
    // Solo acepta un código con el formato esperado: 43 caracteres de base64 para URL.
    if (codigo && token && /^[A-Za-z0-9_-]{43}$/.test(token)) {
        codigo.value = token;
        window.history.replaceState(null, '', window.location.pathname);
    }
}());
