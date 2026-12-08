package com.reservas.turnoservice.controller;

import com.reservas.turnoservice.exception.ConflictoDeNegocioException;
import com.reservas.turnoservice.exception.EntidadNoEncontradaException;
import com.reservas.turnoservice.mapper.LocalMapper;
import com.reservas.turnoservice.model.dto.LocalRequestDTO;
import com.reservas.turnoservice.model.dto.LocalResponseDTO;
import com.reservas.turnoservice.model.dto.LocalUpdateDTO;
import com.reservas.turnoservice.model.entity.Local;
import com.reservas.turnoservice.service.LocalService;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(LocalController.class)
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class LocalControllerWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LocalService localService;

    @MockitoBean
    private LocalMapper localMapper;

    private static final String LOCAL_VALIDO = """
            { "rubroId": 1, "duenoId": 5, "nombre": "Club Norte", "direccion": "Calle 123" }
            """;

    private static final String ACTUALIZACION_VALIDA = """
            { "nombre": "Club Sur", "direccion": "Calle 456" }
            """;

    private LocalResponseDTO respuesta(Long id, String nombre) {
        LocalResponseDTO dto = new LocalResponseDTO();
        dto.setId(id);
        dto.setRubroId(1L);
        dto.setRubroNombre("Canchas");
        dto.setNombre(nombre);
        dto.setDireccion("Calle 123");
        dto.setActivo(true);
        dto.setMinutosLimiteConfirmacionEfectivo(180);
        dto.setMinutosAnticipacionCancelacionEfectivo(240);
        return dto;
    }

    // ---------- Crear ----------

    @Test
    void crearLocal_conDatosValidos_devuelve201ConLocation() throws Exception {
        Local local = new Local();
        when(localService.crear(any(LocalRequestDTO.class))).thenReturn(local);
        when(localMapper.toResponseDTO(local)).thenReturn(respuesta(1L, "Club Norte"));

        mockMvc.perform(post("/api/locales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOCAL_VALIDO))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/locales/1")))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.rubroNombre").value("Canchas"))
                .andExpect(jsonPath("$.duenoId").doesNotExist());
    }

    @Test
    void crearLocal_conDatosInvalidos_devuelveErroresPorCampoYNoLlegaAlService() throws Exception {
        String invalido = """
                { "nombre": "", "minutosLimiteConfirmacion": -1 }
                """;

        mockMvc.perform(post("/api/locales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalido))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Error de validación"))
                .andExpect(jsonPath("$.errores.rubroId").isArray())
                .andExpect(jsonPath("$.errores.duenoId").isArray())
                .andExpect(jsonPath("$.errores.nombre").isArray())
                .andExpect(jsonPath("$.errores.direccion").isArray())
                .andExpect(jsonPath("$.errores.minutosLimiteConfirmacion").isArray());

        verifyNoInteractions(localService);
    }

    @Test
    void crearLocal_conRubroInexistente_devuelve404() throws Exception {
        when(localService.crear(any(LocalRequestDTO.class)))
                .thenThrow(new EntidadNoEncontradaException("Rubro", 1L));

        mockMvc.perform(post("/api/locales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOCAL_VALIDO))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Rubro no encontrado con ID: 1"));
    }

    // ---------- Consultar ----------

    @Test
    void obtenerLocal_existente_devuelve200() throws Exception {
        Local local = new Local();
        when(localService.buscarPorId(1L)).thenReturn(local);
        when(localMapper.toResponseDTO(local)).thenReturn(respuesta(1L, "Club Norte"));

        mockMvc.perform(get("/api/locales/{id}", 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Club Norte"))
                .andExpect(jsonPath("$.minutosLimiteConfirmacionEfectivo").value(180));
    }

    @Test
    void obtenerLocal_inexistente_devuelve404ProblemDetail() throws Exception {
        when(localService.buscarPorId(99L)).thenThrow(new EntidadNoEncontradaException("Local", 99L));

        mockMvc.perform(get("/api/locales/{id}", 99))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Local no encontrado con ID: 99"));
    }

    @Test
    void listarLocales_conFiltroDeRubro_devuelveLaPaginaYPasaElFiltro() throws Exception {
        Local local = new Local();
        Page<Local> pagina = new PageImpl<>(List.of(local));
        when(localService.listarActivos(eq(1L), any(Pageable.class))).thenReturn(pagina);
        when(localMapper.toResponseDTO(local)).thenReturn(respuesta(1L, "Club Norte"));

        mockMvc.perform(get("/api/locales").param("rubroId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].nombre").value("Club Norte"));

        verify(localService).listarActivos(eq(1L), any(Pageable.class));
    }

    @Test
    void listarLocales_ordenandoPorCampoInexistente_devuelve400() throws Exception {
        mockMvc.perform(get("/api/locales").param("sort", "duenoId"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Parámetro de orden inválido"));

        verifyNoInteractions(localService);
    }

    @Test
    void listarLocales_ordenandoPorCampoPermitido_devuelve200() throws Exception {
        when(localService.listarActivos(any(), any(Pageable.class))).thenReturn(Page.empty());

        mockMvc.perform(get("/api/locales").param("sort", "nombre,desc"))
                .andExpect(status().isOk());
    }

    // ---------- Actualizar ----------

    @Test
    void actualizarLocal_conDatosValidos_devuelve200() throws Exception {
        Local local = new Local();
        when(localService.actualizar(eq(1L), any(LocalUpdateDTO.class))).thenReturn(local);
        when(localMapper.toResponseDTO(local)).thenReturn(respuesta(1L, "Club Sur"));

        mockMvc.perform(put("/api/locales/{id}", 1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ACTUALIZACION_VALIDA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Club Sur"));
    }

    @Test
    void actualizarLocal_conDatosInvalidos_devuelve400() throws Exception {
        mockMvc.perform(put("/api/locales/{id}", 1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"nombre\": \"\" }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.nombre").isArray())
                .andExpect(jsonPath("$.errores.direccion").isArray());

        verifyNoInteractions(localService);
    }

    @Test
    void actualizarLocal_dadoDeBaja_devuelve409() throws Exception {
        when(localService.actualizar(eq(1L), any(LocalUpdateDTO.class)))
                .thenThrow(new ConflictoDeNegocioException("El local está dado de baja y no se puede modificar"));

        mockMvc.perform(put("/api/locales/{id}", 1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ACTUALIZACION_VALIDA))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflicto"));
    }

    // ---------- Baja y reactivación ----------

    @Test
    void darDeBajaLocal_devuelve204() throws Exception {
        mockMvc.perform(delete("/api/locales/{id}", 1))
                .andExpect(status().isNoContent());

        verify(localService).darDeBaja(1L);
    }

    @Test
    void darDeBajaLocal_inexistente_devuelve404() throws Exception {
        org.mockito.Mockito.doThrow(new EntidadNoEncontradaException("Local", 99L))
                .when(localService).darDeBaja(99L);

        mockMvc.perform(delete("/api/locales/{id}", 99))
                .andExpect(status().isNotFound());
    }

    @Test
    void reactivarLocal_devuelve200ConElLocalActivo() throws Exception {
        Local local = new Local();
        when(localService.reactivar(1L)).thenReturn(local);
        when(localMapper.toResponseDTO(local)).thenReturn(respuesta(1L, "Club Norte"));

        mockMvc.perform(post("/api/locales/{id}/reactivar", 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(true));
    }

    @Test
    void reactivarLocal_inexistente_devuelve404() throws Exception {
        when(localService.reactivar(99L)).thenThrow(new EntidadNoEncontradaException("Local", 99L));

        mockMvc.perform(post("/api/locales/{id}/reactivar", 99))
                .andExpect(status().isNotFound());
    }
}