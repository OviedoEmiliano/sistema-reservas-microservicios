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
@Schema(description = "Datos para dar de alta un local")
public class LocalRequestDTO {

    @Schema(description = "Rubro al que pertenece el local", example = "1")
    @NotNull(message = "El rubro es obligatorio")
    private Long rubroId;

    @Schema(description = "ID del dueño en usuario-service (temporal: cuando exista JWT saldrá del token)", example = "1")
    @NotNull(message = "El dueño es obligatorio")
    private Long duenoId;

    @Schema(description = "Nombre del local", example = "Club Norte")
    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 100, message = "El nombre no puede superar los 100 caracteres")
    private String nombre;

    @Schema(description = "Dirección del local", example = "Av. Corrientes 1234")
    @NotBlank(message = "La dirección es obligatoria")
    @Size(max = 200, message = "La dirección no puede superar los 200 caracteres")
    private String direccion;

    @Schema(description = "Límite de confirmación propio, en minutos. Si no se envía, se usa el del rubro", example = "120")
    @PositiveOrZero(message = "El límite de confirmación no puede ser negativo")
    private Integer minutosLimiteConfirmacion;

    @Schema(description = "Anticipación de cancelación propia, en minutos. Si no se envía, se usa la del rubro", example = "240")
    @PositiveOrZero(message = "La anticipación de cancelación no puede ser negativa")
    private Integer minutosAnticipacionCancelacion;
}