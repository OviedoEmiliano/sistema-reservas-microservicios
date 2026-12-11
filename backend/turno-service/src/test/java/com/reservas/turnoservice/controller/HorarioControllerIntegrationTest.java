package com.reservas.turnoservice.controller;

import com.reservas.turnoservice.model.entity.Rubro;
import com.reservas.turnoservice.repository.RubroRepository;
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

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "DB_PASSWORD=test")
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class HorarioControllerIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RubroRepository rubroRepository;

    @Autowired
    private JdbcTemplate jdbc;

    private Long rubroCanchasId;

    @BeforeEach
    void prepararRubro() {
        // RESTART IDENTITY: los ids vuelven a empezar en 1, así que el primer horario creado es el 1
        jdbc.execute("TRUNCATE turnos, horarios, recursos, locales, rubros RESTART IDENTITY CASCADE");
        Rubro rubro = new Rubro();
        rubro.setNombre("Canchas");
        rubro.setMinutosLimiteConfirmacion(180);
        rubro.setMinutosAnticipacionCancelacion(240);
        rubroCanchasId = rubroRepository.saveAndFlush(rubro).getId();
    }

    // ---------- helpers ----------

    private String crearLocal(String nombre) throws Exception {
        return mockMvc.perform(post("/api/locales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "rubroId": %d, "duenoId": 5, "nombre": "%s", "direccion": "Calle 123" }
                                """.formatted(rubroCanchasId, nombre)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
    }

    private String crearRecurso(String localLocation, String nombre) throws Exception {
        return mockMvc.perform(post(localLocation + "/recursos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"nombre\": \"%s\" }".formatted(nombre)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
    }

    // Duración fija de 60 minutos y precio 40000.50; hasta == null significa "sin fecha de cierre"
    private String json(String dias, String inicio, String fin, String desde, String hasta) {
        String vigencia = hasta == null
                ? "\"vigenteDesde\": \"%s\"".formatted(desde)
                : "\"vigenteDesde\": \"%s\", \"vigenteHasta\": \"%s\"".formatted(desde, hasta);
        return """
                { "dias": %s, "horaInicio": "%s", "horaFin": "%s", "duracionMinutos": 60, "precio": 40000.50, %s }
                """.formatted(dias, inicio, fin, vigencia);
    }

    private void crearHorario(String recurso, String dias, String inicio, String fin,
                              String desde, String hasta) throws Exception {
        mockMvc.perform(post(recurso + "/horarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(dias, inicio, fin, desde, hasta)))
                .andExpect(status().isCreated());
    }

    // ---------- alta y listado ----------

    @Test
    void crearVariosDias_guardaElPrecioYListaOrdenadoPorDiaDeLaSemana() throws Exception {
        String recurso = crearRecurso(crearLocal("Club Norte"), "Cancha 1");

        mockMvc.perform(post(recurso + "/horarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("[\"FRIDAY\", \"MONDAY\", \"WEDNESDAY\"]", "18:00", "23:00", "2026-01-01", null)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost" + recurso.substring("http://localhost".length()) + "/horarios"))
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].diaSemana").value("MONDAY"))
                .andExpect(jsonPath("$[1].diaSemana").value("WEDNESDAY"))
                .andExpect(jsonPath("$[2].diaSemana").value("FRIDAY"));

        // La base, ordenando por texto, devolvería FRIDAY primero: el orden correcto lo aplica el service
        mockMvc.perform(get(recurso + "/horarios"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].diaSemana").value("MONDAY"))
                .andExpect(jsonPath("$[1].diaSemana").value("WEDNESDAY"))
                .andExpect(jsonPath("$[2].diaSemana").value("FRIDAY"))
                .andExpect(jsonPath("$[0].horaInicio").value(startsWith("18:00")))
                .andExpect(jsonPath("$[0].horaFin").value(startsWith("23:00")))
                .andExpect(jsonPath("$[0].duracionMinutos").value(60))
                .andExpect(jsonPath("$[0].precio").value(40000.5))
                .andExpect(jsonPath("$[0].vigenteDesde").value("2026-01-01"))
                .andExpect(jsonPath("$[0].vigenteHasta").doesNotExist());
    }

    @Test
    void crearUnaFranjaQueCruzaLaMedianoche_seGuardaYSeListaCompleta() throws Exception {
        String recurso = crearRecurso(crearLocal("Club Norte"), "Cancha 1");

        crearHorario(recurso, "[\"FRIDAY\"]", "22:00", "02:00", "2026-01-01", null);

        mockMvc.perform(get(recurso + "/horarios"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].horaInicio").value(startsWith("22:00")))
                .andExpect(jsonPath("$[0].horaFin").value(startsWith("02:00")));
    }

    // ---------- solapamientos ----------

    @Test
    void crearUnHorarioQueSePisaConUnoGuardado_devuelve409YNoGuardaNingunDia() throws Exception {
        String recurso = crearRecurso(crearLocal("Club Norte"), "Cancha 1");
        crearHorario(recurso, "[\"MONDAY\"]", "18:00", "23:00", "2026-01-01", null);

        // El martes estaría libre, pero el lunes se pisa: el request entero se rechaza
        mockMvc.perform(post(recurso + "/horarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("[\"TUESDAY\", \"MONDAY\"]", "22:00", "02:00", "2026-01-01", null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("se superpone")));

        mockMvc.perform(get(recurso + "/horarios"))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void crearHorariosContiguosOSeparados_noSeConsideraSolapamiento() throws Exception {
        String recurso = crearRecurso(crearLocal("Club Norte"), "Cancha 1");

        crearHorario(recurso, "[\"MONDAY\"]", "18:00", "23:00", "2026-01-01", null);
        crearHorario(recurso, "[\"MONDAY\"]", "23:00", "02:00", "2026-01-01", null); // empieza donde termina el anterior
        crearHorario(recurso, "[\"MONDAY\"]", "09:00", "13:00", "2026-01-01", null); // otra franja del mismo día

        mockMvc.perform(get(recurso + "/horarios"))
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].horaInicio").value(startsWith("09:00")))
                .andExpect(jsonPath("$[1].horaInicio").value(startsWith("18:00")))
                .andExpect(jsonPath("$[2].horaInicio").value(startsWith("23:00")));
    }

    @Test
    void crearHorariosConVigenciasQueNoSeCruzan_noSeSolapan_peroElUltimoDiaDeVigenciaCuenta() throws Exception {
        String recurso = crearRecurso(crearLocal("Club Norte"), "Cancha 1");
        crearHorario(recurso, "[\"MONDAY\"]", "18:00", "23:00", "2026-01-01", "2026-03-31");

        // Empieza el día siguiente al cierre: es válido
        crearHorario(recurso, "[\"MONDAY\"]", "18:00", "23:00", "2026-04-01", null);

        // Empieza el mismo día en que termina el primero: se pisan
        mockMvc.perform(post(recurso + "/horarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("[\"MONDAY\"]", "18:00", "23:00", "2026-03-31", "2026-04-15")))
                .andExpect(status().isConflict());
    }

    @Test
    void elMismoHorarioEnOtroRecurso_noSeSolapa() throws Exception {
        String local = crearLocal("Club Norte");
        String cancha1 = crearRecurso(local, "Cancha 1");
        String cancha2 = crearRecurso(local, "Cancha 2");

        crearHorario(cancha1, "[\"MONDAY\"]", "18:00", "23:00", "2026-01-01", null);
        crearHorario(cancha2, "[\"MONDAY\"]", "18:00", "23:00", "2026-01-01", null);

        mockMvc.perform(get(cancha1 + "/horarios")).andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get(cancha2 + "/horarios")).andExpect(jsonPath("$.length()").value(1));
    }

    // ---------- cierre ----------

    @Test
    void cerrarUnHorario_loOcultaDelListadoPorDefectoYPermiteCrearUnoNuevo() throws Exception {
        String recurso = crearRecurso(crearLocal("Club Norte"), "Cancha 1");
        crearHorario(recurso, "[\"MONDAY\"]", "18:00", "23:00", "2026-01-01", null);

        mockMvc.perform(post("/api/horarios/1/cerrar").param("fecha", "2026-06-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vigenteHasta").value("2026-06-30"));

        // Cerrado en el pasado: no aparece por defecto, sí con incluirCerrados
        mockMvc.perform(get(recurso + "/horarios"))
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get(recurso + "/horarios").param("incluirCerrados", "true"))
                .andExpect(jsonPath("$.length()").value(1));

        // El "cambio de horario": se crea uno nuevo desde el día siguiente
        crearHorario(recurso, "[\"MONDAY\"]", "18:00", "23:00", "2026-07-01", null);

        mockMvc.perform(get(recurso + "/horarios"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].vigenteDesde").value("2026-07-01"));
        mockMvc.perform(get(recurso + "/horarios").param("incluirCerrados", "true"))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].vigenteDesde").value("2026-01-01"))
                .andExpect(jsonPath("$[1].vigenteDesde").value("2026-07-01"));
    }

    @Test
    void cerrarConFechasInvalidas_devuelve409_yAcortarUnCierreSiSePuede() throws Exception {
        String recurso = crearRecurso(crearLocal("Club Norte"), "Cancha 1");
        crearHorario(recurso, "[\"MONDAY\"]", "18:00", "23:00", "2026-03-01", null);

        // Antes de que empiece la vigencia
        mockMvc.perform(post("/api/horarios/1/cerrar").param("fecha", "2026-02-28"))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/horarios/1/cerrar").param("fecha", "2026-06-30"))
                .andExpect(status().isOk());

        // Extender un cierre ya establecido no es cerrar
        mockMvc.perform(post("/api/horarios/1/cerrar").param("fecha", "2026-07-31"))
                .andExpect(status().isConflict());

        // Acortarlo sí
        mockMvc.perform(post("/api/horarios/1/cerrar").param("fecha", "2026-05-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vigenteHasta").value("2026-05-31"));
    }

    @Test
    void cerrarUnHorarioInexistente_devuelve404() throws Exception {
        mockMvc.perform(post("/api/horarios/999/cerrar"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Horario no encontrado con ID: 999"));
    }

    // ---------- recurso y local ----------

    @Test
    void conUnRecursoInexistente_elAltaYElListadoDevuelven404() throws Exception {
        mockMvc.perform(post("/api/recursos/999/horarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("[\"MONDAY\"]", "18:00", "23:00", "2026-01-01", null)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Recurso no encontrado con ID: 999"));

        mockMvc.perform(get("/api/recursos/999/horarios"))
                .andExpect(status().isNotFound());
    }

    @Test
    void crearUnHorarioEnUnRecursoDadoDeBaja_devuelve409() throws Exception {
        String recurso = crearRecurso(crearLocal("Club Norte"), "Cancha 1");
        mockMvc.perform(delete(recurso)).andExpect(status().isNoContent());

        mockMvc.perform(post(recurso + "/horarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("[\"MONDAY\"]", "18:00", "23:00", "2026-01-01", null)))
                .andExpect(status().isConflict());
    }

    @Test
    void crearUnHorarioEnUnRecursoDeUnLocalDadoDeBaja_devuelve409() throws Exception {
        String local = crearLocal("Club Norte");
        String recurso = crearRecurso(local, "Cancha 1");
        mockMvc.perform(delete(local)).andExpect(status().isNoContent());

        mockMvc.perform(post(recurso + "/horarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("[\"MONDAY\"]", "18:00", "23:00", "2026-01-01", null)))
                .andExpect(status().isConflict());
    }
}