package com.reservas.turnoservice.model.entity;

import com.reservas.turnoservice.model.enums.EstadoTurno;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import com.reservas.turnoservice.exception.ConflictoDeNegocioException;


@Getter
@Setter
@NoArgsConstructor
@ToString
@Entity
@Table(name = "turnos")
public class Turno {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recurso_id", nullable = false)
    @ToString.Exclude
    private Recurso recurso;

    // Referencia a usuario-service: solo el id, sin relación JPA ni FK
    @Column(nullable = false)
    private Long usuarioId;

    // Jornada a la que pertenece el turno (un turno pasada la medianoche sigue en la jornada que empezó)
    @Column(nullable = false)
    private LocalDate fechaJornada;

    @Column(nullable = false)
    private LocalDateTime fechaHoraInicio;

    @Column(nullable = false)
    private LocalDateTime fechaHoraFin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Setter(AccessLevel.NONE) // el estado solo cambia con las transiciones de abajo
    private EstadoTurno estado = EstadoTurno.SOLICITADO;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime fechaCreacion;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime fechaActualizacion;

    // Copia del precio del turno libre al reservar (no se recalcula si el horario cambia después)
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal precio;

    // ---------- transiciones de estado ----------

    public void confirmar() {
        pasarA(EstadoTurno.CONFIRMADO, "confirmar");
    }

    public void cancelar() {
        pasarA(EstadoTurno.CANCELADO, "cancelar");
    }

    public void completar() {
        pasarA(EstadoTurno.COMPLETADO, "completar");
    }

    public void marcarAusente() {
        pasarA(EstadoTurno.AUSENTE, "marcar como ausente");
    }

    public void vencer() {
        pasarA(EstadoTurno.VENCIDO, "vencer");
    }

    private void pasarA(EstadoTurno destino, String accion) {
        if (!estado.puedePasarA(destino)) {
            throw new ConflictoDeNegocioException("No se puede " + accion + " un turno en estado " + estado);
        }
        estado = destino;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Turno turno)) return false;
        return getId() != null && getId().equals(turno.getId());
    }

    @Override
    public int hashCode() {
        return Turno.class.hashCode();
    }
}