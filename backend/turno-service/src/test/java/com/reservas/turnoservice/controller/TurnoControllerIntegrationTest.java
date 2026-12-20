package com.reservas.turnoservice.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
class TurnoControllerIntegrationTest {

    // Lunes, siempre en el futuro respecto del reloj real
    private static final String LUNES = "2030-03-04";
    private static final String MARTES = "2030-03-05";
    private static final String VIGENTE_DESDE = "2030-01-01";
    private static final long USUARIO = 5L;
    private static final String TURNO_NO_DISPONIBLE = "El turno no está disponible o ya fue ocupado";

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

    private void insertarHorario(String dia, String inicio, String fin, int duracion, String precio) {
        jdbc.update("""
                INSERT INTO horarios (recurso_id, dia_semana, hora_inicio, hora_fin, duracion_minutos,
                                      precio, vigente_desde, vigente_hasta)
                VALUES (?, ?, CAST(? AS time), CAST(? AS time), ?, ?, CAST(? AS date), NULL)
                """, recursoId, dia, inicio, fin, duracion, new BigDecimal(precio), VIGENTE_DESDE);
    }

    /** Horario de los lunes, vigente desde 2030-01-01 y sin fecha de cierre. */
    private void horarioLunes(String inicio, String fin, int duracion, String precio) {
        insertarHorario("MONDAY", inicio, fin, duracion, precio);
    }

    private void insertarTurno(long usuario, String inicio, String fin, String estado) {
        jdbc.update("""
                INSERT INTO turnos (recurso_id, usuario_id, fecha_jornada, fecha_hora_inicio,
                                    fecha_hora_fin, estado, precio, fecha_creacion, fecha_actualizacion)
                VALUES (?, ?, CAST(? AS date), CAST(? AS timestamp), CAST(? AS timestamp), ?, 40000, now(), now())
                """, recursoId, usuario, LUNES, inicio, fin, estado);
    }

    /** Fecha y hora en punto del lunes de prueba, en el formato del JSON. */
    private static String hora(int hora) {
        return LUNES + "T" + String.format("%02d:00:00", hora);
    }

    private ResultActions reservar(Long recurso, long usuario, String fecha, String inicio, String fin) throws Exception {
        String cuerpo = """
                { "usuarioId": %d, "fecha": "%s", "inicio": "%s", "fin": "%s" }
                """.formatted(usuario, fecha, inicio, fin);
        return mockMvc.perform(post("/api/recursos/{id}/turnos", recurso)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    /** Reserva el turno de una hora que empieza a la hora indicada del lunes. */
    private ResultActions reservarDeLaHora(int hora) throws Exception {
        return reservar(recursoId, USUARIO, LUNES, hora(hora), hora(hora + 1));
    }

    private int contarTurnos() {
        return jdbc.queryForObject("SELECT count(*) FROM turnos", Integer.class);
    }

    // ---------- reservar ----------

    @Test
    void reservar_guardaElTurnoSolicitadoConElPrecioDelHorario() throws Exception {
        horarioLunes("18:00", "23:00", 60, "40000.00");

        reservarDeLaHora(19)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/turnos/1"))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.recursoId").value(recursoId))
                .andExpect(jsonPath("$.recursoNombre").value("Cancha 1"))
                .andExpect(jsonPath("$.usuarioId").value(USUARIO))
                .andExpect(jsonPath("$.fecha").value(LUNES))
                .andExpect(jsonPath("$.inicio").value(hora(19)))
                .andExpect(jsonPath("$.fin").value(hora(20)))
                .andExpect(jsonPath("$.estado").value("SOLICITADO"))
                .andExpect(jsonPath("$.precio").value(40000.0));

        assertThat(jdbc.queryForObject("SELECT estado FROM turnos WHERE id = 1", String.class))
                .isEqualTo("SOLICITADO");
        assertThat(jdbc.queryForObject("SELECT precio FROM turnos WHERE id = 1", BigDecimal.class))
                .isEqualByComparingTo("40000");
    }

