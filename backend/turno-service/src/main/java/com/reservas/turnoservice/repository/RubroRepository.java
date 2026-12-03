package com.reservas.turnoservice.repository;

import com.reservas.turnoservice.model.entity.Rubro;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RubroRepository extends JpaRepository<Rubro, Long> {
}