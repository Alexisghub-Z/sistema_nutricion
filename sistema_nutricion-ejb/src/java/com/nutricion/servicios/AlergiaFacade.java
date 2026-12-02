package com.nutricion.servicios;

import com.nutricion.entidades.Alergia;
import com.nutricion.entidades.TipoAlergia;
import com.nutricion.util.ReglaNegocioException;
import java.util.List;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

@Stateless
/**
 * Fachada EJB del catálogo de alergias e intolerancias (CRUD heredado de AbstractFacade).
 * Al ser @Stateless, cada método público se ejecuta en una transacción gestionada por el contenedor.
 */
public class AlergiaFacade extends AbstractFacade<Alergia> {

    @PersistenceContext(unitName = "NutricionPU")
    private EntityManager em;

    public AlergiaFacade() {
        super(Alergia.class);
    }

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public List<Alergia> todas() {
        return em.createNamedQuery("Alergia.todas", Alergia.class).getResultList();
    }

    public long contar() {
        return em.createNamedQuery("Alergia.contar", Long.class).getSingleResult();
    }

    /**
     * Crea o actualiza una alergia del catálogo validando nombre obligatorio, longitud máxima y que no esté duplicada.
     */
    public Alergia guardar(Alergia a) {
        if (a == null || a.getNombre() == null || a.getNombre().trim().isEmpty()) {
            throw new ReglaNegocioException("El nombre de la alergia o intolerancia es obligatorio.");
        }
        String nombre = a.getNombre().trim();
        if (nombre.length() > 100) {
            throw new ReglaNegocioException("El nombre no puede superar 100 caracteres.");
        }
        a.setNombre(nombre);
        if (a.getTipo() == null) {
            // Si no se indicó el tipo, se asume alergia (la otra opción es intolerancia).
            a.setTipo(TipoAlergia.ALERGIA);
        }
        // Búsqueda sin distinguir mayúsculas (se compara en minúsculas). Si ya existe con otro id, es un duplicado.
        List<Alergia> existentes = em.createNamedQuery("Alergia.porNombre", Alergia.class)
                .setParameter("nombre", nombre.toLowerCase())
                .getResultList();
        if (!existentes.isEmpty() && !existentes.get(0).getId().equals(a.getId())) {
            throw new ReglaNegocioException("Ya existe en el catálogo: " + nombre + ".");
        }
        // Sin id: alta nueva (persist). Con id: edición (merge).
        if (a.getId() == null) {
            em.persist(a);
            return a;
        }
        return em.merge(a);
    }
}
