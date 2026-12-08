package com.reservas.turnoservice.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "Datos modificables de un local. Si las políticas se omiten, el local vuelve a usar las del rubro")
public class LocalUpdateDTO {

    @Schema(description = "Nombre del local", example = "Club Norte")
    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 100, message = "El nombre no puede superar los 100 caracteres")
    private String nombre;

    @Schema(description = "Dirección del local", example = "Av. Corrientes 1234")
    @NotBlank(message = "La dirección es obligatoria")
    @Size(max = 200, message = "La dirección no puede superar los 200 caracteres")
    private String direccion;

    @Schema(description = "Límite de confirmación propio, en minutos (null = usar el del rubro)", example = "120")
    @PositiveOrZero(message = "El límite de confirmación no puede ser negativo")
    private Integer minutosLimiteConfirmacion;

    @Schema(description = "Anticipación de cancelación propia, en minutos (null = usar la del rubro)", example = "240")
    @PositiveOrZero(message = "La anticipación de cancelación no puede ser negativa")
    private Integer minutosAnticipacionCancelacion;
}