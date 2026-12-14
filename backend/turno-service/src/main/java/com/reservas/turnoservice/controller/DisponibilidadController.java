package com.reservas.turnoservice.controller;

import com.reservas.turnoservice.model.dto.TurnoLibreDTO;
import com.reservas.turnoservice.service.DisponibilidadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/recursos/{recursoId}/disponibilidad")
@Tag(name = "Disponibilidad", description = "Consulta de los turnos libres de un recurso en una fecha")
public class DisponibilidadController {

    private final DisponibilidadService disponibilidadService;

    public DisponibilidadController(DisponibilidadService disponibilidadService) {
        this.disponibilidadService = disponibilidadService;
    }

    @GetMapping
    @Operation(
            summary = "Listar los turnos libres de un recurso en una fecha",
            description = """
                    Calcula los turnos que se pueden reservar ese día a partir de los horarios vigentes \
                    en la fecha, descontando los turnos que ya ocupan el lugar (solicitados, confirmados, \
                    completados y ausentes). Los turnos cancelados o vencidos liberan el lugar. \
                    Si la fecha es hoy, no se ofrecen los turnos que ya empezaron. \
                    Devuelve una lista vacía si el recurso o su local están dados de baja, si la fecha \
                    ya pasó o si no hay horarios vigentes ese día.""")
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Turnos libres ordenados por inicio (puede ser una lista vacía)",
                    content = @Content(array = @ArraySchema(schema = @Schema(implementation = TurnoLibreDTO.class)))),
            @ApiResponse(
                    responseCode = "400",
                    description = "La fecha falta o no tiene el formato AAAA-MM-DD",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(
                    responseCode = "404",
                    description = "El recurso no existe",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public List<TurnoLibreDTO> turnosLibres(
            @PathVariable Long recursoId,
            @Parameter(description = "Fecha a consultar, formato AAAA-MM-DD", example = "2027-03-15")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        return disponibilidadService.turnosLibres(recursoId, fecha);
    }
}