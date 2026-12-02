package com.nutricion.servicios;

import java.util.List;
import javax.persistence.EntityManager;
import javax.persistence.criteria.CriteriaQuery;

/**
 * Operaciones CRUD comunes (mismo patrón que genera NetBeans en
 * "Session Beans For Entity Classes").
 */
public abstract class AbstractFacade<T> {

    // Clase de la entidad que maneja la fachada concreta (Paciente, Cita, ...); la usan find y las consultas Criteria.
    private final Class<T> entityClass;

    protected AbstractFacade(Class<T> entityClass) {
        this.entityClass = entityClass;
    }

    // Cada fachada concreta entrega su EntityManager inyectado con @PersistenceContext (patrón Template Method).
    protected abstract EntityManager getEntityManager();

    /** Inserta una entidad nueva (INSERT al confirmar la transacción). */
    public void create(T entity) {
        getEntityManager().persist(entity);
    }

    /** Actualiza una entidad: merge copia el objeto desconectado sobre el gestionado y devuelve este último. */
    public T edit(T entity) {
        return getEntityManager().merge(entity);
    }

    /** Elimina una entidad; primero se hace merge porque remove solo acepta entidades gestionadas. */
    public void remove(T entity) {
        getEntityManager().remove(getEntityManager().merge(entity));
    }

    /** Busca por llave primaria; devuelve null si el id es null o no existe. */
    public T find(Object id) {
        return id == null ? null : getEntityManager().find(entityClass, id);
    }

    /** Todas las filas de la entidad, usando la API Criteria (equivale a SELECT e FROM Entidad e). */
    public List<T> findAll() {
        CriteriaQuery<T> cq = getEntityManager().getCriteriaBuilder().createQuery(entityClass);
        cq.select(cq.from(entityClass));
        return getEntityManager().createQuery(cq).getResultList();
    }

    /** Cuántas filas tiene la entidad (SELECT COUNT). */
    public int count() {
        CriteriaQuery<Long> cq = getEntityManager().getCriteriaBuilder().createQuery(Long.class);
        cq.select(getEntityManager().getCriteriaBuilder().count(cq.from(entityClass)));
        return getEntityManager().createQuery(cq).getSingleResult().intValue();
    }
}
