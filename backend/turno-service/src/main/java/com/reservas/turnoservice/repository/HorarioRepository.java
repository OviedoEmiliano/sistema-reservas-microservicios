package com.reservas.turnoservice.repository;

import com.reservas.turnoservice.model.entity.Horario;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HorarioRepository extends JpaRepository<Horario, Long> {
}