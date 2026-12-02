package com.nutricion.entidades;

/**
 * Objetivo del tratamiento nutricional. Cada objetivo propone valores iniciales que el nutriólogo
 * puede ajustar: kcal a sumar o restar al gasto total (ajusteSugerido) y reparto de energía en
 * porcentajes de proteínas, lípidos y carbohidratos (cada fila suma 100).
 */
public enum ObjetivoTratamiento {
    // Pérdida: déficit de 500 kcal; mantenimiento: sin ajuste; ganancia: superávit de 300 kcal.
    PERDIDA("Pérdida de peso", -500, 25, 25, 50),
    MANTENIMIENTO("Mantenimiento", 0, 20, 30, 50),
    GANANCIA("Ganancia muscular", 300, 25, 25, 50);

    // Etiqueta, ajuste calórico sugerido y porcentajes sugeridos de cada macronutriente.
    private final String etiqueta;
    private final int ajusteSugerido;
    private final int pctProteinasSugerido;
    private final int pctLipidosSugerido;
    private final int pctCarbohidratosSugerido;

    ObjetivoTratamiento(String etiqueta, int ajusteSugerido, int pctProt, int pctLip, int pctHc) {
        this.etiqueta = etiqueta;
        this.ajusteSugerido = ajusteSugerido;
        this.pctProteinasSugerido = pctProt;
        this.pctLipidosSugerido = pctLip;
        this.pctCarbohidratosSugerido = pctHc;
    }

    public String getEtiqueta() { return etiqueta; }
    public int getAjusteSugerido() { return ajusteSugerido; }
    public int getPctProteinasSugerido() { return pctProteinasSugerido; }
    public int getPctLipidosSugerido() { return pctLipidosSugerido; }
    public int getPctCarbohidratosSugerido() { return pctCarbohidratosSugerido; }
}
