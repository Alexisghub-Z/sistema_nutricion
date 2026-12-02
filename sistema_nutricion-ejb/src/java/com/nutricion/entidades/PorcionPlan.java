package com.nutricion.entidades;

import java.io.Serializable;
import javax.persistence.Column;
import javax.persistence.Embeddable;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;

/**
 * Porción de un alimento dentro de un plan alimenticio, según el sistema de equivalentes SMAE. Es
 * embebible: se guarda en la tabla porciones_plan del plan, sin id propio.
 */
@Embeddable
public class PorcionPlan implements Serializable {

    private static final long serialVersionUID = 1L;

    // Tiempo de comida en que se come la porción.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private TiempoComida tiempo;

    // Código del alimento en el catálogo, o LIBRE_ seguido del grupo si lo eligió la IA.
    @Column(name = "codigo_alimento", nullable = false, length = 24)
    private String codigoAlimento;

    // Nombre del alimento y grupo SMAE al que pertenece.
    @Column(nullable = false, length = 80)
    private String alimento;

    @Column(nullable = false, length = 70)
    private String grupo;

    // Cantidad en medios equivalentes (entero): 3 significa 1.5 equivalentes. Así se permiten medias
    // porciones sin usar decimales.
    @Column(name = "medios_equivalentes", nullable = false)
    private int mediosEquivalentes;

    // Medida casera de la porción (por ejemplo 1 taza).
    @Column(nullable = false, length = 50)
    private String medida;

    /** Prefijo del código de una porción que eligió la IA en lugar del catálogo fijo; lo sigue el grupo SMAE. */
    public static final String PREFIJO_LIBRE = "LIBRE_";

    // Constructor vacío exigido por JPA.
    protected PorcionPlan() { }

    public PorcionPlan(TiempoComida tiempo, String codigoAlimento, String alimento, String grupo,
            int mediosEquivalentes, String medida) {
        this.tiempo = tiempo;
        this.codigoAlimento = codigoAlimento;
        this.alimento = alimento;
        this.grupo = grupo;
        this.mediosEquivalentes = mediosEquivalentes;
        this.medida = medida;
    }

    /** ¿La eligió la IA (alimento y medida libres) y no el catálogo de 16 alimentos? */
    public boolean isLibre() { return codigoAlimento != null && codigoAlimento.startsWith(PREFIJO_LIBRE); }

    // Getters; getEquivalentes convierte los medios equivalentes a equivalentes dividiendo entre 2.
    public TiempoComida getTiempo() { return tiempo; }
    public String getCodigoAlimento() { return codigoAlimento; }
    public String getAlimento() { return alimento; }
    public String getGrupo() { return grupo; }
    public int getMediosEquivalentes() { return mediosEquivalentes; }
    public double getEquivalentes() { return mediosEquivalentes / 2.0; }
    public String getMedida() { return medida; }
}
