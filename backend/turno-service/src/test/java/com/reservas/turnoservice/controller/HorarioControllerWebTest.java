package com.reservas.turnoservice.controller;

import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.reservas.turnoservice.exception.ConflictoDeNegocioException;
import com.reservas.turnoservice.exception.EntidadNoEncontradaException;
import com.reservas.turnoservice.mapper.HorarioMapperImpl;
import com.reservas.turnoservice.model.dto.HorarioRequestDTO;
import com.reservas.turnoservice.model.entity.Horario;
import com.reservas.turnoservice.service.HorarioService;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;

@WebMvcTest(HorarioController.class)
@Import(HorarioMapperImpl.class)
class HorarioControllerWebTest {

    private static final String VIGENCIA = "\"vigenteDesde\": \"2027-03-01\"";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HorarioService horarioService;

    // ---------- helpers ----------

    private String body(String dias, String inicio, String fin, int duracion, String precio, String vigencia) {
        return """
                { "dias": %s, "horaInicio": "%s", "horaFin": "%s", "duracionMinutos": %d, "precio": %s, %s }
                """.formatted(dias, inicio, fin, duracion, precio, vigencia);
    }

    private String bodyValido() {
        return body("[\"MONDAY\", \"TUESDAY\"]", "18:00", "23:00", 60, "40000", VIGENCIA);
    }

    private Horario horario(Long id, DayOfWeek dia, LocalDate hasta) {
        Horario horario = new Horario();
        ReflectionTestUtils.setField(horario, "id", id);
        horario.setDiaSemana(dia);
        horario.setHoraInicio(LocalTime.of(18, 0));
        horario.setHoraFin(LocalTime.of(23, 0));
        horario.setDuracionMinutos(60);
        horario.setPrecio(new BigDecimal("45000"));
        horario.setVigenteDesde(LocalDate.of(2027, 3, 1));
        horario.setVigenteHasta(hasta);
        return horario;
    }

    // ---------- POST /api/recursos/{recursoId}/horarios ----------

