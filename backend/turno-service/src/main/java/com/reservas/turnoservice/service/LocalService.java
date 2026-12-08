package com.reservas.turnoservice.service;

import com.reservas.turnoservice.exception.ConflictoDeNegocioException;
import com.reservas.turnoservice.exception.EntidadNoEncontradaException;
import com.reservas.turnoservice.mapper.LocalMapper;
import com.reservas.turnoservice.model.dto.LocalRequestDTO;
import com.reservas.turnoservice.model.dto.LocalUpdateDTO;
import com.reservas.turnoservice.model.entity.Local;
import com.reservas.turnoservice.model.entity.Rubro;
import com.reservas.turnoservice.repository.LocalRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LocalService {

    private final LocalRepository localRepository;
    private final RubroService rubroService;
    private final LocalMapper localMapper;

    @Transactional
    public Local crear(LocalRequestDTO dto) {
        // Falla con 404 si el rubro no existe
        Rubro rubro = rubroService.buscarPorId(dto.getRubroId());

        Local local = localMapper.toEntity(dto);
        local.setRubro(rubro);
        normalizarTextos(local);
        return localRepository.save(local);
    }

    @Transactional(readOnly = true)
    public Local buscarPorId(Long id) {
        return obtenerOrThrow(id);
    }

    @Transactional(readOnly = true)
    public Page<Local> listarActivos(Long rubroId, Pageable pageable) {
        if (rubroId == null) {
            return localRepository.findByActivoTrue(pageable);
        }
        return localRepository.findByActivoTrueAndRubroId(rubroId, pageable);
    }

    @Transactional
    public Local actualizar(Long id, LocalUpdateDTO dto) {
        Local local = obtenerOrThrow(id);
        if (!local.isActivo()) {
            throw new ConflictoDeNegocioException("El local está dado de baja y no se puede modificar");
        }
        localMapper.actualizarEntity(dto, local);
        normalizarTextos(local);
        // Sin save(): el local ya está administrado por Hibernate y los cambios se guardan al cerrar la transacción
        return local;
    }

    @Transactional
    public void darDeBaja(Long id) {
        Local local = obtenerOrThrow(id);
        local.setActivo(false);
    }

    @Transactional
    public Local reactivar(Long id) {
        Local local = obtenerOrThrow(id);
        local.setActivo(true);
        return local;
    }

    private Local obtenerOrThrow(Long id) {
        return localRepository.findById(id)
                .orElseThrow(() -> new EntidadNoEncontradaException("Local", id));
    }

    private void normalizarTextos(Local local) {
        local.setNombre(local.getNombre() == null ? null : local.getNombre().trim());
        local.setDireccion(local.getDireccion() == null ? null : local.getDireccion().trim());
    }
}