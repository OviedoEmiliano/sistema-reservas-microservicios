package com.reservas.turnoservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.reservas.turnoservice.exception.ConflictoDeNegocioException;
import com.reservas.turnoservice.exception.EntidadNoEncontradaException;
import com.reservas.turnoservice.model.dto.TurnoLibreDTO;
import com.reservas.turnoservice.model.dto.TurnoRequestDTO;
import com.reservas.turnoservice.model.entity.Local;
import com.reservas.turnoservice.model.entity.Recurso;
import com.reservas.turnoservice.model.entity.Rubro;
import com.reservas.turnoservice.model.entity.Turno;
import com.reservas.turnoservice.model.enums.EstadoTurno;
import com.reservas.turnoservice.repository.RecursoRepository;
import com.reservas.turnoservice.repository.TurnoRepository;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class TurnoServiceTest {

    private static final LocalDate LUNES = LocalDate.of(2030, 3, 4);

    @Mock
    private DisponibilidadService disponibilidadService;

    @Mock
    private RecursoRepository recursoRepository;

    @Mock
    private TurnoRepository turnoRepository;

    private TurnoService turnoService;

    // ---------- helpers ----------

    @BeforeEach
    void crearService() {
        // Lunes 4 de marzo de 2030, 10:00 en Buenos Aires
        Clock reloj = Clock.fixed(Instant.parse("2030-03-04T13:00:00Z"), ZoneId.of("America/Argentina/Buenos_Aires"));
        turnoService = new TurnoService(disponibilidadService, recursoRepository, turnoRepository, reloj);
    }
    private Recurso recurso() {
        return recurso(null);
    }

    private Recurso recurso(Integer limiteConfirmacionLocal) {
        Rubro rubro = new Rubro();
        rubro.setNombre("Canchas");
        rubro.setMinutosLimiteConfirmacion(60);
        rubro.setMinutosAnticipacionCancelacion(120);

        Local local = new Local();
        local.setRubro(rubro);
        local.setMinutosLimiteConfirmacion(limiteConfirmacionLocal);

        Recurso recurso = new Recurso();
        ReflectionTestUtils.setField(recurso, "id", 1L);
        recurso.setNombre("Cancha 1");
        recurso.setLocal(local);
        return recurso;
    }

    private TurnoLibreDTO libre(LocalDateTime inicio, LocalDateTime fin, String precio) {
        return new TurnoLibreDTO(inicio, fin, new BigDecimal(precio));
    }

    private TurnoLibreDTO libreDeLaHora(int hora, String precio) {
        return libre(LUNES.atTime(hora, 0), LUNES.atTime(hora + 1, 0), precio);
    }

    private TurnoRequestDTO pedido(LocalDate fecha, LocalDateTime inicio, LocalDateTime fin) {
        return new TurnoRequestDTO(5L, fecha, inicio, fin);
    }

    private TurnoRequestDTO pedidoDeLaHora(int hora) {
        return pedido(LUNES, LUNES.atTime(hora, 0), LUNES.atTime(hora + 1, 0));
    }

    private void hayTurnosLibres(TurnoLibreDTO... libres) {
        when(disponibilidadService.turnosLibres(1L, LUNES)).thenReturn(List.of(libres));
    }

    private void elRepositoryGuardaYDevuelveElMismoTurno() {
        when(recursoRepository.findById(1L)).thenReturn(Optional.of(recurso()));
        when(turnoRepository.saveAndFlush(any(Turno.class))).thenAnswer(invocacion -> invocacion.getArgument(0));
    }

    // ---------- reserva exitosa ----------

    @Test
    void reservar_conUnTurnoLibre_guardaElTurnoConSusDatosYEstadoSolicitado() {
        hayTurnosLibres(libreDeLaHora(19, "40000.00"));
        elRepositoryGuardaYDevuelveElMismoTurno();

        Turno resultado = turnoService.reservar(1L, pedidoDeLaHora(19));

        ArgumentCaptor<Turno> captor = ArgumentCaptor.forClass(Turno.class);
        verify(turnoRepository).saveAndFlush(captor.capture());
        Turno guardado = captor.getValue();
        assertThat(guardado.getRecurso().getId()).isEqualTo(1L);
        assertThat(guardado.getUsuarioId()).isEqualTo(5L);
        assertThat(guardado.getFechaJornada()).isEqualTo(LUNES);
        assertThat(guardado.getFechaHoraInicio()).isEqualTo(LUNES.atTime(19, 0));
        assertThat(guardado.getFechaHoraFin()).isEqualTo(LUNES.atTime(20, 0));
        assertThat(guardado.getPrecio()).isEqualByComparingTo("40000");
        assertThat(guardado.getEstado()).isEqualTo(EstadoTurno.SOLICITADO);
        assertThat(resultado).isSameAs(guardado);
    }

    @Test
    void reservar_conVariosTurnosLibres_eligeElQueCoincideYCopiaSuPrecio() {
        hayTurnosLibres(libreDeLaHora(18, "30000.00"), libreDeLaHora(19, "40000.00"), libreDeLaHora(20, "45000.00"));
        elRepositoryGuardaYDevuelveElMismoTurno();

        Turno resultado = turnoService.reservar(1L, pedidoDeLaHora(20));

        assertThat(resultado.getFechaHoraInicio()).isEqualTo(LUNES.atTime(20, 0));
        assertThat(resultado.getPrecio()).isEqualByComparingTo("45000");
    }

    @Test
    void reservar_unTurnoDeMadrugada_laJornadaEsLaFechaPedidaYNoLaDelInicio() {
        // Franja de 22 a 02 del lunes: el turno de las 00:00 es del martes, pero de la jornada del lunes
        LocalDateTime inicio = LUNES.plusDays(1).atTime(0, 0);
        LocalDateTime fin = LUNES.plusDays(1).atTime(1, 0);
        hayTurnosLibres(libre(inicio, fin, "40000.00"));
        elRepositoryGuardaYDevuelveElMismoTurno();

        Turno resultado = turnoService.reservar(1L, pedido(LUNES, inicio, fin));

        assertThat(resultado.getFechaJornada()).isEqualTo(LUNES);
        assertThat(resultado.getFechaHoraInicio()).isEqualTo(inicio);
    }

    @Test
    void reservar_cuandoYaNoQuedaTiempoParaConfirmar_elTurnoNaceConfirmado() {
        // Son las 10:00 y el límite del rubro es 60: un turno de las 10:30 ya no llega a confirmarse
        LocalDateTime inicio = LUNES.atTime(10, 30);
        LocalDateTime fin = LUNES.atTime(11, 30);
        hayTurnosLibres(libre(inicio, fin, "40000.00"));
        elRepositoryGuardaYDevuelveElMismoTurno();

        Turno resultado = turnoService.reservar(1L, pedido(LUNES, inicio, fin));

        assertThat(resultado.getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
    }

    @Test
    void reservar_justoEnElLimiteDeConfirmacion_elTurnoQuedaSolicitado() {
        // A las 10:00 con límite 60, un turno de las 11:00 todavía puede confirmarse
        LocalDateTime inicio = LUNES.atTime(11, 0);
        LocalDateTime fin = LUNES.atTime(12, 0);
        hayTurnosLibres(libre(inicio, fin, "40000.00"));
        elRepositoryGuardaYDevuelveElMismoTurno();

        Turno resultado = turnoService.reservar(1L, pedido(LUNES, inicio, fin));

        assertThat(resultado.getEstado()).isEqualTo(EstadoTurno.SOLICITADO);
    }

    @Test
    void reservar_conPoliticaDelLocal_usaElLimiteDelLocalYNoElDelRubro() {
        // Con el límite del rubro (60) quedaría SOLICITADO; el local exige confirmar 10 horas antes
        hayTurnosLibres(libreDeLaHora(19, "40000.00"));
        when(recursoRepository.findById(1L)).thenReturn(Optional.of(recurso(600)));
        when(turnoRepository.saveAndFlush(any(Turno.class))).thenAnswer(invocacion -> invocacion.getArgument(0));

        Turno resultado = turnoService.reservar(1L, pedidoDeLaHora(19));

        assertThat(resultado.getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
    }

    // ---------- turno que no se puede reservar ----------

    @Test
    void reservar_conUnInicioQueNoCoincideConNingunTurnoLibre_lanzaConflicto() {
        hayTurnosLibres(libreDeLaHora(19, "40000.00"));
        TurnoRequestDTO pedido = pedido(LUNES, LUNES.atTime(19, 30), LUNES.atTime(20, 0));

        assertThatThrownBy(() -> turnoService.reservar(1L, pedido))
                .isInstanceOf(ConflictoDeNegocioException.class)
                .hasMessage(TurnoService.TURNO_NO_DISPONIBLE);

        verifyNoInteractions(recursoRepository, turnoRepository);
    }

    @Test
    void reservar_conUnFinQueNoCoincideConElTurnoLibre_lanzaConflicto() {
        hayTurnosLibres(libreDeLaHora(19, "40000.00"));
        // Mismo inicio, pero el pedido dura dos horas y el turno libre una
        TurnoRequestDTO pedido = pedido(LUNES, LUNES.atTime(19, 0), LUNES.atTime(21, 0));

        assertThatThrownBy(() -> turnoService.reservar(1L, pedido))
                .isInstanceOf(ConflictoDeNegocioException.class)
                .hasMessage(TurnoService.TURNO_NO_DISPONIBLE);

        verifyNoInteractions(recursoRepository, turnoRepository);
    }

    @Test
    void reservar_sinTurnosLibres_lanzaConflicto() {
        // Cubre un turno ya ocupado, una fecha sin horarios y un recurso o local dados de baja
        hayTurnosLibres();

        assertThatThrownBy(() -> turnoService.reservar(1L, pedidoDeLaHora(19)))
                .isInstanceOf(ConflictoDeNegocioException.class)
                .hasMessage(TurnoService.TURNO_NO_DISPONIBLE);

        verifyNoInteractions(recursoRepository, turnoRepository);
    }

    @Test
    void reservar_siElRecursoNoExiste_propagaElNoEncontrado() {
        when(disponibilidadService.turnosLibres(1L, LUNES)).thenThrow(EntidadNoEncontradaException.class);

        assertThatThrownBy(() -> turnoService.reservar(1L, pedidoDeLaHora(19)))
                .isInstanceOf(EntidadNoEncontradaException.class);

        verifyNoInteractions(recursoRepository, turnoRepository);
    }

    // ---------- carrera entre dos reservas ----------

    @Test
    void reservar_siLaBaseRechazaElSolapamiento_lanzaConflicto() {
        hayTurnosLibres(libreDeLaHora(19, "40000.00"));
        when(recursoRepository.findById(1L)).thenReturn(Optional.of(recurso()));
        when(turnoRepository.saveAndFlush(any(Turno.class))).thenThrow(new DataIntegrityViolationException(
                "could not execute statement",
                new RuntimeException("ERROR: conflicting key value violates exclusion constraint \"ex_turnos_sin_solapamiento\"")));

        assertThatThrownBy(() -> turnoService.reservar(1L, pedidoDeLaHora(19)))
                .isInstanceOf(ConflictoDeNegocioException.class)
                .hasMessage(TurnoService.TURNO_NO_DISPONIBLE);
    }

    @Test
    void reservar_conOtraViolacionDeIntegridad_noLaTraduceAConflicto() {
        hayTurnosLibres(libreDeLaHora(19, "40000.00"));
        when(recursoRepository.findById(1L)).thenReturn(Optional.of(recurso()));
        when(turnoRepository.saveAndFlush(any(Turno.class))).thenThrow(new DataIntegrityViolationException(
                "could not execute statement",
                new RuntimeException("ERROR: null value in column \"precio\" violates not-null constraint")));

        assertThatThrownBy(() -> turnoService.reservar(1L, pedidoDeLaHora(19)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .isNotInstanceOf(ConflictoDeNegocioException.class);
    }

    // ---------- consultas ----------

    @Test
    void obtener_conUnIdExistente_devuelveElTurno() {
        Turno turno = new Turno();
        when(turnoRepository.findConRecursoById(10L)).thenReturn(Optional.of(turno));

        assertThat(turnoService.obtener(10L)).isSameAs(turno);
    }

    @Test
    void obtener_conUnIdInexistente_lanzaNoEncontrado() {
        when(turnoRepository.findConRecursoById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> turnoService.obtener(99L))
                .isInstanceOf(EntidadNoEncontradaException.class);
    }

    @Test
    void listarPorUsuario_devuelveLosTurnosQueDevuelveElRepositoryEnSuOrden() {
        Turno reciente = new Turno();
        Turno antiguo = new Turno();
        when(turnoRepository.findByUsuarioIdOrderByFechaHoraInicioDesc(5L)).thenReturn(List.of(reciente, antiguo));

        assertThat(turnoService.listarPorUsuario(5L)).containsExactly(reciente, antiguo);
    }

    @Test
    void listarPorUsuario_sinTurnos_devuelveListaVacia() {
        when(turnoRepository.findByUsuarioIdOrderByFechaHoraInicioDesc(5L)).thenReturn(List.of());

        assertThat(turnoService.listarPorUsuario(5L)).isEmpty();
    }
}