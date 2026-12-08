package com.reservas.turnoservice.controller;

import com.reservas.turnoservice.mapper.RubroMapper;
import com.reservas.turnoservice.model.dto.RubroRequestDTO;
import com.reservas.turnoservice.model.dto.RubroResponseDTO;
import com.reservas.turnoservice.model.entity.Rubro;
import com.reservas.turnoservice.service.RubroService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/rubros")
@RequiredArgsConstructor
@Tag(name = "Rubros", description = "Categorías de negocio y sus políticas de confirmación y cancelación por defecto")
public class RubroController {

    private final RubroService rubroService;
    private final RubroMapper rubroMapper;

    @GetMapping
    @Operation(summary = "Listar rubros", description = "Devuelve todos los rubros, ordenados por nombre.")
    @ApiResponse(responseCode = "200", description = "Listado de rubros")
    public ResponseEntity<List<RubroResponseDTO>> listarRubros() {
        List<RubroResponseDTO> rubros = rubroService.listar().stream()
                .map(rubroMapper::toResponseDTO)
                .toList();
        return ResponseEntity.ok(rubros);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Buscar rubro por ID")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Rubro encontrado"),
            @ApiResponse(responseCode = "404", description = "Rubro no encontrado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<RubroResponseDTO> obtenerRubro(
            @Parameter(description = "ID del rubro", example = "1") @PathVariable Long id) {
        return ResponseEntity.ok(rubroMapper.toResponseDTO(rubroService.buscarPorId(id)));
    }

    @PostMapping
    @Operation(summary = "Crear rubro", description = "Registra un rubro nuevo con sus políticas por defecto y devuelve el header Location.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Rubro creado"),
            @ApiResponse(responseCode = "400", description = "Datos de entrada inválidos",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Ya existe un rubro con ese nombre",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<RubroResponseDTO> crearRubro(@Valid @RequestBody RubroRequestDTO dto) {
        Rubro guardado = rubroService.crear(rubroMapper.toEntity(dto));
        RubroResponseDTO respuesta = rubroMapper.toResponseDTO(guardado);

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(respuesta.getId())
                .toUri();

        return ResponseEntity.created(location).body(respuesta);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Actualizar rubro", description = "Reemplaza el nombre y las políticas por defecto del rubro indicado.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Rubro actualizado"),
            @ApiResponse(responseCode = "400", description = "Datos de entrada inválidos",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Rubro no encontrado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Ya existe otro rubro con ese nombre",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<RubroResponseDTO> actualizarRubro(
            @Parameter(description = "ID del rubro", example = "1") @PathVariable Long id,
            @Valid @RequestBody RubroRequestDTO dto) {
        Rubro actualizado = rubroService.actualizar(id, dto);
        return ResponseEntity.ok(rubroMapper.toResponseDTO(actualizado));
    }
}