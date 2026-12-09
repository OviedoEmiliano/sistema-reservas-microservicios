package com.reservas.turnoservice.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "Representación de un rubro")
public class RubroResponseDTO {

    @Schema(description = "Identificador único", example = "1")
    private Long id;

    @Schema(description = "Nombre del rubro", example = "Canchas")
    private String nombre;

    @Schema(description = "Límite de confirmación por defecto, en minutos", example = "180")
    private Integer minutosLimiteConfirmacion;

    @Schema(description = "Anticipación mínima de cancelación por defecto, en minutos", example = "180")
    private Integer minutosAnticipacionCancelacion;
}