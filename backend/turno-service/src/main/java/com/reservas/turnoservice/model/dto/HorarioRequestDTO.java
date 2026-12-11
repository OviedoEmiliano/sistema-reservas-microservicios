package com.reservas.turnoservice.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;

@Schema(description = "Alta de una regla de disponibilidad; se crea un horario por cada día indicado")
public record HorarioRequestDTO(

        @NotEmpty(message = "Debe indicar al menos un día")
        List<@NotNull(message = "Los días no pueden ser nulos") DayOfWeek> dias,

        @NotNull(message = "La hora de inicio es obligatoria")
        LocalTime horaInicio,

        @Schema(description = "Si es menor que la hora de inicio, la franja cruza la medianoche")
        @NotNull(message = "La hora de fin es obligatoria")
        LocalTime horaFin,

        @Schema(description = "Duración de cada turno, en minutos (múltiplo de 15)")
        @NotNull(message = "La duración es obligatoria")
        @Min(value = 15, message = "La duración mínima es de 15 minutos")
        Integer duracionMinutos,

        @Schema(description = "Precio de cada turno de la franja")
        @NotNull(message = "El precio es obligatorio")
        @DecimalMin(value = "0.00", message = "El precio no puede ser negativo")
        @Digits(integer = 10, fraction = 2, message = "El precio admite hasta 10 enteros y 2 decimales")
        BigDecimal precio,

        @NotNull(message = "La fecha de inicio de vigencia es obligatoria")
        LocalDate vigenteDesde,

        @Schema(description = "Última fecha de vigencia; si no se indica, la regla no tiene fecha de cierre")
        LocalDate vigenteHasta
) {

    @Schema(hidden = true)
    @AssertTrue(message = "La hora de fin no puede ser igual a la de inicio")
    public boolean isFranjaValida() {
        return horaInicio == null || horaFin == null || !horaInicio.equals(horaFin);
    }

    @Schema(hidden = true)
    @AssertTrue(message = "La duración debe ser múltiplo de 15 minutos")
    public boolean isDuracionMultiploDe15() {
        return duracionMinutos == null || duracionMinutos % 15 == 0;
    }

    @Schema(hidden = true)
    @AssertTrue(message = "La duración debe dividir exactamente la franja horaria")
    public boolean isDuracionDivideLaFranja() {
        if (horaInicio == null || horaFin == null || duracionMinutos == null || duracionMinutos <= 0) {
            return true; // los demás constraints ya informan estos casos
        }
        long franja = Duration.between(horaInicio, horaFin).toMinutes();
        if (franja < 0) {
            franja += 24 * 60; // la franja cruza la medianoche
        }
        return franja % duracionMinutos == 0;
    }

    @Schema(hidden = true)
    @AssertTrue(message = "La vigencia no puede terminar antes de empezar")
    public boolean isVigenciaValida() {
        return vigenteDesde == null || vigenteHasta == null || !vigenteHasta.isBefore(vigenteDesde);
    }

    @Schema(hidden = true)
    @AssertTrue(message = "No se puede repetir un día")
    public boolean isDiasSinRepetir() {
        return dias == null || new HashSet<>(dias).size() == dias.size();
    }
}