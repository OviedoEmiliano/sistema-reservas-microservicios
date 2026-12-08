package com.reservas.turnoservice.mapper;

import com.reservas.turnoservice.model.dto.RubroRequestDTO;
import com.reservas.turnoservice.model.dto.RubroResponseDTO;
import com.reservas.turnoservice.model.entity.Rubro;
import org.mapstruct.Mapper;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring")
public interface RubroMapper {

    Rubro toEntity(RubroRequestDTO dto);

    RubroResponseDTO toResponseDTO(Rubro rubro);

    void actualizarEntity(RubroRequestDTO dto, @MappingTarget Rubro rubro);
}