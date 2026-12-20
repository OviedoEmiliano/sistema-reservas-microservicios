package com.reservas.turnoservice.service;

import com.reservas.turnoservice.exception.ConflictoDeNegocioException;
import com.reservas.turnoservice.exception.EntidadNoEncontradaException;
import com.reservas.turnoservice.model.dto.TurnoLibreDTO;
import com.reservas.turnoservice.model.dto.TurnoRequestDTO;
import com.reservas.turnoservice.model.entity.Recurso;
import com.reservas.turnoservice.model.entity.Turno;
import com.reservas.turnoservice.repository.RecursoRepository;
import com.reservas.turnoservice.repository.TurnoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class TurnoService {

    static final String TURNO_NO_DISPONIBLE = "El turno no está disponible o ya fue ocupado";
    private static final String CONSTRAINT_SOLAPAMIENTO = "ex_turnos_sin_solapamiento";

    private final DisponibilidadService disponibilidadService;
    private final RecursoRepository recursoRepository;
    private final TurnoRepository turnoRepository;

    /**
     * Reserva un turno que tiene que coincidir exactamente con uno de los que devuelve la disponibilidad.
     * El precio no lo manda el cliente: se copia del turno libre.
     */
    @Transactional
    public Turno reservar(Long recursoId, TurnoRequestDTO dto) {
        // Lanza 404 si el recurso no existe, y devuelve lista vacía si el recurso o su local están de baja
        TurnoLibreDTO libre = disponibilidadService.turnosLibres(recursoId, dto.fecha()).stream()
                .filter(t -> t.inicio().equals(dto.inicio()) && t.fin().equals(dto.fin()))
                .findFirst()
                .orElseThrow(() -> new ConflictoDeNegocioException(TURNO_NO_DISPONIBLE));

        // Ya sabemos que existe: turnosLibres lanzó el 404 si no
        Recurso recurso = recursoRepository.findById(recursoId).orElseThrow();

        Turno turno = new Turno();
        turno.setRecurso(recurso);
        turno.setUsuarioId(dto.usuarioId());
        turno.setFechaJornada(dto.fecha());
        turno.setFechaHoraInicio(libre.inicio());
        turno.setFechaHoraFin(libre.fin());
        turno.setPrecio(libre.precio());

        try {
            // saveAndFlush para que el constraint de la base salte acá y no al cerrar la transacción
            return turnoRepository.saveAndFlush(turno);
        } catch (DataIntegrityViolationException ex) {
            if (esSolapamiento(ex)) {
                throw new ConflictoDeNegocioException(TURNO_NO_DISPONIBLE);
            }
            throw ex; // cualquier otro problema de datos no es un conflicto de reserva
        }
    }

    private boolean esSolapamiento(DataIntegrityViolationException ex) {
        String mensaje = ex.getMostSpecificCause().getMessage();
        return mensaje != null && mensaje.contains(CONSTRAINT_SOLAPAMIENTO);
    }
    @Transactional(readOnly = true)
    public Turno obtener(Long id) {
        return turnoRepository.findConRecursoById(id)
                .orElseThrow(() -> new EntidadNoEncontradaException("Turno", id));
    }

    @Transactional(readOnly = true)
    public List<Turno> listarPorUsuario(Long usuarioId) {
        return turnoRepository.findByUsuarioIdOrderByFechaHoraInicioDesc(usuarioId);
    }

}
