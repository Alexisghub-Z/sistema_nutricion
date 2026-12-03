package com.nutricion.entidades;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.persistence.*;

/**
 * Plan alimenticio aprobado para un plan de tratamiento: porciones por tiempo de comida (sistema de
 * equivalentes SMAE), platillos opcionales propuestos por la IA y los totales de energía y
 * macronutrientes. Primero se arma como borrador; solo se guarda cuando el nutriólogo lo aprueba y los
 * equivalentes cuadran con la meta.
 */
@Entity
@Table(name = "planes_alimenticios")
public class PlanAlimenticio implements Serializable {

    private static final long serialVersionUID = 1L;

    // Llave primaria autoincremental: la genera MySQL al insertar (estrategia IDENTITY).
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Identificador aleatorio (UUID) del borrador; permite referirse a él antes de que tenga id en la
    // base.
    @Column(name = "folio_borrador", nullable = false, unique = true, length = 36)
    private String folioBorrador;

    // Plan de tratamiento del que salen las metas (obligatorio).
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tratamiento_id", nullable = false)
    private PlanTratamiento tratamiento;

    // Metas copiadas del tratamiento al crear el borrador: si después cambia el tratamiento, se detecta
    // con coincideCon().
    @Column(name = "meta_kcal", nullable = false)
    private double metaKcal;

    @Column(name = "meta_proteinas", nullable = false)
    private double metaProteinas;

    @Column(name = "meta_lipidos", nullable = false)
    private double metaLipidos;

    @Column(name = "meta_carbohidratos", nullable = false)
    private double metaCarbohidratos;

    // Totales reales que suman las porciones elegidas.
    private double kcal;
    private double proteinas;
    private double lipidos;
    private double carbohidratos;

    // @ElementCollection con @OrderColumn: las porciones se guardan en porciones_plan conservando su orden
    // mediante la columna posicion.
    @ElementCollection
    @CollectionTable(name = "porciones_plan", joinColumns = @JoinColumn(name = "plan_id", nullable = false))
    @OrderColumn(name = "posicion", nullable = false)
    private List<PorcionPlan> porciones = new ArrayList<>();

    /** Platillos propuestos por la IA a partir de las porciones; vacío si no se pidieron. */
    @ElementCollection
    @CollectionTable(name = "platillos_plan", joinColumns = @JoinColumn(name = "plan_id", nullable = false))
    @OrderColumn(name = "posicion", nullable = false)
    private List<PlatilloPlan> platillos = new ArrayList<>();

    /** Ajustes en lenguaje natural que pidió el nutriólogo para llegar a este borrador. */
    @Column(name = "ajustes_solicitados", length = 500)
    private String ajustesSolicitados;

