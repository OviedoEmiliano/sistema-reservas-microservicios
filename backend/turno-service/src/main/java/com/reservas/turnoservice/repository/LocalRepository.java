package com.reservas.turnoservice.repository;

import com.reservas.turnoservice.model.entity.Local;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface LocalRepository extends JpaRepository<Local, Long> {

    // Trae el rubro en la misma consulta: el response lo necesita y, con open-in-view
    // desactivado, no se puede cargar después fuera del service
    @Override
    @EntityGraph(attributePaths = "rubro")
    Optional<Local> findById(Long id);

    @EntityGraph(attributePaths = "rubro")
    Page<Local> findByActivoTrue(Pageable pageable);

    @EntityGraph(attributePaths = "rubro")
    Page<Local> findByActivoTrueAndRubroId(Long rubroId, Pageable pageable);
}