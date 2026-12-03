package com.reservas.turnoservice.repository;

import com.reservas.turnoservice.model.entity.Local;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LocalRepository extends JpaRepository<Local, Long> {
}