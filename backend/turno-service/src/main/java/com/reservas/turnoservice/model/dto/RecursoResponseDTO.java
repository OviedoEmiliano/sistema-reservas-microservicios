package com.reservas.turnoservice.model.dto;

public record RecursoResponseDTO(
        Long id,
        Long localId,
        String nombre,
        boolean activo
) {
}