package com.nutricion.servicios;

import com.nutricion.entidades.Alergia;
import com.nutricion.entidades.Paciente;
import com.nutricion.entidades.PlanAlimenticio;
import com.nutricion.entidades.PlanTratamiento;
import com.nutricion.entidades.Rol;
import com.nutricion.entidades.Usuario;
import com.nutricion.servicios.CatalogoSmae.Alimento;
import com.nutricion.util.ReglaNegocioException;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.persistence.CacheStoreMode;
import javax.persistence.EntityManager;
import javax.persistence.LockModeType;
import javax.persistence.PersistenceContext;
import javax.persistence.TypedQuery;

@Stateless
public class PlanAlimenticioFacade extends AbstractFacade<PlanAlimenticio> {

    private static final String REFRESCAR = "javax.persistence.cache.storeMode";
    private static final String AMBITO = " WHERE a.tratamiento.paciente.id = :paciente"
            + " AND a.tratamiento.paciente.consultorio.id = :consultorio AND a.fechaAprobacion IS NOT NULL";

    @PersistenceContext(unitName = "NutricionPU")
    private EntityManager em;

    @EJB
    private PacienteFacade pacienteFacade;

    public PlanAlimenticioFacade() { super(PlanAlimenticio.class); }

    @Override
    protected EntityManager getEntityManager() { return em; }

    public PlanAlimenticio generar(Long pacienteId, Long usuarioId) {
        return generar(pacienteId, usuarioId, new LinkedHashSet<String>());
    }

    /**
     * Genera el borrador sin los alimentos que el nutriólogo pidió quitar con un ajuste (códigos del
     * catálogo SMAE). La meta y los macros siguen siendo los guardados.
     */
    public PlanAlimenticio generar(Long pacienteId, Long usuarioId, Set<String> excluidos) {
        Usuario usuario = usuarioClinico(usuarioId, LockModeType.NONE);
        Paciente paciente = expediente(pacienteId, usuario, LockModeType.NONE);
        PlanTratamiento tratamiento = tratamientoVigente(paciente, LockModeType.NONE);
        Set<Alimento> permitidos = EnumSet.noneOf(Alimento.class);
        permitidos.addAll(permitidos(paciente));
        for (String codigo : excluidos) {
            permitidos.remove(Alimento.valueOf(codigo));
        }
        return GeneradorPlanes.generar(tratamiento, permitidos);
    }

    /**
     * Palabras que el texto de un platillo no puede nombrar: las restricciones del paciente, los
     * alimentos que quedan fuera por ellas y los que el nutriólogo pidió quitar.
     */
    public Set<String> terminosBloqueados(Long pacienteId, Long usuarioId, Set<String> excluidosPorAjuste) {
        Usuario usuario = usuarioClinico(usuarioId, LockModeType.NONE);
        Paciente paciente = expediente(pacienteId, usuario, LockModeType.NONE);
        return bloqueadosDe(paciente, excluidosPorAjuste);
    }

    /**
     * Calcula TODO lo que no puede aparecer en texto para este paciente: alimentos que el catálogo excluye por
     * sus restricciones, más los que el nutriólogo pidió quitar, más los nombres de sus alergias registradas.
     */
    private Set<String> bloqueadosDe(Paciente paciente, Set<String> excluidosPorAjuste) {
        Set<Alimento> prohibidos = EnumSet.allOf(Alimento.class);
        prohibidos.removeAll(permitidos(paciente));
        for (String codigo : excluidosPorAjuste) {
            prohibidos.add(Alimento.valueOf(codigo));
        }
        Set<String> terminos = new LinkedHashSet<>(CatalogoSmae.nombresRestringidos(paciente, alergiasRegistradas(paciente)));
        terminos.addAll(Platillos.terminosDe(prohibidos));
        return Platillos.bloqueados(terminos);
    }

    public RevisionCatalogoSmae revisarCatalogo(Long pacienteId, Long usuarioId) {
        Usuario usuario = usuarioClinico(usuarioId, LockModeType.NONE);
        Paciente paciente = expediente(pacienteId, usuario, LockModeType.NONE);
        return CatalogoSmae.revisar(paciente, alergiasRegistradas(paciente));
    }

