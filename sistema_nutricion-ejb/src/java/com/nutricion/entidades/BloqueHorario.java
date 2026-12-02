package com.nutricion.entidades;

import java.io.Serializable;
import java.util.Objects;
import javax.persistence.Column;
import javax.persistence.Embeddable;

/** Intervalo de atención dentro de un día laboral, en formato HH:mm (HU-15). */
@Embeddable
public class BloqueHorario implements Serializable {

    private static final long serialVersionUID = 1L;

    @Column(name = "hora_inicio", nullable = false, length = 5)
    private String inicio;

    @Column(name = "hora_fin", nullable = false, length = 5)
    private String fin;

    public BloqueHorario() {
    }

    public BloqueHorario(String inicio, String fin) {
        this.inicio = inicio;
        this.fin = fin;
    }

    public String getInicio() { return inicio; }
    public void setInicio(String inicio) { this.inicio = inicio; }
    public String getFin() { return fin; }
    public void setFin(String fin) { this.fin = fin; }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof BloqueHorario)) {
            return false;
        }
        BloqueHorario otro = (BloqueHorario) o;
        return Objects.equals(inicio, otro.inicio) && Objects.equals(fin, otro.fin);
    }

    @Override
    public int hashCode() { return Objects.hash(inicio, fin); }

    @Override
    public String toString() { return inicio + "–" + fin; }
}
