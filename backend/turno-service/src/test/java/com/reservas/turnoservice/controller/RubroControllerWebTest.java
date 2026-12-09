package com.reservas.turnoservice.controller;

import com.reservas.turnoservice.exception.ConflictoDeNegocioException;
import com.reservas.turnoservice.exception.EntidadNoEncontradaException;
import com.reservas.turnoservice.mapper.RubroMapper;
import com.reservas.turnoservice.model.dto.RubroRequestDTO;
import com.reservas.turnoservice.model.dto.RubroResponseDTO;
import com.reservas.turnoservice.model.entity.Rubro;
import com.reservas.turnoservice.service.RubroService;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(RubroController.class)
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class RubroControllerWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RubroService rubroService;

    @MockitoBean
    private RubroMapper rubroMapper;

    private static final String RUBRO_VALIDO = """
            { "nombre": "Canchas", "minutosLimiteConfirmacion": 180, "minutosAnticipacionCancelacion": 180 }
            """;

    private RubroResponseDTO respuesta(Long id, String nombre) {
        RubroResponseDTO dto = new RubroResponseDTO();
        dto.setId(id);
        dto.setNombre(nombre);
        dto.setMinutosLimiteConfirmacion(180);
        dto.setMinutosAnticipacionCancelacion(180);
        return dto;
    }

    // ---------- Errores del framework (los resuelve ResponseEntityExceptionHandler) ----------

    @Test
    void crearRubro_conJsonMalformado_devuelve400ProblemDetail() throws Exception {
        mockMvc.perform(post("/api/rubros")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ esto no es json"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void obtenerRubro_conIdNoNumerico_devuelve400() throws Exception {
        mockMvc.perform(get("/api/rubros/{id}", "abc"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void metodoNoSoportado_devuelve405() throws Exception {
        mockMvc.perform(post("/api/rubros/{id}", 1))
                .andExpect(status().isMethodNotAllowed());
    }

    // ---------- Consultas ----------

    @Test
    void listarRubros_devuelveLaLista() throws Exception {
        Rubro rubro = new Rubro();
        when(rubroService.listar()).thenReturn(List.of(rubro));
        when(rubroMapper.toResponseDTO(rubro)).thenReturn(respuesta(1L, "Canchas"));

        mockMvc.perform(get("/api/rubros"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].nombre").value("Canchas"))
                .andExpect(jsonPath("$[0].minutosLimiteConfirmacion").value(180));
    }

    @Test
    void obtenerRubro_existente_devuelve200() throws Exception {
        Rubro rubro = new Rubro();
        when(rubroService.buscarPorId(1L)).thenReturn(rubro);
        when(rubroMapper.toResponseDTO(rubro)).thenReturn(respuesta(1L, "Canchas"));

        mockMvc.perform(get("/api/rubros/{id}", 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Canchas"));
    }

    @Test
    void obtenerRubro_inexistente_devuelve404ProblemDetail() throws Exception {
        when(rubroService.buscarPorId(99L)).thenThrow(new EntidadNoEncontradaException("Rubro", 99L));

        mockMvc.perform(get("/api/rubros/{id}", 99))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("No encontrado"))
                .andExpect(jsonPath("$.detail").value("Rubro no encontrado con ID: 99"));
    }

    // ---------- Crear ----------

    @Test
    void crearRubro_conDatosValidos_devuelve201ConLocation() throws Exception {
        Rubro rubro = new Rubro();
        when(rubroMapper.toEntity(any(RubroRequestDTO.class))).thenReturn(rubro);
        when(rubroService.crear(rubro)).thenReturn(rubro);
        when(rubroMapper.toResponseDTO(rubro)).thenReturn(respuesta(1L, "Canchas"));

        mockMvc.perform(post("/api/rubros")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(RUBRO_VALIDO))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/rubros/1")))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.nombre").value("Canchas"));
    }

    @Test
    void crearRubro_conDatosInvalidos_devuelveErroresPorCampoYNoLlegaAlService() throws Exception {
        String invalido = """
                { "nombre": "", "minutosLimiteConfirmacion": -5 }
                """;

        mockMvc.perform(post("/api/rubros")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalido))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Error de validación"))
                .andExpect(jsonPath("$.errores.nombre").isArray())
                .andExpect(jsonPath("$.errores.minutosLimiteConfirmacion").isArray())
                .andExpect(jsonPath("$.errores.minutosAnticipacionCancelacion").isArray());

        verifyNoInteractions(rubroService);
    }

    @Test
    void crearRubro_conNombreDuplicado_devuelve409ProblemDetail() throws Exception {
        when(rubroService.crear(any())).thenThrow(new ConflictoDeNegocioException("Ya existe un rubro con el nombre: Canchas"));

        mockMvc.perform(post("/api/rubros")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(RUBRO_VALIDO))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Conflicto"))
                .andExpect(jsonPath("$.detail").value("Ya existe un rubro con el nombre: Canchas"));
    }

    // ---------- Actualizar ----------

    @Test
    void actualizarRubro_conDatosValidos_devuelve200() throws Exception {
        Rubro rubro = new Rubro();
        when(rubroService.actualizar(eq(1L), any(RubroRequestDTO.class))).thenReturn(rubro);
        when(rubroMapper.toResponseDTO(rubro)).thenReturn(respuesta(1L, "Canchas"));

        mockMvc.perform(put("/api/rubros/{id}", 1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(RUBRO_VALIDO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Canchas"));
    }

    @Test
    void actualizarRubro_inexistente_devuelve404() throws Exception {
        when(rubroService.actualizar(eq(99L), any(RubroRequestDTO.class)))
                .thenThrow(new EntidadNoEncontradaException("Rubro", 99L));

        mockMvc.perform(put("/api/rubros/{id}", 99)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(RUBRO_VALIDO))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Rubro no encontrado con ID: 99"));
    }

    @Test
    void actualizarRubro_conDatosInvalidos_devuelve400() throws Exception {
        mockMvc.perform(put("/api/rubros/{id}", 1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"nombre\": \"\" }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.nombre").isArray());

        verifyNoInteractions(rubroService);
    }
}