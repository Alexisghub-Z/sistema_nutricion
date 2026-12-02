package com.nutricion.servicios;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Ajustes en lenguaje natural que el nutriólogo pidió sobre un borrador y su efecto: alimentos
 * que se excluyen (Java recalcula las porciones sin ellos) e indicaciones de estilo para los platillos.
 * Viven con el borrador y se descartan con él.
 */
public final class AjustesPlan implements Serializable {

    private static final long serialVersionUID = 1L;
    public static final int MAXIMO_AJUSTES = 10;
    public static final int MAXIMO_CARACTERES = 200;

    private final Set<String> excluidos = new LinkedHashSet<>();
    private final List<String> instrucciones = new ArrayList<>();
    private final List<String> estilos = new ArrayList<>();

    /** Códigos del catálogo SMAE que el nutriólogo pidió quitar. */
    Set<String> getExcluidos() { return Collections.unmodifiableSet(excluidos); }

    /** Indicaciones de estilo para los platillos ("más variedad en la cena"). */
    List<String> getEstilos() { return Collections.unmodifiableList(estilos); }

    /** Lo que pidió el nutriólogo, tal como lo escribió. */
    public List<String> getInstrucciones() { return Collections.unmodifiableList(instrucciones); }

    public boolean isVacio() { return instrucciones.isEmpty(); }

    public int getTotal() { return instrucciones.size(); }

    /** Texto para guardar con el plan aprobado. */
    public String getResumen() { return String.join("; ", instrucciones); }

    AjustesPlan copia() {
        AjustesPlan c = new AjustesPlan();
        c.excluidos.addAll(excluidos);
        c.instrucciones.addAll(instrucciones);
        c.estilos.addAll(estilos);
        return c;
    }

    void agregar(String instruccion, Set<String> nuevosExcluidos, String estilo) {
        instrucciones.add(instruccion);
        excluidos.addAll(nuevosExcluidos);
        if (estilo != null && !estilo.isEmpty()) {
            estilos.add(estilo);
        }
    }

    /** Reemplaza el contenido por el de otro (para confirmar un ajuste que salió bien). */
    public void reemplazarCon(AjustesPlan otro) {
        excluidos.clear();
        excluidos.addAll(otro.excluidos);
        instrucciones.clear();
        instrucciones.addAll(otro.instrucciones);
        estilos.clear();
        estilos.addAll(otro.estilos);
    }
}
