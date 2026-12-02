package com.nutricion.web.beans;

import com.nutricion.entidades.*;
import javax.enterprise.context.ApplicationScoped;
import javax.inject.Named;

/** Listas de valores para los select de las vistas. */
// @ApplicationScoped: una sola instancia para toda la aplicación, porque los catálogos
// (enums) nunca cambian y no dependen del usuario. Las vistas la usan como #{catalogosBean.sexos}, etc.
@Named
@ApplicationScoped
public class CatalogosBean {

    // Cada getter expone los valores de un enum para llenar los p:selectOneMenu de las pantallas.
    public Sexo[] getSexos() { return Sexo.values(); }
    public TipoCita[] getTiposCita() { return TipoCita.values(); }
    public EstadoCita[] getEstadosCita() { return EstadoCita.values(); }
    public MetodoPago[] getMetodosPago() { return MetodoPago.values(); }
    public EstadoPago[] getEstadosPago() { return EstadoPago.values(); }
    public FormulaEnergetica[] getFormulas() { return FormulaEnergetica.values(); }
    public FactorActividad[] getFactoresActividad() { return FactorActividad.values(); }
    public ObjetivoTratamiento[] getObjetivosTratamiento() { return ObjetivoTratamiento.values(); }
    public TipoAlergia[] getTiposAlergia() { return TipoAlergia.values(); }
    public Rol[] getRoles() { return Rol.values(); }
    // Duraciones de cita permitidas, en minutos.
    public int[] getDuraciones() { return new int[]{30, 45, 60, 90}; }

    /** Clase de insignia por estado de cita; la misma en agenda y panel. */
    public String badgeEstado(EstadoCita estado) {
        // Sin estado conocido se pinta una insignia neutra para no fallar con nulos.
        if (estado == null) return "badge badge-neutro";
        switch (estado) {
            case CONFIRMADA:
            case COMPLETADA:
                return "badge badge-exito";
            case PENDIENTE:
            case APARTADA:
                return "badge badge-alerta";
            case CANCELADA:
            case NO_ASISTIO:
                return "badge badge-peligro";
            default:
                return "badge badge-neutro";
        }
    }
}