    // Quién y cuándo aprobó el plan; ambos son obligatorios porque solo se guardan planes aprobados.
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "fecha_aprobacion", nullable = false)
    private Date fechaAprobacion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "aprobado_por", nullable = false)
    private Usuario aprobadoPor;

    // Momento en que se entregó el plan al paciente; nulo si aún no se entrega.
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "fecha_entrega")
    private Date fechaEntrega;

    /** Equivalentes que no cuadran en un borrador de la IA. No se guarda: un plan con discrepancias no se aprueba. */
    // @Transient: este campo no es una columna de la base; solo existe en memoria.
    @Transient
    private List<String> discrepancias = new ArrayList<>();

    // Constructor vacío exigido por JPA.
    protected PlanAlimenticio() { }

    // Crea un borrador con un folio nuevo y copia las metas del tratamiento en ese momento.
    public PlanAlimenticio(PlanTratamiento tratamiento, List<PorcionPlan> porciones,
            double kcal, double proteinas, double lipidos, double carbohidratos) {
        this.folioBorrador = UUID.randomUUID().toString();
        this.tratamiento = tratamiento;
        this.metaKcal = tratamiento.getMetaKcal();
        this.metaProteinas = tratamiento.getGramosProteinas();
        this.metaLipidos = tratamiento.getGramosLipidos();
        this.metaCarbohidratos = tratamiento.getGramosCarbohidratos();
        this.kcal = kcal;
        this.proteinas = proteinas;
        this.lipidos = lipidos;
        this.carbohidratos = carbohidratos;
        this.porciones.addAll(porciones);
    }

    /** Un borrador nuevo con la misma meta y tratamiento pero con otras porciones (por ejemplo las que eligió la IA). */
    public PlanAlimenticio conPorciones(List<PorcionPlan> nuevas, double kcal, double proteinas,
            double lipidos, double carbohidratos) {
        return new PlanAlimenticio(tratamiento, nuevas, kcal, proteinas, lipidos, carbohidratos);
    }

    // Guarda una copia de la lista de discrepancias detectadas al revisar el borrador.
    public void registrarDiscrepancias(List<String> nuevas) {
        this.discrepancias = new ArrayList<>(nuevas);
    }

    /** ¿Los alimentos eligen exactamente los equivalentes pedidos? Si no, el plan no se puede aprobar. */
    public boolean isCuadra() { return discrepancias.isEmpty(); }

    // Lista de solo lectura para que no se modifique desde fuera.
    public List<String> getDiscrepancias() { return Collections.unmodifiableList(discrepancias); }

    /** ¿Sus alimentos los eligió la IA? */
    public boolean isGeneradaConIa() {
        // Basta una porción con prefijo LIBRE_ para saber que intervino la IA.
        return porciones.stream().anyMatch(PorcionPlan::isLibre);
    }

    /**
     * Comprueba que el borrador corresponda al tratamiento vigente: mismo tratamiento y mismas metas.
     * Evita aprobar un plan calculado con metas que ya cambiaron.
     */
    public boolean coincideCon(PlanTratamiento vigente) {
        return tratamiento.getId().equals(vigente.getId())
                && Double.valueOf(metaKcal).equals(vigente.getMetaKcal())
                && Double.valueOf(metaProteinas).equals(vigente.getGramosProteinas())
                && Double.valueOf(metaLipidos).equals(vigente.getGramosLipidos())
                && Double.valueOf(metaCarbohidratos).equals(vigente.getGramosCarbohidratos());
    }

    /** Aprueba el plan: registra al responsable y la fecha de aprobación. */
    public void aprobar(PlanTratamiento vigente, Usuario responsable) {
        this.tratamiento = vigente;
        this.aprobadoPor = responsable;
        this.fechaAprobacion = new Date();
    }

    // Marca el plan como entregado en este momento.
    public void entregar() { this.fechaEntrega = new Date(); }

    /** Solo se usa mientras es borrador: los platillos se reemplazan por completo. */
    public void asignarPlatillos(List<PlatilloPlan> nuevos, String ajustes) {
        this.platillos.clear();
        this.platillos.addAll(nuevos);
        // Normaliza los ajustes: vacío se guarda como nulo y el texto se recorta a 500 caracteres, el tamaño
        // de la columna.
        String texto = ajustes == null ? "" : ajustes.trim();
        this.ajustesSolicitados = texto.isEmpty() ? null : (texto.length() > 500 ? texto.substring(0, 500) : texto);
    }

    // Platillos de un tiempo de comida (desayuno, comida, etc.), filtrados con streams.
    public List<PlatilloPlan> platillosDe(TiempoComida tiempo) {
        return platillos.stream().filter(p -> p.getTiempo() == tiempo).collect(Collectors.toList());
    }

    public boolean isConPlatillos() { return !platillos.isEmpty(); }

    // Porciones de un tiempo de comida.
    public List<PorcionPlan> porcionesDe(TiempoComida tiempo) {
        return porciones.stream().filter(p -> p.getTiempo() == tiempo).collect(Collectors.toList());
    }

    // Tolerancias para considerar que el plan cuadra: 5 % en energía y 5 % en cada macronutriente, con un
    // mínimo de 2 g (si la meta es 0, no hay margen). El 5 % en macros lo propuso el nutriólogo.
    public static double margenEnergia(double meta) { return meta * 0.05; }
    public static double margenMacro(double meta) { return meta == 0 ? 0 : Math.max(2, meta * 0.05); }

    // Getters: los márgenes se calculan al vuelo y las listas se devuelven de solo lectura.
    public Long getId() { return id; }
    public String getFolioBorrador() { return folioBorrador; }
    public double getMetaKcal() { return metaKcal; }
    public double getMetaProteinas() { return metaProteinas; }
    public double getMetaLipidos() { return metaLipidos; }
    public double getMetaCarbohidratos() { return metaCarbohidratos; }
    public double getMargenKcal() { return margenEnergia(metaKcal); }
    public double getMargenProteinas() { return margenMacro(metaProteinas); }
    public double getMargenLipidos() { return margenMacro(metaLipidos); }
    public double getMargenCarbohidratos() { return margenMacro(metaCarbohidratos); }
    public double getKcal() { return kcal; }
    public double getProteinas() { return proteinas; }
    public double getLipidos() { return lipidos; }
    public double getCarbohidratos() { return carbohidratos; }
    public List<PorcionPlan> getPorciones() { return Collections.unmodifiableList(porciones); }
    public List<PlatilloPlan> getPlatillos() { return Collections.unmodifiableList(platillos); }
    public String getAjustesSolicitados() { return ajustesSolicitados; }
    public Date getFechaAprobacion() { return fechaAprobacion; }
    public Date getFechaEntrega() { return fechaEntrega; }
}
