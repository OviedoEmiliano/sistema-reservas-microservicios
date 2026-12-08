package com.reservas.turnoservice.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void entidadNoEncontrada_respondeNotFoundConElMensaje() {
        ProblemDetail problema = handler.handleNoEncontrada(new EntidadNoEncontradaException("Rubro", 7L));

        assertThat(problema.getStatus()).isEqualTo(HttpStatus.NOT_FOUND.value());
        assertThat(problema.getTitle()).isEqualTo("No encontrado");
        assertThat(problema.getDetail()).isEqualTo("Rubro no encontrado con ID: 7");
    }

    @Test
    void conflictoDeNegocio_respondeConflictConElMensaje() {
        ProblemDetail problema = handler.handleConflicto(new ConflictoDeNegocioException("Ya existe un rubro con ese nombre"));

        assertThat(problema.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat(problema.getTitle()).isEqualTo("Conflicto");
        assertThat(problema.getDetail()).isEqualTo("Ya existe un rubro con ese nombre");
    }

    @Test
    void errorInesperado_respondeInternalServerErrorSinFiltrarElMensaje() {
        ProblemDetail problema = handler.handleGenerico(new RuntimeException("password=secreta, tabla=usuarios"));

        assertThat(problema.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
        assertThat(problema.getDetail()).doesNotContain("secreta").doesNotContain("usuarios");
    }
    @Test
    void campoDeOrdenInvalido_respondeBadRequestConLosCamposPermitidos() {
        ProblemDetail problema = handler.handleCampoOrdenInvalido(
                new CampoOrdenInvalidoException("foo", List.of("id", "nombre")));

        assertThat(problema.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat(problema.getTitle()).isEqualTo("Parámetro de orden inválido");
        assertThat(problema.getDetail()).contains("foo").contains("id").contains("nombre");
    }
}