    @Test
    void crear_conDatosValidos_respondeCreatedConLaListaYLocation() throws Exception {
        when(horarioService.crear(eq(1L), any(HorarioRequestDTO.class))).thenReturn(List.of(
                horario(1L, DayOfWeek.MONDAY, null),
                horario(2L, DayOfWeek.TUESDAY, null)));

        mockMvc.perform(post("/api/recursos/1/horarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyValido()))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/recursos/1/horarios"))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].diaSemana").value("MONDAY"))
                .andExpect(jsonPath("$[0].horaInicio").value(startsWith("18:00")))
                .andExpect(jsonPath("$[0].horaFin").value(startsWith("23:00")))
                .andExpect(jsonPath("$[0].duracionMinutos").value(60))
                .andExpect(jsonPath("$[0].precio").value(45000))
                .andExpect(jsonPath("$[0].vigenteDesde").value("2027-03-01"))
                .andExpect(jsonPath("$[0].vigenteHasta").doesNotExist())
                .andExpect(jsonPath("$[0].recursoId").doesNotExist())
                .andExpect(jsonPath("$[1].diaSemana").value("TUESDAY"));
    }

    @Test
    void crear_conUnaFranjaQueCruzaLaMedianoche_esValida() throws Exception {
        when(horarioService.crear(eq(1L), any(HorarioRequestDTO.class)))
                .thenReturn(List.of(horario(1L, DayOfWeek.FRIDAY, null)));

        mockMvc.perform(post("/api/recursos/1/horarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("[\"FRIDAY\"]", "22:00", "02:00", 60, "40000", VIGENCIA)))
                .andExpect(status().isCreated());
    }

    @Test
    void crear_conDuracionQueNoEsMultiploDe15_respondeBadRequest() throws Exception {
        mockMvc.perform(post("/api/recursos/1/horarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("[\"MONDAY\"]", "18:00", "23:00", 20, "40000", VIGENCIA)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.duracionMultiploDe15").exists());
    }

    @Test
    void crear_conDuracionMenorAlMinimo_respondeBadRequest() throws Exception {
        mockMvc.perform(post("/api/recursos/1/horarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("[\"MONDAY\"]", "18:00", "23:00", 10, "40000", VIGENCIA)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.duracionMinutos").exists());
    }

    @Test
    void crear_conDuracionQueNoDivideLaFranja_respondeBadRequest() throws Exception {
        // 5 horas = 300 minutos; 300 no es divisible por 45
        mockMvc.perform(post("/api/recursos/1/horarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("[\"MONDAY\"]", "18:00", "23:00", 45, "40000", VIGENCIA)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.duracionDivideLaFranja").exists());
    }

    @Test
    void crear_conHoraDeInicioIgualALaDeFin_respondeBadRequest() throws Exception {
        mockMvc.perform(post("/api/recursos/1/horarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("[\"MONDAY\"]", "18:00", "18:00", 60, "40000", VIGENCIA)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.franjaValida").exists());
    }

    @Test
    void crear_conVigenciaQueTerminaAntesDeEmpezar_respondeBadRequest() throws Exception {
        String vigencia = "\"vigenteDesde\": \"2027-03-01\", \"vigenteHasta\": \"2027-02-01\"";

        mockMvc.perform(post("/api/recursos/1/horarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("[\"MONDAY\"]", "18:00", "23:00", 60, "40000", vigencia)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.vigenciaValida").exists());
    }

    @Test
    void crear_conDiasRepetidos_respondeBadRequest() throws Exception {
        mockMvc.perform(post("/api/recursos/1/horarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("[\"MONDAY\", \"MONDAY\"]", "18:00", "23:00", 60, "40000", VIGENCIA)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.diasSinRepetir").exists());
    }

    @Test
    void crear_sinDias_respondeBadRequest() throws Exception {
        mockMvc.perform(post("/api/recursos/1/horarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("[]", "18:00", "23:00", 60, "40000", VIGENCIA)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.dias").exists());
    }

    @Test
    void crear_conPrecioNegativo_respondeBadRequest() throws Exception {
        mockMvc.perform(post("/api/recursos/1/horarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("[\"MONDAY\"]", "18:00", "23:00", 60, "-1", VIGENCIA)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.precio").exists());
    }

    @Test
    void crear_sinCamposObligatorios_informaCadaUno() throws Exception {
        mockMvc.perform(post("/api/recursos/1/horarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.dias").exists())
                .andExpect(jsonPath("$.errores.horaInicio").exists())
                .andExpect(jsonPath("$.errores.horaFin").exists())
                .andExpect(jsonPath("$.errores.duracionMinutos").exists())
                .andExpect(jsonPath("$.errores.precio").exists())
                .andExpect(jsonPath("$.errores.vigenteDesde").exists());
    }

    @Test
    void crear_conUnDiaQueNoExiste_respondeBadRequest() throws Exception {
        mockMvc.perform(post("/api/recursos/1/horarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("[\"FUNDAY\"]", "18:00", "23:00", 60, "40000", VIGENCIA)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void crear_siElRecursoNoExiste_respondeNotFound() throws Exception {
        when(horarioService.crear(eq(99L), any(HorarioRequestDTO.class)))
                .thenThrow(new EntidadNoEncontradaException("Recurso", 99L));

        mockMvc.perform(post("/api/recursos/99/horarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyValido()))
                .andExpect(status().isNotFound());
    }

    @Test
    void crear_siSeSuperponeConUnHorarioExistente_respondeConflict() throws Exception {
        when(horarioService.crear(eq(1L), any(HorarioRequestDTO.class)))
                .thenThrow(new ConflictoDeNegocioException("El horario del lunes se superpone con el horario 5"));

        mockMvc.perform(post("/api/recursos/1/horarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyValido()))
                .andExpect(status().isConflict());
    }

    // ---------- GET /api/recursos/{recursoId}/horarios ----------

    @Test
    void listar_porDefectoNoIncluyeLosCerrados() throws Exception {
        when(horarioService.listar(1L, false)).thenReturn(List.of(
                horario(1L, DayOfWeek.MONDAY, null),
                horario(2L, DayOfWeek.FRIDAY, LocalDate.of(2027, 12, 31))));

        mockMvc.perform(get("/api/recursos/1/horarios"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].diaSemana").value("MONDAY"))
                .andExpect(jsonPath("$[1].vigenteHasta").value("2027-12-31"));

        verify(horarioService).listar(1L, false);
    }

    @Test
    void listar_conIncluirCerrados_seLoPasaAlService() throws Exception {
        when(horarioService.listar(1L, true)).thenReturn(List.of());

        mockMvc.perform(get("/api/recursos/1/horarios").param("incluirCerrados", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        verify(horarioService).listar(1L, true);
    }

    @Test
    void listar_conIncluirCerradosInvalido_respondeBadRequest() throws Exception {
        mockMvc.perform(get("/api/recursos/1/horarios").param("incluirCerrados", "quizas"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listar_siElRecursoNoExiste_respondeNotFound() throws Exception {
        when(horarioService.listar(99L, false)).thenThrow(new EntidadNoEncontradaException("Recurso", 99L));

        mockMvc.perform(get("/api/recursos/99/horarios"))
                .andExpect(status().isNotFound());
    }

    // ---------- POST /api/horarios/{id}/cerrar ----------

    @Test
    void cerrar_sinFecha_respondeOkConElHorarioCerrado() throws Exception {
        when(horarioService.cerrar(10L, null))
                .thenReturn(horario(10L, DayOfWeek.MONDAY, LocalDate.of(2027, 3, 10)));

        mockMvc.perform(post("/api/horarios/10/cerrar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.vigenteHasta").value("2027-03-10"));
    }

    @Test
    void cerrar_conFecha_seLaPasaAlService() throws Exception {
        when(horarioService.cerrar(eq(10L), eq(LocalDate.of(2027, 4, 30))))
                .thenReturn(horario(10L, DayOfWeek.MONDAY, LocalDate.of(2027, 4, 30)));

        mockMvc.perform(post("/api/horarios/10/cerrar").param("fecha", "2027-04-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vigenteHasta").value("2027-04-30"));
    }

    @Test
    void cerrar_conUnaFechaMalEscrita_respondeBadRequestSinLlamarAlService() throws Exception {
        mockMvc.perform(post("/api/horarios/10/cerrar").param("fecha", "30-04-2027"))
                .andExpect(status().isBadRequest());

        verify(horarioService, never()).cerrar(any(), any());
    }

    @Test
    void cerrar_siNoExiste_respondeNotFound() throws Exception {
        when(horarioService.cerrar(99L, null)).thenThrow(new EntidadNoEncontradaException("Horario", 99L));

        mockMvc.perform(post("/api/horarios/99/cerrar"))
                .andExpect(status().isNotFound());
    }

    @Test
    void cerrar_siLaFechaEsAnteriorAlInicio_respondeConflict() throws Exception {
        when(horarioService.cerrar(10L, null))
                .thenThrow(new ConflictoDeNegocioException("El horario empieza el 2027-05-01"));

        mockMvc.perform(post("/api/horarios/10/cerrar"))
                .andExpect(status().isConflict());
    }
}