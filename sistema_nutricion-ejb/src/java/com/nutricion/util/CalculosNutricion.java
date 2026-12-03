package com.nutricion.util;

import com.nutricion.entidades.FormulaEnergetica;

/**
 * Cálculos antropométricos y dietéticos usados en las consultas (HU-08, HU-22, HU-23, HU-24).
 */
public final class CalculosNutricion {

    // Clase de utilidad con métodos estáticos: no se instancia.
    private CalculosNutricion() {
    }

    /** IMC = peso (kg) / talla (m)². Devuelve null si falta algún dato. */
    public static Double imc(Double pesoKg, Double tallaM) {
        if (pesoKg == null || tallaM == null || pesoKg <= 0 || tallaM <= 0) {
            return null;
        }
        // Si capturaron la talla en centímetros (ej. 165) la convertimos a metros.
        double t = tallaM > 3 ? tallaM / 100.0 : tallaM;
        // Se redondea a 2 decimales.
        return redondear(pesoKg / (t * t), 2);
    }

    /** Clasificación de la OMS para adultos. */
    public static String clasificarImc(Double imc) {
        if (imc == null) {
            return "—";
        }
        // Rangos de la OMS: menos de 18.5 bajo peso, 18.5 a 24.9 normal, 25 a 29.9 sobrepeso, y obesidad I, II
        // y III a partir de 30, 35 y 40.
        if (imc < 18.5) {
            return "Bajo peso";
        }
        if (imc < 25) {
            return "Normal";
        }
        if (imc < 30) {
            return "Sobrepeso";
        }
        if (imc < 35) {
            return "Obesidad I";
        }
        if (imc < 40) {
            return "Obesidad II";
        }
        return "Obesidad III";
    }

    /**
     * Índice cintura/cadera (indicador de grasa abdominal). Devuelve null si falta algún dato o la cadera
     * no es positiva, para evitar dividir entre cero.
     */
    public static Double indiceCinturaCadera(Double cintura, Double cadera) {
        if (cintura == null || cadera == null || cadera <= 0) {
            return null;
        }
        return redondear(cintura / cadera, 2);
    }

    /**
     * Gasto energético basal (Mifflin-St Jeor), en kcal/día.
     *
     * @param masculino true si es hombre
     */
    public static Double gastoEnergeticoBasal(Double pesoKg, Double tallaM, int edad, boolean masculino) {
        return gastoEnergeticoBasal(FormulaEnergetica.MIFFLIN_ST_JEOR, pesoKg, tallaM, edad, masculino, null);
    }

