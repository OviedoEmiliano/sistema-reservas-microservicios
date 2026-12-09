package com.reservas.turnoservice.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "Datos de un rubro y sus políticas por defecto")
public class RubroRequestDTO {

    @Schema(description = "Nombre del rubro (único en el sistema)", example = "Canchas")
    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 50, message = "El nombre no puede superar los 50 caracteres")
    private String nombre;

    @Schema(description = "Hasta cuántos minutos antes del turno puede confirmar el cliente", example = "180")
    @NotNull(message = "El límite de confirmación es obligatorio")
    @PositiveOrZero(message = "El límite de confirmación no puede ser negativo")
    private Integer minutosLimiteConfirmacion;

    @Schema(description = "Hasta cuántos minutos antes del turno puede cancelar el cliente", example = "180")
    @NotNull(message = "La anticipación de cancelación es obligatoria")
    @PositiveOrZero(message = "La anticipación de cancelación no puede ser negativa")
    private Integer minutosAnticipacionCancelacion;
}