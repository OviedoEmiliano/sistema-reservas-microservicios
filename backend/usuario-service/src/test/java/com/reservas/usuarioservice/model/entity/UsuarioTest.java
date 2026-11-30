package com.reservas.usuarioservice.model.entity;

import com.reservas.usuarioservice.model.entity.Usuario;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UsuarioTest {

    private Usuario usuarioConEmail(String email) {
        Usuario usuario = new Usuario();
        usuario.setEmail(email);
        return usuario;
    }

    @Test
    void equals_mismaInstancia_esTrue() {
        Usuario usuario = usuarioConEmail("juan@test.com");
        assertThat(usuario).isEqualTo(usuario);
    }

    @Test
    void equals_conNull_esFalse() {
        assertThat(usuarioConEmail("juan@test.com")).isNotEqualTo(null);
    }

    @Test
    void equals_conOtroTipo_esFalse() {
        assertThat(usuarioConEmail("juan@test.com")).isNotEqualTo("juan@test.com");
    }

    @Test
    void equals_mismoEmail_esTrueYMismoHashCode() {
        Usuario a = usuarioConEmail("juan@test.com");
        Usuario b = usuarioConEmail("juan@test.com");

        assertThat(a).isEqualTo(b);
        assertThat(a.hashCode()).isEqualTo(b.hashCode());
    }

    @Test
    void equals_distintoEmail_esFalse() {
        assertThat(usuarioConEmail("juan@test.com"))
                .isNotEqualTo(usuarioConEmail("ana@test.com"));
    }

    @Test
    void equals_sinEmail_esFalseAunqueElOtroTampocoTenga() {
        // Dos entidades sin email (no persistidas) no se consideran iguales
        assertThat(usuarioConEmail(null)).isNotEqualTo(usuarioConEmail(null));
    }

    @Test
    void equals_conProxySimulado_comparaPorGetterYMantieneHashCode() {
        Usuario real = usuarioConEmail("juan@test.com");

        // Simula un proxy de Hibernate: es una subclase con los campos vacíos
        // que devuelve los datos a través de los getters
        Usuario proxy = new Usuario() {
            @Override
            public String getEmail() {
                return "juan@test.com";
            }
        };

        assertThat(real).isEqualTo(proxy);
        assertThat(proxy).isEqualTo(real);
        assertThat(proxy.hashCode()).isEqualTo(real.hashCode());
    }
}