    /**
     * Calcula el GEB según la fórmula seleccionada (HU-22).
     * Katch-McArdle y Cunningham requieren porcentaje de grasa corporal.
     */
    public static Double gastoEnergeticoBasal(FormulaEnergetica formula, Double pesoKg, Double tallaM,
            int edad, boolean masculino, Double porcentajeGrasa) {
        if (formula == null || pesoKg == null || pesoKg <= 0) {
            return null;
        }
        // Las fórmulas usan la talla en centímetros: si viene en metros (3 o menos) se multiplica por 100.
        double cm = tallaM == null ? 0 : (tallaM > 3 ? tallaM : tallaM * 100.0);
        switch (formula) {
            // Harris-Benedict: usa peso, talla y edad con coeficientes distintos para hombre y mujer.
            case HARRIS_BENEDICT:
                if (tallaM == null || tallaM <= 0) return null;
                return redondear(masculino
                        ? 66.47 + 13.75 * pesoKg + 5.003 * cm - 6.755 * edad
                        : 655.1 + 9.563 * pesoKg + 1.850 * cm - 4.676 * edad, 0);
            // Mifflin-St Jeor: 10 por peso + 6.25 por talla - 5 por edad, más 5 en hombres o menos 161 en mujeres.
            case MIFFLIN_ST_JEOR:
                if (tallaM == null || tallaM <= 0) return null;
                return redondear(10.0 * pesoKg + 6.25 * cm - 5.0 * edad + (masculino ? 5 : -161), 0);
            // Katch-McArdle: usa la masa libre de grasa (peso sin la grasa corporal); por eso exige un porcentaje
            // de grasa válido entre 0 y 100.
            case KATCH_MCARDLE: {
                if (porcentajeGrasa == null || porcentajeGrasa <= 0 || porcentajeGrasa >= 100) return null;
                double mlg = pesoKg * (1.0 - porcentajeGrasa / 100.0);
                return redondear(370.0 + 21.6 * mlg, 0);
            }
            // Cunningham: también se basa en la masa libre de grasa, con otros coeficientes.
            case CUNNINGHAM: {
                if (porcentajeGrasa == null || porcentajeGrasa <= 0 || porcentajeGrasa >= 100) return null;
                double mlg = pesoKg * (1.0 - porcentajeGrasa / 100.0);
                return redondear(500.0 + 22.0 * mlg, 0);
            }
            // FAO/OMS: solo usa el peso, con ecuaciones distintas por rango de edad (menos de 30, 30 a 60 y más de
            // 60) y por sexo.
            case FAO_OMS: {
                if (edad < 30) {
                    return redondear(masculino ? 15.3 * pesoKg + 679 : 14.7 * pesoKg + 496, 0);
                }
                if (edad <= 60) {
                    return redondear(masculino ? 11.6 * pesoKg + 879 : 8.7 * pesoKg + 829, 0);
                }
                return redondear(masculino ? 13.5 * pesoKg + 487 : 10.5 * pesoKg + 596, 0);
            }
            default:
                return null;
        }
    }

    /** Gramos diarios de un macronutriente a partir de la meta calórica, porcentaje y kcal/gramo (4 o 9). */
    public static Double gramosMacro(Double metaKcal, Integer porcentaje, int kcalPorGramo) {
        if (metaKcal == null || porcentaje == null || kcalPorGramo <= 0) {
            return null;
        }
        // Ejemplo: 2000 kcal con 20 % de proteínas = 400 kcal, entre 4 kcal/g = 100 g.
        return redondear((metaKcal * (porcentaje / 100.0)) / kcalPorGramo, 1);
    }

    /**
     * Advertencias si un reparto de macronutrientes sale de los rangos AMDR para adultos (proteína 10–35 %,
     * lípidos 20–35 %, hidratos 45–65 %). Es una advertencia para el nutriólogo, no un bloqueo. Lista vacía si el reparto cae en rango.
     */
    public static java.util.List<String> advertenciasMacros(Integer proteinas, Integer lipidos, Integer carbohidratos) {
        java.util.List<String> avisos = new java.util.ArrayList<>();
        if (proteinas != null && (proteinas < 10 || proteinas > 35)) {
            avisos.add("Proteínas " + proteinas + " %: fuera del rango 10–35 %.");
        }
        if (lipidos != null && (lipidos < 20 || lipidos > 35)) {
            avisos.add("Lípidos " + lipidos + " %: fuera del rango 20–35 %.");
        }
        if (carbohidratos != null && (carbohidratos < 45 || carbohidratos > 65)) {
            avisos.add("Hidratos de carbono " + carbohidratos + " %: fuera del rango 45–65 %.");
        }
        return avisos;
    }

    /** Variación porcentual entre valor anterior y actual. */
    public static Double variacionPorcentual(Double actual, Double anterior) {
        if (actual == null || anterior == null || anterior == 0) {
            return null;
        }
        return redondear(((actual - anterior) / anterior) * 100.0, 1);
    }

    /**
     * Redondea un valor a la cantidad de decimales indicada, multiplicando por la potencia de 10
     * correspondiente.
     */
    public static double redondear(double valor, int decimales) {
        double f = Math.pow(10, decimales);
        return Math.round(valor * f) / f;
    }
}
