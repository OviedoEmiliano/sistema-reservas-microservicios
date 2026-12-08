package com.reservas.turnoservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.reservas.turnoservice.exception.ConflictoDeNegocioException;
import com.reservas.turnoservice.exception.EntidadNoEncontradaException;
import com.reservas.turnoservice.mapper.RecursoMapper;
import com.reservas.turnoservice.model.dto.RecursoRequestDTO;
import com.reservas.turnoservice.model.entity.Local;
import com.reservas.turnoservice.model.entity.Recurso;
import com.reservas.turnoservice.repository.LocalRepository;
import com.reservas.turnoservice.repository.RecursoRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class RecursoServiceTest {

    @Mock
    private RecursoRepository recursoRepository;

    @Mock
    private LocalRepository localRepository;

    @Spy
    private RecursoMapper recursoMapper = Mappers.getMapper(RecursoMapper.class);

    @InjectMocks
    private RecursoService recursoService;

    // ---------- helpers ----------

    private Local local(boolean activo) {
        Local local = new Local();
        ReflectionTestUtils.setField(local, "id", 1L);
        local.setActivo(activo);
        return local;
    }

    private Recurso recurso(Local local, boolean activo) {
        Recurso recurso = new Recurso();
        ReflectionTestUtils.setField(recurso, "id", 10L);
        recurso.setNombre("Cancha 1");
        recurso.setLocal(local);
        recurso.setActivo(activo);
        return recurso;
    }

    // ---------- crear ----------

    @Test
    void crear_enUnLocalActivo_guardaElRecursoActivoYAsociado() {
        Local local = local(true);
        when(localRepository.findById(1L)).thenReturn(Optional.of(local));
        when(recursoRepository.save(any(Recurso.class))).thenAnswer(inv -> inv.getArgument(0));

        Recurso creado = recursoService.crear(1L, new RecursoRequestDTO("Cancha 2"));

        assertThat(creado.getNombre()).isEqualTo("Cancha 2");
        assertThat(creado.getLocal()).isSameAs(local);
        assertThat(creado.isActivo()).isTrue();
    }

    @Test
    void crear_siElLocalNoExiste_lanzaNoEncontradaYNoGuarda() {
        when(localRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> recursoService.crear(99L, new RecursoRequestDTO("Cancha 2")))
                .isInstanceOf(EntidadNoEncontradaException.class);
        verify(recursoRepository, never()).save(any());
    }

    @Test
    void crear_siElLocalEstaDadoDeBaja_lanzaConflictoYNoGuarda() {
        when(localRepository.findById(1L)).thenReturn(Optional.of(local(false)));

        assertThatThrownBy(() -> recursoService.crear(1L, new RecursoRequestDTO("Cancha 2")))
                .isInstanceOf(ConflictoDeNegocioException.class);
        verify(recursoRepository, never()).save(any());
    }

    // ---------- listar ----------

    @Test
    void listarActivosDelLocal_devuelveLosRecursosDelRepositorio() {
        Recurso r = recurso(local(true), true);
        when(localRepository.findById(1L)).thenReturn(Optional.of(local(true)));
        when(recursoRepository.findByLocalIdAndActivoTrueOrderByNombreAsc(1L)).thenReturn(List.of(r));

        assertThat(recursoService.listarActivosDelLocal(1L)).containsExactly(r);
    }

    @Test
    void listarActivosDelLocal_siElLocalNoExiste_lanzaNoEncontrada() {
        when(localRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> recursoService.listarActivosDelLocal(99L))
                .isInstanceOf(EntidadNoEncontradaException.class);
    }

    // ---------- buscarPorId ----------

    @Test
    void buscarPorId_siExiste_loDevuelve() {
        Recurso r = recurso(local(true), true);
        when(recursoRepository.findById(10L)).thenReturn(Optional.of(r));

        assertThat(recursoService.buscarPorId(10L)).isSameAs(r);
    }

    @Test
    void buscarPorId_siNoExiste_lanzaNoEncontrada() {
        when(recursoRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> recursoService.buscarPorId(99L))
                .isInstanceOf(EntidadNoEncontradaException.class);
    }

    // ---------- actualizar ----------

    @Test
    void actualizar_cambiaElNombre() {
        Recurso r = recurso(local(true), true);
        when(recursoRepository.findById(10L)).thenReturn(Optional.of(r));

        Recurso actualizado = recursoService.actualizar(10L, new RecursoRequestDTO("Cancha Central"));

        assertThat(actualizado.getNombre()).isEqualTo("Cancha Central");
        assertThat(actualizado.isActivo()).isTrue();
        assertThat(actualizado.getLocal()).isSameAs(r.getLocal());
    }

    @Test
    void actualizar_siElRecursoEstaDadoDeBaja_lanzaConflicto() {
        when(recursoRepository.findById(10L)).thenReturn(Optional.of(recurso(local(true), false)));

        assertThatThrownBy(() -> recursoService.actualizar(10L, new RecursoRequestDTO("Otro")))
                .isInstanceOf(ConflictoDeNegocioException.class);
    }

    @Test
    void actualizar_siElLocalEstaDadoDeBaja_lanzaConflicto() {
        when(recursoRepository.findById(10L)).thenReturn(Optional.of(recurso(local(false), true)));

        assertThatThrownBy(() -> recursoService.actualizar(10L, new RecursoRequestDTO("Otro")))
                .isInstanceOf(ConflictoDeNegocioException.class);
    }

    @Test
    void actualizar_siNoExiste_lanzaNoEncontrada() {
        when(recursoRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> recursoService.actualizar(99L, new RecursoRequestDTO("Otro")))
                .isInstanceOf(EntidadNoEncontradaException.class);
    }

    // ---------- darDeBaja ----------

    @Test
    void darDeBaja_marcaElRecursoComoInactivo() {
        Recurso r = recurso(local(true), true);
        when(recursoRepository.findById(10L)).thenReturn(Optional.of(r));

        recursoService.darDeBaja(10L);

        assertThat(r.isActivo()).isFalse();
    }

    @Test
    void darDeBaja_siNoExiste_lanzaNoEncontrada() {
        when(recursoRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> recursoService.darDeBaja(99L))
                .isInstanceOf(EntidadNoEncontradaException.class);
    }

    // ---------- reactivar ----------

    @Test
    void reactivar_conElLocalActivo_loMarcaComoActivo() {
        Recurso r = recurso(local(true), false);
        when(recursoRepository.findById(10L)).thenReturn(Optional.of(r));

        Recurso reactivado = recursoService.reactivar(10L);

        assertThat(reactivado.isActivo()).isTrue();
    }

    @Test
    void reactivar_siElLocalEstaDadoDeBaja_lanzaConflictoYSigueInactivo() {
        Recurso r = recurso(local(false), false);
        when(recursoRepository.findById(10L)).thenReturn(Optional.of(r));

        assertThatThrownBy(() -> recursoService.reactivar(10L))
                .isInstanceOf(ConflictoDeNegocioException.class);
        assertThat(r.isActivo()).isFalse();
    }

    @Test
    void reactivar_siNoExiste_lanzaNoEncontrada() {
        when(recursoRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> recursoService.reactivar(99L))
                .isInstanceOf(EntidadNoEncontradaException.class);
    }
}