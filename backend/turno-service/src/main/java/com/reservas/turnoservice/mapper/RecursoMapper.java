package com.reservas.turnoservice.mapper;

import com.reservas.turnoservice.model.dto.RecursoRequestDTO;
import com.reservas.turnoservice.model.dto.RecursoResponseDTO;
import com.reservas.turnoservice.model.entity.Recurso;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring")
public interface RecursoMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "local", ignore = true)
    @Mapping(target = "activo", ignore = true)
    Recurso toEntity(RecursoRequestDTO dto);

    @Mapping(source = "local.id", target = "localId")
    RecursoResponseDTO toResponseDTO(Recurso recurso);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "local", ignore = true)
    @Mapping(target = "activo", ignore = true)
    void actualizarEntity(RecursoRequestDTO dto, @MappingTarget Recurso recurso);
}