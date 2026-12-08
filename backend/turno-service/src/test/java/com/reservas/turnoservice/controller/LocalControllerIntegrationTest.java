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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "DB_PASSWORD=test")
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class LocalControllerIntegrationTest {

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
        jdbc.execute("TRUNCATE turnos, recursos, locales, rubros RESTART IDENTITY CASCADE");
        rubroCanchasId = crearRubro("Canchas", 180, 240);
    }

    private Long crearRubro(String nombre, int confirmacion, int cancelacion) {
        Rubro rubro = new Rubro();
        rubro.setNombre(nombre);
        rubro.setMinutosLimiteConfirmacion(confirmacion);
        rubro.setMinutosAnticipacionCancelacion(cancelacion);
        return rubroRepository.saveAndFlush(rubro).getId();
    }

    private String jsonLocal(Long rubroId, String nombre, String politicas) {
        return """
                { "rubroId": %d, "duenoId": 5, "nombre": "%s", "direccion": "Calle 123" %s }
                """.formatted(rubroId, nombre, politicas);
    }

    // Crea un local por HTTP y devuelve la URL de su header Location
    private String crearLocal(Long rubroId, String nombre) throws Exception {
        return mockMvc.perform(post("/api/locales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonLocal(rubroId, nombre, "")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
    }

    @Test
    void crearUnLocal_devuelveElRubroYLaPoliticaDelRubroSinErroresDeCargaLazy() throws Exception {
        String location = crearLocal(rubroCanchasId, "Club Norte");

        mockMvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Club Norte"))
                .andExpect(jsonPath("$.rubroId").value(rubroCanchasId))
                .andExpect(jsonPath("$.rubroNombre").value("Canchas"))
                .andExpect(jsonPath("$.activo").value(true))
                .andExpect(jsonPath("$.minutosLimiteConfirmacionEfectivo").value(180))
                .andExpect(jsonPath("$.minutosAnticipacionCancelacionEfectivo").value(240));
    }

    @Test
    void crearUnLocalConPoliticaPropia_laEfectivaEsLaDelLocal() throws Exception {
        mockMvc.perform(post("/api/locales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonLocal(rubroCanchasId, "Club Norte",
                                ", \"minutosLimiteConfirmacion\": 60, \"minutosAnticipacionCancelacion\": 90")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.minutosLimiteConfirmacionEfectivo").value(60))
                .andExpect(jsonPath("$.minutosAnticipacionCancelacionEfectivo").value(90));
    }

    @Test
    void crearUnLocalConRubroInexistente_devuelve404() throws Exception {
        mockMvc.perform(post("/api/locales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonLocal(999L, "Club Norte", "")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Rubro no encontrado con ID: 999"));
    }

    @Test
    void actualizarSinPoliticas_elLocalVuelveALasDelRubro() throws Exception {
        String location = crearLocal(rubroCanchasId, "Club Norte");

        mockMvc.perform(put(location)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "nombre": "Club Norte", "direccion": "Calle 123",
                                  "minutosLimiteConfirmacion": 30, "minutosAnticipacionCancelacion": 30 }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.minutosLimiteConfirmacionEfectivo").value(30));

        mockMvc.perform(put(location)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"nombre\": \"Club Norte\", \"direccion\": \"Calle 123\" }"))
                .andExpect(status().isOk());

        mockMvc.perform(get(location))
                .andExpect(jsonPath("$.minutosLimiteConfirmacionEfectivo").value(180))
                .andExpect(jsonPath("$.minutosAnticipacionCancelacionEfectivo").value(240));
    }

    @Test
    void listarLocales_filtraPorRubroYOcultaLosDadosDeBaja() throws Exception {
        Long rubroPeluqueriaId = crearRubro("Peluqueria", 60, 60);
        crearLocal(rubroCanchasId, "Club Norte");
        String locationDadoDeBaja = crearLocal(rubroCanchasId, "Club Sur");
        crearLocal(rubroPeluqueriaId, "Corte Fino");

        mockMvc.perform(delete(locationDadoDeBaja)).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/locales").param("rubroId", rubroCanchasId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].nombre").value("Club Norte"))
                .andExpect(jsonPath("$.content[0].rubroNombre").value("Canchas"));

        mockMvc.perform(get("/api/locales"))
                .andExpect(jsonPath("$.content.length()").value(2));
    }

    @Test
    void listarLocales_ordenadosPorNombreDescendente() throws Exception {
        crearLocal(rubroCanchasId, "Alfa");
        crearLocal(rubroCanchasId, "Beta");

        mockMvc.perform(get("/api/locales").param("sort", "nombre,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].nombre").value("Beta"))
                .andExpect(jsonPath("$.content[1].nombre").value("Alfa"));
    }

    @Test
    void cicloDeBajaYReactivacion() throws Exception {
        String location = crearLocal(rubroCanchasId, "Club Norte");

        // Baja: sigue existiendo, pero inactivo y fuera de los listados
        mockMvc.perform(delete(location)).andExpect(status().isNoContent());
        mockMvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false));
        mockMvc.perform(get("/api/locales"))
                .andExpect(jsonPath("$.content.length()").value(0));

        // Un local dado de baja no se puede modificar
        mockMvc.perform(put(location)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"nombre\": \"Otro\", \"direccion\": \"Calle 1\" }"))
                .andExpect(status().isConflict());

        // Reactivación: vuelve a estar activo y a listarse
        mockMvc.perform(post(location + "/reactivar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(true));
        mockMvc.perform(get("/api/locales"))
                .andExpect(jsonPath("$.content.length()").value(1));
    }
}
