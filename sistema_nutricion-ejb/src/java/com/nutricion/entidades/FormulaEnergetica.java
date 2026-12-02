package com.nutricion.entidades;

/**
 * Fórmulas disponibles para calcular el gasto energético basal (HU-22). Las que marcan requiereGrasa
 * (Katch-McArdle y Cunningham) usan la masa libre de grasa, así que necesitan el porcentaje de grasa
 * corporal del paciente.
 */
public enum FormulaEnergetica {
    MIFFLIN_ST_JEOR("Mifflin-St Jeor", false),
    HARRIS_BENEDICT("Harris-Benedict", false),
    KATCH_MCARDLE("Katch-McArdle", true),
    CUNNINGHAM("Cunningham", true),
    FAO_OMS("FAO/OMS", false);

    // Nombre de la fórmula y si exige el porcentaje de grasa corporal.
    private final String etiqueta;
    private final boolean requiereGrasa;

    FormulaEnergetica(String etiqueta, boolean requiereGrasa) {
        this.etiqueta = etiqueta;
        this.requiereGrasa = requiereGrasa;
    }

    public String getEtiqueta() { return etiqueta; }
    public boolean isRequiereGrasa() { return requiereGrasa; }
}
