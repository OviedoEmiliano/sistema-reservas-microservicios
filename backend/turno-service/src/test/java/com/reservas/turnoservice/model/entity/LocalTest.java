package com.reservas.turnoservice.model.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LocalTest {

    private Local localConRubro() {
        Rubro rubro = new Rubro();
        rubro.setNombre("Canchas");
        rubro.setMinutosLimiteConfirmacion(60);
        rubro.setMinutosAnticipacionCancelacion(120);

        Local local = new Local();
        local.setRubro(rubro);
        return local;
    }

    @Test
    void sinPoliticaPropia_usaLaDelRubro() {
        Local local = localConRubro();

        assertThat(local.getMinutosLimiteConfirmacionEfectivo()).isEqualTo(60);
        assertThat(local.getMinutosAnticipacionCancelacionEfectivo()).isEqualTo(120);
    }

    @Test
    void conPoliticaPropia_usaLaDelLocal() {
        Local local = localConRubro();
        local.setMinutosLimiteConfirmacion(30);
        local.setMinutosAnticipacionCancelacion(240);

        assertThat(local.getMinutosLimiteConfirmacionEfectivo()).isEqualTo(30);
        assertThat(local.getMinutosAnticipacionCancelacionEfectivo()).isEqualTo(240);
    }

    @Test
    void cadaPoliticaSeResuelvePorSeparado() {
        Local local = localConRubro();
        local.setMinutosLimiteConfirmacion(30); // solo pisa la confirmación

        assertThat(local.getMinutosLimiteConfirmacionEfectivo()).isEqualTo(30);
        assertThat(local.getMinutosAnticipacionCancelacionEfectivo()).isEqualTo(120);
    }
}