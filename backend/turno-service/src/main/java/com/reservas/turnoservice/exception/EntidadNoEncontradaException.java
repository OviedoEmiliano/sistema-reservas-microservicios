package com.reservas.turnoservice.exception;

public class EntidadNoEncontradaException extends RuntimeException {
    public  EntidadNoEncontradaException(String entidad, Long id) {
        super(entidad + " no encontrado con ID: " + id);
    }
}