    public PlanAlimenticio ultimoAprobado(Long pacienteId, Long usuarioId) {
        Usuario usuario = usuarioClinico(usuarioId, LockModeType.NONE);
        Paciente paciente = expediente(pacienteId, usuario, LockModeType.NONE);
        return cargarPorciones(ultimo(paciente, false));
    }

    public PlanAlimenticio aprobar(Long pacienteId, Long usuarioId, PlanAlimenticio borrador, boolean revisado) {
        if (borrador == null || !revisado) {
            throw new ReglaNegocioException("Revisa el borrador y confirma la revisión antes de aprobar.");
        }
        // Candado de seguridad: una dieta de IA cuyos equivalentes no cuadran NO se puede aprobar, aunque
        // alguien intente saltarse el botón deshabilitado de la pantalla (la regla vive aquí, en el servidor).
        if (!borrador.isCuadra()) {
            throw new ReglaNegocioException("Los alimentos propuestos no cuadran con los equivalentes de cada tiempo. "
                    + "Pide un ajuste o genera otra dieta antes de aprobar.");
        }
        Usuario usuario = usuarioClinico(usuarioId, LockModeType.PESSIMISTIC_READ);
        Paciente paciente = expediente(pacienteId, usuario, LockModeType.PESSIMISTIC_WRITE);
        PlanTratamiento tratamiento = tratamientoVigente(paciente, LockModeType.PESSIMISTIC_WRITE);
        validarVigente(borrador, tratamiento, paciente);
        PlanAlimenticio anterior = primero(consultaPlanes(paciente, " AND a.folioBorrador = :folio")
                .setParameter("folio", borrador.getFolioBorrador()));
        if (anterior != null) {
            return cargarPorciones(anterior);
        }
        borrador.aprobar(tratamiento, usuario);
        em.persist(borrador);
        return borrador;
    }

    public PlanAlimenticio entregar(Long pacienteId, Long usuarioId, Long planId) {
        Usuario usuario = usuarioClinico(usuarioId, LockModeType.PESSIMISTIC_READ);
        Paciente paciente = expediente(pacienteId, usuario, LockModeType.PESSIMISTIC_WRITE);
        PlanAlimenticio plan = ultimo(paciente, false);
        if (plan == null || !plan.getId().equals(planId)) {
            throw new ReglaNegocioException("Aprueba el borrador vigente antes de entregarlo al portal.");
        }
        if (plan.getFechaEntrega() == null) {
            validarVigente(plan, tratamientoVigente(paciente, LockModeType.PESSIMISTIC_WRITE), paciente);
            plan.entregar();
        }
        return cargarPorciones(plan);
    }

    public PlanAlimenticio entregadoParaCodigo(String codigo) {
        Paciente paciente = pacienteFacade.porCodigoAcceso(codigo);
        if (paciente == null || paciente.getConsultorio() == null) {
            return null;
        }
        em.refresh(paciente);
        PlanAlimenticio plan = ultimo(paciente, true);
        if (plan != null) {
            try {
                GeneradorPlanes.validar(plan, permitidos(paciente));
                if (plan.isConPlatillos() || plan.isGeneradaConIa()) {
                    // Re-validación al ENTREGAR al paciente (portal): una alergia registrada después de aprobar
                    // también aplica al texto de platillos y alimentos. Si falla, no se muestra el plan. también aplica al texto de platillos y alimentos.
                    Set<String> bloqueados = bloqueadosDe(paciente, new LinkedHashSet<String>());
                    Platillos.validarTextos(plan, plan.getPlatillos(), bloqueados);
                    Platillos.validarTextosPorciones(plan, bloqueados);
                }
            } catch (ReglaNegocioException restringido) {
                return null;
            }
        }
        return plan;
    }

