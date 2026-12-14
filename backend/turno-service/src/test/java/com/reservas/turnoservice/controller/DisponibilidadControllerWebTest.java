package com.reservas.turnoservice.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.reservas.turnoservice.exception.EntidadNoEncontradaException;
import com.reservas.turnoservice.model.dto.TurnoLibreDTO;
import com.reservas.turnoservice.service.DisponibilidadService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(DisponibilidadController.class)
class DisponibilidadControllerWebTest {

    private static final LocalDate LUNES = LocalDate.of(2027, 3, 15);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DisponibilidadService disponibilidadService;

    private TurnoLibreDTO turno(int hora, String precio) {
        return new TurnoLibreDTO(LUNES.atTime(hora, 0), LUNES.atTime(hora + 1, 0), new BigDecimal(precio));
    }

    // ---------- GET /api/recursos/{recursoId}/disponibilidad ----------

    @Test
    void turnosLibres_conFechaValida_devuelve200ConLosCamposDelTurno() throws Exception {
        when(disponibilidadService.turnosLibres(1L, LUNES)).thenReturn(List.of(turno(18, "40000.00")));

        mockMvc.perform(get("/api/recursos/1/disponibilidad").param("fecha", "2027-03-15"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].inicio").value("2027-03-15T18:00:00"))
                .andExpect(jsonPath("$[0].fin").value("2027-03-15T19:00:00"))
                .andExpect(jsonPath("$[0].precio").value(40000.0));
    }

    @Test
    void turnosLibres_delegaEnElServiceConElRecursoYLaFechaRecibidos() throws Exception {
        when(disponibilidadService.turnosLibres(7L, LUNES)).thenReturn(List.of());

        mockMvc.perform(get("/api/recursos/7/disponibilidad").param("fecha", "2027-03-15"))
                .andExpect(status().isOk());

        verify(disponibilidadService).turnosLibres(7L, LUNES);
    }

    @Test
    void turnosLibres_conVariosTurnos_losDevuelveEnElOrdenDelService() throws Exception {
        when(disponibilidadService.turnosLibres(1L, LUNES))
                .thenReturn(List.of(turno(18, "40000.00"), turno(19, "40000.00"), turno(20, "45000.00")));

        mockMvc.perform(get("/api/recursos/1/disponibilidad").param("fecha", "2027-03-15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].inicio").value("2027-03-15T18:00:00"))
                .andExpect(jsonPath("$[1].inicio").value("2027-03-15T19:00:00"))
                .andExpect(jsonPath("$[2].precio").value(45000.0));
    }

    @Test
    void turnosLibres_sinTurnosLibres_devuelve200ConListaVacia() throws Exception {
        when(disponibilidadService.turnosLibres(1L, LUNES)).thenReturn(List.of());

        mockMvc.perform(get("/api/recursos/1/disponibilidad").param("fecha", "2027-03-15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    // ---------- parámetros inválidos ----------

    @Test
    void turnosLibres_sinFecha_devuelve400() throws Exception {
        mockMvc.perform(get("/api/recursos/1/disponibilidad"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(disponibilidadService);
    }

    @ParameterizedTest(name = "fecha \"{0}\" → 400")
    @ValueSource(strings = {"15/03/2027", "abc", "2027-13-45", "2027-3-5"})
    void turnosLibres_conFechaMalFormateada_devuelve400(String fecha) throws Exception {
        mockMvc.perform(get("/api/recursos/1/disponibilidad").param("fecha", fecha))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(disponibilidadService);
    }

    @Test
    void turnosLibres_conRecursoIdNoNumerico_devuelve400() throws Exception {
        mockMvc.perform(get("/api/recursos/abc/disponibilidad").param("fecha", "2027-03-15"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(disponibilidadService);
    }

    // ---------- errores del service y métodos no permitidos ----------

    @Test
    void turnosLibres_conRecursoInexistente_devuelve404() throws Exception {
        when(disponibilidadService.turnosLibres(99L, LUNES))
                .thenThrow(new EntidadNoEncontradaException("No existe el recurso con id", 99L));

        mockMvc.perform(get("/api/recursos/99/disponibilidad").param("fecha", "2027-03-15"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void disponibilidad_conMetodoPost_devuelve405() throws Exception {
        mockMvc.perform(post("/api/recursos/1/disponibilidad").param("fecha", "2027-03-15"))
                .andExpect(status().isMethodNotAllowed());

        verifyNoInteractions(disponibilidadService);
    }
}