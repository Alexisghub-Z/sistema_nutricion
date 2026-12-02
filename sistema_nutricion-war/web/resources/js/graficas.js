/* Estilo común de las gráficas de evolución (jqPlot de PrimeFaces 5).
   Se aplica con LineChartModel.setExtender("graficaNutriVida"). */
function graficaNutriVida() {
    // this es el widget de la gráfica; cfg es la configuración de jqPlot que se ajusta antes de dibujar.
    var cfg = this.cfg;
    // Fondo blanco, líneas de rejilla suaves y sin borde ni sombra.
    cfg.grid = {
        background: '#ffffff', borderWidth: 0, shadow: false,
        gridLineColor: '#e4e7eb', drawBorder: false
    };
    // Líneas más gruesas y puntos sin sombra para todas las series.
    cfg.seriesDefaults = cfg.seriesDefaults || {};
    cfg.seriesDefaults.shadow = false;
    cfg.seriesDefaults.lineWidth = 2.5;
    cfg.seriesDefaults.markerOptions = { shadow: false, size: 8 };
    // Se oculta la leyenda porque cada gráfica muestra un solo indicador.
    if (cfg.legend) {
        cfg.legend.show = false;
    }
}
