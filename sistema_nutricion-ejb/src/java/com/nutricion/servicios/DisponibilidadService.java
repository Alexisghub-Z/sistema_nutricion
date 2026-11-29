package com.nutricion.servicios;

import com.nutricion.entidades.Cita;
import com.nutricion.entidades.BloqueHorario;
import com.nutricion.entidades.BloqueoCalendario;
import com.nutricion.entidades.ConfiguracionAgenda;
import com.nutricion.entidades.Consultorio;
import com.nutricion.entidades.HorarioLaboral;
import com.nutricion.util.ReglaNegocioException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.LockModeType;
import javax.persistence.PersistenceContext;

@Stateless
public class DisponibilidadService {

    @PersistenceContext(unitName = "NutricionPU")
    private EntityManager em;

    public ConfiguracionAgenda obtenerConfiguracion(Consultorio consultorio) {
        return em.createQuery("SELECT c FROM ConfiguracionAgenda c WHERE c.consultorio = :consultorio ORDER BY c.id",
                ConfiguracionAgenda.class)
                .setParameter("consultorio", consultorio).setMaxResults(1)
                .getResultStream().findFirst().orElseGet(ConfiguracionAgenda::new);
    }

    public void guardar(Consultorio consultorio, ConfiguracionAgenda cfg, List<HorarioLaboral> horarios) {
        if (cfg == null) {
            throw new ReglaNegocioException("Configuración inválida.");
        }
        if (cfg.getDuracionConsultaMin() < 15 || cfg.getDuracionConsultaMin() > 180) {
            throw new ReglaNegocioException("La duración de consulta debe estar entre 15 y 180 minutos.");
        }
        if (cfg.getAnticipacionMinimaHoras() < 0 || cfg.getAnticipacionMinimaHoras() > 168) {
            throw new ReglaNegocioException("La anticipación mínima debe estar entre 0 y 168 horas.");
        }
        int minutosRecordatorio = cfg.getMinutosRecordatorioNutriologo();
        if (minutosRecordatorio < ConfiguracionAgenda.MIN_RECORDATORIO
                || minutosRecordatorio > ConfiguracionAgenda.MAX_RECORDATORIO) {
            throw new ReglaNegocioException("El aviso de consulta debe configurarse entre "
                    + ConfiguracionAgenda.MIN_RECORDATORIO + " y " + ConfiguracionAgenda.MAX_RECORDATORIO + " minutos.");
        }
        if (cfg.getDiasPacienteActivo() < 7 || cfg.getDiasPacienteActivo() > 365) {
            throw new ReglaNegocioException("Los días para paciente activo deben estar entre 7 y 365.");
        }
        if (cfg.getMinutosExpiracionApartado() < 1 || cfg.getMinutosExpiracionApartado() > 1440) {
            throw new ReglaNegocioException("La expiración debe estar entre 1 y 1440 minutos.");
        }
        if (consultorio == null || em.find(Consultorio.class, consultorio.getId(), LockModeType.PESSIMISTIC_WRITE) == null) {
            throw new ReglaNegocioException("Selecciona un consultorio.");
        }
        ConfiguracionAgenda actual = obtenerConfiguracion(consultorio);
        actual.setDuracionConsultaMin(cfg.getDuracionConsultaMin());
        actual.setAnticipacionMinimaHoras(cfg.getAnticipacionMinimaHoras());
        actual.setMinutosRecordatorioNutriologo(minutosRecordatorio);
        actual.setMinutosExpiracionApartado(cfg.getMinutosExpiracionApartado());
        actual.setDiasPacienteActivo(cfg.getDiasPacienteActivo());
        actual.setConsultorio(consultorio);
        if (actual.getId() == null) {
            em.persist(actual);
        }
        for (HorarioLaboral h : horarios) {
            if (h.getDiaSemana() < 1 || h.getDiaSemana() > 7) {
                throw new ReglaNegocioException("Día de la semana inválido.");
            }
            List<BloqueHorario> normalizados = normalizarBloques(h.getNombreDia(), h.getBloquesVigentes());
            HorarioLaboral actualDia = horarioDelDia(h.getDiaSemana(), consultorio);
            actualDia.reemplazarBloques(normalizados);
            if (actualDia.getId() == null) {
                actualDia.setConsultorio(consultorio);
                em.persist(actualDia);
            }
        }
    }

    /** Máximo de bloques de atención por día. */
    static final int MAX_BLOQUES_DIA = 12;

