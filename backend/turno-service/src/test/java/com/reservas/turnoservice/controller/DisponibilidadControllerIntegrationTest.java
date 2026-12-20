package com.reservas.turnoservice.controller;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = "DB_PASSWORD=test")
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class DisponibilidadControllerIntegrationTest {

    // Lunes, siempre en el futuro respecto del reloj real
    private static final String LUNES = "2030-03-04";
    private static final String MARTES = "2030-03-05";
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

        Long rubroId = jdbc.queryForObject("""
                INSERT INTO rubros (nombre, minutos_limite_confirmacion, minutos_anticipacion_cancelacion)
                VALUES ('Canchas', 60, 120) RETURNING id
                """, Long.class);

        localId = jdbc.queryForObject("""
                INSERT INTO locales (rubro_id, dueno_id, nombre, direccion, fecha_creacion, fecha_actualizacion)
                VALUES (?, 1, 'Club Norte', 'Calle 123', now(), now()) RETURNING id
                """, Long.class, rubroId);

        recursoId = crearRecurso("Cancha 1");
    }

    // ---------- helpers ----------

    private Long crearRecurso(String nombre) {
        return jdbc.queryForObject(
                "INSERT INTO recursos (local_id, nombre) VALUES (?, ?) RETURNING id", Long.class, localId, nombre);
    }

    private void insertarHorario(Long recurso, String dia, String inicio, String fin, int duracion,
                                 String precio, String desde, String hasta) {
        jdbc.update("""
                INSERT INTO horarios (recurso_id, dia_semana, hora_inicio, hora_fin, duracion_minutos,
                                      precio, vigente_desde, vigente_hasta)
                VALUES (?, ?, CAST(? AS time), CAST(? AS time), ?, ?, CAST(? AS date), CAST(? AS date))
                """, recurso, dia, inicio, fin, duracion, new BigDecimal(precio), desde, hasta);
    }

    /** Horario de los lunes, vigente desde 2030-01-01 y sin fecha de cierre. */
    private void horarioLunes(String inicio, String fin, int duracion, String precio) {
        insertarHorario(recursoId, "MONDAY", inicio, fin, duracion, precio, VIGENTE_DESDE, null);
    }

    private void insertarTurno(Long recurso, String jornada, String inicio, String fin, String estado) {
        jdbc.update("""
                INSERT INTO turnos (recurso_id, usuario_id, fecha_jornada, fecha_hora_inicio,
                                    fecha_hora_fin, estado, precio, fecha_creacion, fecha_actualizacion)
                VALUES (?, 1, CAST(? AS date), CAST(? AS timestamp), CAST(? AS timestamp), ?, 40000, now(), now())
                """, recurso, jornada, inicio, fin, estado);
    }

    private void turnoLunes(String horaInicio, String horaFin, String estado) {
        insertarTurno(recursoId, LUNES, LUNES + "T" + horaInicio + ":00", LUNES + "T" + horaFin + ":00", estado);
    }

    private static String lunes(String hora) {
        return LUNES + "T" + hora + ":00";
    }

    private org.springframework.test.web.servlet.ResultActions consultar(Long recurso, String fecha) throws Exception {
        return mockMvc.perform(get("/api/recursos/{id}/disponibilidad", recurso).param("fecha", fecha));
    }

    // ---------- cálculo de turnos libres ----------

    @Test
    void sinReservas_devuelveTodosLosTurnosDeLaFranjaConSuPrecio() throws Exception {
        horarioLunes("18:00", "23:00", 60, "40000.00");

        consultar(recursoId, LUNES)
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[0].inicio").value(lunes("18:00")))
                .andExpect(jsonPath("$[0].fin").value(lunes("19:00")))
                .andExpect(jsonPath("$[0].precio").value(40000.0))
                .andExpect(jsonPath("$[4].inicio").value(lunes("22:00")));
    }

    @Test
    void losTurnosEnEstadosQueOcupanElHorario_noSeOfrecen() throws Exception {
        horarioLunes("18:00", "23:00", 60, "40000.00");
        turnoLunes("19:00", "20:00", "CONFIRMADO");
        turnoLunes("20:00", "21:00", "SOLICITADO");

        consultar(recursoId, LUNES)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].inicio", contains(lunes("18:00"), lunes("21:00"), lunes("22:00"))));
    }

    @Test
    void losTurnosCompletadosYAusentes_tambienOcupanElHorario() throws Exception {
        horarioLunes("18:00", "23:00", 60, "40000.00");
        turnoLunes("18:00", "19:00", "COMPLETADO");
        turnoLunes("19:00", "20:00", "AUSENTE");

        consultar(recursoId, LUNES)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].inicio", contains(lunes("20:00"), lunes("21:00"), lunes("22:00"))));
    }

    @Test
    void losTurnosCanceladosYVencidos_liberanElLugar() throws Exception {
        horarioLunes("18:00", "23:00", 60, "40000.00");
        turnoLunes("19:00", "20:00", "CANCELADO");
        turnoLunes("20:00", "21:00", "VENCIDO");

        consultar(recursoId, LUNES)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));
    }

    @Test
    void unaReservaDeTresHoras_sacaLosTresTurnosQueOcupa() throws Exception {
        horarioLunes("18:00", "23:00", 60, "40000.00");
        turnoLunes("19:00", "22:00", "CONFIRMADO");

        consultar(recursoId, LUNES)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].inicio", contains(lunes("18:00"), lunes("22:00"))));
    }

    @Test
    void lasReservasDeOtroRecurso_noAfectanLaDisponibilidad() throws Exception {
        horarioLunes("18:00", "23:00", 60, "40000.00");
        Long otroRecurso = crearRecurso("Cancha 2");
        insertarTurno(otroRecurso, LUNES, lunes("19:00"), lunes("20:00"), "CONFIRMADO");

        consultar(recursoId, LUNES)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));
    }

    @Test
    void conDosFranjasElMismoDia_devuelveLosTurnosOrdenadosConElPrecioDeCadaUna() throws Exception {
        horarioLunes("18:00", "20:00", 60, "45000.00");
        horarioLunes("09:00", "11:00", 60, "30000.00");

        consultar(recursoId, LUNES)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].inicio",
                        contains(lunes("09:00"), lunes("10:00"), lunes("18:00"), lunes("19:00"))))
                .andExpect(jsonPath("$[0].precio").value(30000.0))
                .andExpect(jsonPath("$[3].precio").value(45000.0));
    }

    @Test
    void conUnaFranjaQueCruzaLaMedianoche_losTurnosDeMadrugadaSonDeLaJornadaDelLunes() throws Exception {
        horarioLunes("22:00", "02:00", 60, "40000.00");
        // Reserva del martes de 00:00 a 01:00, que pertenece a la jornada del lunes
        insertarTurno(recursoId, LUNES, MARTES + "T00:00:00", MARTES + "T01:00:00", "CONFIRMADO");

        consultar(recursoId, LUNES)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].inicio",
                        contains(lunes("22:00"), lunes("23:00"), MARTES + "T01:00:00")))
                .andExpect(jsonPath("$[2].fin").value(MARTES + "T02:00:00"));
    }

    // ---------- vigencia de los horarios ----------

    @Test
    void conHorariosDeOtroDiaDeLaSemana_devuelveListaVacia() throws Exception {
        insertarHorario(recursoId, "TUESDAY", "18:00", "23:00", 60, "40000.00", VIGENTE_DESDE, null);

        consultar(recursoId, LUNES)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void elUltimoDiaDeVigencia_todaviaSeOfrece() throws Exception {
        insertarHorario(recursoId, "MONDAY", "18:00", "20:00", 60, "40000.00", VIGENTE_DESDE, LUNES);

        consultar(recursoId, LUNES)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void unHorarioCerradoAntesDeLaFecha_noSeOfrece() throws Exception {
        insertarHorario(recursoId, "MONDAY", "18:00", "23:00", 60, "40000.00", VIGENTE_DESDE, "2030-02-25");

        consultar(recursoId, LUNES)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void unHorarioQueTodaviaNoEmpezo_noSeOfrece() throws Exception {
        insertarHorario(recursoId, "MONDAY", "18:00", "23:00", 60, "40000.00", "2030-03-11", null);

        consultar(recursoId, LUNES)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void conUnaFechaPasada_devuelveListaVaciaAunqueHayaHorarioVigente() throws Exception {
        // Lunes 6 de enero de 2020
        insertarHorario(recursoId, "MONDAY", "18:00", "23:00", 60, "40000.00", "2019-01-01", null);

        consultar(recursoId, "2020-01-06")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    // ---------- bajas y errores ----------

    @Test
    void conElRecursoDadoDeBaja_devuelveListaVacia() throws Exception {
        horarioLunes("18:00", "23:00", 60, "40000.00");
        jdbc.update("UPDATE recursos SET activo = FALSE WHERE id = ?", recursoId);

        consultar(recursoId, LUNES)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void conElLocalDadoDeBaja_devuelveListaVacia() throws Exception {
        horarioLunes("18:00", "23:00", 60, "40000.00");
        jdbc.update("UPDATE locales SET activo = FALSE WHERE id = ?", localId);

        consultar(recursoId, LUNES)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void conUnRecursoInexistente_devuelve404() throws Exception {
        consultar(9999L, LUNES)
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void conUnaFechaMalFormateada_devuelve400() throws Exception {
        consultar(recursoId, "15/03/2030")
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));
    }
}