package com.reservas.turnoservice.service;

import com.reservas.turnoservice.exception.EntidadNoEncontradaException;
import com.reservas.turnoservice.model.dto.TurnoLibreDTO;
import com.reservas.turnoservice.model.entity.Horario;
import com.reservas.turnoservice.model.entity.Recurso;
import com.reservas.turnoservice.model.entity.Turno;
import com.reservas.turnoservice.model.enums.EstadoTurno;
import com.reservas.turnoservice.repository.HorarioRepository;
import com.reservas.turnoservice.repository.RecursoRepository;
import com.reservas.turnoservice.repository.TurnoRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DisponibilidadService {

    private static final int MINUTOS_POR_DIA = 24 * 60;

    // La misma regla que el constraint de la base, expresada una sola vez en el enum
    private static final List<EstadoTurno> ESTADOS_QUE_OCUPAN = Arrays.stream(EstadoTurno.values())
            .filter(EstadoTurno::bloqueaHorario)
            .toList();

    private final RecursoRepository recursoRepository;
    private final HorarioRepository horarioRepository;
    private final TurnoRepository turnoRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<TurnoLibreDTO> turnosLibres(Long recursoId, LocalDate fecha) {
        Recurso recurso = recursoRepository.findById(recursoId)
                .orElseThrow(() -> new EntidadNoEncontradaException("Recurso", recursoId));

        // Un recurso o local dado de baja no se ofrece: no hay turnos libres, pero tampoco es un error
        if (!recurso.isActivo() || !recurso.getLocal().isActivo()) {
            return List.of();
        }

        // Los turnos de una franja que cruza la medianoche pertenecen a la jornada del día en que empieza
        List<TurnoLibreDTO> candidatos = horarioRepository
                .findVigentesEnFecha(recursoId, fecha.getDayOfWeek(), fecha).stream()
                .flatMap(horario -> generarTurnos(horario, fecha).stream())
                .sorted(Comparator.comparing(TurnoLibreDTO::inicio))
                .toList();
        if (candidatos.isEmpty()) {
            return List.of();
        }

        LocalDateTime desde = candidatos.getFirst().inicio();
        LocalDateTime hasta = candidatos.stream().map(TurnoLibreDTO::fin).max(Comparator.naturalOrder()).orElseThrow();
        List<Turno> ocupados = turnoRepository.findEnRangoConEstado(recursoId, ESTADOS_QUE_OCUPAN, desde, hasta);

        LocalDateTime ahora = LocalDateTime.now(clock);
        return candidatos.stream()
                .filter(turno -> turno.inicio().isAfter(ahora)) // los que ya empezaron no se ofrecen
                .filter(turno -> ocupados.stream().noneMatch(reservado -> seSolapan(turno, reservado)))
                .toList();
    }

    /** Parte la franja de un horario en turnos de su duración, empezando por la hora de inicio. */
    static List<TurnoLibreDTO> generarTurnos(Horario horario, LocalDate fecha) {
        LocalDateTime inicioFranja = fecha.atTime(horario.getHoraInicio());
        int franja = (int) Duration.between(horario.getHoraInicio(), horario.getHoraFin()).toMinutes();
        if (franja <= 0) {
            franja += MINUTOS_POR_DIA; // la franja cruza la medianoche
        }

        int duracion = horario.getDuracionMinutos();
        List<TurnoLibreDTO> turnos = new ArrayList<>();
        for (int minuto = 0; minuto + duracion <= franja; minuto += duracion) {
            LocalDateTime inicio = inicioFranja.plusMinutes(minuto);
            turnos.add(new TurnoLibreDTO(inicio, inicio.plusMinutes(duracion), horario.getPrecio()));
        }
        return turnos;
    }

    // Dos rangos se pisan si cada uno empieza antes de que el otro termine: terminar y empezar a la misma hora no pisa
    private static boolean seSolapan(TurnoLibreDTO libre, Turno reservado) {
        return reservado.getFechaHoraInicio().isBefore(libre.fin())
                && reservado.getFechaHoraFin().isAfter(libre.inicio());
    }
}