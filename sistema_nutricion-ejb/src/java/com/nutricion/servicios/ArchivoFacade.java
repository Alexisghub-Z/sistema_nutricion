package com.nutricion.servicios;

import com.nutricion.entidades.ArchivoAdjunto;
import com.nutricion.entidades.CategoriaArchivo;
import com.nutricion.entidades.Paciente;
import com.nutricion.entidades.Rol;
import com.nutricion.util.AlmacenArchivos;
import com.nutricion.util.ReglaNegocioException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.annotation.Resource;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.LockModeType;
import javax.persistence.PersistenceContext;
import javax.transaction.Status;
import javax.transaction.Synchronization;
import javax.transaction.TransactionSynchronizationRegistry;

/**
 * Fachada de archivos adjuntos del expediente (estudios, fotos de progreso, etc.).
 * Los metadatos se guardan en la base de datos y el contenido en disco con un nombre aleatorio (UUID).
 * Solo usuarios clínicos (ADMIN o NUTRIOLOGO) del mismo consultorio pueden ver o subir archivos.
 * <p>
 * Punto clave: la base y el disco no comparten transacción, por eso se registra una sincronización JTA que
 * borra el archivo del disco solo cuando la transacción termina en el estado esperado (ver limpiarAlFinalizar).
 */
@Stateless
public class ArchivoFacade extends AbstractFacade<ArchivoAdjunto> {

    @PersistenceContext(unitName = "NutricionPU")
    private EntityManager em;

    @Resource(lookup = "java:comp/TransactionSynchronizationRegistry")
    // Registro de JTA que permite ejecutar código cuando la transacción actual se confirma o se revierte.
    private TransactionSynchronizationRegistry transacciones;

    public ArchivoFacade() {
        super(ArchivoAdjunto.class);
    }

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    /** Lista los adjuntos de un paciente del consultorio, más recientes primero. */
    public List<ArchivoAdjunto> porExpediente(Long paciente, Long consultorio, Rol rol) {
        validarAcceso(consultorio, rol);
        return metadatosDelPaciente(paciente, consultorio);
    }

    /** Devuelve el adjunto solo si pertenece al consultorio del usuario; si no, null (no se puede descargar el de otro). */
    public ArchivoAdjunto paraDescarga(Long id, Long consultorio, Rol rol) {
        validarAcceso(consultorio, rol);
        return em.createQuery("SELECT a FROM ArchivoAdjunto a WHERE a.id = :id AND a.consultorio.id = :consultorio", ArchivoAdjunto.class)
                .setParameter("id", id).setParameter("consultorio", consultorio)
                .getResultStream().findFirst().orElse(null);
    }

    public void guardar(Long pacienteId, Long consultorio, Rol rol, CategoriaArchivo categoria,
            Date fechaFoto, String nombreOriginal, long tamano, InputStream datos) throws IOException {
        validarAcceso(consultorio, rol);
        if (categoria == null) {
            throw new ReglaNegocioException("Selecciona la categoría del adjunto.");
        }

        // Las fotos de progreso llevan fecha (hoy por defecto) y no puede ser futura.
        Date fechaProgreso = null;
        if (categoria == CategoriaArchivo.FOTO_PROGRESO) {
            LocalDate hoy = LocalDate.now();
            LocalDate fecha = fechaFoto == null ? hoy : new java.sql.Date(fechaFoto.getTime()).toLocalDate();
            if (fecha.isAfter(hoy)) {
                throw new ReglaNegocioException("La fecha de la foto no puede ser futura.");
            }
            fechaProgreso = java.sql.Date.valueOf(fecha);
        }

        // Bloqueo de lectura del paciente: evita que lo eliminen mientras se sube su archivo.
        Paciente paciente = em.createQuery("SELECT p FROM Paciente p WHERE p.id = :paciente AND p.consultorio.id = :consultorio", Paciente.class)
                .setParameter("paciente", pacienteId).setParameter("consultorio", consultorio)
                .setLockMode(LockModeType.PESSIMISTIC_READ)
                .getResultStream().findFirst().orElse(null);
        if (paciente == null) {
            throw new ReglaNegocioException("El expediente no pertenece a este consultorio.");
        }

        // Se valida el nombre y el contenido (tipo y tamaño); en disco se guarda con un UUID, nunca con el nombre del usuario.
        String nombre = AlmacenArchivos.nombreValido(nombreOriginal);
        String clave = UUID.randomUUID().toString();
        Path destino = AlmacenArchivos.ubicacion(clave);
        String mime = AlmacenArchivos.guardar(destino, nombre, datos, tamano, categoria == CategoriaArchivo.FOTO_PROGRESO);
        try {
            // Si la transacción se revierte, el archivo ya escrito se borra para no dejar basura en disco.
            limpiarAlFinalizar(Collections.singletonList(destino), Status.STATUS_ROLLEDBACK);
        } catch (RuntimeException e) {
            AlmacenArchivos.borrar(destino);
            throw e;
        }
        em.persist(new ArchivoAdjunto(paciente, categoria, nombre, clave, mime, tamano, fechaProgreso));
    }

    /** Se ejecuta dentro de la misma transacción que elimina al paciente. */
    public void eliminarDelPaciente(Paciente paciente) {
        List<ArchivoAdjunto> adjuntos = metadatosDelPaciente(paciente.getId(), paciente.getConsultorio().getId());
        if (adjuntos.isEmpty()) {
            return;
        }
        List<Path> rutas = adjuntos.stream().map(a -> AlmacenArchivos.ubicacion(a.getRutaDisco()))
                .collect(Collectors.toList());
        // El archivo físico se borra solo si la eliminación se confirma (COMMITTED); si se revierte, se conserva.
        adjuntos.forEach(em::remove);
        limpiarAlFinalizar(rutas, Status.STATUS_COMMITTED);
    }

    private List<ArchivoAdjunto> metadatosDelPaciente(Long paciente, Long consultorio) {
        return em.createQuery("SELECT a FROM ArchivoAdjunto a WHERE a.paciente.id = :paciente "
                + "AND a.consultorio.id = :consultorio ORDER BY a.fechaCarga DESC, a.id DESC", ArchivoAdjunto.class)
                .setParameter("paciente", paciente).setParameter("consultorio", consultorio).getResultList();
    }

    /** Regla de seguridad: recepción no tiene acceso a archivos clínicos. */
    private void validarAcceso(Long consultorio, Rol rol) {
        if (consultorio == null || (rol != Rol.ADMIN && rol != Rol.NUTRIOLOGO)) {
            throw new ReglaNegocioException("El acceso a archivos requiere un usuario clínico.");
        }
    }

    /** Programa el borrado de los archivos en disco para cuando la transacción termine con el estado indicado. */
    private void limpiarAlFinalizar(List<Path> rutas, int estadoEsperado) {
        transacciones.registerInterposedSynchronization(new Synchronization() {
            @Override
            public void beforeCompletion() {
            }

            @Override
            public void afterCompletion(int estado) {
                if (estado == estadoEsperado) {
                    rutas.forEach(AlmacenArchivos::borrar);
                }
            }
        });
    }
}
