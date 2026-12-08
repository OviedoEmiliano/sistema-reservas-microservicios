package com.reservas.turnoservice.controller;

import com.reservas.turnoservice.exception.CampoOrdenInvalidoException;
import com.reservas.turnoservice.mapper.LocalMapper;
import com.reservas.turnoservice.model.dto.LocalRequestDTO;
import com.reservas.turnoservice.model.dto.LocalResponseDTO;
import com.reservas.turnoservice.model.dto.LocalUpdateDTO;
import com.reservas.turnoservice.model.entity.Local;
import com.reservas.turnoservice.service.LocalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/locales")
@RequiredArgsConstructor
@Tag(name = "Locales", description = "Negocios que ofrecen turnos, con su dueño, su rubro y su política de confirmación y cancelación")
public class LocalController {

    private final LocalService localService;
    private final LocalMapper localMapper;

    private static final List<String> CAMPOS_ORDENABLES = List.of("id", "nombre", "direccion");

    @GetMapping
    @Operation(summary = "Listar locales activos",
            description = "Devuelve los locales activos paginados, con filtro opcional por rubro. Campos permitidos para ordenar: id, nombre, direccion.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Página de locales"),
            @ApiResponse(responseCode = "400", description = "Parámetro de orden inválido",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<Page<LocalResponseDTO>> listarLocales(
            @Parameter(description = "Filtra por rubro", example = "1") @RequestParam(required = false) Long rubroId,
            @ParameterObject @PageableDefault(size = 20, sort = "id") Pageable pageable) {

        validarOrden(pageable);

        Page<LocalResponseDTO> locales = localService.listarActivos(rubroId, pageable)
                .map(localMapper::toResponseDTO);
        return ResponseEntity.ok(locales);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Buscar local por ID")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Local encontrado"),
            @ApiResponse(responseCode = "404", description = "Local no encontrado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<LocalResponseDTO> obtenerLocal(
            @Parameter(description = "ID del local", example = "1") @PathVariable Long id) {
        return ResponseEntity.ok(localMapper.toResponseDTO(localService.buscarPorId(id)));
    }

    @PostMapping
    @Operation(summary = "Crear local", description = "Da de alta un local en un rubro existente y devuelve el header Location.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Local creado"),
            @ApiResponse(responseCode = "400", description = "Datos de entrada inválidos",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "El rubro no existe",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<LocalResponseDTO> crearLocal(@Valid @RequestBody LocalRequestDTO dto) {
        LocalResponseDTO respuesta = localMapper.toResponseDTO(localService.crear(dto));

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(respuesta.getId())
                .toUri();

        return ResponseEntity.created(location).body(respuesta);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Actualizar local",
            description = "Reemplaza nombre, dirección y políticas del local. Si las políticas se omiten, vuelve a usar las del rubro.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Local actualizado"),
            @ApiResponse(responseCode = "400", description = "Datos de entrada inválidos",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "Local no encontrado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "El local está dado de baja",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<LocalResponseDTO> actualizarLocal(
            @Parameter(description = "ID del local", example = "1") @PathVariable Long id,
            @Valid @RequestBody LocalUpdateDTO dto) {
        Local actualizado = localService.actualizar(id, dto);
        return ResponseEntity.ok(localMapper.toResponseDTO(actualizado));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Dar de baja un local", description = "Baja lógica: el local deja de aparecer en los listados, pero conserva su historial.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Local dado de baja"),
            @ApiResponse(responseCode = "404", description = "Local no encontrado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<Void> darDeBajaLocal(
            @Parameter(description = "ID del local", example = "1") @PathVariable Long id) {
        localService.darDeBaja(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/reactivar")
    @Operation(summary = "Reactivar un local", description = "Vuelve a activar un local dado de baja. Si ya estaba activo, no hace nada.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Local reactivado"),
            @ApiResponse(responseCode = "404", description = "Local no encontrado",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    public ResponseEntity<LocalResponseDTO> reactivarLocal(
            @Parameter(description = "ID del local", example = "1") @PathVariable Long id) {
        return ResponseEntity.ok(localMapper.toResponseDTO(localService.reactivar(id)));
    }

    private void validarOrden(Pageable pageable) {
        pageable.getSort().forEach(order -> {
            if (!CAMPOS_ORDENABLES.contains(order.getProperty())) {
                throw new CampoOrdenInvalidoException(order.getProperty(), CAMPOS_ORDENABLES);
            }
        });
    }
}