package com.reservas.turnoservice.model.enums;

import java.util.EnumSet;
import java.util.Set;

public enum EstadoTurno {
    SOLICITADO,
    CONFIRMADO,
    CANCELADO,
    VENCIDO,
    COMPLETADO,
    AUSENTE;

    /**
     * Indica si un turno en este estado ocupa el horario del recurso.
     * Tiene que coincidir con el WHERE del constraint ex_turnos_sin_solapamiento.
     */
    public boolean bloqueaHorario() {
        return this == SOLICITADO || this == CONFIRMADO || this == COMPLETADO || this == AUSENTE;
    }

    /**
     * Estados a los que puede pasar un turno que está en este estado.
     * Los estados finales no tienen ninguna salida: en particular, un turno cancelado o vencido no
     * se revive, porque su lugar pudo haber sido reservado por otra persona.
     */
    public Set<EstadoTurno> transicionesPermitidas() {
        return switch (this) {
            case SOLICITADO -> EnumSet.of(CONFIRMADO, CANCELADO, VENCIDO);
            case CONFIRMADO -> EnumSet.of(CANCELADO, COMPLETADO, AUSENTE);
            case CANCELADO, VENCIDO, COMPLETADO, AUSENTE -> EnumSet.noneOf(EstadoTurno.class);
        };
    }

    public boolean puedePasarA(EstadoTurno destino) {
        return transicionesPermitidas().contains(destino);
    }

    public boolean esFinal() {
        return transicionesPermitidas().isEmpty();
    }
}