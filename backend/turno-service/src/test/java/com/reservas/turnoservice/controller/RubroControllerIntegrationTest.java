package com.reservas.turnoservice.controller;

import com.reservas.turnoservice.model.entity.Rubro;
import com.reservas.turnoservice.repository.RubroRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "DB_PASSWORD=test")
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class RubroControllerIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RubroRepository rubroRepository;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void limpiarTablas() {
        jdbc.execute("TRUNCATE turnos, recursos, locales, rubros RESTART IDENTITY CASCADE");
    }

    private String json(String nombre, int confirmacion, int cancelacion) {
        return """
                { "nombre": "%s", "minutosLimiteConfirmacion": %d, "minutosAnticipacionCancelacion": %d }
                """.formatted(nombre, confirmacion, cancelacion);
    }

    // Crea un rubro por HTTP y devuelve la URL de su header Location
    private String crearRubro(String nombre) throws Exception {
        return mockMvc.perform(post("/api/rubros")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(nombre, 180, 180)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
    }

    @Test
    void crearUnRubro_sePersisteYSePuedeConsultar() throws Exception {
        String location = crearRubro("Canchas");

        mockMvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Canchas"))
                .andExpect(jsonPath("$.minutosLimiteConfirmacion").value(180))
                .andExpect(jsonPath("$.minutosAnticipacionCancelacion").value(180));
    }

    @Test
    void crearUnRubro_conNombreRepetidoSinImportarMayusculas_devuelve409() throws Exception {
        crearRubro("Canchas");

        mockMvc.perform(post("/api/rubros")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("canchas", 60, 60)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflicto"));
    }

    @Test
    void listarRubros_losDevuelveOrdenadosPorNombre() throws Exception {
        crearRubro("Peluqueria");
        crearRubro("Canchas");

        mockMvc.perform(get("/api/rubros"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].nombre").value("Canchas"))
                .andExpect(jsonPath("$[1].nombre").value("Peluqueria"));
    }

    @Test
    void actualizarUnRubro_persisteLosCambios() throws Exception {
        String location = crearRubro("Canchas");

        mockMvc.perform(put(location)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("Canchas de futbol", 120, 240)))
                .andExpect(status().isOk());

        mockMvc.perform(get(location))
                .andExpect(jsonPath("$.nombre").value("Canchas de futbol"))
                .andExpect(jsonPath("$.minutosLimiteConfirmacion").value(120))
                .andExpect(jsonPath("$.minutosAnticipacionCancelacion").value(240));
    }

    @Test
    void actualizarUnRubro_conElNombreDeOtro_devuelve409() throws Exception {
        crearRubro("Canchas");
        String locationPeluqueria = crearRubro("Peluqueria");

        mockMvc.perform(put(locationPeluqueria)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("Canchas", 60, 60)))
                .andExpect(status().isConflict());
    }

    @Test
    void actualizarUnRubro_conSuPropioNombre_noEsConflicto() throws Exception {
        String location = crearRubro("Canchas");

        mockMvc.perform(put(location)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("Canchas", 90, 90)))
                .andExpect(status().isOk());
    }

    @Test
    void laBaseRechazaDosRubrosConElMismoNombre_conElConstraintEsperado() {
        rubroRepository.saveAndFlush(rubroConNombre("Canchas"));

        // Se guarda directo con el repository, salteando el chequeo previo del service,
        // para que sea la base la que rechace el duplicado
        assertThatThrownBy(() -> rubroRepository.saveAndFlush(rubroConNombre("Canchas")))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(ex -> assertThat(
                        ((DataIntegrityViolationException) ex).getMostSpecificCause().getMessage())
                        .contains("uk_rubros_nombre"));
    }

    private Rubro rubroConNombre(String nombre) {
        Rubro rubro = new Rubro();
        rubro.setNombre(nombre);
        rubro.setMinutosLimiteConfirmacion(60);
        rubro.setMinutosAnticipacionCancelacion(60);
        return rubro;
    }
}