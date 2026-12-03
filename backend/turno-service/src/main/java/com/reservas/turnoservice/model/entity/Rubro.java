package com.reservas.turnoservice.model.entity;

import jakarta.persistence.*;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@ToString
@Entity
@Table(name = "rubros")
public class Rubro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @Column(nullable = false, length = 50)
    private String nombre;

    @Column(nullable = false)
    private Integer minutosLimiteConfirmacion;

    @Column(nullable = false)
    private Integer minutosAnticipacionCancelacion;

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Rubro rubro)) return false;
        return getNombre() != null && getNombre().equals(rubro.getNombre());
    }

    @Override
    public int hashCode() {
        return Rubro.class.hashCode();
    }
}