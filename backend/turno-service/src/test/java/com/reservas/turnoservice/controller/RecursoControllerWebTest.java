package com.reservas.turnoservice.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.reservas.turnoservice.exception.ConflictoDeNegocioException;
import com.reservas.turnoservice.exception.EntidadNoEncontradaException;
import com.reservas.turnoservice.mapper.RecursoMapperImpl;
import com.reservas.turnoservice.model.dto.RecursoRequestDTO;
import com.reservas.turnoservice.model.entity.Local;
import com.reservas.turnoservice.model.entity.Recurso;
import com.reservas.turnoservice.service.RecursoService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
// IMPORTANTE: copiá estos dos imports de LocalControllerWebTest (en Spring Boot 4 cambiaron de paquete)
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;

@WebMvcTest(RecursoController.class)
@Import(RecursoMapperImpl.class)
class RecursoControllerWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RecursoService recursoService;

    private static final String JSON_VALIDO = "{\"nombre\":\"Cancha 1\"}";

    // ---------- helpers ----------

    private Recurso recurso(Long id, String nombre, boolean activo) {
        Local local = new Local();
        ReflectionTestUtils.setField(local, "id", 1L);
        local.setActivo(true);

        Recurso recurso = new Recurso();
        ReflectionTestUtils.setField(recurso, "id", id);
        recurso.setNombre(nombre);
        recurso.setLocal(local);
        recurso.setActivo(activo);
        return recurso;
    }

    // ---------- POST /api/locales/{localId}/recursos ----------

    @Test
    void crear_conDatosValidos_respondeCreatedConLocationYCuerpo() throws Exception {
        when(recursoService.crear(eq(1L), any(RecursoRequestDTO.class)))
                .thenReturn(recurso(10L, "Cancha 1", true));

        mockMvc.perform(post("/api/locales/1/recursos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON_VALIDO))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/recursos/10"))
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.localId").value(1))
                .andExpect(jsonPath("$.nombre").value("Cancha 1"))
                .andExpect(jsonPath("$.activo").value(true));
    }

    @Test
    void crear_sinNombre_respondeBadRequestConElCampoInvalido() throws Exception {
        mockMvc.perform(post("/api/locales/1/recursos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.nombre").exists());
    }

    @Test
    void crear_conNombreEnBlanco_respondeBadRequest() throws Exception {
        mockMvc.perform(post("/api/locales/1/recursos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.nombre").exists());
    }

    @Test
    void crear_conNombreDeMasDe50Caracteres_respondeBadRequest() throws Exception {
        String nombreLargo = "a".repeat(51);

        mockMvc.perform(post("/api/locales/1/recursos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"" + nombreLargo + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.nombre").exists());
    }

    @Test
    void crear_siElLocalNoExiste_respondeNotFound() throws Exception {
        when(recursoService.crear(eq(99L), any(RecursoRequestDTO.class)))
                .thenThrow(new EntidadNoEncontradaException("Local", 99L));

        mockMvc.perform(post("/api/locales/99/recursos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON_VALIDO))
                .andExpect(status().isNotFound());
    }

    @Test
    void crear_siElLocalEstaDadoDeBaja_respondeConflict() throws Exception {
        when(recursoService.crear(eq(1L), any(RecursoRequestDTO.class)))
                .thenThrow(new ConflictoDeNegocioException("El local 1 está dado de baja"));

        mockMvc.perform(post("/api/locales/1/recursos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON_VALIDO))
                .andExpect(status().isConflict());
    }

    // ---------- GET /api/locales/{localId}/recursos ----------

    @Test
    void listarActivosDelLocal_respondeOkConLaLista() throws Exception {
        when(recursoService.listarActivosDelLocal(1L)).thenReturn(List.of(
                recurso(10L, "Cancha 1", true),
                recurso(11L, "Cancha 2", true)));

        mockMvc.perform(get("/api/locales/1/recursos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].nombre").value("Cancha 1"))
                .andExpect(jsonPath("$[1].nombre").value("Cancha 2"));
    }

    @Test
    void listarActivosDelLocal_siElLocalNoExiste_respondeNotFound() throws Exception {
        when(recursoService.listarActivosDelLocal(99L))
                .thenThrow(new EntidadNoEncontradaException("Local", 99L));

        mockMvc.perform(get("/api/locales/99/recursos"))
                .andExpect(status().isNotFound());
    }

    // ---------- GET /api/recursos/{id} ----------

    @Test
    void buscarPorId_siExiste_respondeOk() throws Exception {
        when(recursoService.buscarPorId(10L)).thenReturn(recurso(10L, "Cancha 1", true));

        mockMvc.perform(get("/api/recursos/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.localId").value(1))
                .andExpect(jsonPath("$.nombre").value("Cancha 1"));
    }

    @Test
    void buscarPorId_siNoExiste_respondeNotFound() throws Exception {
        when(recursoService.buscarPorId(99L))
                .thenThrow(new EntidadNoEncontradaException("Recurso", 99L));

        mockMvc.perform(get("/api/recursos/99"))
                .andExpect(status().isNotFound());
    }

    // ---------- PUT /api/recursos/{id} ----------

    @Test
    void actualizar_conDatosValidos_respondeOk() throws Exception {
        when(recursoService.actualizar(eq(10L), any(RecursoRequestDTO.class)))
                .thenReturn(recurso(10L, "Cancha Central", true));

        mockMvc.perform(put("/api/recursos/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Cancha Central\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Cancha Central"));
    }

    @Test
    void actualizar_sinNombre_respondeBadRequest() throws Exception {
        mockMvc.perform(put("/api/recursos/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.nombre").exists());
    }

    @Test
    void actualizar_siNoExiste_respondeNotFound() throws Exception {
        when(recursoService.actualizar(eq(99L), any(RecursoRequestDTO.class)))
                .thenThrow(new EntidadNoEncontradaException("Recurso", 99L));

        mockMvc.perform(put("/api/recursos/99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON_VALIDO))
                .andExpect(status().isNotFound());
    }

    @Test
    void actualizar_siEstaDadoDeBaja_respondeConflict() throws Exception {
        when(recursoService.actualizar(eq(10L), any(RecursoRequestDTO.class)))
                .thenThrow(new ConflictoDeNegocioException("No se puede modificar un recurso dado de baja"));

        mockMvc.perform(put("/api/recursos/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON_VALIDO))
                .andExpect(status().isConflict());
    }

    // ---------- DELETE /api/recursos/{id} ----------

    @Test
    void darDeBaja_respondeNoContent() throws Exception {
        mockMvc.perform(delete("/api/recursos/10"))
                .andExpect(status().isNoContent());

        verify(recursoService).darDeBaja(10L);
    }

    @Test
    void darDeBaja_siNoExiste_respondeNotFound() throws Exception {
        org.mockito.Mockito.doThrow(new EntidadNoEncontradaException("Recurso", 99L))
                .when(recursoService).darDeBaja(99L);

        mockMvc.perform(delete("/api/recursos/99"))
                .andExpect(status().isNotFound());
    }

    // ---------- POST /api/recursos/{id}/reactivar ----------

    @Test
    void reactivar_respondeOkConElRecursoActivo() throws Exception {
        when(recursoService.reactivar(10L)).thenReturn(recurso(10L, "Cancha 1", true));

        mockMvc.perform(post("/api/recursos/10/reactivar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(true));
    }

    @Test
    void reactivar_siElLocalEstaDadoDeBaja_respondeConflict() throws Exception {
        when(recursoService.reactivar(10L))
                .thenThrow(new ConflictoDeNegocioException("El local 1 está dado de baja"));

        mockMvc.perform(post("/api/recursos/10/reactivar"))
                .andExpect(status().isConflict());
    }

    @Test
    void reactivar_siNoExiste_respondeNotFound() throws Exception {
        when(recursoService.reactivar(99L))
                .thenThrow(new EntidadNoEncontradaException("Recurso", 99L));

        mockMvc.perform(post("/api/recursos/99/reactivar"))
                .andExpect(status().isNotFound());
    }
}











