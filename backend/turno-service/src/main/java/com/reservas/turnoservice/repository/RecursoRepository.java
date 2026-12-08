package com.reservas.turnoservice.repository;

import com.reservas.turnoservice.model.entity.Recurso;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecursoRepository extends JpaRepository<Recurso, Long> {

    // Trae el local junto con el recurso: con open-in-view=false no hay carga lazy fuera del service.
    @Override
    @EntityGraph(attributePaths = "local")
    Optional<Recurso> findById(Long id);

    List<Recurso> findByLocalIdAndActivoTrueOrderByNombreAsc(Long localId);
}