package com.reservas.turnoservice.repository;

import com.reservas.turnoservice.model.entity.Turno;
import com.reservas.turnoservice.model.enums.EstadoTurno;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TurnoRepository extends JpaRepository<Turno, Long> {

    // Turnos del recurso, en los estados indicados, que se pisan con el rango [desde, hasta)
    @Query("""
            select t from Turno t
            where t.recurso.id = :recursoId
              and t.estado in :estados
              and t.fechaHoraInicio < :hasta
              and t.fechaHoraFin > :desde
            """)
    List<Turno> findEnRangoConEstado(@Param("recursoId") Long recursoId,
                                     @Param("estados") Collection<EstadoTurno> estados,
                                     @Param("desde") LocalDateTime desde,
                                     @Param("hasta") LocalDateTime hasta);
}