    private void validarVigente(PlanAlimenticio plan, PlanTratamiento tratamiento, Paciente paciente) {
        if (tratamiento == null || !plan.coincideCon(tratamiento)) {
            throw new ReglaNegocioException("La meta o los macros guardados cambiaron. Genera otro borrador con el cálculo vigente.");
        }
        GeneradorPlanes.validar(plan, permitidos(paciente));
        if (plan.isConPlatillos() || plan.isGeneradaConIa()) {
            // Las alergias pudieron cambiar desde que la IA propuso los platillos o los alimentos.
            Set<String> bloqueados = bloqueadosDe(paciente, new LinkedHashSet<String>());
            Platillos.validarTextos(plan, plan.getPlatillos(), bloqueados);
            Platillos.validarTextosPorciones(plan, bloqueados);
        }
    }

    private Usuario usuarioClinico(Long id, LockModeType bloqueo) {
        Usuario usuario = id == null ? null : em.find(Usuario.class, id, bloqueo);
        if (usuario != null) {
            em.refresh(usuario, bloqueo);
        }
        if (usuario == null || !usuario.isActivo() || usuario.getConsultorio() == null
                || (usuario.getRol() != Rol.ADMIN && usuario.getRol() != Rol.NUTRIOLOGO)) {
            throw new ReglaNegocioException("Se requiere una cuenta clínica activa para gestionar el plan alimenticio.");
        }
        return usuario;
    }

    private Paciente expediente(Long id, Usuario usuario, LockModeType bloqueo) {
        Paciente paciente = primero(em.createQuery("SELECT p FROM Paciente p WHERE p.id = :id"
                        + " AND p.consultorio = :consultorio", Paciente.class)
                .setParameter("id", id).setParameter("consultorio", usuario.getConsultorio())
                .setLockMode(bloqueo).setHint(REFRESCAR, CacheStoreMode.REFRESH));
        if (paciente == null) {
            throw new ReglaNegocioException("El expediente no pertenece a este consultorio.");
        }
        return paciente;
    }

    private PlanTratamiento tratamientoVigente(Paciente paciente, LockModeType bloqueo) {
        return primero(em.createQuery("SELECT t FROM PlanTratamiento t WHERE t.paciente = :paciente"
                        + " AND t.paciente.consultorio.id = :consultorio ORDER BY t.fecha DESC, t.id DESC", PlanTratamiento.class)
                .setParameter("paciente", paciente).setParameter("consultorio", paciente.getConsultorio().getId())
                .setLockMode(bloqueo).setHint(REFRESCAR, CacheStoreMode.REFRESH));
    }

    private Set<Alimento> permitidos(Paciente paciente) {
        return CatalogoSmae.permitidos(paciente, alergiasRegistradas(paciente));
    }

    private List<Alergia> alergiasRegistradas(Paciente paciente) {
        return em.createQuery("SELECT a FROM Paciente p JOIN p.alergiasCatalogo a "
                        + "WHERE p.id = :paciente AND p.consultorio.id = :consultorio", Alergia.class)
                .setParameter("paciente", paciente.getId()).setParameter("consultorio", paciente.getConsultorio().getId())
                .setHint(REFRESCAR, CacheStoreMode.REFRESH).getResultList();
    }

    private PlanAlimenticio ultimo(Paciente paciente, boolean entregado) {
        String orden = entregado ? " AND a.fechaEntrega IS NOT NULL ORDER BY a.fechaEntrega DESC, a.id DESC"
                : " ORDER BY a.id DESC";
        return primero(consultaPlanes(paciente, orden));
    }

    private TypedQuery<PlanAlimenticio> consultaPlanes(Paciente paciente, String sufijo) {
        return em.createQuery("SELECT a FROM PlanAlimenticio a" + AMBITO + sufijo, PlanAlimenticio.class)
                .setParameter("paciente", paciente.getId()).setParameter("consultorio", paciente.getConsultorio().getId())
                .setHint(REFRESCAR, CacheStoreMode.REFRESH);
    }

    private static <T> T primero(TypedQuery<T> query) {
        List<T> resultados = query.setMaxResults(1).getResultList();
        return resultados.isEmpty() ? null : resultados.get(0);
    }

    private PlanAlimenticio cargarPorciones(PlanAlimenticio plan) {
        if (plan != null) {
            plan.getPorciones().size();
            plan.getPlatillos().size();
        }
        return plan;
    }
}
