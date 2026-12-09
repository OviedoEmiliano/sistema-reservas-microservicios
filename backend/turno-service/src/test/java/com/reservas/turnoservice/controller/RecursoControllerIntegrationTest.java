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
class RecursoControllerIntegrationTest {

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
        Rubro rubro = new Rubro();
        rubro.setNombre("Canchas");
        rubro.setMinutosLimiteConfirmacion(180);
        rubro.setMinutosAnticipacionCancelacion(240);
        rubroCanchasId = rubroRepository.saveAndFlush(rubro).getId();
    }

    // Crea un local por HTTP y devuelve la URL de su header Location
    private String crearLocal(String nombre) throws Exception {
        return mockMvc.perform(post("/api/locales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "rubroId": %d, "duenoId": 5, "nombre": "%s", "direccion": "Calle 123" }
                                """.formatted(rubroCanchasId, nombre)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
    }

    // Crea un recurso en el local indicado y devuelve la URL de su header Location
    private String crearRecurso(String localLocation, String nombre) throws Exception {
        return mockMvc.perform(post(localLocation + "/recursos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"nombre\": \"%s\" }".formatted(nombre)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
    }

    @Test
    void crearUnRecurso_quedaActivoYAsociadoAlLocalSinErroresDeCargaLazy() throws Exception {
        String local = crearLocal("Club Norte");
        String recurso = crearRecurso(local, "Cancha 1");

        mockMvc.perform(get(recurso))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Cancha 1"))
                .andExpect(jsonPath("$.localId").value(1))
                .andExpect(jsonPath("$.activo").value(true));
    }

    @Test
    void crearUnRecursoEnUnLocalInexistente_devuelve404() throws Exception {
        mockMvc.perform(post("/api/locales/999/recursos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"nombre\": \"Cancha 1\" }"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Local no encontrado con ID: 999"));
    }

    @Test
    void crearUnRecursoEnUnLocalDadoDeBaja_devuelve409() throws Exception {
        String local = crearLocal("Club Norte");
        mockMvc.perform(delete(local)).andExpect(status().isNoContent());

        mockMvc.perform(post(local + "/recursos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"nombre\": \"Cancha 1\" }"))
                .andExpect(status().isConflict());
    }

    @Test
    void listarRecursos_devuelveSoloLosActivosOrdenadosPorNombre() throws Exception {
        String local = crearLocal("Club Norte");
        crearRecurso(local, "Cancha B");
        crearRecurso(local, "Cancha A");
        String dadoDeBaja = crearRecurso(local, "Cancha C");

        mockMvc.perform(delete(dadoDeBaja)).andExpect(status().isNoContent());

        mockMvc.perform(get(local + "/recursos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].nombre").value("Cancha A"))
                .andExpect(jsonPath("$[1].nombre").value("Cancha B"));
    }

    @Test
    void actualizarUnRecurso_cambiaElNombreYQuedaPersistido() throws Exception {
        String local = crearLocal("Club Norte");
        String recurso = crearRecurso(local, "Cancha 1");

        mockMvc.perform(put(recurso)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"nombre\": \"Cancha Central\" }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Cancha Central"));

        mockMvc.perform(get(recurso))
                .andExpect(jsonPath("$.nombre").value("Cancha Central"))
                .andExpect(jsonPath("$.activo").value(true));
    }

    @Test
    void cicloDeBajaYReactivacion() throws Exception {
        String local = crearLocal("Club Norte");
        String recurso = crearRecurso(local, "Cancha 1");

        // Baja: sigue existiendo, pero inactivo y fuera del listado. Repetirla no falla.
        mockMvc.perform(delete(recurso)).andExpect(status().isNoContent());
        mockMvc.perform(delete(recurso)).andExpect(status().isNoContent());
        mockMvc.perform(get(recurso))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false));
        mockMvc.perform(get(local + "/recursos"))
                .andExpect(jsonPath("$.length()").value(0));

        // Un recurso dado de baja no se puede modificar
        mockMvc.perform(put(recurso)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"nombre\": \"Otro\" }"))
                .andExpect(status().isConflict());

        // Reactivación: vuelve a estar activo y a listarse
        mockMvc.perform(post(recurso + "/reactivar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(true));
        mockMvc.perform(get(local + "/recursos"))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void reactivarUnRecursoConElLocalDadoDeBaja_devuelve409HastaQueSeReactivaElLocal() throws Exception {
        String local = crearLocal("Club Norte");
        String recurso = crearRecurso(local, "Cancha 1");

        mockMvc.perform(delete(recurso)).andExpect(status().isNoContent());
        mockMvc.perform(delete(local)).andExpect(status().isNoContent());

        mockMvc.perform(post(recurso + "/reactivar"))
                .andExpect(status().isConflict());
        mockMvc.perform(get(recurso))
                .andExpect(jsonPath("$.activo").value(false));

        mockMvc.perform(post(local + "/reactivar")).andExpect(status().isOk());
        mockMvc.perform(post(recurso + "/reactivar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(true));
    }
}