package com.reservas.turnoservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.reservas.turnoservice.exception.ConflictoDeNegocioException;
import com.reservas.turnoservice.exception.EntidadNoEncontradaException;
import com.reservas.turnoservice.model.entity.Local;
import com.reservas.turnoservice.model.entity.Recurso;
import com.reservas.turnoservice.model.entity.Rubro;
import com.reservas.turnoservice.model.entity.Turno;
import com.reservas.turnoservice.model.enums.EstadoTurno;
import com.reservas.turnoservice.repository.RecursoRepository;
import com.reservas.turnoservice.repository.TurnoRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class TurnoServiceEstadosTest {

    // Lunes 4 de marzo de 2030, 10:00 en Buenos Aires
    private static final LocalDateTime AHORA = LocalDateTime.of(2030, 3, 4, 10, 0);

    @Mock
    private DisponibilidadService disponibilidadService;

    @Mock
    private RecursoRepository recursoRepository;

    @Mock
    private TurnoRepository turnoRepository;

    private TurnoService turnoService;

    @BeforeEach
    void crearService() {
        Clock reloj = Clock.fixed(Instant.parse("2030-03-04T13:00:00Z"), ZoneId.of("America/Argentina/Buenos_Aires"));
        turnoService = new TurnoService(disponibilidadService, recursoRepository, turnoRepository, reloj);
    }

    // ---------- helpers ----------

    /** Turno con política de rubro 60 (confirmar) y 120 (cancelar); el local puede pisarlas. */
    private Turno turno(EstadoTurno estado, LocalDateTime inicio, Integer limiteLocal, Integer anticipacionLocal) {
        Rubro rubro = new Rubro();
        rubro.setNombre("Canchas");
        rubro.setMinutosLimiteConfirmacion(60);
        rubro.setMinutosAnticipacionCancelacion(120);

        Local local = new Local();
        local.setRubro(rubro);
        local.setMinutosLimiteConfirmacion(limiteLocal);
        local.setMinutosAnticipacionCancelacion(anticipacionLocal);

        Recurso recurso = new Recurso();
        recurso.setLocal(local);
        recurso.setNombre("Cancha 1");

        Turno turno = new Turno();
        turno.setRecurso(recurso);
        turno.setFechaHoraInicio(inicio);
        turno.setFechaHoraFin(inicio.plusHours(1));
        ReflectionTestUtils.setField(turno, "estado", estado);

        when(turnoRepository.findConRecursoById(10L)).thenReturn(Optional.of(turno));
        return turno;
    }

    private Turno turno(EstadoTurno estado, LocalDateTime inicio) {
        return turno(estado, inicio, null, null);
    }

    // ---------- confirmar ----------

    @Test
    void confirmar_dentroDelPlazo_pasaAConfirmado() {
        Turno turno = turno(EstadoTurno.SOLICITADO, AHORA.plusHours(9));

        Turno resultado = turnoService.confirmar(10L);

        assertThat(resultado).isSameAs(turno);
        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
    }

    @Test
    void confirmar_justoEnElLimiteDelPlazo_esValido() {
        Turno turno = turno(EstadoTurno.SOLICITADO, AHORA.plusMinutes(60));

        turnoService.confirmar(10L);

        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
    }

    @Test
    void confirmar_pasadoElPlazo_lanzaConflicto() {
        turno(EstadoTurno.SOLICITADO, AHORA.plusMinutes(59));

        assertThatThrownBy(() -> turnoService.confirmar(10L))
                .isInstanceOf(ConflictoDeNegocioException.class)
                .hasMessage("El plazo para confirmar el turno ya venció");
    }

    @Test
    void confirmar_conPoliticaDelLocal_usaLaDelLocalYNoLaDelRubro() {
        // Con la del rubro (60) alcanzaría; el local exige confirmar 10 horas antes
        turno(EstadoTurno.SOLICITADO, AHORA.plusHours(9), 600, null);

        assertThatThrownBy(() -> turnoService.confirmar(10L))
                .isInstanceOf(ConflictoDeNegocioException.class)
                .hasMessage("El plazo para confirmar el turno ya venció");
    }

    @Test
    void confirmar_conUnEstadoQueNoLoPermite_lanzaConflictoPorElEstado() {
        turno(EstadoTurno.CANCELADO, AHORA.plusHours(9));

        assertThatThrownBy(() -> turnoService.confirmar(10L))
                .isInstanceOf(ConflictoDeNegocioException.class)
                .hasMessage("No se puede confirmar un turno en estado CANCELADO");
    }

    // ---------- cancelar ----------

    @Test
    void cancelar_unTurnoSolicitadoDentroDelPlazo_pasaACancelado() {
        Turno turno = turno(EstadoTurno.SOLICITADO, AHORA.plusHours(9));

        turnoService.cancelar(10L);

        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
    }

    @Test
    void cancelar_unTurnoConfirmadoDentroDelPlazo_pasaACancelado() {
        Turno turno = turno(EstadoTurno.CONFIRMADO, AHORA.plusHours(9));

        turnoService.cancelar(10L);

        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
    }

    @Test
    void cancelar_justoEnElLimiteDeLaAnticipacion_esValido() {
        Turno turno = turno(EstadoTurno.CONFIRMADO, AHORA.plusMinutes(120));

        turnoService.cancelar(10L);

        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
    }

    @Test
    void cancelar_conMenosAnticipacionDeLaExigida_lanzaConflictoConLosMinutos() {
        turno(EstadoTurno.CONFIRMADO, AHORA.plusMinutes(119));

        assertThatThrownBy(() -> turnoService.cancelar(10L))
                .isInstanceOf(ConflictoDeNegocioException.class)
                .hasMessage("El turno solo se puede cancelar con al menos 120 minutos de anticipación");
    }

    @Test
    void cancelar_conPoliticaDelLocal_usaLaDelLocalYNoLaDelRubro() {
        // Con la del rubro (120) no alcanzaría; el local acepta cancelar hasta 30 minutos antes
        Turno turno = turno(EstadoTurno.CONFIRMADO, AHORA.plusMinutes(60), null, 30);

        turnoService.cancelar(10L);

        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
    }

    @Test
    void cancelar_desdeUnEstadoFinal_lanzaConflictoPorElEstado() {
        turno(EstadoTurno.COMPLETADO, AHORA.plusHours(9));

        assertThatThrownBy(() -> turnoService.cancelar(10L))
                .isInstanceOf(ConflictoDeNegocioException.class)
                .hasMessage("No se puede cancelar un turno en estado COMPLETADO");
    }

    // ---------- completar ----------

    @Test
    void completar_unTurnoQueYaEmpezo_pasaACompletado() {
        Turno turno = turno(EstadoTurno.CONFIRMADO, AHORA.minusHours(1));

        turnoService.completar(10L);

        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.COMPLETADO);
    }

    @Test
    void completar_justoEnElMomentoDelInicio_esValido() {
        Turno turno = turno(EstadoTurno.CONFIRMADO, AHORA);

        turnoService.completar(10L);

        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.COMPLETADO);
    }

    @Test
    void completar_unTurnoQueTodaviaNoEmpezo_lanzaConflicto() {
        turno(EstadoTurno.CONFIRMADO, AHORA.plusMinutes(1));

        assertThatThrownBy(() -> turnoService.completar(10L))
                .isInstanceOf(ConflictoDeNegocioException.class)
                .hasMessage("No se puede completar un turno que todavía no empezó");
    }

    @Test
    void completar_unTurnoSinConfirmar_lanzaConflictoPorElEstado() {
        turno(EstadoTurno.SOLICITADO, AHORA.minusHours(1));

        assertThatThrownBy(() -> turnoService.completar(10L))
                .isInstanceOf(ConflictoDeNegocioException.class)
                .hasMessage("No se puede completar un turno en estado SOLICITADO");
    }

    // ---------- marcar ausente ----------

    @Test
    void marcarAusente_unTurnoQueYaEmpezo_pasaAAusente() {
        Turno turno = turno(EstadoTurno.CONFIRMADO, AHORA.minusMinutes(15));

        turnoService.marcarAusente(10L);

        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.AUSENTE);
    }

    @Test
    void marcarAusente_unTurnoQueTodaviaNoEmpezo_lanzaConflicto() {
        turno(EstadoTurno.CONFIRMADO, AHORA.plusMinutes(1));

        assertThatThrownBy(() -> turnoService.marcarAusente(10L))
                .isInstanceOf(ConflictoDeNegocioException.class)
                .hasMessage("No se puede marcar como ausente un turno que todavía no empezó");
    }

    @Test
    void marcarAusente_unTurnoSinConfirmar_lanzaConflictoPorElEstado() {
        turno(EstadoTurno.SOLICITADO, AHORA.minusHours(1));

        assertThatThrownBy(() -> turnoService.marcarAusente(10L))
                .isInstanceOf(ConflictoDeNegocioException.class)
                .hasMessage("No se puede marcar como ausente un turno en estado SOLICITADO");
    }

    // ---------- turno inexistente ----------

    @Test
    void lasAcciones_conUnTurnoInexistente_lanzanNoEncontrado() {
        when(turnoRepository.findConRecursoById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> turnoService.confirmar(99L)).isInstanceOf(EntidadNoEncontradaException.class);
        assertThatThrownBy(() -> turnoService.cancelar(99L)).isInstanceOf(EntidadNoEncontradaException.class);
        assertThatThrownBy(() -> turnoService.completar(99L)).isInstanceOf(EntidadNoEncontradaException.class);
        assertThatThrownBy(() -> turnoService.marcarAusente(99L)).isInstanceOf(EntidadNoEncontradaException.class);
    }
}