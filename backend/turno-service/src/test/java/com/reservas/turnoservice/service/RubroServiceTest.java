package com.reservas.turnoservice.service;

import com.reservas.turnoservice.exception.ConflictoDeNegocioException;
import com.reservas.turnoservice.exception.EntidadNoEncontradaException;
import com.reservas.turnoservice.mapper.RubroMapper;
import com.reservas.turnoservice.mapper.RubroMapperImpl;
import com.reservas.turnoservice.model.dto.RubroRequestDTO;
import com.reservas.turnoservice.model.entity.Rubro;
import com.reservas.turnoservice.repository.RubroRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RubroServiceTest {

    @Mock
    private RubroRepository rubroRepository;

    @Spy
    private RubroMapper rubroMapper = new RubroMapperImpl();

    @InjectMocks
    private RubroService rubroService;

    private Rubro rubro(String nombre) {
        Rubro rubro = new Rubro();
        rubro.setNombre(nombre);
        rubro.setMinutosLimiteConfirmacion(180);
        rubro.setMinutosAnticipacionCancelacion(180);
        return rubro;
    }

    private RubroRequestDTO dto(String nombre, int confirmacion, int cancelacion) {
        RubroRequestDTO dto = new RubroRequestDTO();
        dto.setNombre(nombre);
        dto.setMinutosLimiteConfirmacion(confirmacion);
        dto.setMinutosAnticipacionCancelacion(cancelacion);
        return dto;
    }

    // ---------- crear ----------

    @Test
    void crear_normalizaElNombreYGuarda() {
        when(rubroRepository.existsByNombreIgnoreCase("Canchas")).thenReturn(false);
        when(rubroRepository.saveAndFlush(any(Rubro.class))).thenAnswer(inv -> inv.getArgument(0));

        Rubro guardado = rubroService.crear(rubro("  Canchas  "));

        assertThat(guardado.getNombre()).isEqualTo("Canchas");
    }

    @Test
    void crear_conNombreExistente_lanzaConflictoYNoGuarda() {
        when(rubroRepository.existsByNombreIgnoreCase("Canchas")).thenReturn(true);

        assertThatThrownBy(() -> rubroService.crear(rubro("Canchas")))
                .isInstanceOf(ConflictoDeNegocioException.class)
                .hasMessageContaining("Canchas");

        verify(rubroRepository, never()).saveAndFlush(any());
    }

    @Test
    void crear_siLaBdRechazaElNombrePorConcurrencia_lanzaConflicto() {
        when(rubroRepository.existsByNombreIgnoreCase("Canchas")).thenReturn(false);
        when(rubroRepository.saveAndFlush(any(Rubro.class))).thenThrow(new DataIntegrityViolationException(
                "no se pudo insertar",
                new RuntimeException("duplicate key value violates unique constraint \"uk_rubros_nombre\"")));

        assertThatThrownBy(() -> rubroService.crear(rubro("Canchas")))
                .isInstanceOf(ConflictoDeNegocioException.class)
                .hasMessageContaining("Canchas");
    }

    @Test
    void crear_siFallaOtroConstraint_propagaLaExcepcionOriginal() {
        when(rubroRepository.existsByNombreIgnoreCase("Canchas")).thenReturn(false);
        when(rubroRepository.saveAndFlush(any(Rubro.class))).thenThrow(new DataIntegrityViolationException(
                "no se pudo insertar",
                new RuntimeException("new row violates check constraint \"ck_rubros_minutos\"")));

        assertThatThrownBy(() -> rubroService.crear(rubro("Canchas")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // ---------- consultar ----------

    @Test
    void listar_devuelveLosRubrosOrdenadosPorNombre() {
        List<Rubro> rubros = List.of(rubro("Canchas"), rubro("Peluquerías"));
        when(rubroRepository.findAllByOrderByNombreAsc()).thenReturn(rubros);

        assertThat(rubroService.listar()).containsExactlyElementsOf(rubros);
    }

    @Test
    void buscarPorId_siNoExiste_lanzaNoEncontrada() {
        when(rubroRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> rubroService.buscarPorId(99L))
                .isInstanceOf(EntidadNoEncontradaException.class)
                .hasMessage("Rubro no encontrado con ID: 99");
    }

    // ---------- actualizar ----------

    @Test
    void actualizar_reemplazaLosCamposYNormalizaElNombre() {
        Rubro existente = rubro("Canchas");
        when(rubroRepository.findById(1L)).thenReturn(Optional.of(existente));
        when(rubroRepository.existsByNombreIgnoreCaseAndIdNot("Canchas de fútbol", 1L)).thenReturn(false);
        when(rubroRepository.saveAndFlush(any(Rubro.class))).thenAnswer(inv -> inv.getArgument(0));

        Rubro actualizado = rubroService.actualizar(1L, dto("  Canchas de fútbol ", 120, 240));

        assertThat(actualizado.getNombre()).isEqualTo("Canchas de fútbol");
        assertThat(actualizado.getMinutosLimiteConfirmacion()).isEqualTo(120);
        assertThat(actualizado.getMinutosAnticipacionCancelacion()).isEqualTo(240);
    }

    @Test
    void actualizar_conElNombreDeOtroRubro_lanzaConflictoYNoGuarda() {
        when(rubroRepository.findById(1L)).thenReturn(Optional.of(rubro("Canchas")));
        when(rubroRepository.existsByNombreIgnoreCaseAndIdNot("Peluquerías", 1L)).thenReturn(true);

        assertThatThrownBy(() -> rubroService.actualizar(1L, dto("Peluquerías", 60, 60)))
                .isInstanceOf(ConflictoDeNegocioException.class);

        verify(rubroRepository, never()).saveAndFlush(any());
    }

    @Test
    void actualizar_siNoExiste_lanzaNoEncontrada() {
        when(rubroRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> rubroService.actualizar(99L, dto("Canchas", 60, 60)))
                .isInstanceOf(EntidadNoEncontradaException.class);
    }
}