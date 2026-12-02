package com.nutricion.servicios;

import com.nutricion.entidades.BloqueoCalendario;
import com.nutricion.entidades.Consultorio;
import com.nutricion.entidades.VinculoGoogleCalendar;
import com.nutricion.util.ReglaNegocioException;
import java.util.Date;
import java.util.List;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.LockModeType;
import javax.persistence.PersistenceContext;

/**
 * Acceso a datos de la integración con Google Calendar: el vínculo (token cifrado, estado de la última
 * sincronización, cuenta) y los bloqueos de horario importados de Google. Es un EJB sin estado con
 * transacciones (por defecto REQUIRED), así que cada método público es una transacción.
 *
 * Concurrencia: casi todas las operaciones bloquean la fila del consultorio con PESSIMISTIC_WRITE, para
 * que vincular, desvincular y sincronizar no se pisen entre sí (por ejemplo el temporizador de 5 minutos
 * contra el botón "sincronizar ahora" o "desvincular").
 */
@Stateless
public class CalendarioGoogleFacade extends AbstractFacade<VinculoGoogleCalendar> {

    @PersistenceContext(unitName = "NutricionPU")
    private EntityManager em;

    public CalendarioGoogleFacade() {
        super(VinculoGoogleCalendar.class);
    }

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    /** Devuelve el vínculo del consultorio, o null si nunca se ha vinculado. */
    public VinculoGoogleCalendar vinculo(Consultorio consultorio) {
        return em.createQuery("SELECT v FROM VinculoGoogleCalendar v WHERE v.consultorio = :consultorio",
                VinculoGoogleCalendar.class).setParameter("consultorio", consultorio)
                .getResultStream().findFirst().orElse(null);
    }

    /** Vínculos que hay que sincronizar: consultorio activo y con token (los desvinculados tienen token nulo). */
    public List<VinculoGoogleCalendar> vinculados() {
        return em.createQuery("SELECT v FROM VinculoGoogleCalendar v "
                + "WHERE v.consultorio.activo = true AND v.tokenCifrado IS NOT NULL", VinculoGoogleCalendar.class)
                .getResultList();
    }

    /**
     * Crea o actualiza el vínculo con el token ya cifrado. Reinicia el estado de sincronización y borra los
     * bloqueos antiguos, porque podrían ser de otra cuenta de Google.
     */
    public void vincular(Consultorio c, String cifrado) {
        Consultorio consultorio = bloquear(c);
        VinculoGoogleCalendar vinculo = vinculo(consultorio);
        // Un consultorio tiene a lo mucho un vínculo: se reutiliza si existe.
        if (vinculo == null) {
            vinculo = new VinculoGoogleCalendar(consultorio);
            em.persist(vinculo);
        }
        vinculo.setTokenCifrado(cifrado);
        vinculo.setSincronizadoEn(null);
        vinculo.setErrorSincronizacion(false);
        limpiarBloqueos(consultorio);
    }

    /** Desvincula: borra el token (la fila se conserva) y elimina los bloqueos importados, liberando esos horarios. */
    public void desvincular(Consultorio c) {
        Consultorio consultorio = bloquear(c);
        VinculoGoogleCalendar vinculo = vinculo(consultorio);
        if (vinculo != null) {
            vinculo.setTokenCifrado(null);
            vinculo.setSincronizadoEn(null);
            vinculo.setErrorSincronizacion(false);
            limpiarBloqueos(consultorio);
        }
    }

    /**
     * Sustituye todos los bloqueos del consultorio por los nuevos. Devuelve false si el vínculo ya no es vigente
     * (desvinculado o con otro token mientras se hablaba con Google), para que no se guarden datos obsoletos.
     */
    public boolean guardarBloqueos(VinculoGoogleCalendar origen, List<BloqueoCalendario> bloqueos) {
        Consultorio consultorio = bloquear(origen.getConsultorio());
        if (vigente(origen, consultorio) == null) {
            return false;
        }
        limpiarBloqueos(consultorio);
        bloqueos.forEach(em::persist);
        return true;
    }

    /**
     * Anota el resultado de la sincronización: bandera de error y, si salió bien, la hora y la cuenta de Google.
     * Solo se escribe si el vínculo sigue vigente.
     */
    public void registrarResultado(VinculoGoogleCalendar origen, boolean correcto, String cuenta) {
        Consultorio consultorio = bloquear(origen.getConsultorio());
        VinculoGoogleCalendar actual = vigente(origen, consultorio);
        if (actual != null) {
            actual.setErrorSincronizacion(!correcto);
            if (correcto) {
                actual.setSincronizadoEn(new Date());
                if (cuenta != null && !cuenta.isEmpty()) {
                    actual.setCuenta(cuenta);
                }
            }
        }
    }

    // "Vigente" = el vínculo existe, el consultorio sigue activo y el token guardado es el mismo con el que
    // empezó la sincronización. Evita que una sincronización lenta reviva un vínculo que se acaba de quitar o cambiar.
    private VinculoGoogleCalendar vigente(VinculoGoogleCalendar origen, Consultorio consultorio) {
        VinculoGoogleCalendar actual = vinculo(consultorio);
        return actual != null && consultorio.isActivo() && origen.getTokenCifrado().equals(actual.getTokenCifrado())
                ? actual : null;
    }

    // Relee el consultorio con bloqueo de escritura pesimista (SELECT ... FOR UPDATE): serializa las
    // operaciones concurrentes sobre el mismo consultorio hasta que termine la transacción.
    private Consultorio bloquear(Consultorio consultorio) {
        Consultorio actual = consultorio == null ? null
                : em.find(Consultorio.class, consultorio.getId(), LockModeType.PESSIMISTIC_WRITE);
        if (actual == null) {
            throw new ReglaNegocioException("El consultorio no está disponible.");
        }
        return actual;
    }

    // Borra en bloque (una sola sentencia DELETE) todos los bloqueos importados del consultorio.
    private void limpiarBloqueos(Consultorio consultorio) {
        em.createQuery("DELETE FROM BloqueoCalendario b WHERE b.consultorio = :consultorio")
                .setParameter("consultorio", consultorio).executeUpdate();
    }
}
