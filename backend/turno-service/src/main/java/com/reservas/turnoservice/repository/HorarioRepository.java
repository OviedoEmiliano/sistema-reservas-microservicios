package com.reservas.turnoservice.repository;

import com.reservas.turnoservice.model.entity.Horario;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface HorarioRepository extends JpaRepository<Horario, Long> {

    // Sin ORDER BY: diaSemana se guarda como texto y ordenaría alfabéticamente
    // (FRIDAY antes que MONDAY). El orden por día de la semana se aplica en Java.
    List<Horario> findByRecursoId(Long recursoId);

    // Reglas del recurso cuya vigencia se cruza con [desde, hasta]. Candidatas a solaparse.
    @Query("""
            select h from Horario h
            where h.recurso.id = :recursoId
              and h.vigenteDesde <= :hasta
              and (h.vigenteHasta is null or h.vigenteHasta >= :desde)
            """)
    List<Horario> findConVigenciaEnRango(@Param("recursoId") Long recursoId,
                                         @Param("desde") LocalDate desde,
                                         @Param("hasta") LocalDate hasta);

    // Reglas de un día de la semana cuya vigencia incluye la fecha indicada
    @Query("""
            select h from Horario h
            where h.recurso.id = :recursoId
              and h.diaSemana = :dia
              and h.vigenteDesde <= :fecha
              and (h.vigenteHasta is null or h.vigenteHasta >= :fecha)
            """)
    List<Horario> findVigentesEnFecha(@Param("recursoId") Long recursoId,
                                      @Param("dia") DayOfWeek dia,
                                      @Param("fecha") LocalDate fecha);

}