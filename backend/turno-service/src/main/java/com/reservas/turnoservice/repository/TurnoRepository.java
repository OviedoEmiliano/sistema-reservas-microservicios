package com.reservas.turnoservice.repository;

import com.reservas.turnoservice.model.entity.Turno;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TurnoRepository extends JpaRepository<Turno, Long> {
}