    /**
     * Valida y ordena los bloques de un día (HU-15). Cada bloque usa HH:mm con fin posterior al inicio;
     * los bloques no se pueden encimar y los que se tocan se unen en uno solo.
     */
    static List<BloqueHorario> normalizarBloques(String nombreDia, List<BloqueHorario> bloques) {
        List<int[]> minutos = new ArrayList<>();
        for (BloqueHorario b : bloques) {
            int ini = aMinutos(b.getInicio() == null ? null : b.getInicio().trim());
            int fin = aMinutos(b.getFin() == null ? null : b.getFin().trim());
            if (ini < 0 || fin < 0 || fin <= ini) {
                throw new ReglaNegocioException("Bloque inválido el " + nombreDia.toLowerCase(java.util.Locale.ROOT)
                        + " (" + b.getInicio() + "–" + b.getFin() + "): usa HH:mm y una hora de fin posterior.");
            }
            minutos.add(new int[]{ini, fin});
        }
        minutos.sort((a, b) -> Integer.compare(a[0], b[0]));
        List<int[]> unidos = new ArrayList<>();
        for (int[] actual : minutos) {
            int[] previo = unidos.isEmpty() ? null : unidos.get(unidos.size() - 1);
            if (previo != null && actual[0] < previo[1]) {
                throw new ReglaNegocioException("Los bloques del " + nombreDia.toLowerCase(java.util.Locale.ROOT)
                        + " se enciman (" + aTexto(previo[0]) + "–" + aTexto(previo[1]) + " y "
                        + aTexto(actual[0]) + "–" + aTexto(actual[1]) + ").");
            }
            if (previo != null && actual[0] == previo[1]) {
                previo[1] = actual[1];
            } else {
                unidos.add(actual);
            }
        }
        if (unidos.size() > MAX_BLOQUES_DIA) {
            throw new ReglaNegocioException("El " + nombreDia.toLowerCase(java.util.Locale.ROOT)
                    + " admite hasta " + MAX_BLOQUES_DIA + " bloques.");
        }
        List<BloqueHorario> resultado = new ArrayList<>(unidos.size());
        for (int[] u : unidos) {
            resultado.add(new BloqueHorario(aTexto(u[0]), aTexto(u[1])));
        }
        return resultado;
    }

    /** Bloques vigentes del día en minutos desde medianoche: {inicio, fin}. */
    static List<int[]> bloques(HorarioLaboral h) {
        List<int[]> lista = new ArrayList<>();
        for (BloqueHorario b : h.getBloquesVigentes()) {
            int ini = aMinutos(b.getInicio());
            int fin = aMinutos(b.getFin());
            if (ini >= 0 && fin > ini) {
                lista.add(new int[]{ini, fin});
            }
        }
        return lista;
    }

    private static String aTexto(int minutos) {
        return String.format("%02d:%02d", minutos / 60, minutos % 60);
    }

    public List<HorarioLaboral> listarHorarios(Consultorio consultorio) {
        List<HorarioLaboral> guardados = em.createNamedQuery("HorarioLaboral.todos", HorarioLaboral.class)
                .setParameter("consultorio", consultorio).getResultList();
        List<HorarioLaboral> semana = new ArrayList<>(7);
        for (int dia = 1; dia <= 7; dia++) {
            semana.add(horarioPredeterminado(dia));
        }
        for (HorarioLaboral h : guardados) {
            semana.set(h.getDiaSemana() - 1, h);
        }
        return semana;
    }

    private HorarioLaboral horarioDelDia(int dia, Consultorio consultorio) {
        return em.createNamedQuery("HorarioLaboral.porDia", HorarioLaboral.class)
                .setParameter("dia", dia).setParameter("consultorio", consultorio).setMaxResults(1)
                .getResultStream().findFirst().orElseGet(() -> horarioPredeterminado(dia));
    }

    private HorarioLaboral horarioPredeterminado(int dia) {
        return new HorarioLaboral(dia, "09:00", "19:00", dia != 7);
    }

