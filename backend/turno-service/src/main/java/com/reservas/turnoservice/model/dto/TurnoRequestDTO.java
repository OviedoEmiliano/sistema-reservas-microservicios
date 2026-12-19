package com.reservas.turnoservice.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record TurnoRequestDTO(

        @Schema(description = "Id del usuario que reserva. Temporal: saldrá del token cuando exista autenticación", example = "5")
        @NotNull(message = "El usuario es obligatorio")
        @Positive(message = "El id del usuario debe ser positivo")
        Long usuarioId,

        @Schema(description = "Fecha de la jornada consultada en la disponibilidad", example = "2030-03-04")
        @NotNull(message = "La fecha es obligatoria")
        LocalDate fecha,

        @Schema(description = "Inicio del turno, tal como lo devolvió la disponibilidad", example = "2030-03-04T19:00:00")
        @NotNull(message = "El inicio es obligatorio")
        LocalDateTime inicio,

        @Schema(description = "Fin del turno, tal como lo devolvió la disponibilidad", example = "2030-03-04T20:00:00")
        @NotNull(message = "El fin es obligatorio")
        LocalDateTime fin
) {

    @Schema(hidden = true)
    @AssertTrue(message = "El fin debe ser posterior al inicio")
    public boolean isFinPosteriorAlInicio() {
        if (inicio == null || fin == null) {
            return true; // de los datos faltantes ya se ocupa @NotNull
        }
        return fin.isAfter(inicio);
    }
}