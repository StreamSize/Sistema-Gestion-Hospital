package com.clinica.service;

import com.clinica.dto.CitaRequest;
import com.clinica.entity.Cita;
import com.clinica.entity.Medico;
import com.clinica.entity.Paciente;
import com.clinica.exception.BusinessException;
import com.clinica.repository.CitaRepository;
import com.clinica.repository.FacturaRepository;
import com.clinica.repository.MedicoRepository;
import com.clinica.repository.PacienteRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Lógica del módulo de citas.
 * RF07 / HU05 / RNF08: un mismo profesional NO puede tener dos citas activas
 * cuyos horarios se crucen. Tampoco un mismo paciente.
 */
@Service
public class CitaService {

    public static final String AGENDADA = "Agendada";
    public static final String ASISTIO = "Asistió";
    public static final String CANCELADA = "Cancelada";
    public static final String NO_SE_PRESENTO = "No Se Presentó";

    /** Estados que ocupan el horario del profesional. */
    public static final List<String> ESTADOS_ACTIVOS = List.of(AGENDADA, ASISTIO);
    public static final List<String> ESTADOS_VALIDOS = List.of(AGENDADA, ASISTIO, CANCELADA, NO_SE_PRESENTO);

    /** Horario de atención del hospital. */
    public static final LocalTime HORA_APERTURA = LocalTime.of(7, 0);
    public static final LocalTime HORA_CIERRE = LocalTime.of(21, 0);

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final CitaRepository citaRepository;
    private final PacienteRepository pacienteRepository;
    private final MedicoRepository medicoRepository;
    private final FacturaRepository facturaRepository;

    public CitaService(CitaRepository citaRepository, PacienteRepository pacienteRepository,
                       MedicoRepository medicoRepository, FacturaRepository facturaRepository) {
        this.citaRepository = citaRepository;
        this.pacienteRepository = pacienteRepository;
        this.medicoRepository = medicoRepository;
        this.facturaRepository = facturaRepository;
    }

    // ------------------------------------------------------------------ crear / actualizar

    @Transactional
    public Cita crear(CitaRequest req) {
        validarDatosBasicos(req, true);
        Paciente paciente = pacienteRepository.findById(req.getPacienteId())
                .orElseThrow(() -> BusinessException.notFound("El paciente seleccionado no existe."));
        Medico medico = medicoRepository.findById(req.getMedicoId())
                .orElseThrow(() -> BusinessException.notFound("El profesional seleccionado no existe."));

        verificarDisponibilidadOLanzar(medico.getId(), paciente.getId(), req.getFechaHora(), req.getDuracionMin(), null);

        Cita cita = new Cita();
        cita.setPaciente(paciente);
        cita.setMedico(medico);
        cita.setFechaHora(req.getFechaHora().withSecond(0).withNano(0));
        cita.setDuracionMin(req.getDuracionMin());
        cita.setMotivoConsulta(limpiar(req.getMotivoConsulta()));
        cita.setEstado(AGENDADA);
        cita.setCreatedAt(LocalDateTime.now());
        return citaRepository.save(cita);
    }

    /** Reprogramar (RF09 / HU07): libera el horario anterior y valida el nuevo. */
    @Transactional
    public Cita actualizar(Integer id, CitaRequest req) {
        Cita cita = citaRepository.findById(id)
                .orElseThrow(() -> BusinessException.notFound("La cita no existe."));
        if (!AGENDADA.equals(cita.getEstado())) {
            throw BusinessException.conflict("Solo se pueden modificar citas en estado 'Agendada'.");
        }
        if (req.getPacienteId() == null) req.setPacienteId(cita.getPaciente().getId());
        if (req.getMedicoId() == null) req.setMedicoId(cita.getMedico().getId());
        validarDatosBasicos(req, true);

        Paciente paciente = pacienteRepository.findById(req.getPacienteId())
                .orElseThrow(() -> BusinessException.notFound("El paciente seleccionado no existe."));
        Medico medico = medicoRepository.findById(req.getMedicoId())
                .orElseThrow(() -> BusinessException.notFound("El profesional seleccionado no existe."));

        verificarDisponibilidadOLanzar(medico.getId(), paciente.getId(), req.getFechaHora(), req.getDuracionMin(), id);

        cita.setPaciente(paciente);
        cita.setMedico(medico);
        cita.setFechaHora(req.getFechaHora().withSecond(0).withNano(0));
        cita.setDuracionMin(req.getDuracionMin());
        cita.setMotivoConsulta(limpiar(req.getMotivoConsulta()));
        return citaRepository.save(cita);
    }

