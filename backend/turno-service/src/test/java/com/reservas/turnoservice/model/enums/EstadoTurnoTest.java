package com.reservas.turnoservice.model.enums;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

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

    // ---------- transiciones ----------

    @Test
    void desdeSolicitado_sePuedeIrAConfirmadoCanceladoOVencido() {
        assertThat(EstadoTurno.SOLICITADO.transicionesPermitidas()).containsExactlyInAnyOrder(
                EstadoTurno.CONFIRMADO, EstadoTurno.CANCELADO, EstadoTurno.VENCIDO);
    }

    @Test
    void desdeConfirmado_sePuedeIrACanceladoCompletadoOAusente() {
        assertThat(EstadoTurno.CONFIRMADO.transicionesPermitidas()).containsExactlyInAnyOrder(
                EstadoTurno.CANCELADO, EstadoTurno.COMPLETADO, EstadoTurno.AUSENTE);
    }

    @ParameterizedTest(name = "{0} es un estado final")
    @EnumSource(names = {"CANCELADO", "VENCIDO", "COMPLETADO", "AUSENTE"})
    void losEstadosFinales_noTienenNingunaTransicion(EstadoTurno estado) {
        assertThat(estado.transicionesPermitidas()).isEmpty();
        assertThat(estado.esFinal()).isTrue();
    }

    @Test
    void solicitadoYConfirmado_noSonFinales() {
        assertThat(EstadoTurno.SOLICITADO.esFinal()).isFalse();
        assertThat(EstadoTurno.CONFIRMADO.esFinal()).isFalse();
    }

    @ParameterizedTest(name = "{0} no puede pasar a si mismo")
    @EnumSource(EstadoTurno.class)
    void ningunEstadoPuedePasarASiMismo(EstadoTurno estado) {
        assertThat(estado.puedePasarA(estado)).isFalse();
    }

    @ParameterizedTest(name = "{0} a {1} permitido: {2}")
    @CsvSource({
            "SOLICITADO, CONFIRMADO, true",
            "SOLICITADO, CANCELADO,  true",
            "SOLICITADO, VENCIDO,    true",
            "SOLICITADO, COMPLETADO, false",   // no se completa algo que nunca se confirmó
            "SOLICITADO, AUSENTE,    false",
            "CONFIRMADO, SOLICITADO, false",   // no se vuelve atrás
            "CONFIRMADO, VENCIDO,    false",   // vence solo lo que no se confirmó
            "CANCELADO,  CONFIRMADO, false",   // un turno cancelado no se revive
            "VENCIDO,    SOLICITADO, false",
            "COMPLETADO, AUSENTE,    false"
    })
    void puedePasarA_respetaLaTablaDeTransiciones(EstadoTurno origen, EstadoTurno destino, boolean permitida) {
        assertThat(origen.puedePasarA(destino)).isEqualTo(permitida);
    }

    @Test
    void ningunaTransicionRevivaUnLugarLiberado() {
        // Si un estado que libera el lugar pudiera volver a uno que lo ocupa, podría chocar con otra reserva
        for (EstadoTurno origen : EstadoTurno.values()) {
            if (!origen.bloqueaHorario()) {
                assertThat(origen.transicionesPermitidas())
                        .noneMatch(EstadoTurno::bloqueaHorario);
            }
        }
    }
}