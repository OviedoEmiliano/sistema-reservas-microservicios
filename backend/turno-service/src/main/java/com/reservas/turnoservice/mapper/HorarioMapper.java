package com.reservas.turnoservice.mapper;

import com.reservas.turnoservice.model.dto.HorarioRequestDTO;
import com.reservas.turnoservice.model.dto.HorarioResponseDTO;
import com.reservas.turnoservice.model.entity.Horario;
import java.time.DayOfWeek;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface HorarioMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "recurso", ignore = true)
    @Mapping(target = "diaSemana", source = "dia")
    Horario toEntity(HorarioRequestDTO dto, DayOfWeek dia);

    HorarioResponseDTO toResponseDTO(Horario horario);
}