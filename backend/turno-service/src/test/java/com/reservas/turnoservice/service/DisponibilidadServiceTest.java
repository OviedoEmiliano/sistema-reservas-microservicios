package com.reservas.turnoservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.reservas.turnoservice.exception.EntidadNoEncontradaException;
import com.reservas.turnoservice.model.dto.TurnoLibreDTO;
import com.reservas.turnoservice.model.entity.Horario;
import com.reservas.turnoservice.model.entity.Local;
import com.reservas.turnoservice.model.entity.Recurso;
import com.reservas.turnoservice.model.entity.Turno;
import com.reservas.turnoservice.model.enums.EstadoTurno;
import com.reservas.turnoservice.repository.HorarioRepository;
import com.reservas.turnoservice.repository.RecursoRepository;
import com.reservas.turnoservice.repository.TurnoRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class DisponibilidadServiceTest {

    private static final LocalDate LUNES = LocalDate.of(2027, 3, 15);
    private static final LocalDate HOY = LocalDate.of(2027, 3, 10); // miércoles, 09:00 en el reloj fijo

    @Mock
    private RecursoRepository recursoRepository;

    @Mock
    private HorarioRepository horarioRepository;

    @Mock
    private TurnoRepository turnoRepository;

    @Captor
    private ArgumentCaptor<Collection<EstadoTurno>> estadosCaptor;

    private DisponibilidadService disponibilidadService;

    @BeforeEach
    void crearService() {
        // El 10/03/2027 a las 09:00 en Buenos Aires
        Clock reloj = Clock.fixed(Instant.parse("2027-03-10T12:00:00Z"), ZoneId.of("America/Argentina/Buenos_Aires"));
        disponibilidadService = new DisponibilidadService(recursoRepository, horarioRepository, turnoRepository, reloj);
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

    private Horario horario(DayOfWeek dia, String inicio, String fin, int duracion, String precio) {
        Horario horario = new Horario();
        horario.setDiaSemana(dia);
        horario.setHoraInicio(LocalTime.parse(inicio));
        horario.setHoraFin(LocalTime.parse(fin));
        horario.setDuracionMinutos(duracion);
        horario.setPrecio(new BigDecimal(precio));
        horario.setVigenteDesde(LocalDate.of(2027, 1, 1));
        return horario;
    }

    private Turno reservado(LocalDateTime inicio, LocalDateTime fin) {
        Turno turno = new Turno();
        turno.setFechaHoraInicio(inicio);
        turno.setFechaHoraFin(fin);
        return turno;
    }

    private void recursoActivoConReglas(DayOfWeek dia, LocalDate fecha, Horario... reglas) {
        when(recursoRepository.findById(1L)).thenReturn(Optional.of(recurso(true, true)));
        when(horarioRepository.findVigentesEnFecha(1L, dia, fecha)).thenReturn(List.of(reglas));
    }

    private void sinReservas() {
        when(turnoRepository.findEnRangoConEstado(eq(1L), anyCollection(), any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of());
    }

    private List<LocalTime> horasDeInicio(List<TurnoLibreDTO> turnos) {
        return turnos.stream().map(t -> t.inicio().toLocalTime()).toList();
    }

    // ---------- generación de turnos ----------

    @ParameterizedTest(name = "{0} a {1} con turnos de {2} min → {3} turnos")
    @CsvSource({
            "18:00, 23:00, 60, 5",
            "18:00, 23:00, 30, 10",
            "18:00, 23:00, 15, 20",
            "22:00, 02:00, 60, 4",   // cruza la medianoche
            "09:00, 13:00, 90, 2",   // 240 minutos: caben dos turnos de 90
            "18:00, 19:30, 60, 1"    // el medio turno final no se ofrece
    })
    void generarTurnos_cuentaLosTurnosQueEntranEnLaFranja(String inicio, String fin, int duracion, int esperados) {
        List<TurnoLibreDTO> turnos = DisponibilidadService.generarTurnos(
                horario(DayOfWeek.MONDAY, inicio, fin, duracion, "40000"), LUNES);

        assertThat(turnos).hasSize(esperados);
    }

    @Test
    void generarTurnos_conFranjaQueCruzaLaMedianoche_losUltimosPasanAlDiaSiguiente() {
        List<TurnoLibreDTO> turnos = DisponibilidadService.generarTurnos(
                horario(DayOfWeek.MONDAY, "22:00", "02:00", 60, "40000"), LUNES);

        assertThat(turnos.getFirst().inicio()).isEqualTo(LUNES.atTime(22, 0));
        assertThat(turnos.get(1).inicio()).isEqualTo(LUNES.atTime(23, 0));
        assertThat(turnos.get(2).inicio()).isEqualTo(LUNES.plusDays(1).atTime(0, 0));
        assertThat(turnos.getLast().fin()).isEqualTo(LUNES.plusDays(1).atTime(2, 0));
    }

    // ---------- turnos libres ----------

    @Test
    void turnosLibres_sinReservas_devuelveTodosLosTurnosDeLaFranja() {
        recursoActivoConReglas(DayOfWeek.MONDAY, LUNES, horario(DayOfWeek.MONDAY, "18:00", "23:00", 60, "40000"));
        sinReservas();

        List<TurnoLibreDTO> libres = disponibilidadService.turnosLibres(1L, LUNES);

        assertThat(horasDeInicio(libres)).containsExactly(
                LocalTime.of(18, 0), LocalTime.of(19, 0), LocalTime.of(20, 0), LocalTime.of(21, 0), LocalTime.of(22, 0));
        assertThat(libres.getFirst().fin()).isEqualTo(LUNES.atTime(19, 0));
        assertThat(libres.getFirst().precio()).isEqualByComparingTo("40000");
    }

    @Test
    void turnosLibres_consultaSoloLosEstadosQueOcupanElHorarioEnElRangoDelDia() {
        recursoActivoConReglas(DayOfWeek.MONDAY, LUNES, horario(DayOfWeek.MONDAY, "18:00", "23:00", 60, "40000"));
        sinReservas();

        disponibilidadService.turnosLibres(1L, LUNES);

        verify(turnoRepository).findEnRangoConEstado(
                eq(1L), estadosCaptor.capture(), eq(LUNES.atTime(18, 0)), eq(LUNES.atTime(23, 0)));
        assertThat(estadosCaptor.getValue()).containsExactlyInAnyOrder(
                EstadoTurno.SOLICITADO, EstadoTurno.CONFIRMADO, EstadoTurno.COMPLETADO, EstadoTurno.AUSENTE);
    }

    @Test
    void turnosLibres_conUnTurnoReservado_sacaSoloEseTurno() {
        recursoActivoConReglas(DayOfWeek.MONDAY, LUNES, horario(DayOfWeek.MONDAY, "18:00", "23:00", 60, "40000"));
        when(turnoRepository.findEnRangoConEstado(eq(1L), anyCollection(), any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of(reservado(LUNES.atTime(19, 0), LUNES.atTime(20, 0))));

        List<TurnoLibreDTO> libres = disponibilidadService.turnosLibres(1L, LUNES);

        assertThat(horasDeInicio(libres)).containsExactly(
                LocalTime.of(18, 0), LocalTime.of(20, 0), LocalTime.of(21, 0), LocalTime.of(22, 0));
    }

    @Test
    void turnosLibres_conUnaReservaDeTresHoras_sacaLosTresTurnosQueOcupa() {
        recursoActivoConReglas(DayOfWeek.MONDAY, LUNES, horario(DayOfWeek.MONDAY, "18:00", "23:00", 60, "40000"));
        when(turnoRepository.findEnRangoConEstado(eq(1L), anyCollection(), any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of(reservado(LUNES.atTime(19, 0), LUNES.atTime(22, 0))));

        List<TurnoLibreDTO> libres = disponibilidadService.turnosLibres(1L, LUNES);

        assertThat(horasDeInicio(libres)).containsExactly(LocalTime.of(18, 0), LocalTime.of(22, 0));
    }

    @Test
    void turnosLibres_conReservasContiguasALaFranja_noSacaNingunTurno() {
        recursoActivoConReglas(DayOfWeek.MONDAY, LUNES, horario(DayOfWeek.MONDAY, "18:00", "23:00", 60, "40000"));
        when(turnoRepository.findEnRangoConEstado(eq(1L), anyCollection(), any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of(
                        reservado(LUNES.atTime(17, 0), LUNES.atTime(18, 0)),   // termina justo cuando empieza la franja
                        reservado(LUNES.atTime(23, 0), LUNES.plusDays(1).atTime(0, 0)))); // empieza justo cuando termina

        List<TurnoLibreDTO> libres = disponibilidadService.turnosLibres(1L, LUNES);

        assertThat(libres).hasSize(5);
    }

    @Test
    void turnosLibres_conDosFranjasElMismoDia_devuelveTodosOrdenadosPorInicio() {
        recursoActivoConReglas(DayOfWeek.MONDAY, LUNES,
                horario(DayOfWeek.MONDAY, "17:00", "21:00", 120, "40000"),
                horario(DayOfWeek.MONDAY, "09:00", "13:00", 120, "40000"));
        sinReservas();

        List<TurnoLibreDTO> libres = disponibilidadService.turnosLibres(1L, LUNES);

        assertThat(horasDeInicio(libres)).containsExactly(
                LocalTime.of(9, 0), LocalTime.of(11, 0), LocalTime.of(17, 0), LocalTime.of(19, 0));
    }

    @Test
    void turnosLibres_cadaTurnoTraeElPrecioDeSuFranja() {
        recursoActivoConReglas(DayOfWeek.MONDAY, LUNES,
                horario(DayOfWeek.MONDAY, "09:00", "11:00", 60, "30000"),
                horario(DayOfWeek.MONDAY, "18:00", "20:00", 60, "45000"));
        sinReservas();

        List<TurnoLibreDTO> libres = disponibilidadService.turnosLibres(1L, LUNES);

        assertThat(libres).extracting(TurnoLibreDTO::precio).usingComparatorForType(BigDecimal::compareTo, BigDecimal.class)
                .containsExactly(new BigDecimal("30000"), new BigDecimal("30000"),
                        new BigDecimal("45000"), new BigDecimal("45000"));
    }

    @Test
    void turnosLibres_conUnaFranjaQueCruzaLaMedianoche_sonDeLaJornadaDelDiaQueEmpieza() {
        recursoActivoConReglas(DayOfWeek.MONDAY, LUNES, horario(DayOfWeek.MONDAY, "22:00", "02:00", 60, "40000"));
        sinReservas();

        List<TurnoLibreDTO> libres = disponibilidadService.turnosLibres(1L, LUNES);

        assertThat(libres).hasSize(4);
        assertThat(libres.getLast().fin()).isEqualTo(LUNES.plusDays(1).atTime(2, 0));
        verify(turnoRepository).findEnRangoConEstado(
                eq(1L), anyCollection(), eq(LUNES.atTime(22, 0)), eq(LUNES.plusDays(1).atTime(2, 0)));
    }

    // ---------- turnos que ya pasaron ----------

    @Test
    void turnosLibres_elDiaDeHoy_noOfreceLosTurnosQueYaEmpezaron() {
        // "Ahora" son las 09:00: el turno de las 09:00 ya empezó y tampoco se ofrece
        recursoActivoConReglas(DayOfWeek.WEDNESDAY, HOY, horario(DayOfWeek.WEDNESDAY, "07:00", "13:00", 60, "40000"));
        sinReservas();

        List<TurnoLibreDTO> libres = disponibilidadService.turnosLibres(1L, HOY);

        assertThat(horasDeInicio(libres)).containsExactly(LocalTime.of(10, 0), LocalTime.of(11, 0), LocalTime.of(12, 0));
    }

    @Test
    void turnosLibres_deUnaFechaPasada_devuelveListaVacia() {
        LocalDate fechaPasada = LocalDate.of(2027, 3, 1);
        recursoActivoConReglas(DayOfWeek.MONDAY, fechaPasada, horario(DayOfWeek.MONDAY, "18:00", "23:00", 60, "40000"));
        sinReservas();

        assertThat(disponibilidadService.turnosLibres(1L, fechaPasada)).isEmpty();
    }

    // ---------- sin disponibilidad ----------

    @Test
    void turnosLibres_sinHorariosVigentesEnEsaFecha_devuelveListaVaciaSinConsultarTurnos() {
        recursoActivoConReglas(DayOfWeek.MONDAY, LUNES);

        assertThat(disponibilidadService.turnosLibres(1L, LUNES)).isEmpty();
        verifyNoInteractions(turnoRepository);
    }

    @Test
    void turnosLibres_siElRecursoEstaDadoDeBaja_devuelveListaVaciaSinConsultarNada() {
        when(recursoRepository.findById(1L)).thenReturn(Optional.of(recurso(false, true)));

        assertThat(disponibilidadService.turnosLibres(1L, LUNES)).isEmpty();
        verifyNoInteractions(horarioRepository, turnoRepository);
    }

    @Test
    void turnosLibres_siElLocalEstaDadoDeBaja_devuelveListaVaciaSinConsultarNada() {
        when(recursoRepository.findById(1L)).thenReturn(Optional.of(recurso(true, false)));

        assertThat(disponibilidadService.turnosLibres(1L, LUNES)).isEmpty();
        verifyNoInteractions(horarioRepository, turnoRepository);
    }

    @Test
    void turnosLibres_siElRecursoNoExiste_lanzaNoEncontrada() {
        when(recursoRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> disponibilidadService.turnosLibres(99L, LUNES))
                .isInstanceOf(EntidadNoEncontradaException.class);
    }
}