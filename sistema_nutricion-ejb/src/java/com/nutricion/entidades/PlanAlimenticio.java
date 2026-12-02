package com.nutricion.entidades;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.persistence.*;

@Entity
@Table(name = "planes_alimenticios")
public class PlanAlimenticio implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "folio_borrador", nullable = false, unique = true, length = 36)
    private String folioBorrador;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tratamiento_id", nullable = false)
    private PlanTratamiento tratamiento;

    @Column(name = "meta_kcal", nullable = false)
    private double metaKcal;

    @Column(name = "meta_proteinas", nullable = false)
    private double metaProteinas;

    @Column(name = "meta_lipidos", nullable = false)
    private double metaLipidos;

    @Column(name = "meta_carbohidratos", nullable = false)
    private double metaCarbohidratos;

    private double kcal;
    private double proteinas;
    private double lipidos;
    private double carbohidratos;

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

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "fecha_aprobacion", nullable = false)
    private Date fechaAprobacion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "aprobado_por", nullable = false)
    private Usuario aprobadoPor;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "fecha_entrega")
    private Date fechaEntrega;

    /** Equivalentes que no cuadran en un borrador de la IA. No se guarda: un plan con discrepancias no se aprueba. */
    @Transient
    private List<String> discrepancias = new ArrayList<>();

    protected PlanAlimenticio() { }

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

    public void registrarDiscrepancias(List<String> nuevas) {
        this.discrepancias = new ArrayList<>(nuevas);
    }

    /** ¿Los alimentos eligen exactamente los equivalentes pedidos? Si no, el plan no se puede aprobar. */
    public boolean isCuadra() { return discrepancias.isEmpty(); }

    public List<String> getDiscrepancias() { return Collections.unmodifiableList(discrepancias); }

    /** ¿Sus alimentos los eligió la IA? */
    public boolean isGeneradaConIa() {
        return porciones.stream().anyMatch(PorcionPlan::isLibre);
    }

    public boolean coincideCon(PlanTratamiento vigente) {
        return tratamiento.getId().equals(vigente.getId())
                && Double.valueOf(metaKcal).equals(vigente.getMetaKcal())
                && Double.valueOf(metaProteinas).equals(vigente.getGramosProteinas())
                && Double.valueOf(metaLipidos).equals(vigente.getGramosLipidos())
                && Double.valueOf(metaCarbohidratos).equals(vigente.getGramosCarbohidratos());
    }

    public void aprobar(PlanTratamiento vigente, Usuario responsable) {
        this.tratamiento = vigente;
        this.aprobadoPor = responsable;
        this.fechaAprobacion = new Date();
    }

    public void entregar() { this.fechaEntrega = new Date(); }

    /** Solo se usa mientras es borrador: los platillos se reemplazan por completo. */
    public void asignarPlatillos(List<PlatilloPlan> nuevos, String ajustes) {
        this.platillos.clear();
        this.platillos.addAll(nuevos);
        String texto = ajustes == null ? "" : ajustes.trim();
        this.ajustesSolicitados = texto.isEmpty() ? null : (texto.length() > 500 ? texto.substring(0, 500) : texto);
    }

    public List<PlatilloPlan> platillosDe(TiempoComida tiempo) {
        return platillos.stream().filter(p -> p.getTiempo() == tiempo).collect(Collectors.toList());
    }

    public boolean isConPlatillos() { return !platillos.isEmpty(); }

    public List<PorcionPlan> porcionesDe(TiempoComida tiempo) {
        return porciones.stream().filter(p -> p.getTiempo() == tiempo).collect(Collectors.toList());
    }

    public static double margenEnergia(double meta) { return meta * 0.05; }
    public static double margenMacro(double meta) { return meta == 0 ? 0 : Math.max(2, meta * 0.10); }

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
