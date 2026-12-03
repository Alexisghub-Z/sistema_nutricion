package com.nutricion.servicios;

import com.nutricion.entidades.Paciente;
import com.nutricion.entidades.PlanTratamiento;
import com.nutricion.entidades.Sexo;
import com.nutricion.util.ReglaNegocioException;
import java.util.List;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

@Stateless
/**
 * Fachada EJB del plan de tratamiento (meta calórica y macros del paciente). @Stateless: cada método público corre en una transacción del contenedor.
 */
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

    /**
     * Valida y guarda un plan de tratamiento: paciente obligatorio, meta entre 1200 kcal (mujeres; 1500 hombres) y 8000 kcal,
     * porcentajes de macros entre 0 y 100 y suma exacta de 100%. Es la base de cálculo de la dieta SMAE.
     */
    public PlanTratamiento guardar(PlanTratamiento plan) {
        if (plan == null || plan.getPaciente() == null) {
            throw new ReglaNegocioException("El plan debe pertenecer a un paciente.");
        }
        // Piso de seguridad propuesto por el nutriólogo: 1500 kcal para hombres y 1200 para mujeres (y sin sexo registrado).
        int piso = plan.getPaciente().getSexo() == Sexo.MASCULINO ? 1500 : 1200;
        if (plan.getMetaKcal() == null || plan.getMetaKcal() < piso || plan.getMetaKcal() > 8000) {
            throw new ReglaNegocioException("La meta calórica debe estar entre " + piso + " y 8000 kcal.");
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
        // Java calcula los gramos de cada macro a partir de la meta y los porcentajes, para no depender de lo que mande la pantalla.
        plan.recalcularMacros();
        // Cada guardado agrega un plan al historial del paciente. Volver a guardar el mismo formulario no
        // reemplaza el anterior, porque los planes alimenticios ya aprobados dependen de su meta.
        plan.setId(null);
        plan.setFecha(null);
        em.persist(plan);
        return plan;
    }

    // Un porcentaje vale si no es nulo y está entre 0 y 100.
    private boolean porcentajeValido(Integer valor) {
        return valor != null && valor >= 0 && valor <= 100;
    }

    /**
     * Elimina un plan por id; si ya no existe no hace nada.
     */
    public void eliminar(Long id) {
        PlanTratamiento p = em.find(PlanTratamiento.class, id);
        if (p != null) {
            em.remove(p);
        }
    }
}
