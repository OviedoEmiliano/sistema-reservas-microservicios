package com.reservas.turnoservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.reservas.turnoservice.exception.ConflictoDeNegocioException;
import com.reservas.turnoservice.exception.EntidadNoEncontradaException;
import com.reservas.turnoservice.mapper.HorarioMapper;
import com.reservas.turnoservice.model.dto.HorarioRequestDTO;
import com.reservas.turnoservice.model.entity.Horario;
import com.reservas.turnoservice.model.entity.Local;
import com.reservas.turnoservice.model.entity.Recurso;
import com.reservas.turnoservice.repository.HorarioRepository;
import com.reservas.turnoservice.repository.RecursoRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class HorarioServiceTest {

    private static final LocalDate HOY = LocalDate.of(2027, 3, 10);
    private static final LocalDate SIN_CIERRE = LocalDate.of(9999, 12, 31);

    @Mock
    private HorarioRepository horarioRepository;

    @Mock
    private RecursoRepository recursoRepository;

    private final HorarioMapper horarioMapper = Mappers.getMapper(HorarioMapper.class);

    private HorarioService horarioService;

    @BeforeEach
    void crearService() {
        // El 10/03/2027 a las 09:00 en Buenos Aires
        Clock reloj = Clock.fixed(Instant.parse("2027-03-10T12:00:00Z"), ZoneId.of("America/Argentina/Buenos_Aires"));
        horarioService = new HorarioService(horarioRepository, recursoRepository, horarioMapper, reloj);
    }

    // ---------- helpers ----------

    private Recurso recurso(boolean recursoActivo, boolean localActivo) {
        Local local = new Local();
        ReflectionTestUtils.setField(local, "id", 1L);
        local.setActivo(localActivo);

        Recurso recurso = new Recurso();
        ReflectionTestUtils.setField(recurso, "id", 1L);
        recurso.setLocal(local);
        recurso.setActivo(recursoActivo);
        return recurso;
    }

    private Horario horario(Long id, DayOfWeek dia, String inicio, String fin, LocalDate desde, LocalDate hasta) {
        Horario horario = new Horario();
        ReflectionTestUtils.setField(horario, "id", id);
        horario.setDiaSemana(dia);
        horario.setHoraInicio(LocalTime.parse(inicio));
        horario.setHoraFin(LocalTime.parse(fin));
        horario.setDuracionMinutos(60);
        horario.setPrecio(new BigDecimal("40000"));
        horario.setVigenteDesde(desde);
        horario.setVigenteHasta(hasta);
        return horario;
    }

    private Horario horario(DayOfWeek dia, String inicio, String fin) {
        return horario(null, dia, inicio, fin, LocalDate.of(2027, 1, 1), null);
    }

    private HorarioRequestDTO request(List<DayOfWeek> dias, String inicio, String fin, LocalDate hasta) {
        return new HorarioRequestDTO(dias, LocalTime.parse(inicio), LocalTime.parse(fin), 60,
                new BigDecimal("40000"), LocalDate.of(2027, 3, 1), hasta);
    }

    // ---------- solapamiento ----------

    @ParameterizedTest(name = "{0} {1}-{2} contra {3} {4}-{5} → se solapan: {6}")
    @CsvSource({
            // mismo día
            "MONDAY, 18:00, 23:00, MONDAY, 18:00, 23:00, true",   // idénticas
            "MONDAY, 18:00, 23:00, MONDAY, 22:00, 02:00, true",   // se pisa una hora
            "MONDAY, 18:00, 23:00, MONDAY, 23:00, 02:00, false",  // contiguas: no se pisan
            "MONDAY, 23:00, 02:00, MONDAY, 18:00, 23:00, false",  // contiguas, al revés
            "MONDAY, 09:00, 21:00, MONDAY, 12:00, 14:00, true",   // una dentro de la otra
            "MONDAY, 09:00, 13:00, MONDAY, 17:00, 21:00, false",  // dos turnos del día, separados
            "MONDAY, 20:00, 02:00, MONDAY, 23:00, 03:00, true",   // las dos cruzan la medianoche
            // días distintos
            "MONDAY, 18:00, 23:00, TUESDAY, 18:00, 23:00, false", // misma hora, otro día
            "MONDAY, 22:00, 02:00, TUESDAY, 01:00, 05:00, true",  // la del lunes se prolonga al martes
            "MONDAY, 22:00, 02:00, TUESDAY, 02:00, 05:00, false", // termina justo cuando empieza la otra
            "MONDAY, 22:00, 02:00, TUESDAY, 18:00, 23:00, false", // el martes empieza mucho después
            // vuelta de la semana
            "SUNDAY, 22:00, 02:00, MONDAY, 01:00, 03:00, true",   // el domingo se prolonga al lunes
            "MONDAY, 01:00, 03:00, SUNDAY, 22:00, 02:00, true",   // lo mismo, en el otro orden
            "SUNDAY, 22:00, 02:00, MONDAY, 02:00, 06:00, false"   // termina justo cuando empieza el lunes
    })
    void seSolapan_segunLasFranjas(DayOfWeek diaA, String inicioA, String finA,
                                   DayOfWeek diaB, String inicioB, String finB, boolean esperado) {
        Horario a = horario(diaA, inicioA, finA);
        Horario b = horario(diaB, inicioB, finB);

        assertThat(HorarioService.seSolapan(a, b)).isEqualTo(esperado);
    }

    // ---------- crear ----------

    @Test
    void crear_conVariosDias_creaUnHorarioPorDiaOrdenadosPorDiaDeLaSemana() {
        Recurso recurso = recurso(true, true);
        when(recursoRepository.findById(1L)).thenReturn(Optional.of(recurso));
        when(horarioRepository.findConVigenciaEnRango(eq(1L), eq(LocalDate.of(2027, 3, 1)), eq(SIN_CIERRE)))
                .thenReturn(List.of());
        when(horarioRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        List<Horario> creados = horarioService.crear(1L,
                request(List.of(DayOfWeek.FRIDAY, DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), "18:00", "23:00", null));

        assertThat(creados).extracting(Horario::getDiaSemana)
                .containsExactly(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY);
        assertThat(creados).allSatisfy(h -> {
            assertThat(h.getRecurso()).isSameAs(recurso);
            assertThat(h.getHoraInicio()).isEqualTo(LocalTime.of(18, 0));
            assertThat(h.getHoraFin()).isEqualTo(LocalTime.of(23, 0));
            assertThat(h.getDuracionMinutos()).isEqualTo(60);
            assertThat(h.getPrecio()).isEqualByComparingTo("40000");
            assertThat(h.getVigenteHasta()).isNull();
        });
    }

    @Test
    void crear_conFechaDeCierre_buscaSolapamientosHastaEsaFecha() {
        LocalDate cierre = LocalDate.of(2027, 6, 30);
        when(recursoRepository.findById(1L)).thenReturn(Optional.of(recurso(true, true)));
        when(horarioRepository.findConVigenciaEnRango(eq(1L), eq(LocalDate.of(2027, 3, 1)), eq(cierre)))
                .thenReturn(List.of());
        when(horarioRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        List<Horario> creados = horarioService.crear(1L,
                request(List.of(DayOfWeek.MONDAY), "18:00", "23:00", cierre));

        assertThat(creados).singleElement().satisfies(h -> assertThat(h.getVigenteHasta()).isEqualTo(cierre));
    }

    @Test
    void crear_siSePisaConUnoExistente_lanzaConflictoYNoGuarda() {
        when(recursoRepository.findById(1L)).thenReturn(Optional.of(recurso(true, true)));
        when(horarioRepository.findConVigenciaEnRango(eq(1L), any(), any()))
                .thenReturn(List.of(horario(5L, DayOfWeek.MONDAY, "18:00", "23:00",
                        LocalDate.of(2027, 1, 1), null)));

        assertThatThrownBy(() -> horarioService.crear(1L,
                request(List.of(DayOfWeek.MONDAY), "22:00", "02:00", null)))
                .isInstanceOf(ConflictoDeNegocioException.class)
                .hasMessageContaining("se superpone")
                .hasMessageContaining("lunes");
        verify(horarioRepository, never()).saveAll(anyList());
    }

    @Test
    void crear_siElExistenteEsContiguo_noHayConflicto() {
        when(recursoRepository.findById(1L)).thenReturn(Optional.of(recurso(true, true)));
        when(horarioRepository.findConVigenciaEnRango(eq(1L), any(), any()))
                .thenReturn(List.of(horario(5L, DayOfWeek.MONDAY, "18:00", "23:00",
                        LocalDate.of(2027, 1, 1), null)));
        when(horarioRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        List<Horario> creados = horarioService.crear(1L,
                request(List.of(DayOfWeek.MONDAY), "23:00", "02:00", null));

        assertThat(creados).hasSize(1);
    }

    @Test
    void crear_siElExistenteEsDeOtroDia_noHayConflicto() {
        when(recursoRepository.findById(1L)).thenReturn(Optional.of(recurso(true, true)));
        when(horarioRepository.findConVigenciaEnRango(eq(1L), any(), any()))
                .thenReturn(List.of(horario(5L, DayOfWeek.TUESDAY, "18:00", "23:00",
                        LocalDate.of(2027, 1, 1), null)));
        when(horarioRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        List<Horario> creados = horarioService.crear(1L,
                request(List.of(DayOfWeek.MONDAY), "18:00", "23:00", null));

        assertThat(creados).hasSize(1);
    }

    @Test
    void crear_siElRecursoNoExiste_lanzaNoEncontrada() {
        when(recursoRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> horarioService.crear(99L,
                request(List.of(DayOfWeek.MONDAY), "18:00", "23:00", null)))
                .isInstanceOf(EntidadNoEncontradaException.class);
    }

    @Test
    void crear_siElRecursoEstaDadoDeBaja_lanzaConflictoYNoGuarda() {
        when(recursoRepository.findById(1L)).thenReturn(Optional.of(recurso(false, true)));

        assertThatThrownBy(() -> horarioService.crear(1L,
                request(List.of(DayOfWeek.MONDAY), "18:00", "23:00", null)))
                .isInstanceOf(ConflictoDeNegocioException.class);
        verify(horarioRepository, never()).saveAll(anyList());
    }

    @Test
    void crear_siElLocalEstaDadoDeBaja_lanzaConflictoYNoGuarda() {
        when(recursoRepository.findById(1L)).thenReturn(Optional.of(recurso(true, false)));

        assertThatThrownBy(() -> horarioService.crear(1L,
                request(List.of(DayOfWeek.MONDAY), "18:00", "23:00", null)))
                .isInstanceOf(ConflictoDeNegocioException.class);
        verify(horarioRepository, never()).saveAll(anyList());
    }

    // ---------- listar ----------

    @Test
    void listar_porDefectoOcultaLosCerradosYOrdenaPorDiaYHora() {
        when(recursoRepository.findById(1L)).thenReturn(Optional.of(recurso(true, true)));
        when(horarioRepository.findByRecursoId(1L)).thenReturn(List.of(
                horario(1L, DayOfWeek.FRIDAY, "18:00", "23:00", LocalDate.of(2027, 1, 1), null),
                horario(2L, DayOfWeek.MONDAY, "18:00", "23:00", LocalDate.of(2027, 1, 1), HOY),            // cierra hoy: sigue vigente
                horario(3L, DayOfWeek.MONDAY, "09:00", "13:00", LocalDate.of(2027, 1, 1), HOY.minusDays(1)), // ya cerrado
                horario(4L, DayOfWeek.MONDAY, "07:00", "08:00", LocalDate.of(2027, 5, 1), null)));          // empieza más adelante

        List<Horario> listados = horarioService.listar(1L, false);

        assertThat(listados).extracting(Horario::getId).containsExactly(4L, 2L, 1L);
    }

    @Test
    void listar_conIncluirCerrados_devuelveTodosOrdenados() {
        when(recursoRepository.findById(1L)).thenReturn(Optional.of(recurso(true, true)));
        when(horarioRepository.findByRecursoId(1L)).thenReturn(List.of(
                horario(1L, DayOfWeek.FRIDAY, "18:00", "23:00", LocalDate.of(2027, 1, 1), null),
                horario(2L, DayOfWeek.MONDAY, "18:00", "23:00", LocalDate.of(2027, 1, 1), HOY),
                horario(3L, DayOfWeek.MONDAY, "09:00", "13:00", LocalDate.of(2027, 1, 1), HOY.minusDays(1)),
                horario(4L, DayOfWeek.MONDAY, "07:00", "08:00", LocalDate.of(2027, 5, 1), null)));

        List<Horario> listados = horarioService.listar(1L, true);

        assertThat(listados).extracting(Horario::getId).containsExactly(4L, 3L, 2L, 1L);
    }

    @Test
    void listar_siElRecursoNoExiste_lanzaNoEncontrada() {
        when(recursoRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> horarioService.listar(99L, false))
                .isInstanceOf(EntidadNoEncontradaException.class);
    }

    // ---------- cerrar ----------

    @Test
    void cerrar_sinFecha_cierraElDiaDeHoy() {
        Horario horario = horario(10L, DayOfWeek.MONDAY, "18:00", "23:00", LocalDate.of(2027, 1, 1), null);
        when(horarioRepository.findById(10L)).thenReturn(Optional.of(horario));

        Horario cerrado = horarioService.cerrar(10L, null);

        assertThat(cerrado.getVigenteHasta()).isEqualTo(HOY);
    }

    @Test
    void cerrar_conFecha_usaEsaFecha() {
        Horario horario = horario(10L, DayOfWeek.MONDAY, "18:00", "23:00", LocalDate.of(2027, 1, 1), null);
        when(horarioRepository.findById(10L)).thenReturn(Optional.of(horario));

        Horario cerrado = horarioService.cerrar(10L, LocalDate.of(2027, 4, 30));

        assertThat(cerrado.getVigenteHasta()).isEqualTo(LocalDate.of(2027, 4, 30));
    }

    @Test
    void cerrar_antesDeQueEmpiece_lanzaConflictoYNoLoModifica() {
        Horario horario = horario(10L, DayOfWeek.MONDAY, "18:00", "23:00", LocalDate.of(2027, 5, 1), null);
        when(horarioRepository.findById(10L)).thenReturn(Optional.of(horario));

        assertThatThrownBy(() -> horarioService.cerrar(10L, null))
                .isInstanceOf(ConflictoDeNegocioException.class);
        assertThat(horario.getVigenteHasta()).isNull();
    }

    @Test
    void cerrar_unHorarioYaCerradoConUnaFechaPosterior_lanzaConflicto() {
        Horario horario = horario(10L, DayOfWeek.MONDAY, "18:00", "23:00",
                LocalDate.of(2027, 1, 1), LocalDate.of(2027, 3, 1));
        when(horarioRepository.findById(10L)).thenReturn(Optional.of(horario));

        assertThatThrownBy(() -> horarioService.cerrar(10L, null))
                .isInstanceOf(ConflictoDeNegocioException.class);
        assertThat(horario.getVigenteHasta()).isEqualTo(LocalDate.of(2027, 3, 1));
    }

    @Test
    void cerrar_unHorarioYaCerradoConUnaFechaAnterior_permiteAcortarlo() {
        Horario horario = horario(10L, DayOfWeek.MONDAY, "18:00", "23:00",
                LocalDate.of(2027, 1, 1), LocalDate.of(2027, 6, 30));
        when(horarioRepository.findById(10L)).thenReturn(Optional.of(horario));

        Horario cerrado = horarioService.cerrar(10L, null);

        assertThat(cerrado.getVigenteHasta()).isEqualTo(HOY);
    }

    @Test
    void cerrar_conLaMismaFechaDeCierre_esIdempotente() {
        Horario horario = horario(10L, DayOfWeek.MONDAY, "18:00", "23:00",
                LocalDate.of(2027, 1, 1), HOY);
        when(horarioRepository.findById(10L)).thenReturn(Optional.of(horario));

        Horario cerrado = horarioService.cerrar(10L, null);

        assertThat(cerrado.getVigenteHasta()).isEqualTo(HOY);
    }

    @Test
    void cerrar_siNoExiste_lanzaNoEncontrada() {
        when(horarioRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> horarioService.cerrar(99L, null))
                .isInstanceOf(EntidadNoEncontradaException.class);
    }
}