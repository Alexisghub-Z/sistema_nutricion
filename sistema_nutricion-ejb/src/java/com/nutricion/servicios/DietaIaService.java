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

    /**
     * Indica si hay un proveedor de IA configurado (clave y modelo); la pantalla lo usa para habilitar o no los botones de IA.
     */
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

    /**
     * Versión con el proveedor de IA inyectado como parámetro (visibilidad de paquete) para poder probar el flujo con una IA simulada sin llamar al servicio real.
     */
    PlanAlimenticio ajustar(Long pacienteId, Long usuarioId, String instruccion, PlanAlimenticio actual,
            AjustesPlan ajustes, ProveedorJson ia) {
        // Ajuste en lenguaje natural ("sin lácteos", "más variedad"): 1) la IA lo convierte a un JSON
        // estructurado (qué alimentos excluir y qué estilo), 2) Java rechaza lo que toca la meta calórica,
        // 3) se regenera TODA la dieta con los ajustes acumulados. Si algo falla no se pierde el borrador anterior.
        String texto = PlatillosIa.prepararAjuste(instruccion, ajustes, actual);
        Ajuste ajuste = PlatillosIa.interpretarAjuste(ia, texto);
        // Si el ajuste intenta tocar la meta calórica o los macros, Java lo rechaza: eso solo se cambia en Cálculo dietético.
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

    /**
     * Flujo central de generación: Java calcula la base, la IA elige alimentos, Java valida y arma el borrador.
     * Es el corazón de "la IA propone, Java valida".
     */
    PlanAlimenticio construir(Long pacienteId, Long usuarioId, AjustesPlan ajustes, ProveedorJson ia) {
        // 1) Java: meta y equivalentes por tiempo, ya sin los alimentos que el nutriólogo pidió excluir.
        PlanAlimenticio base = planes.generar(pacienteId, usuarioId, ajustes.getExcluidos());
        // 2) Java: términos prohibidos = alergias/restricciones del paciente + exclusiones del ajuste.
        Set<String> bloqueados = planes.terminosBloqueados(pacienteId, usuarioId, ajustes.getExcluidos());
        // 3) IA elige alimentos y Java valida (con un reintento). 4) Se arma el borrador con totales reales.
        // 2b) Preferencias del expediente (vegetariano, disgustos) como indicaciones para la IA, junto a las del nutriólogo.
        java.util.List<String> estilos = new java.util.ArrayList<>(planes.preferenciasParaIa(pacienteId, usuarioId));
        estilos.addAll(ajustes.getEstilos());
        DietaIa.Resultado resultado = DietaIa.generar(ia, base, bloqueados, estilos);
        PlanAlimenticio plan = DietaIa.armar(base, resultado);
        // Se dejan los platillos vacíos (se proponen en otro paso) y solo se guarda el resumen de los ajustes pedidos para registrarlo con el plan.
        plan.asignarPlatillos(Collections.<com.nutricion.entidades.PlatilloPlan>emptyList(), ajustes.getResumen());
        return plan;
    }
}