    public void validarDentroDeHorario(Date inicio, int duracionMin, Consultorio consultorio) {
        HorarioLaboral h = horarioDelDia(diaSemanaIso(inicio), consultorio);
        if (bloques(h).isEmpty()) {
            throw new ReglaNegocioException("El consultorio no labora ese día de la semana.");
        }
        Calendar cal = Calendar.getInstance();
        cal.setTime(inicio);
        int iniCita = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);
        if (!citaDentroDeBloques(h, iniCita, duracionMin)) {
            throw new ReglaNegocioException("El horario de atención para " + h.getNombreDia()
                    + " es " + h.getDescripcionBloques() + ".");
        }
    }

    /** La cita debe caber completa dentro de uno de los bloques del día. */
    static boolean citaDentroDeBloques(HorarioLaboral h, int iniCita, int duracionMin) {
        int finCita = iniCita + duracionMin;
        for (int[] bloque : bloques(h)) {
            if (iniCita >= bloque[0] && finCita <= bloque[1]) {
                return true;
            }
        }
        return false;
    }

    /** Calcula los horarios libres reales de un día para reservación en línea (HU-15, HU-19). */
    // Las lecturas de disponibilidad y las escrituras usan las mismas citas activas.
    public List<Cita> citasQueOcupan(Date desde, Date hasta, Consultorio consultorio) {
        return em.createNamedQuery("Cita.choques", Cita.class)
                .setParameter("desde", Fechas.sumarMinutos(desde, -180)).setParameter("hasta", hasta)
                .setParameter("consultorio", consultorio).getResultList();
    }

    public List<BloqueoCalendario> bloqueos(Date desde, Date hasta, Consultorio consultorio) {
        return em.createQuery("SELECT b FROM BloqueoCalendario b WHERE b.consultorio = :consultorio "
                + "AND b.inicio < :hasta AND b.fin > :desde ORDER BY b.inicio", BloqueoCalendario.class)
                .setParameter("consultorio", consultorio).setParameter("desde", desde)
                .setParameter("hasta", hasta).getResultList();
    }

    public List<Date> slotsDisponibles(Date dia, Consultorio consultorio) {
        List<Date> libres = new ArrayList<>();
        if (dia == null || consultorio == null || !consultorio.isActivo()) {
            return libres;
        }
        HorarioLaboral h = horarioDelDia(diaSemanaIso(dia), consultorio);
        if (bloques(h).isEmpty()) {
            return libres;
        }
        ConfiguracionAgenda cfg = obtenerConfiguracion(consultorio);
        int duracion = cfg.getDuracionConsultaMin();

        Date inicioDia = Fechas.inicioDelDia(dia);
        Date finDia = Fechas.sumarDias(inicioDia, 1);
        List<Cita> ocupadas = citasQueOcupan(inicioDia, finDia, consultorio);
        List<BloqueoCalendario> bloqueos = bloqueos(inicioDia, finDia, consultorio);

        Date limiteMinimo = Fechas.sumarMinutos(new Date(), cfg.getAnticipacionMinimaHoras() * 60);

        for (int min : inicioDeTurnos(h, duracion)) {
            Date slotInicio = Fechas.sumarMinutos(inicioDia, min);
            Date slotFin = Fechas.sumarMinutos(slotInicio, duracion);
            if (slotInicio.before(limiteMinimo)) {
                continue;
            }
            boolean choca = false;
            for (Cita c : ocupadas) {
                Date cInicio = c.getFechaHora();
                Date cFin = Fechas.sumarMinutos(cInicio, c.getDuracionMinutos());
                if (slotInicio.before(cFin) && slotFin.after(cInicio)) {
                    choca = true;
                    break;
                }
            }
            if (!choca && bloqueos.stream().noneMatch(bloqueo -> bloqueo.coincide(slotInicio, slotFin))) {
                libres.add(slotInicio);
            }
        }
        return libres;
    }

    /** Minutos de inicio de cada turno que cabe completo en alguno de los bloques del día. */
    static List<Integer> inicioDeTurnos(HorarioLaboral h, int duracion) {
        List<Integer> inicios = new ArrayList<>();
        for (int[] bloque : bloques(h)) {
            for (int min = bloque[0]; min + duracion <= bloque[1]; min += duracion) {
                inicios.add(min);
            }
        }
        return inicios;
    }

    private static int diaSemanaIso(Date fecha) {
        Calendar c = Calendar.getInstance();
        c.setTime(fecha);
        int dow = c.get(Calendar.DAY_OF_WEEK); // 1=Dom, 2=Lun ... 7=Sab
        return dow == Calendar.SUNDAY ? 7 : dow - 1;
    }

    private static int aMinutos(String hhmm) {
        if (hhmm == null || !hhmm.matches("\\d{2}:\\d{2}")) {
            return -1;
        }
        String[] p = hhmm.split(":");
        int h = Integer.parseInt(p[0]);
        int m = Integer.parseInt(p[1]);
        if (h < 0 || h > 23 || m < 0 || m > 59) {
            return -1;
        }
        return h * 60 + m;
    }
}
