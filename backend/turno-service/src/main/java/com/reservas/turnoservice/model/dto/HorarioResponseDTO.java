package com.reservas.turnoservice.model.dto;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;

public record HorarioResponseDTO(
        Long id,
        DayOfWeek diaSemana,
        LocalTime horaInicio,
        LocalTime horaFin,
        Integer duracionMinutos,
        BigDecimal precio,
        LocalDate vigenteDesde,
        LocalDate vigenteHasta
) {
}