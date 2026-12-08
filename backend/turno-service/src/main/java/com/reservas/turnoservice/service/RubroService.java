package com.reservas.turnoservice.service;

import com.reservas.turnoservice.exception.ConflictoDeNegocioException;
import com.reservas.turnoservice.exception.EntidadNoEncontradaException;
import com.reservas.turnoservice.mapper.RubroMapper;
import com.reservas.turnoservice.model.dto.RubroRequestDTO;
import com.reservas.turnoservice.model.entity.Rubro;
import com.reservas.turnoservice.repository.RubroRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class RubroService {

    private static final String CONSTRAINT_NOMBRE_UNICO = "uk_rubros_nombre";

    private final RubroRepository rubroRepository;
    private final RubroMapper rubroMapper;

    @Transactional
    public Rubro crear(Rubro rubro) {
        rubro.setNombre(normalizarNombre(rubro.getNombre()));
        if (rubroRepository.existsByNombreIgnoreCase(rubro.getNombre())) {
            throw nombreDuplicado(rubro.getNombre());
        }
        return guardar(rubro);
    }

    @Transactional(readOnly = true)
    public List<Rubro> listar() {
        return rubroRepository.findAllByOrderByNombreAsc();
    }

    @Transactional(readOnly = true)
    public Rubro buscarPorId(Long id) {
        return obtenerOrThrow(id);
    }

    @Transactional
    public Rubro actualizar(Long id, RubroRequestDTO dto) {
        Rubro rubro = obtenerOrThrow(id);
        String nombre = normalizarNombre(dto.getNombre());
        if (rubroRepository.existsByNombreIgnoreCaseAndIdNot(nombre, id)) {
            throw nombreDuplicado(nombre);
        }
        rubroMapper.actualizarEntity(dto, rubro);
        rubro.setNombre(nombre);
        return guardar(rubro);
    }

    private Rubro guardar(Rubro rubro) {
        try {
            // saveAndFlush envía el SQL ahora, dentro del try: si la base rechaza el nombre,
            // la excepción se captura acá y no al hacer commit, fuera de este método
            return rubroRepository.saveAndFlush(rubro);
        } catch (DataIntegrityViolationException ex) {
            if (esViolacionDeNombreUnico(ex)) {
                throw nombreDuplicado(rubro.getNombre());
            }
            throw ex;
        }
    }

    private Rubro obtenerOrThrow(Long id) {
        return rubroRepository.findById(id)
                .orElseThrow(() -> new EntidadNoEncontradaException("Rubro", id));
    }

    private String normalizarNombre(String nombre) {
        return nombre == null ? null : nombre.trim();
    }

    private ConflictoDeNegocioException nombreDuplicado(String nombre) {
        return new ConflictoDeNegocioException("Ya existe un rubro con el nombre: " + nombre);
    }

    private boolean esViolacionDeNombreUnico(DataIntegrityViolationException ex) {
        String mensaje = ex.getMostSpecificCause().getMessage();
        return mensaje != null && mensaje.contains(CONSTRAINT_NOMBRE_UNICO);
    }
}