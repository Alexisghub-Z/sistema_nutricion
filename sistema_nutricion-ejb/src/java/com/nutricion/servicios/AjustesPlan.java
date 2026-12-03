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
    // Límites para que el nutriólogo no acumule ajustes sin fin ni mande textos enormes a la IA (se validan en PlatillosIa.prepararAjuste).
    public static final int MAXIMO_AJUSTES = 10;
    public static final int MAXIMO_CARACTERES = 200;

    // LinkedHashSet conserva el orden de inserción y evita códigos repetidos; las tres colecciones son privadas y se exponen solo de lectura.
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

    /**
     * Copia independiente. Los servicios aplican el ajuste sobre la copia y solo si todo sale bien
     * la confirman con {@link #reemplazarCon}; así un fallo no daña los ajustes anteriores.
     */
    AjustesPlan copia() {
        AjustesPlan c = new AjustesPlan();
        c.excluidos.addAll(excluidos);
        c.instrucciones.addAll(instrucciones);
        c.estilos.addAll(estilos);
        return c;
    }

    /**
     * Registra un ajuste ya interpretado: el texto original, los códigos SMAE a excluir y, si hay, la indicación de estilo.
     */
    void agregar(String instruccion, Set<String> nuevosExcluidos, String estilo) {
        instrucciones.add(instruccion);
        excluidos.addAll(nuevosExcluidos);
        if (estilo != null && !estilo.isEmpty()) {
            estilos.add(estilo);
        }
    }

    /** Indicación de estilo que pide la cocina oaxaqueña (HU-29). No cuenta como ajuste del nutriólogo. */
    public static final String ESTILO_REGIONAL = "Da preferencia a la cocina oaxaqueña: usa quelites, chayote, flor de calabaza, mango, "
            + "queso Oaxaca o chapulines cuando el grupo de equivalentes lo permita. No cambies cantidades ni equivalentes.";

    /**
     * Activa o desactiva la preferencia regional. Se guarda como estilo para que los ajustes posteriores en la dieta la conserven.
     */
    public void fijarPreferenciaRegional(boolean activa) {
        estilos.remove(ESTILO_REGIONAL);
        if (activa) {
            estilos.add(ESTILO_REGIONAL);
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