    @Test
    void elPrecioDelTurnoEsUnaCopia_unCambioPosteriorDelHorarioNoLoAltera() throws Exception {
        horarioLunes("18:00", "23:00", 60, "40000.00");
        reservarDeLaHora(19).andExpect(status().isCreated());

        jdbc.update("UPDATE horarios SET precio = 99999 WHERE recurso_id = ?", recursoId);

        mockMvc.perform(get("/api/turnos/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.precio").value(40000.0));
    }

    @Test
    void unTurnoReservado_dejaDeAparecerEnLaDisponibilidad() throws Exception {
        horarioLunes("18:00", "23:00", 60, "40000.00");
        reservarDeLaHora(19).andExpect(status().isCreated());

        mockMvc.perform(get("/api/recursos/{id}/disponibilidad", recursoId).param("fecha", LUNES))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].inicio", contains(hora(18), hora(20), hora(21), hora(22))));
    }

    @Test
    void reservarElMismoTurnoDosVeces_laSegundaDa409() throws Exception {
        horarioLunes("18:00", "23:00", 60, "40000.00");
        reservarDeLaHora(19).andExpect(status().isCreated());

        reservar(recursoId, 6L, LUNES, hora(19), hora(20))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(TURNO_NO_DISPONIBLE));

        assertThat(contarTurnos()).isEqualTo(1);
    }

    @Test
    void reservarUnHorarioQueNoEsUnTurnoDeLaDisponibilidad_da409() throws Exception {
        horarioLunes("18:00", "23:00", 60, "40000.00");

        reservar(recursoId, USUARIO, LUNES, hora(19).replace("19:00", "19:30"), hora(20))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(TURNO_NO_DISPONIBLE));

        assertThat(contarTurnos()).isZero();
    }

    @Test
    void reservarConUnFinDistintoAlDelTurnoLibre_da409() throws Exception {
        horarioLunes("18:00", "23:00", 60, "40000.00");

        // Dos horas desde las 19:00: todavía no se pueden reservar turnos seguidos en una sola reserva
        reservar(recursoId, USUARIO, LUNES, hora(19), hora(21))
                .andExpect(status().isConflict());

        assertThat(contarTurnos()).isZero();
    }

    @Test
    void unTurnoCancelado_liberaElLugarYSePuedeReservarDeNuevo() throws Exception {
        horarioLunes("18:00", "23:00", 60, "40000.00");
        insertarTurno(7L, hora(19), hora(20), "CANCELADO");

        reservarDeLaHora(19).andExpect(status().isCreated());

        assertThat(contarTurnos()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM turnos WHERE estado = 'CANCELADO'", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void reservarEnUnRecursoDadoDeBaja_da409() throws Exception {
        horarioLunes("18:00", "23:00", 60, "40000.00");
        jdbc.update("UPDATE recursos SET activo = FALSE WHERE id = ?", recursoId);

        reservarDeLaHora(19).andExpect(status().isConflict());

        assertThat(contarTurnos()).isZero();
    }

    @Test
    void reservarEnUnLocalDadoDeBaja_da409() throws Exception {
        horarioLunes("18:00", "23:00", 60, "40000.00");
        jdbc.update("UPDATE locales SET activo = FALSE WHERE id = ?", localId);

        reservarDeLaHora(19).andExpect(status().isConflict());

        assertThat(contarTurnos()).isZero();
    }

    @Test
    void reservarEnUnRecursoInexistente_da404() throws Exception {
        reservar(9999L, USUARIO, LUNES, hora(19), hora(20))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void reservarUnTurnoDeMadrugada_quedaEnLaJornadaDelLunes() throws Exception {
        horarioLunes("22:00", "02:00", 60, "40000.00");

        reservar(recursoId, USUARIO, LUNES, MARTES + "T00:00:00", MARTES + "T01:00:00")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fecha").value(LUNES))
                .andExpect(jsonPath("$.inicio").value(MARTES + "T00:00:00"));

        assertThat(jdbc.queryForObject("SELECT fecha_jornada FROM turnos WHERE id = 1", java.sql.Date.class)
                .toString()).isEqualTo(LUNES);

        mockMvc.perform(get("/api/recursos/{id}/disponibilidad", recursoId).param("fecha", LUNES))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].inicio",
                        contains(hora(22), hora(23), MARTES + "T01:00:00")));
    }

    @Test
    void conDosFranjasConPreciosDistintos_cadaTurnoGuardaElPrecioDeSuFranja() throws Exception {
        horarioLunes("09:00", "11:00", 60, "30000.00");
        horarioLunes("18:00", "20:00", 60, "45000.00");

        reservarDeLaHora(10).andExpect(status().isCreated()).andExpect(jsonPath("$.precio").value(30000.0));
        reservarDeLaHora(19).andExpect(status().isCreated()).andExpect(jsonPath("$.precio").value(45000.0));
    }

    // ---------- doble reserva simultánea ----------

    @Test
    void conVariosRequestsSimultaneosAlMismoTurno_soloUnoLoConsigueYLosDemasRecibenConflicto() throws Exception {
        horarioLunes("18:00", "23:00", 60, "40000.00");
        int pedidos = 8;

        ExecutorService pool = Executors.newFixedThreadPool(pedidos);
        CountDownLatch salida = new CountDownLatch(1);
        List<Future<Integer>> resultados = new ArrayList<>();
        try {
            for (int i = 0; i < pedidos; i++) {
                long usuario = 100 + i;
                resultados.add(pool.submit(() -> {
                    salida.await(); // todos arrancan juntos
                    return reservar(recursoId, usuario, LUNES, hora(19), hora(20))
                            .andReturn().getResponse().getStatus();
                }));
            }
            salida.countDown();

            List<Integer> codigos = new ArrayList<>();
            for (Future<Integer> resultado : resultados) {
                codigos.add(resultado.get(30, TimeUnit.SECONDS));
            }

            assertThat(codigos).filteredOn(codigo -> codigo == 201).hasSize(1);
            assertThat(codigos).filteredOn(codigo -> codigo == 409).hasSize(pedidos - 1);
        } finally {
            pool.shutdownNow();
        }

        assertThat(contarTurnos()).isEqualTo(1);
    }

    // ---------- consultas ----------

    @Test
    void obtenerUnTurno_devuelveElTurnoConElNombreDelRecurso() throws Exception {
        horarioLunes("18:00", "23:00", 60, "40000.00");
        reservarDeLaHora(19).andExpect(status().isCreated());

        mockMvc.perform(get("/api/turnos/{id}", 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.recursoNombre").value("Cancha 1"))
                .andExpect(jsonPath("$.usuarioId").value(USUARIO))
                .andExpect(jsonPath("$.estado").value("SOLICITADO"));
    }

    @Test
    void obtenerUnTurnoInexistente_da404() throws Exception {
        mockMvc.perform(get("/api/turnos/{id}", 999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void listarLosTurnosDeUnUsuario_losDevuelveDelMasRecienteAlMasAntiguoSoloDeEseUsuario() throws Exception {
        insertarTurno(USUARIO, hora(18), hora(19), "CONFIRMADO");
        insertarTurno(USUARIO, hora(19), hora(20), "CANCELADO");
        insertarTurno(6L, hora(20), hora(21), "CONFIRMADO");
        insertarTurno(USUARIO, hora(21), hora(22), "SOLICITADO");

        mockMvc.perform(get("/api/turnos").param("usuarioId", String.valueOf(USUARIO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[*].inicio", contains(hora(21), hora(19), hora(18))))
                .andExpect(jsonPath("$[*].estado", contains("SOLICITADO", "CANCELADO", "CONFIRMADO")))
                .andExpect(jsonPath("$[0].recursoNombre").value("Cancha 1"));
    }

    @Test
    void listarLosTurnosDeUnUsuarioSinTurnos_devuelveListaVacia() throws Exception {
        mockMvc.perform(get("/api/turnos").param("usuarioId", "42"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }
}