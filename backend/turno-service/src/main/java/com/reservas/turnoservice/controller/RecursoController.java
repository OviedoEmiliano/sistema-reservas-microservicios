package com.reservas.turnoservice.controller;

import com.reservas.turnoservice.mapper.RecursoMapper;
import com.reservas.turnoservice.model.dto.RecursoRequestDTO;
import com.reservas.turnoservice.model.dto.RecursoResponseDTO;
import com.reservas.turnoservice.service.RecursoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "Recursos", description = "Recursos reservables de un local (canchas, boxes, sillones, etc.)")
public class RecursoController {

    private final RecursoService recursoService;
    private final RecursoMapper recursoMapper;

    @Operation(summary = "Crear un recurso en un local",
            description = "El local debe existir y estar activo.")
    @ApiResponse(responseCode = "201", description = "Recurso creado")
    @ApiResponse(responseCode = "400", description = "Datos inválidos")
    @ApiResponse(responseCode = "404", description = "El local no existe")
    @ApiResponse(responseCode = "409", description = "El local está dado de baja")
    @PostMapping("/locales/{localId}/recursos")
    @ResponseStatus(HttpStatus.CREATED)
    public RecursoResponseDTO crear(@PathVariable Long localId,
                                    @Valid @RequestBody RecursoRequestDTO dto) {
        return recursoMapper.toResponseDTO(recursoService.crear(localId, dto));
    }

    @Operation(summary = "Listar los recursos activos de un local")
    @ApiResponse(responseCode = "200", description = "Listado ordenado por nombre")
    @ApiResponse(responseCode = "404", description = "El local no existe")
    @GetMapping("/locales/{localId}/recursos")
    public List<RecursoResponseDTO> listarActivosDelLocal(@PathVariable Long localId) {
        return recursoService.listarActivosDelLocal(localId).stream()
                .map(recursoMapper::toResponseDTO)
                .toList();
    }

    @Operation(summary = "Obtener un recurso por id")
    @ApiResponse(responseCode = "200", description = "Recurso encontrado")
    @ApiResponse(responseCode = "404", description = "El recurso no existe")
    @GetMapping("/recursos/{id}")
    public RecursoResponseDTO buscarPorId(@PathVariable Long id) {
        return recursoMapper.toResponseDTO(recursoService.buscarPorId(id));
    }

    @Operation(summary = "Modificar un recurso",
            description = "El recurso y su local deben estar activos.")
    @ApiResponse(responseCode = "200", description = "Recurso modificado")
    @ApiResponse(responseCode = "400", description = "Datos inválidos")
    @ApiResponse(responseCode = "404", description = "El recurso no existe")
    @ApiResponse(responseCode = "409", description = "El recurso o su local están dados de baja")
    @PutMapping("/recursos/{id}")
    public RecursoResponseDTO actualizar(@PathVariable Long id,
                                         @Valid @RequestBody RecursoRequestDTO dto) {
        return recursoMapper.toResponseDTO(recursoService.actualizar(id, dto));
    }

    @Operation(summary = "Dar de baja un recurso",
            description = "Baja lógica: el recurso queda inactivo y se puede reactivar. Es idempotente.")
    @ApiResponse(responseCode = "204", description = "Recurso dado de baja")
    @ApiResponse(responseCode = "404", description = "El recurso no existe")
    @DeleteMapping("/recursos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void darDeBaja(@PathVariable Long id) {
        recursoService.darDeBaja(id);
    }

    @Operation(summary = "Reactivar un recurso dado de baja",
            description = "Solo se puede reactivar si su local está activo.")
    @ApiResponse(responseCode = "200", description = "Recurso reactivado")
    @ApiResponse(responseCode = "404", description = "El recurso no existe")
    @ApiResponse(responseCode = "409", description = "El local está dado de baja")
    @PostMapping("/recursos/{id}/reactivar")
    public RecursoResponseDTO reactivar(@PathVariable Long id) {
        return recursoMapper.toResponseDTO(recursoService.reactivar(id));
    }
}