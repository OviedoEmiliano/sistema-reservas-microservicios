package com.reservas.turnoservice.model.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@ToString
@Entity
@Table(name = "locales")
public class Local {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rubro_id", nullable = false)
    @ToString.Exclude
    private Rubro rubro;

    // Referencia a usuario-service: solo el id, sin relación JPA ni FK (database per service)
    @Column(nullable = false)
    private Long duenoId;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(nullable = false, length = 200)
    private String direccion;

    @Column(nullable = false)
    private boolean activo = true;

    // Opcionales: si son null, se usa la política del rubro
    private Integer minutosLimiteConfirmacion;

    private Integer minutosAnticipacionCancelacion;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime fechaCreacion;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime fechaActualizacion;

    // Si el local define su propia política se usa esa; si no, la del rubro
    public Integer getMinutosLimiteConfirmacionEfectivo() {
        return minutosLimiteConfirmacion != null
                ? minutosLimiteConfirmacion
                : rubro.getMinutosLimiteConfirmacion();
    }

    public Integer getMinutosAnticipacionCancelacionEfectivo() {
        return minutosAnticipacionCancelacion != null
                ? minutosAnticipacionCancelacion
                : rubro.getMinutosAnticipacionCancelacion();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Local local)) return false;
        return getId() != null && getId().equals(local.getId());
    }

    @Override
    public int hashCode() {
        return Local.class.hashCode();
    }
}