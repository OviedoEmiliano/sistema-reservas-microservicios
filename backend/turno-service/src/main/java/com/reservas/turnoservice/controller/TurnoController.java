package com.reservas.turnoservice.controller;

import com.reservas.turnoservice.mapper.TurnoMapper;
import com.reservas.turnoservice.model.dto.TurnoRequestDTO;
import com.reservas.turnoservice.model.dto.TurnoResponseDTO;
import com.reservas.turnoservice.model.entity.Turno;
import com.reservas.turnoservice.service.TurnoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "Turnos", description = "Reserva y consulta de turnos")
public class TurnoController {

    private final TurnoService turnoService;
    private final TurnoMapper turnoMapper;

    @PostMapping("/recursos/{recursoId}/turnos")
    @Operation(
            summary = "Reservar un turno",
            description = """
                    Reserva un turno libre del recurso. Los datos del turno (fecha, inicio y fin) tienen que \
                    coincidir exactamente con uno de los que devuelve la disponibilidad. El precio no se envía: \
                    se copia del turno libre al reservar, y el turno queda en estado SOLICITADO. \
                    Si el turno no existe, ya fue ocupado o el recurso o su local están dados de baja, \
                    responde 409.""")
    @ApiResponses({
            @ApiResponse(
                    responseCode = "201",
                    description = "Turno reservado (estado SOLICITADO)",
                    content = @Content(schema = @Schema(implementation = TurnoResponseDTO.class))),
            @ApiResponse(
                    responseCode = "400",
                    description = "Datos inválidos: campos faltantes o fin no posterior al inicio",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(
                    responseCode = "404",
                    description = "El recurso no existe",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(
                    responseCode = "409",
                    description = "El turno no está disponible o ya fue ocupado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<TurnoResponseDTO> reservar(
            @PathVariable Long recursoId,
            @Valid @RequestBody TurnoRequestDTO dto) {
        Turno turno = turnoService.reservar(recursoId, dto);

        URI ubicacion = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/turnos/{id}")
                .buildAndExpand(turno.getId())
                .toUri();

        return ResponseEntity.created(ubicacion).body(turnoMapper.toResponseDTO(turno));
    }
}
