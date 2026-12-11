package com.reservas.turnoservice.service;

import com.reservas.turnoservice.exception.ConflictoDeNegocioException;
import com.reservas.turnoservice.exception.EntidadNoEncontradaException;
import com.reservas.turnoservice.mapper.HorarioMapper;
import com.reservas.turnoservice.model.dto.HorarioRequestDTO;
import com.reservas.turnoservice.model.entity.Horario;
import com.reservas.turnoservice.model.entity.Recurso;
import com.reservas.turnoservice.repository.HorarioRepository;
import com.reservas.turnoservice.repository.RecursoRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class HorarioService {

    // Fecha usada como "sin cierre" en la consulta de solapamientos (JPQL no admite parámetro nulo en Postgres)
    private static final LocalDate SIN_FECHA_DE_CIERRE = LocalDate.of(9999, 12, 31);
    private static final int MINUTOS_POR_DIA = 24 * 60;
    private static final int MINUTOS_POR_SEMANA = 7 * MINUTOS_POR_DIA;
    private static final Locale ES_AR = Locale.of("es", "AR");

    // DayOfWeek compara por orden de la semana (lunes primero), no alfabéticamente
    private static final Comparator<Horario> POR_DIA_Y_HORA = Comparator
            .comparing(Horario::getDiaSemana)
            .thenComparing(Horario::getHoraInicio)
            .thenComparing(Horario::getVigenteDesde);

    private final HorarioRepository horarioRepository;
    private final RecursoRepository recursoRepository;
    private final HorarioMapper horarioMapper;
    private final Clock clock;

    @Transactional
    public List<Horario> crear(Long recursoId, HorarioRequestDTO dto) {
        Recurso recurso = buscarRecurso(recursoId);
        if (!recurso.isActivo()) {
            throw new ConflictoDeNegocioException(
                    "No se pueden crear horarios en un recurso dado de baja (id " + recursoId + ")");
        }
        if (!recurso.getLocal().isActivo()) {
            throw new ConflictoDeNegocioException(
                    "El local " + recurso.getLocal().getId() + " está dado de baja");
        }

        LocalDate hasta = dto.vigenteHasta() != null ? dto.vigenteHasta() : SIN_FECHA_DE_CIERRE;
        List<Horario> existentes =
                horarioRepository.findConVigenciaEnRango(recursoId, dto.vigenteDesde(), hasta);

        // Un mismo request no puede solaparse consigo mismo: todas sus franjas duran menos de 24 horas
        // y empiezan con 24 horas de diferencia, así que solo hay que comparar con las existentes.
        List<Horario> nuevos = dto.dias().stream()
                .map(dia -> {
                    Horario horario = horarioMapper.toEntity(dto, dia);
                    horario.setRecurso(recurso);
                    return horario;
                })
                .toList();

        for (Horario nuevo : nuevos) {
            for (Horario existente : existentes) {
                if (seSolapan(nuevo, existente)) {
                    throw new ConflictoDeNegocioException(
                            "El horario del " + describir(nuevo) + " se superpone con el horario "
                                    + existente.getId() + " (" + describir(existente) + ")");
                }
            }
        }

        return horarioRepository.saveAll(nuevos).stream().sorted(POR_DIA_Y_HORA).toList();
    }

    @Transactional(readOnly = true)
    public List<Horario> listar(Long recursoId, boolean incluirCerrados) {
        buscarRecurso(recursoId); // 404 si el recurso no existe
        LocalDate hoy = LocalDate.now(clock);
        return horarioRepository.findByRecursoId(recursoId).stream()
                .filter(h -> incluirCerrados || h.getVigenteHasta() == null || !h.getVigenteHasta().isBefore(hoy))
                .sorted(POR_DIA_Y_HORA)
                .toList();
    }

    @Transactional
    public Horario cerrar(Long id, LocalDate fechaCierre) {
        Horario horario = horarioRepository.findById(id)
                .orElseThrow(() -> new EntidadNoEncontradaException("Horario", id));

        LocalDate cierre = fechaCierre != null ? fechaCierre : LocalDate.now(clock);
        if (cierre.isBefore(horario.getVigenteDesde())) {
            throw new ConflictoDeNegocioException("El horario empieza el " + horario.getVigenteDesde()
                    + " y no puede cerrarse el " + cierre);
        }
        if (horario.getVigenteHasta() != null && cierre.isAfter(horario.getVigenteHasta())) {
            throw new ConflictoDeNegocioException(
                    "El horario ya estaba cerrado desde el " + horario.getVigenteHasta());
        }

        horario.setVigenteHasta(cierre); // dirty checking: se persiste al cerrar la transacción
        return horario;
    }

    // ---------- solapamiento ----------

    /**
     * Dos reglas se solapan si sus franjas se pisan dentro de la semana. Se miden en minutos desde el lunes
     * a las 00:00; una franja que cruza la medianoche sigue en el día siguiente, y la del domingo continúa
     * en el lunes, por eso también se compara con la otra desplazada una semana hacia atrás y hacia adelante.
     */
    static boolean seSolapan(Horario a, Horario b) {
        int inicioA = minutoDeLaSemana(a);
        int finA = inicioA + duracionDeLaFranja(a);
        int largoB = duracionDeLaFranja(b);
        for (int desplazamiento : new int[]{-MINUTOS_POR_SEMANA, 0, MINUTOS_POR_SEMANA}) {
            int inicioB = minutoDeLaSemana(b) + desplazamiento;
            if (inicioA < inicioB + largoB && inicioB < finA) {
                return true;
            }
        }
        return false;
    }

    private static int minutoDeLaSemana(Horario h) {
        return (h.getDiaSemana().getValue() - 1) * MINUTOS_POR_DIA
                + h.getHoraInicio().getHour() * 60 + h.getHoraInicio().getMinute();
    }

    private static int duracionDeLaFranja(Horario h) {
        int minutos = (int) Duration.between(h.getHoraInicio(), h.getHoraFin()).toMinutes();
        return minutos > 0 ? minutos : minutos + MINUTOS_POR_DIA; // si es negativa, cruza la medianoche
    }

    private static String describir(Horario h) {
        return h.getDiaSemana().getDisplayName(TextStyle.FULL, ES_AR)
                + " " + h.getHoraInicio() + "-" + h.getHoraFin();
    }

    private Recurso buscarRecurso(Long id) {
        return recursoRepository.findById(id)
                .orElseThrow(() -> new EntidadNoEncontradaException("Recurso", id));
    }
}