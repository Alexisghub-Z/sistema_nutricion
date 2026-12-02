package com.nutricion.servicios;

import com.nutricion.asistente.IaClient;
import com.nutricion.asistente.ProveedorJson;
import com.nutricion.entidades.PlanAlimenticio;
import com.nutricion.entidades.PlatilloPlan;
import com.nutricion.servicios.PlatillosIa.Ajuste;
import com.nutricion.util.ReglaNegocioException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;

/**
 * Platillos con IA y ajustes en lenguaje natural sobre un borrador (HU-27 y HU-29 en su parte de
 * platillos). Las llamadas a la IA van fuera de transacción; las consultas a la base, por la fachada.
 */
@Stateless
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class PlatillosService {

    @EJB
    private PlanAlimenticioFacade planes;

    public boolean iaConfigurada() {
        return IaClient.configurado() != null;
    }

    /** Propone un platillo por tiempo de comida para el borrador y los deja en él. */
    public PlanAlimenticio proponer(Long pacienteId, Long usuarioId, PlanAlimenticio borrador, AjustesPlan ajustes) {
        return proponer(pacienteId, usuarioId, borrador, ajustes, proveedor());
    }

    /**
     * Versión con IA inyectable (para pruebas). Los términos bloqueados incluyen alergias del paciente y exclusiones pedidas.
     */
    PlanAlimenticio proponer(Long pacienteId, Long usuarioId, PlanAlimenticio borrador, AjustesPlan ajustes, ProveedorJson ia) {
        if (borrador == null) {
            throw new ReglaNegocioException("Genera primero el borrador SMAE.");
        }
        // Alergias, restricciones y exclusiones: la IA no puede usarlos y Java los revisará en la respuesta.
        Set<String> bloqueados = planes.terminosBloqueados(pacienteId, usuarioId, ajustes.getExcluidos());
        List<PlatilloPlan> platillos = PlatillosIa.proponer(ia, borrador, bloqueados, ajustes);
        borrador.asignarPlatillos(platillos, ajustes.getResumen());
        return borrador;
    }

    /**
     * Aplica un ajuste en lenguaje natural. Si pide quitar alimentos, Java recalcula las porciones sin
     * ellos para mantener la meta, y la IA propone de nuevo los platillos. Si algo falla, el borrador
     * y los ajustes anteriores quedan como estaban. Devuelve el borrador resultante.
     */
    public PlanAlimenticio ajustar(Long pacienteId, Long usuarioId, String instruccion,
            PlanAlimenticio actual, AjustesPlan ajustes) {
        return ajustar(pacienteId, usuarioId, instruccion, actual, ajustes, proveedor());
    }

    /**
     * Versión con IA inyectable (para pruebas).
     */
    PlanAlimenticio ajustar(Long pacienteId, Long usuarioId, String instruccion,
            PlanAlimenticio actual, AjustesPlan ajustes, ProveedorJson ia) {
        String texto = PlatillosIa.prepararAjuste(instruccion, ajustes, actual);
        Ajuste ajuste = PlatillosIa.interpretarAjuste(ia, texto);
        if (ajuste.rechazo != null) {
            throw new ReglaNegocioException("No se aplicó el ajuste: " + ajuste.rechazo
                    + " Para cambiar la meta o los macros usa Cálculo dietético.");
        }
        AjustesPlan nuevos = ajustes.copia();
        Set<String> antes = new LinkedHashSet<>(nuevos.getExcluidos());
        nuevos.agregar(texto, ajuste.excluir, ajuste.estilo);
        // Solo si el ajuste excluye alimentos nuevos hay que recalcular las porciones en Java; si es solo de estilo se conserva el borrador.
        boolean cambianAlimentos = !nuevos.getExcluidos().equals(antes);
        PlanAlimenticio borrador = cambianAlimentos ? planes.generar(pacienteId, usuarioId, nuevos.getExcluidos()) : actual;
        Set<String> bloqueados = planes.terminosBloqueados(pacienteId, usuarioId, nuevos.getExcluidos());
        List<PlatilloPlan> platillos = PlatillosIa.proponer(ia, borrador, bloqueados, nuevos);
        borrador.asignarPlatillos(platillos, nuevos.getResumen());
        // Hasta aquí todo salió bien: recién ahora se confirman los ajustes (si algo fallara antes, no se tocó nada).
        ajustes.reemplazarCon(nuevos);
        return borrador;
    }

    private static ProveedorJson proveedor() {
        return PlatillosIa.proveedorConfigurado();
    }
}
