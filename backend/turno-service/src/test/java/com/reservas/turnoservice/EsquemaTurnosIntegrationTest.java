package com.reservas.turnoservice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = "DB_PASSWORD=test")
@Testcontainers(disabledWithoutDocker = true)
class EsquemaTurnosIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private JdbcTemplate jdbc;

    private Long recursoId;

    @BeforeEach
    void prepararRecurso() {
        jdbc.execute("TRUNCATE turnos, recursos, locales, rubros RESTART IDENTITY CASCADE");

        Long rubroId = jdbc.queryForObject("""
                INSERT INTO rubros (nombre, minutos_limite_confirmacion, minutos_anticipacion_cancelacion)
                VALUES ('Canchas', 60, 120) RETURNING id
                """, Long.class);

        Long localId = jdbc.queryForObject("""
                INSERT INTO locales (rubro_id, dueno_id, nombre, direccion, fecha_creacion, fecha_actualizacion)
                VALUES (?, 1, 'Club Norte', 'Calle 123', now(), now()) RETURNING id
                """, Long.class, rubroId);

        recursoId = jdbc.queryForObject("""
                INSERT INTO recursos (local_id, nombre) VALUES (?, 'Cancha 1') RETURNING id
                """, Long.class, localId);
    }

    private void insertarTurno(String inicio, String fin, String estado) {
        jdbc.update("""
                INSERT INTO turnos (recurso_id, usuario_id, fecha_jornada, fecha_hora_inicio,
                                    fecha_hora_fin, estado, precio, fecha_creacion, fecha_actualizacion)
                VALUES (?, 1, CAST(? AS date), CAST(? AS timestamp), CAST(? AS timestamp), ?, 40000, now(), now())
                """, recursoId, inicio.substring(0, 10), inicio, fin, estado);
    }

    @Test
    void flywayCreaLasTablasDelEsquema() {
        List<String> tablas = jdbc.queryForList("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = 'public'
                """, String.class);

        assertThat(tablas).contains("rubros", "locales", "recursos", "horarios", "turnos",
                "flyway_schema_history");
    }

    @Test
    void dosTurnosSolapadosDelMismoRecurso_laBaseRechazaElSegundo() {
        insertarTurno("2026-12-10 18:00:00", "2026-12-10 19:00:00", "CONFIRMADO");

        assertThatThrownBy(() ->
                insertarTurno("2026-12-10 18:30:00", "2026-12-10 19:30:00", "SOLICITADO"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ex_turnos_sin_solapamiento");
    }

    @Test
    void unTurnoCancelado_noBloqueaElHorario() {
        insertarTurno("2026-12-10 18:00:00", "2026-12-10 19:00:00", "CANCELADO");

        assertThatCode(() ->
                insertarTurno("2026-12-10 18:00:00", "2026-12-10 19:00:00", "SOLICITADO"))
                .doesNotThrowAnyException();
    }

    @Test
    void turnosConsecutivos_noSeConsideranSolapados() {
        insertarTurno("2026-12-10 18:00:00", "2026-12-10 19:00:00", "CONFIRMADO");

        assertThatCode(() ->
                insertarTurno("2026-12-10 19:00:00", "2026-12-10 20:00:00", "CONFIRMADO"))
                .doesNotThrowAnyException();
    }
    @Test
    void unTurnoConPrecioNegativo_laBaseLoRechaza() {
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO turnos (recurso_id, usuario_id, fecha_jornada, fecha_hora_inicio,
                                    fecha_hora_fin, estado, precio, fecha_creacion, fecha_actualizacion)
                VALUES (?, 1, DATE '2026-12-10', TIMESTAMP '2026-12-10 18:00:00',
                        TIMESTAMP '2026-12-10 19:00:00', 'CONFIRMADO', -1, now(), now())
                """, recursoId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_turnos_precio");
    }
}