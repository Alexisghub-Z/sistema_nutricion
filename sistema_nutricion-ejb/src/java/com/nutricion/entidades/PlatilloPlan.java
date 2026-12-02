package com.nutricion.entidades;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.persistence.Column;
import javax.persistence.Embeddable;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;

/**
 * Platillo que la IA propone para un tiempo de comida del plan. Solo organiza los alimentos y las
 * porciones que el sistema ya calculó; no cambia cantidades, calorías ni macronutrientes.
 */
@Embeddable
public class PlatilloPlan implements Serializable {

    private static final long serialVersionUID = 1L;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private TiempoComida tiempo;

    @Column(nullable = false, length = 80)
    private String nombre;

    @Column(nullable = false, length = 300)
    private String descripcion;

    /** Códigos del catálogo SMAE de los alimentos que lleva, separados por coma. */
    @Column(name = "codigos_alimentos", nullable = false, length = 200)
    private String codigosAlimentos;

    /** Nombres legibles de esos alimentos, separados por coma. */
    @Column(nullable = false, length = 300)
    private String ingredientes;

    protected PlatilloPlan() { }

    public PlatilloPlan(TiempoComida tiempo, String nombre, String descripcion,
            List<String> codigos, List<String> ingredientes) {
        this.tiempo = tiempo;
        this.nombre = nombre;
        this.descripcion = descripcion;
        this.codigosAlimentos = String.join(",", codigos);
        this.ingredientes = String.join(", ", ingredientes);
    }

    public TiempoComida getTiempo() { return tiempo; }
    public String getNombre() { return nombre; }
    public String getDescripcion() { return descripcion; }
    public String getCodigosAlimentos() { return codigosAlimentos; }
    public String getIngredientes() { return ingredientes; }

    public List<String> getCodigos() {
        return codigosAlimentos == null || codigosAlimentos.isEmpty()
                ? new ArrayList<String>() : new ArrayList<>(Arrays.asList(codigosAlimentos.split(",")));
    }
}
