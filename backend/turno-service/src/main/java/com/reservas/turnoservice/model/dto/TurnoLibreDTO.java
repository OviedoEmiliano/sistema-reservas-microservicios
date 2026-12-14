package com.reservas.turnoservice.model.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record TurnoLibreDTO(
        LocalDateTime inicio,
        LocalDateTime fin,
        BigDecimal precio
) {
}