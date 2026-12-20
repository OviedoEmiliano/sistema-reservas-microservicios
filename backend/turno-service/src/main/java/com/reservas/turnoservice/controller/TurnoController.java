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
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import java.util.List;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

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
    @GetMapping("/turnos/{id}")
    @Operation(
            summary = "Obtener un turno",
            description = "Devuelve un turno con su estado y el precio que se copió al reservar.")
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Turno encontrado",
                    content = @Content(schema = @Schema(implementation = TurnoResponseDTO.class))),
            @ApiResponse(
                    responseCode = "404",
                    description = "El turno no existe",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public TurnoResponseDTO obtener(@PathVariable Long id) {
        return turnoMapper.toResponseDTO(turnoService.obtener(id));
    }

    @GetMapping("/turnos")
    @Operation(
            summary = "Listar los turnos de un usuario",
            description = """
                    Devuelve los turnos del usuario, del más reciente al más antiguo, en cualquier estado. \
                    Si no tiene turnos, devuelve una lista vacía. El usuario se indica por parámetro de forma \
                    temporal: saldrá del token cuando exista autenticación.""")
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Turnos del usuario (puede ser una lista vacía)",
                    content = @Content(array = @ArraySchema(schema = @Schema(implementation = TurnoResponseDTO.class)))),
            @ApiResponse(
                    responseCode = "400",
                    description = "El usuarioId falta o no es un número",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public List<TurnoResponseDTO> listarPorUsuario(
            @Parameter(description = "Id del usuario", example = "5")
            @RequestParam Long usuarioId) {
        return turnoService.listarPorUsuario(usuarioId).stream()
                .map(turnoMapper::toResponseDTO)
                .toList();
    }
}
