package com.nutricion.servicios;

import com.nutricion.asistente.IaClient;
import com.nutricion.asistente.ProveedorJson;
import com.nutricion.entidades.PlanAlimenticio;
import com.nutricion.servicios.PlatillosIa.Ajuste;
import java.util.Collections;
import java.util.Set;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;

/**
 * Dieta con alimentos elegidos por la IA y ajustes en lenguaje natural. Java calcula antes los
 * equivalentes por grupo y tiempo (con la meta, los macros y las restricciones del paciente); la IA
 * solo elige los alimentos y medidas. Las llamadas a la IA van fuera de transacción.
 */
@Stateless
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class DietaIaService {

    // Esta clase es el "pegamento" entre la pantalla (ExpedienteBean) y la lógica: no valida nada por sí
    // misma; pide la base a PlanAlimenticioFacade (cálculo SMAE en Java) y delega la IA y su validación a DietaIa.
    // NOT_SUPPORTED: la llamada a la IA tarda segundos y no debe tener una transacción abierta.
    @EJB
    private PlanAlimenticioFacade planes;

    public boolean iaConfigurada() {
        return IaClient.configurado() != null;
    }

    /** Genera una dieta nueva con los ajustes acumulados hasta ahora (puede no haber ninguno). */
    public PlanAlimenticio generar(Long pacienteId, Long usuarioId, AjustesPlan ajustes) {
        return construir(pacienteId, usuarioId, ajustes, PlatillosIa.proveedorConfigurado());
    }

    /**
     * Aplica un ajuste en lenguaje natural y genera de nuevo la dieta con todos los ajustes. Si pide
     * quitar alimentos, Java recalcula los equivalentes sin ellos y conserva la meta. Si algo falla, el
     * borrador y los ajustes anteriores quedan como estaban.
     */
    public PlanAlimenticio ajustar(Long pacienteId, Long usuarioId, String instruccion,
            PlanAlimenticio actual, AjustesPlan ajustes) {
        return ajustar(pacienteId, usuarioId, instruccion, actual, ajustes, PlatillosIa.proveedorConfigurado());
    }

    PlanAlimenticio ajustar(Long pacienteId, Long usuarioId, String instruccion, PlanAlimenticio actual,
            AjustesPlan ajustes, ProveedorJson ia) {
        // Ajuste en lenguaje natural ("sin lácteos", "más variedad"): 1) la IA lo convierte a un JSON
        // estructurado (qué alimentos excluir y qué estilo), 2) Java rechaza lo que toca la meta calórica,
        // 3) se regenera TODA la dieta con los ajustes acumulados. Si algo falla no se pierde el borrador anterior.
        String texto = PlatillosIa.prepararAjuste(instruccion, ajustes, actual);
        Ajuste ajuste = PlatillosIa.interpretarAjuste(ia, texto);
        if (ajuste.rechazo != null) {
            throw new com.nutricion.util.ReglaNegocioException("No se aplicó el ajuste: " + ajuste.rechazo
                    + " Para cambiar la meta o los macros usa Cálculo dietético.");
        }
        AjustesPlan nuevos = ajustes.copia();
        nuevos.agregar(texto, ajuste.excluir, ajuste.estilo);
        PlanAlimenticio plan = construir(pacienteId, usuarioId, nuevos, ia);
        ajustes.reemplazarCon(nuevos);
        return plan;
    }

    PlanAlimenticio construir(Long pacienteId, Long usuarioId, AjustesPlan ajustes, ProveedorJson ia) {
        // 1) Java: meta y equivalentes por tiempo, ya sin los alimentos que el nutriólogo pidió excluir.
        PlanAlimenticio base = planes.generar(pacienteId, usuarioId, ajustes.getExcluidos());
        // 2) Java: términos prohibidos = alergias/restricciones del paciente + exclusiones del ajuste.
        Set<String> bloqueados = planes.terminosBloqueados(pacienteId, usuarioId, ajustes.getExcluidos());
        // 3) IA elige alimentos y Java valida (con un reintento). 4) Se arma el borrador con totales reales.
        DietaIa.Resultado resultado = DietaIa.generar(ia, base, bloqueados, ajustes.getEstilos());
        PlanAlimenticio plan = DietaIa.armar(base, resultado);
        plan.asignarPlatillos(Collections.<com.nutricion.entidades.PlatilloPlan>emptyList(), ajustes.getResumen());
        return plan;
    }
}
