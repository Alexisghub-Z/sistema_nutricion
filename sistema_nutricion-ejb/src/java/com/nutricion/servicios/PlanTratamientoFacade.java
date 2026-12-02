package com.nutricion.servicios;

import com.nutricion.entidades.Paciente;
import com.nutricion.entidades.PlanTratamiento;
import com.nutricion.util.ReglaNegocioException;
import java.util.List;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

@Stateless
public class PlanTratamientoFacade extends AbstractFacade<PlanTratamiento> {

    @PersistenceContext(unitName = "NutricionPU")
    private EntityManager em;

    public PlanTratamientoFacade() {
        super(PlanTratamiento.class);
    }

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public List<PlanTratamiento> porPaciente(Paciente p) {
        return em.createNamedQuery("PlanTratamiento.porPaciente", PlanTratamiento.class)
                .setParameter("paciente", p)
                .getResultList();
    }

    public PlanTratamiento guardar(PlanTratamiento plan) {
        if (plan == null || plan.getPaciente() == null) {
            throw new ReglaNegocioException("El plan debe pertenecer a un paciente.");
        }
        if (plan.getMetaKcal() == null || plan.getMetaKcal() < 500 || plan.getMetaKcal() > 8000) {
            throw new ReglaNegocioException("La meta calórica debe estar entre 500 y 8000 kcal.");
        }
        Integer proteinas = plan.getPctProteinas();
        Integer lipidos = plan.getPctLipidos();
        Integer carbohidratos = plan.getPctCarbohidratos();
        if (!porcentajeValido(proteinas) || !porcentajeValido(lipidos) || !porcentajeValido(carbohidratos)) {
            throw new ReglaNegocioException("Cada macronutriente debe tener un porcentaje entre 0 y 100.");
        }
        int suma = proteinas + lipidos + carbohidratos;
        if (suma != 100) {
            throw new ReglaNegocioException("La suma de macronutrientes debe ser exactamente 100% (actual: " + suma + "%).");
        }
        plan.recalcularMacros();
        // Cada guardado agrega un plan al historial del paciente. Volver a guardar el mismo formulario no
        // reemplaza el anterior, porque los planes alimenticios ya aprobados dependen de su meta.
        plan.setId(null);
        plan.setFecha(null);
        em.persist(plan);
        return plan;
    }

    private boolean porcentajeValido(Integer valor) {
        return valor != null && valor >= 0 && valor <= 100;
    }

    public void eliminar(Long id) {
        PlanTratamiento p = em.find(PlanTratamiento.class, id);
        if (p != null) {
            em.remove(p);
        }
    }
}
