package com.reservas.turnoservice.controller;

import com.reservas.turnoservice.mapper.RecursoMapper;
import com.reservas.turnoservice.model.dto.RecursoRequestDTO;
import com.reservas.turnoservice.model.dto.RecursoResponseDTO;
import com.reservas.turnoservice.service.RecursoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "Recursos", description = "Recursos reservables de un local (canchas, boxes, sillones, etc.)")
public class RecursoController {

    private final RecursoService recursoService;
    private final RecursoMapper recursoMapper;

    @Operation(summary = "Crear recurso en un local",
            description = "Da de alta un recurso en un local activo y devuelve el header Location.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Recurso creado"),
            @ApiResponse(responseCode = "400", description = "Datos de entrada inválidos",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Local no encontrado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "El local está dado de baja",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/locales/{localId}/recursos")
    public ResponseEntity<RecursoResponseDTO> crear(@PathVariable Long localId,
                                                    @Valid @RequestBody RecursoRequestDTO dto) {
        RecursoResponseDTO creado = recursoMapper.toResponseDTO(recursoService.crear(localId, dto));
        URI ubicacion = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/recursos/{id}")
                .buildAndExpand(creado.id())
                .toUri();
        return ResponseEntity.created(ubicacion).body(creado);
    }

    @Operation(summary = "Listar recursos activos de un local",
            description = "Devuelve los recursos activos del local, ordenados por nombre.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Listado de recursos"),
            @ApiResponse(responseCode = "404", description = "Local no encontrado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/locales/{localId}/recursos")
    public List<RecursoResponseDTO> listarActivosDelLocal(@PathVariable Long localId) {
        return recursoService.listarActivosDelLocal(localId).stream()
                .map(recursoMapper::toResponseDTO)
                .toList();
    }

    @Operation(summary = "Buscar recurso por ID")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recurso encontrado"),
            @ApiResponse(responseCode = "404", description = "Recurso no encontrado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/recursos/{id}")
    public RecursoResponseDTO buscarPorId(@PathVariable Long id) {
        return recursoMapper.toResponseDTO(recursoService.buscarPorId(id));
    }

    @Operation(summary = "Actualizar recurso",
            description = "Reemplaza el nombre del recurso. Tanto el recurso como su local deben estar activos.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recurso actualizado"),
            @ApiResponse(responseCode = "400", description = "Datos de entrada inválidos",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Recurso no encontrado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "El recurso o su local están dados de baja",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PutMapping("/recursos/{id}")
    public RecursoResponseDTO actualizar(@PathVariable Long id,
                                         @Valid @RequestBody RecursoRequestDTO dto) {
        return recursoMapper.toResponseDTO(recursoService.actualizar(id, dto));
    }

    @Operation(summary = "Dar de baja un recurso",
            description = "Baja lógica: el recurso deja de aparecer en los listados, pero conserva su historial. Si ya estaba dado de baja, no hace nada.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Recurso dado de baja"),
            @ApiResponse(responseCode = "404", description = "Recurso no encontrado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @DeleteMapping("/recursos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void darDeBaja(@PathVariable Long id) {
        recursoService.darDeBaja(id);
    }

    @Operation(summary = "Reactivar un recurso",
            description = "Vuelve a activar un recurso dado de baja, siempre que su local esté activo. Si ya estaba activo, no hace nada.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recurso reactivado"),
            @ApiResponse(responseCode = "404", description = "Recurso no encontrado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "El local está dado de baja",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/recursos/{id}/reactivar")
    public RecursoResponseDTO reactivar(@PathVariable Long id) {
        return recursoMapper.toResponseDTO(recursoService.reactivar(id));
    }
}