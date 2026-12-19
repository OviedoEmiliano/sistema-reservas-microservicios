package com.reservas.turnoservice.mapper;

import com.reservas.turnoservice.model.dto.TurnoResponseDTO;
import com.reservas.turnoservice.model.entity.Turno;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface TurnoMapper {

    @Mapping(target = "recursoId", source = "recurso.id")
    @Mapping(target = "recursoNombre", source = "recurso.nombre")
    @Mapping(target = "fecha", source = "fechaJornada")
    @Mapping(target = "inicio", source = "fechaHoraInicio")
    @Mapping(target = "fin", source = "fechaHoraFin")
    TurnoResponseDTO toResponseDTO(Turno turno);
}