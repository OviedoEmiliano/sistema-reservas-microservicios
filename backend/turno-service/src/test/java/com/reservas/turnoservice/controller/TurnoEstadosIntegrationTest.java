package com.reservas.turnoservice.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = "DB_PASSWORD=test")
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class TurnoEstadosIntegrationTest {

    // Lunes de 2030, siempre en el futuro respecto del reloj real (se usa para reservar por HTTP)
    private static final String LUNES = "2030-03-04";
    private static final String VIGENTE_DESDE = "2030-01-01";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private Long localId;
    private Long recursoId;

    @BeforeEach
    void prepararRecurso() {
        jdbc.execute("TRUNCATE turnos, horarios, recursos, locales, rubros RESTART IDENTITY CASCADE");

        // Políticas del rubro: confirmar hasta 60 minutos antes, cancelar con 120 minutos de anticipación
        Long rubroId = jdbc.queryForObject("""
                INSERT INTO rubros (nombre, minutos_limite_confirmacion, minutos_anticipacion_cancelacion)
                VALUES ('Canchas', 60, 120) RETURNING id
                """, Long.class);

        localId = jdbc.queryForObject("""
                INSERT INTO locales (rubro_id, dueno_id, nombre, direccion, fecha_creacion, fecha_actualizacion)
                VALUES (?, 1, 'Club Norte', 'Calle 123', now(), now()) RETURNING id
                """, Long.class, rubroId);

        recursoId = jdbc.queryForObject(
                "INSERT INTO recursos (local_id, nombre) VALUES (?, 'Cancha 1') RETURNING id", Long.class, localId);
    }

    // ---------- helpers ----------

    /** La hora de pared del local, la misma que usa el Clock de la aplicación. */
    private static LocalDateTime ahora() {
        return LocalDateTime.now(ZoneId.of("America/Argentina/Buenos_Aires")).withNano(0);
    }

    /** Inserta un turno de una hora que empieza en el momento indicado, y devuelve su id. */
    private Long insertarTurno(String estado, LocalDateTime inicio) {
        return jdbc.queryForObject("""
                INSERT INTO turnos (recurso_id, usuario_id, fecha_jornada, fecha_hora_inicio,
                                    fecha_hora_fin, estado, precio, fecha_creacion, fecha_actualizacion)
                VALUES (?, 5, ?, ?, ?, ?, 40000, now(), now()) RETURNING id
                """, Long.class, recursoId, inicio.toLocalDate(), inicio, inicio.plusHours(1), estado);
    }

    private String estadoEnLaBase(Long turnoId) {
        return jdbc.queryForObject("SELECT estado FROM turnos WHERE id = ?", String.class, turnoId);
    }

    private ResultActions accion(String accion, Long turnoId) throws Exception {
        return mockMvc.perform(post("/api/turnos/{id}/" + accion, turnoId));
    }

    private void horarioLunes(String inicio, String fin, int duracion, String precio) {
        jdbc.update("""
                INSERT INTO horarios (recurso_id, dia_semana, hora_inicio, hora_fin, duracion_minutos,
                                      precio, vigente_desde, vigente_hasta)
                VALUES (?, 'MONDAY', CAST(? AS time), CAST(? AS time), ?, ?, CAST(? AS date), NULL)
                """, recursoId, inicio, fin, duracion, new BigDecimal(precio), VIGENTE_DESDE);
    }

    private ResultActions reservarDeLaHora(long usuario, int hora) throws Exception {
        String cuerpo = """
                { "usuarioId": %d, "fecha": "%s", "inicio": "%sT%02d:00:00", "fin": "%sT%02d:00:00" }
                """.formatted(usuario, LUNES, LUNES, hora, LUNES, hora + 1);
        return mockMvc.perform(post("/api/recursos/{id}/turnos", recursoId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    // ---------- confirmar ----------

    @Test
    void confirmar_unTurnoSolicitadoConTiempo_loPasaAConfirmadoYLoGuarda() throws Exception {
        Long id = insertarTurno("SOLICITADO", ahora().plusHours(10));

        accion("confirmar", id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.estado").value("CONFIRMADO"))
                .andExpect(jsonPath("$.recursoNombre").value("Cancha 1"));

        assertThat(estadoEnLaBase(id)).isEqualTo("CONFIRMADO");
        mockMvc.perform(get("/api/turnos/{id}", id))
                .andExpect(jsonPath("$.estado").value("CONFIRMADO"));
    }

    @Test
    void confirmar_fueraDelPlazo_da409YElEstadoQuedaIgualEnLaBase() throws Exception {
        // El rubro exige confirmar 60 minutos antes y el turno empieza dentro de 30
        Long id = insertarTurno("SOLICITADO", ahora().plusMinutes(30));

        accion("confirmar", id)
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("El plazo para confirmar el turno ya venció"));

        // La excepción revierte la transacción: el cambio de estado no se guardó
        assertThat(estadoEnLaBase(id)).isEqualTo("SOLICITADO");
    }

    @Test
    void confirmar_conUnaPoliticaDelLocalMasExigenteQueLaDelRubro_da409() throws Exception {
        // Con el límite del rubro (60) sobraría tiempo; el local exige confirmar 10 horas antes
        jdbc.update("UPDATE locales SET minutos_limite_confirmacion = 600 WHERE id = ?", localId);
        Long id = insertarTurno("SOLICITADO", ahora().plusHours(5));

        accion("confirmar", id).andExpect(status().isConflict());

        assertThat(estadoEnLaBase(id)).isEqualTo("SOLICITADO");
    }

    @Test
    void confirmar_unTurnoYaConfirmado_da409PorElEstado() throws Exception {
        Long id = insertarTurno("CONFIRMADO", ahora().plusHours(10));

        accion("confirmar", id)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("No se puede confirmar un turno en estado CONFIRMADO"));
    }

    // ---------- cancelar ----------

    @Test
    void cancelar_liberaElLugar_ySePuedeVolverAReservarElMismoHorario() throws Exception {
        horarioLunes("18:00", "23:00", 60, "40000.00");
        reservarDeLaHora(5L, 19).andExpect(status().isCreated());

        accion("cancelar", 1L)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CANCELADO"));
        assertThat(estadoEnLaBase(1L)).isEqualTo("CANCELADO");

        // El horario vuelve a aparecer como libre
        mockMvc.perform(get("/api/recursos/{id}/disponibilidad", recursoId).param("fecha", LUNES))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));

        // Y otra persona puede reservarlo; el turno cancelado queda como historial
        reservarDeLaHora(6L, 19).andExpect(status().isCreated());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM turnos", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM turnos WHERE estado = 'CANCELADO'", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void cancelar_conMenosAnticipacionDeLaExigida_da409YElEstadoQuedaIgual() throws Exception {
        // El rubro exige 120 minutos de anticipación y el turno empieza dentro de 60
        Long id = insertarTurno("CONFIRMADO", ahora().plusMinutes(60));

        accion("cancelar", id)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail")
                        .value("El turno solo se puede cancelar con al menos 120 minutos de anticipación"));

        assertThat(estadoEnLaBase(id)).isEqualTo("CONFIRMADO");
    }

    @Test
    void cancelar_conUnaPoliticaDelLocalMenosExigenteQueLaDelRubro_loCancela() throws Exception {
        // Con la anticipación del rubro (120) no alcanzaría; el local acepta cancelar hasta 30 minutos antes
        jdbc.update("UPDATE locales SET minutos_anticipacion_cancelacion = 30 WHERE id = ?", localId);
        Long id = insertarTurno("CONFIRMADO", ahora().plusMinutes(60));

        accion("cancelar", id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CANCELADO"));

        assertThat(estadoEnLaBase(id)).isEqualTo("CANCELADO");
    }

    @ParameterizedTest(name = "cancelar un turno {0} → 409")
    @ValueSource(strings = {"CANCELADO", "VENCIDO", "COMPLETADO", "AUSENTE"})
    void cancelar_desdeUnEstadoFinal_da409YElEstadoQuedaIgual(String estado) throws Exception {
        Long id = insertarTurno(estado, ahora().plusHours(10));

        accion("cancelar", id)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("No se puede cancelar un turno en estado " + estado));

        assertThat(estadoEnLaBase(id)).isEqualTo(estado);
    }

    // ---------- completar y marcar ausente ----------

    @Test
    void completar_unTurnoConfirmadoQueYaEmpezo_loPasaACompletado() throws Exception {
        Long id = insertarTurno("CONFIRMADO", ahora().minusHours(2));

        accion("completar", id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("COMPLETADO"));

        assertThat(estadoEnLaBase(id)).isEqualTo("COMPLETADO");
    }

    @Test
    void completar_unTurnoQueTodaviaNoEmpezo_da409YElEstadoQuedaIgual() throws Exception {
        Long id = insertarTurno("CONFIRMADO", ahora().plusHours(3));

        accion("completar", id)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("No se puede completar un turno que todavía no empezó"));

        assertThat(estadoEnLaBase(id)).isEqualTo("CONFIRMADO");
    }

    @Test
    void completar_unTurnoSinConfirmar_da409PorElEstado() throws Exception {
        Long id = insertarTurno("SOLICITADO", ahora().minusHours(2));

        accion("completar", id)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("No se puede completar un turno en estado SOLICITADO"));
    }

    @Test
    void marcarAusente_unTurnoConfirmadoQueYaEmpezo_loPasaAAusente() throws Exception {
        Long id = insertarTurno("CONFIRMADO", ahora().minusHours(2));

        accion("marcar-ausente", id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("AUSENTE"));

        assertThat(estadoEnLaBase(id)).isEqualTo("AUSENTE");
    }

    @Test
    void marcarAusente_unTurnoQueTodaviaNoEmpezo_da409YElEstadoQuedaIgual() throws Exception {
        Long id = insertarTurno("CONFIRMADO", ahora().plusHours(3));

        accion("marcar-ausente", id)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("No se puede marcar como ausente un turno que todavía no empezó"));

        assertThat(estadoEnLaBase(id)).isEqualTo("CONFIRMADO");
    }

    // ---------- reservas que nacen confirmadas ----------

    @Test
    void reservar_cuandoYaNoQuedaTiempoParaConfirmar_elTurnoNaceConfirmadoYSeGuardaAsi() throws Exception {
        horarioLunes("18:00", "23:00", 60, "40000.00");
        // Un límite de unos 9 años deja a cualquier turno de 2030 dentro de la ventana de confirmación
        jdbc.update("UPDATE locales SET minutos_limite_confirmacion = 5000000 WHERE id = ?", localId);

        reservarDeLaHora(5L, 19)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("CONFIRMADO"));

        assertThat(estadoEnLaBase(1L)).isEqualTo("CONFIRMADO");
    }

    // ---------- turno inexistente ----------

    @ParameterizedTest(name = "{0} de un turno inexistente → 404")
    @ValueSource(strings = {"confirmar", "cancelar", "completar", "marcar-ausente"})
    void lasAcciones_conUnTurnoInexistente_dan404(String accion) throws Exception {
        accion(accion, 999L)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
