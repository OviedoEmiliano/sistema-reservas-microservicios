package com.reservas.turnoservice.repository;

import com.reservas.turnoservice.model.entity.Recurso;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecursoRepository extends JpaRepository<Recurso, Long> {
}