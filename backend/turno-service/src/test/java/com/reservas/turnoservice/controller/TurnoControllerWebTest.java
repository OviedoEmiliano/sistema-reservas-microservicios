package com.reservas.turnoservice.controller;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.reservas.turnoservice.exception.ConflictoDeNegocioException;
import com.reservas.turnoservice.exception.EntidadNoEncontradaException;
import com.reservas.turnoservice.mapper.TurnoMapperImpl;
import com.reservas.turnoservice.model.dto.TurnoRequestDTO;
import com.reservas.turnoservice.model.entity.Recurso;
import com.reservas.turnoservice.model.entity.Turno;
import com.reservas.turnoservice.service.TurnoService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import java.util.List;

@WebMvcTest(TurnoController.class)
@Import(TurnoMapperImpl.class)
class TurnoControllerWebTest {

    private static final LocalDate FECHA = LocalDate.of(2030, 3, 4);
    private static final LocalDateTime INICIO = FECHA.atTime(19, 0);
    private static final LocalDateTime FIN = FECHA.atTime(20, 0);
    private static final String URL = "/api/recursos/1/turnos";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TurnoService turnoService;

    // ---------- helpers ----------

    private static final String CUERPO_VALIDO = """
            {
              "usuarioId": 5,
              "fecha": "2030-03-04",
              "inicio": "2030-03-04T19:00:00",
              "fin": "2030-03-04T20:00:00"
            }
            """;

    private Turno turnoReservado() {
        Recurso recurso = new Recurso();
        ReflectionTestUtils.setField(recurso, "id", 1L);
        recurso.setNombre("Cancha 1");

        Turno turno = new Turno();
        ReflectionTestUtils.setField(turno, "id", 10L);
        turno.setRecurso(recurso);
        turno.setUsuarioId(5L);
        turno.setFechaJornada(FECHA);
        turno.setFechaHoraInicio(INICIO);
        turno.setFechaHoraFin(FIN);
        turno.setPrecio(new BigDecimal("40000.00"));
        return turno;
    }

    /** Cuerpo válido al que se le saca un campo. */
    private String cuerpoSin(String campoOmitido) {
        Map<String, String> campos = new LinkedHashMap<>();
        campos.put("usuarioId", "5");
        campos.put("fecha", "\"2030-03-04\"");
        campos.put("inicio", "\"2030-03-04T19:00:00\"");
        campos.put("fin", "\"2030-03-04T20:00:00\"");
        campos.remove(campoOmitido);
        return campos.entrySet().stream()
                .map(e -> "\"" + e.getKey() + "\": " + e.getValue())
                .collect(Collectors.joining(",", "{", "}"));
    }

    private String cuerpoConFin(String fin) {
        return """
                { "usuarioId": 5, "fecha": "2030-03-04",
                  "inicio": "2030-03-04T19:00:00", "fin": "%s" }
                """.formatted(fin);
    }

    // ---------- reserva exitosa ----------

