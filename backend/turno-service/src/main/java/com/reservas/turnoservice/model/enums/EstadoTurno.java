package com.reservas.turnoservice.model.enums;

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
}