package com.reservas.turnoservice.model.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.reservas.turnoservice.exception.ConflictoDeNegocioException;
import com.reservas.turnoservice.model.enums.EstadoTurno;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

class TurnoTest {

    /** Arma un turno directamente en un estado, sin pasar por las transiciones. */
    private Turno turnoEn(EstadoTurno estado) {
        Turno turno = new Turno();
        ReflectionTestUtils.setField(turno, "estado", estado);
        return turno;
    }

    // ---------- transiciones válidas ----------

    @Test
    void unTurnoNuevo_empiezaSolicitado() {
        assertThat(new Turno().getEstado()).isEqualTo(EstadoTurno.SOLICITADO);
    }

    @Test
    void confirmar_desdeSolicitado_pasaAConfirmado() {
        Turno turno = turnoEn(EstadoTurno.SOLICITADO);

        turno.confirmar();

        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CONFIRMADO);
    }

    @Test
    void cancelar_desdeSolicitado_pasaACancelado() {
        Turno turno = turnoEn(EstadoTurno.SOLICITADO);

        turno.cancelar();

        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
    }

    @Test
    void cancelar_desdeConfirmado_pasaACancelado() {
        Turno turno = turnoEn(EstadoTurno.CONFIRMADO);

        turno.cancelar();

        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
    }

    @Test
    void completar_desdeConfirmado_pasaACompletado() {
        Turno turno = turnoEn(EstadoTurno.CONFIRMADO);

        turno.completar();

        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.COMPLETADO);
    }

    @Test
    void marcarAusente_desdeConfirmado_pasaAAusente() {
        Turno turno = turnoEn(EstadoTurno.CONFIRMADO);

        turno.marcarAusente();

        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.AUSENTE);
    }

    @Test
    void vencer_desdeSolicitado_pasaAVencido() {
        Turno turno = turnoEn(EstadoTurno.SOLICITADO);

        turno.vencer();

        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.VENCIDO);
    }

    @Test
    void unTurnoPuedeRecorrerElFlujoCompleto_solicitadoConfirmadoCompletado() {
        Turno turno = new Turno();

        turno.confirmar();
        turno.completar();

        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.COMPLETADO);
    }

    // ---------- transiciones inválidas ----------

    @ParameterizedTest(name = "confirmar desde {0} → conflicto")
    @EnumSource(value = EstadoTurno.class, mode = EnumSource.Mode.EXCLUDE, names = "SOLICITADO")
    void confirmar_desdeCualquierOtroEstado_lanzaConflictoYNoCambiaElEstado(EstadoTurno estado) {
        Turno turno = turnoEn(estado);

        assertThatThrownBy(turno::confirmar)
                .isInstanceOf(ConflictoDeNegocioException.class)
                .hasMessage("No se puede confirmar un turno en estado " + estado);
        assertThat(turno.getEstado()).isEqualTo(estado);
    }

    @ParameterizedTest(name = "cancelar desde {0} → conflicto")
    @EnumSource(value = EstadoTurno.class, mode = EnumSource.Mode.EXCLUDE, names = {"SOLICITADO", "CONFIRMADO"})
    void cancelar_desdeUnEstadoFinal_lanzaConflictoYNoCambiaElEstado(EstadoTurno estado) {
        Turno turno = turnoEn(estado);

        assertThatThrownBy(turno::cancelar)
                .isInstanceOf(ConflictoDeNegocioException.class)
                .hasMessage("No se puede cancelar un turno en estado " + estado);
        assertThat(turno.getEstado()).isEqualTo(estado);
    }

    @ParameterizedTest(name = "completar desde {0} → conflicto")
    @EnumSource(value = EstadoTurno.class, mode = EnumSource.Mode.EXCLUDE, names = "CONFIRMADO")
    void completar_desdeCualquierEstadoQueNoSeaConfirmado_lanzaConflictoYNoCambiaElEstado(EstadoTurno estado) {
        Turno turno = turnoEn(estado);

        assertThatThrownBy(turno::completar)
                .isInstanceOf(ConflictoDeNegocioException.class)
                .hasMessage("No se puede completar un turno en estado " + estado);
        assertThat(turno.getEstado()).isEqualTo(estado);
    }

    @ParameterizedTest(name = "marcar ausente desde {0} → conflicto")
    @EnumSource(value = EstadoTurno.class, mode = EnumSource.Mode.EXCLUDE, names = "CONFIRMADO")
    void marcarAusente_desdeCualquierEstadoQueNoSeaConfirmado_lanzaConflictoYNoCambiaElEstado(EstadoTurno estado) {
        Turno turno = turnoEn(estado);

        assertThatThrownBy(turno::marcarAusente)
                .isInstanceOf(ConflictoDeNegocioException.class)
                .hasMessage("No se puede marcar como ausente un turno en estado " + estado);
        assertThat(turno.getEstado()).isEqualTo(estado);
    }

    @ParameterizedTest(name = "vencer desde {0} → conflicto")
    @EnumSource(value = EstadoTurno.class, mode = EnumSource.Mode.EXCLUDE, names = "SOLICITADO")
    void vencer_desdeCualquierOtroEstado_lanzaConflictoYNoCambiaElEstado(EstadoTurno estado) {
        Turno turno = turnoEn(estado);

        assertThatThrownBy(turno::vencer)
                .isInstanceOf(ConflictoDeNegocioException.class)
                .hasMessage("No se puede vencer un turno en estado " + estado);
        assertThat(turno.getEstado()).isEqualTo(estado);
    }
}