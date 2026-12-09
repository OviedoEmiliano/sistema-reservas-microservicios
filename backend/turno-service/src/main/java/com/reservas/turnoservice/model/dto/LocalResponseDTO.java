package com.reservas.turnoservice.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "Representación pública de un local")
public class LocalResponseDTO {

    @Schema(description = "Identificador único", example = "1")
    private Long id;

    @Schema(description = "ID del rubro", example = "1")
    private Long rubroId;

    @Schema(description = "Nombre del rubro", example = "Canchas")
    private String rubroNombre;

    @Schema(description = "Nombre del local", example = "Club Norte")
    private String nombre;

    @Schema(description = "Dirección del local", example = "Av. Corrientes 1234")
    private String direccion;

    @Schema(description = "Indica si el local está activo (false = dado de baja)", example = "true")
    private boolean activo;

    @Schema(description = "Límite de confirmación que aplica, en minutos (el del local o, si no tiene, el del rubro)", example = "180")
    private Integer minutosLimiteConfirmacionEfectivo;

    @Schema(description = "Anticipación de cancelación que aplica, en minutos (la del local o, si no tiene, la del rubro)", example = "180")
    private Integer minutosAnticipacionCancelacionEfectivo;
}