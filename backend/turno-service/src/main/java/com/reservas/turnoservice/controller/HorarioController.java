package com.reservas.turnoservice.controller;

import com.reservas.turnoservice.mapper.HorarioMapper;
import com.reservas.turnoservice.model.dto.HorarioRequestDTO;
import com.reservas.turnoservice.model.dto.HorarioResponseDTO;
import com.reservas.turnoservice.service.HorarioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "Horarios", description = "Reglas semanales de disponibilidad de un recurso, con precio, duración del turno y vigencia")
public class HorarioController {

    private final HorarioService horarioService;
    private final HorarioMapper horarioMapper;

    @Operation(summary = "Crear horarios de un recurso",
            description = "Crea una regla por cada día indicado, con la misma franja, duración, precio y vigencia. "
                    + "Si la hora de fin es menor que la de inicio, la franja cruza la medianoche. "
                    + "Devuelve los horarios creados, ordenados por día de la semana.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Horarios creados"),
            @ApiResponse(responseCode = "400", description = "Datos de entrada inválidos",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Recurso no encontrado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409",
                    description = "El recurso o su local están dados de baja, o la franja se superpone con un horario existente",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/recursos/{recursoId}/horarios")
    public ResponseEntity<List<HorarioResponseDTO>> crear(@PathVariable Long recursoId,
                                                          @Valid @RequestBody HorarioRequestDTO dto) {
        List<HorarioResponseDTO> creados = horarioService.crear(recursoId, dto).stream()
                .map(horarioMapper::toResponseDTO)
                .toList();
        URI ubicacion = ServletUriComponentsBuilder.fromCurrentRequest().build().toUri();
        return ResponseEntity.created(ubicacion).body(creados);
    }

    @Operation(summary = "Listar horarios de un recurso",
            description = "Ordenados por día de la semana y hora de inicio. Por defecto no incluye las reglas ya cerradas.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Listado de horarios"),
            @ApiResponse(responseCode = "404", description = "Recurso no encontrado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/recursos/{recursoId}/horarios")
    public List<HorarioResponseDTO> listar(
            @PathVariable Long recursoId,
            @Parameter(description = "Si es true, incluye también las reglas cuya vigencia ya terminó")
            @RequestParam(defaultValue = "false") boolean incluirCerrados) {
        return horarioService.listar(recursoId, incluirCerrados).stream()
                .map(horarioMapper::toResponseDTO)
                .toList();
    }

    @Operation(summary = "Cerrar un horario",
            description = "Pone la fecha de fin de vigencia de la regla (por defecto, hoy). Los horarios no se editan ni se borran: "
                    + "se cierran y, si hace falta un cambio, se crea uno nuevo. Un horario ya cerrado solo puede acortarse.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Horario cerrado"),
            @ApiResponse(responseCode = "400", description = "Fecha inválida",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Horario no encontrado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409",
                    description = "La fecha es anterior al inicio de la vigencia o posterior a un cierre ya establecido",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/horarios/{id}/cerrar")
    public HorarioResponseDTO cerrar(
            @PathVariable Long id,
            @Parameter(description = "Último día de vigencia, en formato AAAA-MM-DD. Si se omite, se usa la fecha de hoy")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        return horarioMapper.toResponseDTO(horarioService.cerrar(id, fecha));
    }
}