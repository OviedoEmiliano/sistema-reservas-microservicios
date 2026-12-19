package com.reservas.turnoservice.model.dto;

import com.reservas.turnoservice.model.enums.EstadoTurno;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record TurnoResponseDTO(
        Long id,
        Long recursoId,
        String recursoNombre,
        Long usuarioId,
        LocalDate fecha,
        LocalDateTime inicio,
        LocalDateTime fin,
        EstadoTurno estado,
        BigDecimal precio
) {
}