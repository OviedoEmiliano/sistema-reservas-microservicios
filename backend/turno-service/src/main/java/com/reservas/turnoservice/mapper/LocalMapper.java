package com.reservas.turnoservice.mapper;

import com.reservas.turnoservice.model.dto.LocalRequestDTO;
import com.reservas.turnoservice.model.dto.LocalResponseDTO;
import com.reservas.turnoservice.model.dto.LocalUpdateDTO;
import com.reservas.turnoservice.model.entity.Local;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring")
public interface LocalMapper {

    // El rubro lo resuelve el service a partir de rubroId
    @Mapping(target = "rubro", ignore = true)
    @Mapping(target = "activo", ignore = true)
    @Mapping(target = "fechaCreacion", ignore = true)
    @Mapping(target = "fechaActualizacion", ignore = true)
    Local toEntity(LocalRequestDTO dto);

    @Mapping(source = "rubro.id", target = "rubroId")
    @Mapping(source = "rubro.nombre", target = "rubroNombre")
    LocalResponseDTO toResponseDTO(Local local);

    // Las políticas en null se copian como null: el local vuelve a usar las del rubro
    @Mapping(target = "rubro", ignore = true)
    @Mapping(target = "duenoId", ignore = true)
    @Mapping(target = "activo", ignore = true)
    @Mapping(target = "fechaCreacion", ignore = true)
    @Mapping(target = "fechaActualizacion", ignore = true)
    void actualizarEntity(LocalUpdateDTO dto, @MappingTarget Local local);
}