    @Transactional
    public Cita cambiarEstado(Integer id, String nuevoEstado) {
        if (nuevoEstado == null || !ESTADOS_VALIDOS.contains(nuevoEstado)) {
            throw BusinessException.badRequest("Estado no válido. Use: " + String.join(", ", ESTADOS_VALIDOS));
        }
        Cita cita = citaRepository.findById(id)
                .orElseThrow(() -> BusinessException.notFound("La cita no existe."));
        String actual = cita.getEstado();
        if (nuevoEstado.equals(actual)) return cita;

        if (!AGENDADA.equals(actual)) {
            throw BusinessException.conflict("La cita ya está en estado '" + actual + "' y no puede cambiarse.");
        }
        if ((CANCELADA.equals(nuevoEstado) || NO_SE_PRESENTO.equals(nuevoEstado))
                && facturaRepository.existsByCitaIdAndEstadoNot(id, FacturaService.ANULADO)) {
            throw BusinessException.conflict("La cita tiene un comprobante emitido. Anule primero el comprobante en Facturación.");
        }
        cita.setEstado(nuevoEstado);
        return citaRepository.save(cita);
    }

    @Transactional
    public void eliminar(Integer id) {
        if (!citaRepository.existsById(id)) throw BusinessException.notFound("La cita no existe.");
        if (facturaRepository.existsByCitaId(id)) {
            throw BusinessException.conflict("No se puede eliminar: la cita tiene comprobantes asociados. Cancélela en su lugar.");
        }
        citaRepository.deleteById(id);
    }

    // ------------------------------------------------------------------ disponibilidad (RF07)

    /**
     * Devuelve las citas activas que se cruzan con el horario propuesto.
     * Dos intervalos [a1,a2) y [b1,b2) se cruzan si a1 < b2 y b1 < a2.
     */
    public List<Cita> buscarConflictosMedico(Integer medicoId, LocalDateTime inicio, int duracion, Integer excluirId) {
        LocalDateTime fin = inicio.plusMinutes(duracion);
        // Se revisa una ventana amplia hacia atrás para captar citas largas que empezaron antes
        List<Cita> candidatas = citaRepository.findActivasMedicoEntre(
                medicoId, ESTADOS_ACTIVOS, inicio.minusHours(12), fin);
        return filtrarCruces(candidatas, inicio, fin, excluirId);
    }

    public List<Cita> buscarConflictosPaciente(Integer pacienteId, LocalDateTime inicio, int duracion, Integer excluirId) {
        LocalDateTime fin = inicio.plusMinutes(duracion);
        List<Cita> candidatas = citaRepository.findActivasPacienteEntre(
                pacienteId, ESTADOS_ACTIVOS, inicio.minusHours(12), fin);
        return filtrarCruces(candidatas, inicio, fin, excluirId);
    }

    private List<Cita> filtrarCruces(List<Cita> candidatas, LocalDateTime inicio, LocalDateTime fin, Integer excluirId) {
        List<Cita> cruces = new ArrayList<>();
        for (Cita c : candidatas) {
            if (excluirId != null && excluirId.equals(c.getId())) continue;
            LocalDateTime cIni = c.getFechaHora();
            LocalDateTime cFin = cIni.plusMinutes(c.getDuracionMin() == null ? 30 : c.getDuracionMin());
            if (inicio.isBefore(cFin) && cIni.isBefore(fin)) cruces.add(c);
        }
        return cruces;
    }

    /** Consulta usada por el frontend para avisar ANTES de guardar. */
    public Map<String, Object> consultarDisponibilidad(Integer medicoId, Integer pacienteId,
                                                       LocalDateTime inicio, Integer duracion, Integer excluirId) {
        int dur = duracion == null ? 30 : duracion;
        Map<String, Object> r = new LinkedHashMap<>();
        List<Cita> crucesMedico = medicoId == null ? List.of() : buscarConflictosMedico(medicoId, inicio, dur, excluirId);
        List<Cita> crucesPaciente = pacienteId == null ? List.of() : buscarConflictosPaciente(pacienteId, inicio, dur, excluirId);

        boolean disponible = crucesMedico.isEmpty() && crucesPaciente.isEmpty();
        r.put("disponible", disponible);
        r.put("mensaje", disponible ? "Horario disponible." : construirMensaje(crucesMedico, crucesPaciente));
        List<Map<String, Object>> conflictos = new ArrayList<>();
        crucesMedico.forEach(c -> conflictos.add(resumen(c, "PROFESIONAL")));
        crucesPaciente.forEach(c -> conflictos.add(resumen(c, "PACIENTE")));
        r.put("conflictos", conflictos);
        if (!disponible && medicoId != null) {
            LocalDateTime sugerido = siguienteHorarioLibre(medicoId, pacienteId, inicio, dur, excluirId);
            r.put("sugerencia", sugerido == null ? null : sugerido.toString());
        }
        return r;
    }

