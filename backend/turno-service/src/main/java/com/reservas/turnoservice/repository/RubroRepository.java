package com.reservas.turnoservice.repository;

import com.reservas.turnoservice.model.entity.Rubro;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RubroRepository extends JpaRepository<Rubro, Long> {

    List<Rubro> findAllByOrderByNombreAsc();

    boolean existsByNombreIgnoreCase(String nombre);

    boolean existsByNombreIgnoreCaseAndIdNot(String nombre, Long id);
}