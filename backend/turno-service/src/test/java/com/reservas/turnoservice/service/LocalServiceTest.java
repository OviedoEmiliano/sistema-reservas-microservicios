package com.reservas.turnoservice.service;

import com.reservas.turnoservice.exception.ConflictoDeNegocioException;
import com.reservas.turnoservice.exception.EntidadNoEncontradaException;
import com.reservas.turnoservice.mapper.LocalMapper;
import com.reservas.turnoservice.mapper.LocalMapperImpl;
import com.reservas.turnoservice.model.dto.LocalRequestDTO;
import com.reservas.turnoservice.model.dto.LocalUpdateDTO;
import com.reservas.turnoservice.model.entity.Local;
import com.reservas.turnoservice.model.entity.Rubro;
import com.reservas.turnoservice.repository.LocalRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LocalServiceTest {

    @Mock
    private LocalRepository localRepository;

    @Mock
    private RubroService rubroService;

    @Spy
    private LocalMapper localMapper = new LocalMapperImpl();

    @InjectMocks
    private LocalService localService;

    private Rubro rubro() {
        Rubro rubro = new Rubro();
        rubro.setNombre("Canchas");
        rubro.setMinutosLimiteConfirmacion(180);
        rubro.setMinutosAnticipacionCancelacion(240);
        return rubro;
    }

    private Local local(Rubro rubro) {
        Local local = new Local();
        local.setRubro(rubro);
        local.setDuenoId(5L);
        local.setNombre("Club Norte");
        local.setDireccion("Calle 123");
        return local;
    }

    private LocalRequestDTO requestDTO() {
        LocalRequestDTO dto = new LocalRequestDTO();
        dto.setRubroId(1L);
        dto.setDuenoId(5L);
        dto.setNombre("  Club Norte ");
        dto.setDireccion(" Calle 123  ");
        return dto;
    }

    private LocalUpdateDTO updateDTO(Integer confirmacion, Integer cancelacion) {
        LocalUpdateDTO dto = new LocalUpdateDTO();
        dto.setNombre("Club Sur");
        dto.setDireccion("Calle 456");
        dto.setMinutosLimiteConfirmacion(confirmacion);
        dto.setMinutosAnticipacionCancelacion(cancelacion);
        return dto;
    }

    // ---------- crear ----------

    @Test
    void crear_resuelveElRubro_normalizaLosTextosYNaceActivo() {
        Rubro rubro = rubro();
        when(rubroService.buscarPorId(1L)).thenReturn(rubro);
        when(localRepository.save(any(Local.class))).thenAnswer(inv -> inv.getArgument(0));

        Local creado = localService.crear(requestDTO());

        assertThat(creado.getRubro()).isSameAs(rubro);
        assertThat(creado.getDuenoId()).isEqualTo(5L);
        assertThat(creado.getNombre()).isEqualTo("Club Norte");
        assertThat(creado.getDireccion()).isEqualTo("Calle 123");
        assertThat(creado.isActivo()).isTrue();
    }

    @Test
    void crear_conRubroInexistente_propagaNoEncontradaYNoGuarda() {
        when(rubroService.buscarPorId(1L)).thenThrow(new EntidadNoEncontradaException("Rubro", 1L));

        assertThatThrownBy(() -> localService.crear(requestDTO()))
                .isInstanceOf(EntidadNoEncontradaException.class)
                .hasMessage("Rubro no encontrado con ID: 1");

        verify(localRepository, never()).save(any());
    }

    // ---------- consultar ----------

    @Test
    void buscarPorId_siNoExiste_lanzaNoEncontrada() {
        when(localRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> localService.buscarPorId(99L))
                .isInstanceOf(EntidadNoEncontradaException.class)
                .hasMessage("Local no encontrado con ID: 99");
    }

    @Test
    void listarActivos_sinRubro_devuelveTodosLosActivos() {
        Pageable pageable = PageRequest.of(0, 20);
        Page<Local> pagina = new PageImpl<>(List.of(local(rubro())));
        when(localRepository.findByActivoTrue(pageable)).thenReturn(pagina);

        assertThat(localService.listarActivos(null, pageable)).isSameAs(pagina);
    }

    @Test
    void listarActivos_conRubro_filtraPorRubro() {
        Pageable pageable = PageRequest.of(0, 20);
        Page<Local> pagina = new PageImpl<>(List.of(local(rubro())));
        when(localRepository.findByActivoTrueAndRubroId(1L, pageable)).thenReturn(pagina);

        assertThat(localService.listarActivos(1L, pageable)).isSameAs(pagina);
    }

    // ---------- actualizar ----------

    @Test
    void actualizar_reemplazaLosCamposYMantieneRubroYDueno() {
        Rubro rubro = rubro();
        Local existente = local(rubro);
        when(localRepository.findById(1L)).thenReturn(Optional.of(existente));

        Local actualizado = localService.actualizar(1L, updateDTO(60, 90));

        assertThat(actualizado.getNombre()).isEqualTo("Club Sur");
        assertThat(actualizado.getDireccion()).isEqualTo("Calle 456");
        assertThat(actualizado.getMinutosLimiteConfirmacionEfectivo()).isEqualTo(60);
        assertThat(actualizado.getMinutosAnticipacionCancelacionEfectivo()).isEqualTo(90);
        assertThat(actualizado.getRubro()).isSameAs(rubro);
        assertThat(actualizado.getDuenoId()).isEqualTo(5L);
    }

    @Test
    void actualizar_sinPoliticas_vuelveALasDelRubro() {
        Local existente = local(rubro());
        existente.setMinutosLimiteConfirmacion(30);
        existente.setMinutosAnticipacionCancelacion(30);
        when(localRepository.findById(1L)).thenReturn(Optional.of(existente));

        Local actualizado = localService.actualizar(1L, updateDTO(null, null));

        assertThat(actualizado.getMinutosLimiteConfirmacionEfectivo()).isEqualTo(180);
        assertThat(actualizado.getMinutosAnticipacionCancelacionEfectivo()).isEqualTo(240);
    }

    @Test
    void actualizar_unLocalDadoDeBaja_lanzaConflicto() {
        Local existente = local(rubro());
        existente.setActivo(false);
        when(localRepository.findById(1L)).thenReturn(Optional.of(existente));

        assertThatThrownBy(() -> localService.actualizar(1L, updateDTO(null, null)))
                .isInstanceOf(ConflictoDeNegocioException.class);
    }

    @Test
    void actualizar_siNoExiste_lanzaNoEncontrada() {
        when(localRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> localService.actualizar(99L, updateDTO(null, null)))
                .isInstanceOf(EntidadNoEncontradaException.class);
    }

    // ---------- baja lógica ----------

    @Test
    void darDeBaja_marcaElLocalComoInactivo() {
        Local existente = local(rubro());
        when(localRepository.findById(1L)).thenReturn(Optional.of(existente));

        localService.darDeBaja(1L);

        assertThat(existente.isActivo()).isFalse();
    }

    @Test
    void darDeBaja_siYaEstabaDeBaja_noFalla() {
        Local existente = local(rubro());
        existente.setActivo(false);
        when(localRepository.findById(1L)).thenReturn(Optional.of(existente));

        assertThatCode(() -> localService.darDeBaja(1L)).doesNotThrowAnyException();
        assertThat(existente.isActivo()).isFalse();
    }

    @Test
    void darDeBaja_siNoExiste_lanzaNoEncontrada() {
        when(localRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> localService.darDeBaja(99L))
                .isInstanceOf(EntidadNoEncontradaException.class);
    }
    // ---------- reactivar ----------

    @Test
    void reactivar_unLocalDadoDeBaja_loMarcaComoActivo() {
        Local existente = local(rubro());
        existente.setActivo(false);
        when(localRepository.findById(1L)).thenReturn(Optional.of(existente));

        Local reactivado = localService.reactivar(1L);

        assertThat(reactivado.isActivo()).isTrue();
    }

    @Test
    void reactivar_siYaEstabaActivo_noFalla() {
        Local existente = local(rubro());
        when(localRepository.findById(1L)).thenReturn(Optional.of(existente));

        assertThatCode(() -> localService.reactivar(1L)).doesNotThrowAnyException();
        assertThat(existente.isActivo()).isTrue();
    }

    @Test
    void reactivar_siNoExiste_lanzaNoEncontrada() {
        when(localRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> localService.reactivar(99L))
                .isInstanceOf(EntidadNoEncontradaException.class);
    }
}