    private void verificarDisponibilidadOLanzar(Integer medicoId, Integer pacienteId,
                                                LocalDateTime inicio, int duracion, Integer excluirId) {
        Map<String, Object> disp = consultarDisponibilidad(medicoId, pacienteId, inicio, duracion, excluirId);
        if (!Boolean.TRUE.equals(disp.get("disponible"))) {
            throw new BusinessException(HttpStatus.CONFLICT, (String) disp.get("mensaje"), disp);
        }
    }

    /** Busca el siguiente bloque libre (cada 15 min) dentro del horario de atención del mismo día. */
    private LocalDateTime siguienteHorarioLibre(Integer medicoId, Integer pacienteId, LocalDateTime desde,
                                                int duracion, Integer excluirId) {
        LocalDateTime t = desde.withSecond(0).withNano(0);
        int resto = t.getMinute() % 15;
        if (resto != 0) t = t.plusMinutes(15 - resto);
        LocalDateTime limite = desde.toLocalDate().atTime(HORA_CIERRE);
        while (!t.plusMinutes(duracion).isAfter(limite)) {
            boolean libreMedico = buscarConflictosMedico(medicoId, t, duracion, excluirId).isEmpty();
            boolean librePaciente = pacienteId == null || buscarConflictosPaciente(pacienteId, t, duracion, excluirId).isEmpty();
            if (libreMedico && librePaciente) return t;
            t = t.plusMinutes(15);
        }
        return null;
    }

    private String construirMensaje(List<Cita> crucesMedico, List<Cita> crucesPaciente) {
        StringBuilder sb = new StringBuilder("Horario no disponible: ");
        if (!crucesMedico.isEmpty()) {
            Cita c = crucesMedico.get(0);
            sb.append(c.getMedico().getUsuario().getNombreCompleto())
              .append(" ya tiene una cita de ").append(rango(c))
              .append(" con ").append(c.getPaciente().getUsuario().getNombreCompleto()).append(". ");
        }
        if (!crucesPaciente.isEmpty()) {
            Cita c = crucesPaciente.get(0);
            sb.append("El paciente ya tiene una cita de ").append(rango(c))
              .append(" con ").append(c.getMedico().getUsuario().getNombreCompleto()).append(".");
        }
        return sb.toString().trim();
    }

    private Map<String, Object> resumen(Cita c, String tipo) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("tipo", tipo);
        m.put("citaId", c.getId());
        m.put("inicio", c.getFechaHora().toString());
        m.put("fin", c.getFechaHora().plusMinutes(c.getDuracionMin() == null ? 30 : c.getDuracionMin()).toString());
        m.put("paciente", c.getPaciente().getUsuario().getNombreCompleto());
        m.put("medico", c.getMedico().getUsuario().getNombreCompleto());
        return m;
    }

    private String rango(Cita c) {
        LocalDateTime fin = c.getFechaHora().plusMinutes(c.getDuracionMin() == null ? 30 : c.getDuracionMin());
        return c.getFechaHora().format(FECHA_HORA) + " a " + fin.format(HORA);
    }

    // ------------------------------------------------------------------ validaciones

    private void validarDatosBasicos(CitaRequest req, boolean exigirFuturo) {
        if (req.getPacienteId() == null) throw BusinessException.badRequest("Seleccione un paciente.");
        if (req.getMedicoId() == null) throw BusinessException.badRequest("Seleccione un profesional.");
        if (req.getFechaHora() == null) throw BusinessException.badRequest("Indique la fecha y hora de la cita.");
        if (req.getDuracionMin() == null) req.setDuracionMin(30);
        if (req.getDuracionMin() < 15 || req.getDuracionMin() > 240) {
            throw BusinessException.badRequest("La duración debe estar entre 15 y 240 minutos.");
        }
        if (exigirFuturo && req.getFechaHora().isBefore(LocalDateTime.now().minusMinutes(5))) {
            throw BusinessException.badRequest("No se puede agendar una cita en una fecha u hora pasada.");
        }
        LocalTime ini = req.getFechaHora().toLocalTime();
        LocalTime fin = ini.plusMinutes(req.getDuracionMin());
        if (ini.isBefore(HORA_APERTURA) || fin.isAfter(HORA_CIERRE) || fin.isBefore(ini)) {
            throw BusinessException.badRequest("La cita debe estar dentro del horario de atención ("
                    + HORA_APERTURA.format(HORA) + " - " + HORA_CIERRE.format(HORA) + ").");
        }
        if (req.getMotivoConsulta() != null && req.getMotivoConsulta().length() > 500) {
            throw BusinessException.badRequest("El motivo de consulta no puede superar 500 caracteres.");
        }
    }

    private String limpiar(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
