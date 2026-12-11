package com.reservas.turnoservice.model.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.math.BigDecimal;


@Getter
@Setter
@NoArgsConstructor
@ToString
@Entity
@Table(name = "horarios")
public class Horario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recurso_id", nullable = false)
    @ToString.Exclude
    private Recurso recurso;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private DayOfWeek diaSemana;

    @Column(nullable = false)
    private LocalTime horaInicio;

    // Si es menor que horaInicio, la franja cruza la medianoche
    @Column(nullable = false)
    private LocalTime horaFin;

    @Column(nullable = false)
    private Integer duracionMinutos;

    @Column(nullable = false)
    private LocalDate vigenteDesde;

    // null = sigue vigente
    private LocalDate vigenteHasta;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal precio;

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Horario horario)) return false;
        return getId() != null && getId().equals(horario.getId());
    }

    @Override
    public int hashCode() {
        return Horario.class.hashCode();
    }
}