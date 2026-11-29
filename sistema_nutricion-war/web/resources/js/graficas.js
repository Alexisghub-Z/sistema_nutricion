/* Estilo común de las gráficas de evolución (jqPlot de PrimeFaces 5).
   Se aplica con LineChartModel.setExtender("graficaNutriVida"). */
function graficaNutriVida() {
    var cfg = this.cfg;
    cfg.grid = {
        background: '#ffffff', borderWidth: 0, shadow: false,
        gridLineColor: '#e4e7eb', drawBorder: false
    };
    cfg.seriesDefaults = cfg.seriesDefaults || {};
    cfg.seriesDefaults.shadow = false;
    cfg.seriesDefaults.lineWidth = 2.5;
    cfg.seriesDefaults.markerOptions = { shadow: false, size: 8 };
    if (cfg.legend) {
        cfg.legend.show = false;
    }
}
