package com.reservas.turnoservice.model.enums;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EstadoTurnoTest {

    @Test
    void bloqueanElHorario_soloSolicitadoConfirmadoCompletadoYAusente() {
        List<EstadoTurno> bloquean = Arrays.stream(EstadoTurno.values())
                .filter(EstadoTurno::bloqueaHorario)
                .toList();

        assertThat(bloquean).containsExactlyInAnyOrder(
                EstadoTurno.SOLICITADO,
                EstadoTurno.CONFIRMADO,
                EstadoTurno.COMPLETADO,
                EstadoTurno.AUSENTE);
    }

    @Test
    void noBloqueanElHorario_canceladoYVencido() {
        assertThat(EstadoTurno.CANCELADO.bloqueaHorario()).isFalse();
        assertThat(EstadoTurno.VENCIDO.bloqueaHorario()).isFalse();
    }
}