    @Test
    void reservar_conDatosValidos_devuelve201ConLocationYElTurno() throws Exception {
        when(turnoService.reservar(eq(1L), eq(new TurnoRequestDTO(5L, FECHA, INICIO, FIN))))
                .thenReturn(turnoReservado());

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(CUERPO_VALIDO))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/turnos/10"))
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.recursoId").value(1))
                .andExpect(jsonPath("$.recursoNombre").value("Cancha 1"))
                .andExpect(jsonPath("$.usuarioId").value(5))
                .andExpect(jsonPath("$.fecha").value("2030-03-04"))
                .andExpect(jsonPath("$.inicio").value("2030-03-04T19:00:00"))
                .andExpect(jsonPath("$.fin").value("2030-03-04T20:00:00"))
                .andExpect(jsonPath("$.estado").value("SOLICITADO"))
                .andExpect(jsonPath("$.precio").value(40000.0));
    }

    @Test
    void reservar_delegaEnElServiceConElRecursoDeLaUrlYLosDatosDelBody() throws Exception {
        when(turnoService.reservar(eq(7L), eq(new TurnoRequestDTO(5L, FECHA, INICIO, FIN))))
                .thenReturn(turnoReservado());

        mockMvc.perform(post("/api/recursos/7/turnos").contentType(MediaType.APPLICATION_JSON).content(CUERPO_VALIDO))
                .andExpect(status().isCreated());

        verify(turnoService).reservar(7L, new TurnoRequestDTO(5L, FECHA, INICIO, FIN));
    }

    // ---------- validaciones del body ----------

    @ParameterizedTest(name = "sin el campo {0} → 400")
    @ValueSource(strings = {"usuarioId", "fecha", "inicio", "fin"})
    void reservar_sinUnCampoObligatorio_devuelve400ConElDetalleDelCampo(String campo) throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(cuerpoSin(campo)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errores." + campo).isNotEmpty());

        verifyNoInteractions(turnoService);
    }

    @ParameterizedTest(name = "usuarioId {0} → 400")
    @ValueSource(strings = {"0", "-3"})
    void reservar_conUsuarioIdNoPositivo_devuelve400(String usuarioId) throws Exception {
        String cuerpo = CUERPO_VALIDO.replace("\"usuarioId\": 5", "\"usuarioId\": " + usuarioId);

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.usuarioId").isNotEmpty());

        verifyNoInteractions(turnoService);
    }

    @ParameterizedTest(name = "fin {0} → 400")
    @ValueSource(strings = {"2030-03-04T19:00:00", "2030-03-04T18:00:00"})
    void reservar_conFinNoPosteriorAlInicio_devuelve400(String fin) throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(cuerpoConFin(fin)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.finPosteriorAlInicio").isNotEmpty());

        verifyNoInteractions(turnoService);
    }

    // ---------- requests mal formados ----------

    @Test
    void reservar_conUnaFechaMalFormateada_devuelve400() throws Exception {
        String cuerpo = CUERPO_VALIDO.replace("2030-03-04\"", "04/03/2030\"");

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(turnoService);
    }

    @Test
    void reservar_conUnJsonMalformado_devuelve400() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{ \"usuarioId\": "))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(turnoService);
    }

    @Test
    void reservar_sinBody_devuelve400() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(turnoService);
    }

    @Test
    void reservar_conRecursoIdNoNumerico_devuelve400() throws Exception {
        mockMvc.perform(post("/api/recursos/abc/turnos").contentType(MediaType.APPLICATION_JSON).content(CUERPO_VALIDO))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(turnoService);
    }

    @Test
    void reservar_conUnContentTypeQueNoEsJson_devuelve415() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.TEXT_PLAIN).content(CUERPO_VALIDO))
                .andExpect(status().isUnsupportedMediaType());

        verifyNoInteractions(turnoService);
    }

    // ---------- errores del service ----------

    @Test
    void reservar_conRecursoInexistente_devuelve404() throws Exception {
        when(turnoService.reservar(eq(99L), eq(new TurnoRequestDTO(5L, FECHA, INICIO, FIN))))
                .thenThrow(EntidadNoEncontradaException.class);

        mockMvc.perform(post("/api/recursos/99/turnos").contentType(MediaType.APPLICATION_JSON).content(CUERPO_VALIDO))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void reservar_conUnTurnoNoDisponible_devuelve409ConElMensaje() throws Exception {
        when(turnoService.reservar(eq(1L), eq(new TurnoRequestDTO(5L, FECHA, INICIO, FIN))))
                .thenThrow(new ConflictoDeNegocioException("El turno no está disponible o ya fue ocupado"));

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(CUERPO_VALIDO))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value("El turno no está disponible o ya fue ocupado"));
    }

    // ---------- GET /api/turnos/{id} ----------

    @Test
    void obtener_conUnIdExistente_devuelve200ConElTurno() throws Exception {
        when(turnoService.obtener(10L)).thenReturn(turnoReservado());

        mockMvc.perform(get("/api/turnos/10"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.recursoId").value(1))
                .andExpect(jsonPath("$.recursoNombre").value("Cancha 1"))
                .andExpect(jsonPath("$.usuarioId").value(5))
                .andExpect(jsonPath("$.fecha").value("2030-03-04"))
                .andExpect(jsonPath("$.inicio").value("2030-03-04T19:00:00"))
                .andExpect(jsonPath("$.fin").value("2030-03-04T20:00:00"))
                .andExpect(jsonPath("$.estado").value("SOLICITADO"))
                .andExpect(jsonPath("$.precio").value(40000.0));
    }

    @Test
    void obtener_conUnIdInexistente_devuelve404() throws Exception {
        when(turnoService.obtener(99L)).thenThrow(EntidadNoEncontradaException.class);

        mockMvc.perform(get("/api/turnos/99"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void obtener_conUnIdNoNumerico_devuelve400() throws Exception {
        mockMvc.perform(get("/api/turnos/abc"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(turnoService);
    }

    // ---------- GET /api/turnos?usuarioId= ----------

    @Test
    void listarPorUsuario_devuelveLosTurnosDelUsuarioEnElOrdenDelService() throws Exception {
        Turno otro = turnoReservado();
        ReflectionTestUtils.setField(otro, "id", 11L);
        when(turnoService.listarPorUsuario(5L)).thenReturn(List.of(turnoReservado(), otro));

        mockMvc.perform(get("/api/turnos").param("usuarioId", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(10))
                .andExpect(jsonPath("$[1].id").value(11))
                .andExpect(jsonPath("$[0].recursoNombre").value("Cancha 1"));

        verify(turnoService).listarPorUsuario(5L);
    }

    @Test
    void listarPorUsuario_sinTurnos_devuelve200ConListaVacia() throws Exception {
        when(turnoService.listarPorUsuario(5L)).thenReturn(List.of());

        mockMvc.perform(get("/api/turnos").param("usuarioId", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void listarPorUsuario_sinUsuarioId_devuelve400() throws Exception {
        mockMvc.perform(get("/api/turnos"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(turnoService);
    }

    @Test
    void listarPorUsuario_conUsuarioIdNoNumerico_devuelve400() throws Exception {
        mockMvc.perform(get("/api/turnos").param("usuarioId", "abc"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(turnoService);
    }
    // ---------- acciones sobre un turno ----------

    @Test
    void confirmar_devuelve200ConElTurnoConfirmado() throws Exception {
        Turno turno = turnoReservado();
        turno.confirmar();
        when(turnoService.confirmar(10L)).thenReturn(turno);

        mockMvc.perform(post("/api/turnos/10/confirmar"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.estado").value("CONFIRMADO"))
                .andExpect(jsonPath("$.recursoNombre").value("Cancha 1"))
                .andExpect(jsonPath("$.precio").value(40000.0));

        verify(turnoService).confirmar(10L);
    }

    @Test
    void cancelar_devuelve200ConElTurnoCancelado() throws Exception {
        Turno turno = turnoReservado();
        turno.cancelar();
        when(turnoService.cancelar(10L)).thenReturn(turno);

        mockMvc.perform(post("/api/turnos/10/cancelar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.estado").value("CANCELADO"));

        verify(turnoService).cancelar(10L);
    }

    @Test
    void completar_devuelve200ConElTurnoCompletado() throws Exception {
        Turno turno = turnoReservado();
        turno.confirmar();
        turno.completar();
        when(turnoService.completar(10L)).thenReturn(turno);

        mockMvc.perform(post("/api/turnos/10/completar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.estado").value("COMPLETADO"));

        verify(turnoService).completar(10L);
    }

    @Test
    void marcarAusente_devuelve200ConElTurnoAusente() throws Exception {
        Turno turno = turnoReservado();
        turno.confirmar();
        turno.marcarAusente();
        when(turnoService.marcarAusente(10L)).thenReturn(turno);

        mockMvc.perform(post("/api/turnos/10/marcar-ausente"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.estado").value("AUSENTE"));

        verify(turnoService).marcarAusente(10L);
    }

    /** Hace que la acción indicada del service lance el error dado. */
    private void elServiceLanza(String accion, Throwable error) {
        switch (accion) {
            case "confirmar" -> when(turnoService.confirmar(10L)).thenThrow(error);
            case "cancelar" -> when(turnoService.cancelar(10L)).thenThrow(error);
            case "completar" -> when(turnoService.completar(10L)).thenThrow(error);
            case "marcar-ausente" -> when(turnoService.marcarAusente(10L)).thenThrow(error);
            default -> throw new IllegalArgumentException(accion);
        }
    }

    @ParameterizedTest(name = "{0} de un turno inexistente → 404")
    @ValueSource(strings = {"confirmar", "cancelar", "completar", "marcar-ausente"})
    void lasAcciones_conUnTurnoInexistente_devuelven404(String accion) throws Exception {
        elServiceLanza(accion, new EntidadNoEncontradaException("Turno", 10L));

        mockMvc.perform(post("/api/turnos/10/" + accion))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }

    @ParameterizedTest(name = "{0} no permitido → 409")
    @ValueSource(strings = {"confirmar", "cancelar", "completar", "marcar-ausente"})
    void lasAcciones_cuandoElServiceRechazaLaTransicion_devuelven409ConElMensaje(String accion) throws Exception {
        elServiceLanza(accion, new ConflictoDeNegocioException("El turno no admite esa acción"));

        mockMvc.perform(post("/api/turnos/10/" + accion))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value("El turno no admite esa acción"));
    }

    @ParameterizedTest(name = "{0} con un id no numérico → 400")
    @ValueSource(strings = {"confirmar", "cancelar", "completar", "marcar-ausente"})
    void lasAcciones_conUnIdNoNumerico_devuelven400(String accion) throws Exception {
        mockMvc.perform(post("/api/turnos/abc/" + accion))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(turnoService);
    }

    @ParameterizedTest(name = "GET de {0} → 405")
    @ValueSource(strings = {"confirmar", "cancelar", "completar", "marcar-ausente"})
    void lasAcciones_soloAdmitenPost(String accion) throws Exception {
        mockMvc.perform(get("/api/turnos/10/" + accion))
                .andExpect(status().isMethodNotAllowed());

        verifyNoInteractions(turnoService);
    }
}