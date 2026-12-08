package com.reservas.turnoservice.service;

import com.reservas.turnoservice.exception.ConflictoDeNegocioException;
import com.reservas.turnoservice.exception.EntidadNoEncontradaException;
import com.reservas.turnoservice.mapper.RecursoMapper;
import com.reservas.turnoservice.model.dto.RecursoRequestDTO;
import com.reservas.turnoservice.model.entity.Local;
import com.reservas.turnoservice.model.entity.Recurso;
import com.reservas.turnoservice.repository.LocalRepository;
import com.reservas.turnoservice.repository.RecursoRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RecursoService {

    private final RecursoRepository recursoRepository;
    private final LocalRepository localRepository;
    private final RecursoMapper recursoMapper;

    @Transactional
    public Recurso crear(Long localId, RecursoRequestDTO dto) {
        Local local = buscarLocal(localId);
        exigirLocalActivo(local);

        Recurso recurso = recursoMapper.toEntity(dto);
        recurso.setLocal(local);
        return recursoRepository.save(recurso);
    }

    @Transactional(readOnly = true)
    public List<Recurso> listarActivosDelLocal(Long localId) {
        buscarLocal(localId); // 404 si el local no existe
        return recursoRepository.findByLocalIdAndActivoTrueOrderByNombreAsc(localId);
    }

    @Transactional(readOnly = true)
    public Recurso buscarPorId(Long id) {
        return buscarRecurso(id);
    }

    @Transactional
    public Recurso actualizar(Long id, RecursoRequestDTO dto) {
        Recurso recurso = buscarRecurso(id);
        if (!recurso.isActivo()) {
            throw new ConflictoDeNegocioException(
                    "No se puede modificar un recurso dado de baja (id " + id + ")");
        }
        exigirLocalActivo(recurso.getLocal());

        recursoMapper.actualizarEntity(dto, recurso);
        return recurso; // dirty checking: se persiste al cerrar la transacción
    }

    @Transactional
    public void darDeBaja(Long id) {
        buscarRecurso(id).setActivo(false);
    }

    @Transactional
    public Recurso reactivar(Long id) {
        Recurso recurso = buscarRecurso(id);
        exigirLocalActivo(recurso.getLocal());
        recurso.setActivo(true);
        return recurso;
    }

    private Local buscarLocal(Long localId) {
        return localRepository.findById(localId)
                .orElseThrow(() -> new EntidadNoEncontradaException("Local", localId));
    }

    private Recurso buscarRecurso(Long id) {
        return recursoRepository.findById(id)
                .orElseThrow(() -> new EntidadNoEncontradaException("Recurso", id));
    }

    private void exigirLocalActivo(Local local) {
        if (!local.isActivo()) {
            throw new ConflictoDeNegocioException(
                    "El local " + local.getId() + " está dado de baja");
        }
    }
}