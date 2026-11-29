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

    PlanAlimenticio proponer(Long pacienteId, Long usuarioId, PlanAlimenticio borrador, AjustesPlan ajustes, ProveedorJson ia) {
        if (borrador == null) {
            throw new ReglaNegocioException("Genera primero el borrador SMAE.");
        }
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

    PlanAlimenticio ajustar(Long pacienteId, Long usuarioId, String instruccion,
            PlanAlimenticio actual, AjustesPlan ajustes, ProveedorJson ia) {
        String texto = PlatillosIa.limpiar(instruccion);
        if (texto.isEmpty()) {
            throw new ReglaNegocioException("Escribe el ajuste que quieres, por ejemplo «sin lácteos».");
        }
        if (texto.length() > AjustesPlan.MAXIMO_CARACTERES) {
            throw new ReglaNegocioException("El ajuste admite hasta " + AjustesPlan.MAXIMO_CARACTERES + " caracteres.");
        }
        if (ajustes.getTotal() >= AjustesPlan.MAXIMO_AJUSTES) {
            throw new ReglaNegocioException("Llegaste al máximo de " + AjustesPlan.MAXIMO_AJUSTES
                    + " ajustes. Genera un borrador nuevo para empezar de cero.");
        }
        if (actual == null) {
            throw new ReglaNegocioException("Genera primero el borrador SMAE.");
        }
        Ajuste ajuste = PlatillosIa.interpretarAjuste(ia, texto);
        if (ajuste.rechazo != null) {
            throw new ReglaNegocioException("No se aplicó el ajuste: " + ajuste.rechazo
                    + " Para cambiar la meta o los macros usa Cálculo dietético.");
        }
        AjustesPlan nuevos = ajustes.copia();
        Set<String> antes = new LinkedHashSet<>(nuevos.getExcluidos());
        nuevos.agregar(texto, ajuste.excluir, ajuste.estilo);
        boolean cambianAlimentos = !nuevos.getExcluidos().equals(antes);
        PlanAlimenticio borrador = cambianAlimentos ? planes.generar(pacienteId, usuarioId, nuevos.getExcluidos()) : actual;
        Set<String> bloqueados = planes.terminosBloqueados(pacienteId, usuarioId, nuevos.getExcluidos());
        List<PlatilloPlan> platillos = PlatillosIa.proponer(ia, borrador, bloqueados, nuevos);
        borrador.asignarPlatillos(platillos, nuevos.getResumen());
        ajustes.reemplazarCon(nuevos);
        return borrador;
    }

    private static ProveedorJson proveedor() {
        IaClient cliente = IaClient.configurado();
        if (cliente == null) {
            throw new ReglaNegocioException("La IA no está configurada. Agrega nutricion.ia.endpoint, nutricion.ia.apiKey "
                    + "y nutricion.ia.modelo en Payara (consulta el README).");
        }
        return cliente;
    }
}
