# turno-service

![turno-service CI](https://github.com/OviedoEmiliano/sistema-reservas-microservicios/actions/workflows/turno-service-ci.yml/badge.svg)

Microservicio de turnos y reservas del sistema de Reservas. Es un sistema genérico, organizado por rubros (canchas, peluquerías, etc.) y locales; cada local tiene recursos (una cancha, un peluquero) con su propia agenda.

## Estado

🚧 **En desarrollo.** Ya están la base técnica, el esquema de base de datos con Flyway, las entidades JPA, los tests de integración del esquema y el CI. Todavía no hay endpoints: el CRUD de rubros, locales y recursos es lo próximo.

---

## Stack específico de este servicio

* **Lenguaje y framework:** Java 25 / Spring Boot 4.1.1 (Spring Web MVC)
* **Persistencia:** Spring Data JPA + PostgreSQL
* **Migraciones:** Flyway (SQL versionado), con Hibernate en modo `validate`
* **Mapeo:** MapStruct 1.5.5 y Lombok
* **Validación:** Jakarta Bean Validation
* **Documentación:** Springdoc OpenAPI (Swagger UI)
* **Testing:** JUnit 5, AssertJ y Testcontainers (PostgreSQL 16 Alpine)
* **Cobertura:** JaCoCo 0.8.15 (reporte; el mínimo exigido se agrega cuando haya código de negocio)
* **CI/CD:** GitHub Actions

## Configuración

### Base de datos

```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/reservas_turnos_db
spring.datasource.username=postgres
spring.datasource.password=${DB_PASSWORD}
```

Requiere la variable de entorno `DB_PASSWORD` con la contraseña de tu instancia de PostgreSQL. La base `reservas_turnos_db` debe existir y estar vacía: las tablas las crea Flyway al arrancar, e Hibernate solo valida que las entidades coincidan (`spring.jpa.hibernate.ddl-auto=validate`).

### Puerto

El servicio corre por defecto en `8082`.

## Cómo correrlo

```bash
cd backend/turno-service
./mvnw spring-boot:run
```

## Migraciones de base de datos (Flyway)

Los scripts están en `src/main/resources/db/migration`, con el formato `V<versión>__<descripción>.sql` (dos guiones bajos). Una migración ya aplicada no se edita: Flyway guarda su checksum y la aplicación se niega a arrancar si cambia. Los cambios van en una migración nueva.

`V1__crear_esquema_turnos.sql` crea todo el esquema inicial, con sus claves foráneas, checks, índices y constraints con nombre (`fk_`, `ck_`, `uk_`, `ex_`).

## Modelo de datos

```
Rubro → Local → Recurso → Horario
                       → Turno
```

| Entidad | Qué representa | Detalles |
|---|---|---|
| `Rubro` | Categoría de negocio (canchas, peluquerías) | Define las políticas por defecto: `minutosLimiteConfirmacion` y `minutosAnticipacionCancelacion` |
| `Local` | Un negocio, con su dueño | `duenoId` apunta a `usuario-service`; puede pisar las políticas del rubro; baja lógica con `activo` |
| `Recurso` | Lo que se reserva (Cancha 1, Peluquero Juan) | Un local atiende varios turnos en paralelo, uno por recurso |
| `Horario` | Regla semanal de disponibilidad | Día, franja, duración del turno y vigencia (`vigenteDesde`, `vigenteHasta`); si `horaFin` es menor que `horaInicio`, la franja cruza la medianoche |
| `Turno` | Una reserva | `usuarioId` apunta a `usuario-service`; inicio y fin como `TIMESTAMP`, más `fechaJornada`; estado |

### Estados del turno

`SOLICITADO`, `CONFIRMADO`, `CANCELADO`, `VENCIDO`, `COMPLETADO`, `AUSENTE`. Los turnos libres no se guardan: se calculan al consultar a partir de los horarios, así que solo se persisten las reservas.

### Decisiones de diseño

* **Sin claves foráneas hacia usuarios:** `duenoId` y `usuarioId` son `Long` simples. Cada servicio tiene su propia base (*database per service*), y la integridad entre servicios la maneja la aplicación.
* **Hora de pared:** los turnos usan `TIMESTAMP` sin zona y `LocalDateTime`, porque un turno es una hora del local (por ejemplo, "sábado 18:00") y no un instante global. Esto permite turnos pasada la medianoche.
* **Un horario no se edita:** se cierra con `vigenteHasta` y se crea uno nuevo, para que los reportes de meses anteriores queden exactos.
* **`equals` y `hashCode` con proxies de Hibernate:** se usan getters y un `hashCode` fijo, igual que en `usuario-service`.

### Doble reserva: exclusion constraint

Validar en el código no alcanza para evitar que dos requests simultáneos reserven el mismo horario. La regla la hace cumplir la base de datos:

```sql
CONSTRAINT ex_turnos_sin_solapamiento
    EXCLUDE USING gist (recurso_id WITH =, tsrange(fecha_hora_inicio, fecha_hora_fin) WITH &&)
    WHERE (estado IN ('SOLICITADO','CONFIRMADO','COMPLETADO','AUSENTE'))
```

* Impide dos turnos del mismo recurso con rangos que se pisan, aunque no empiecen a la misma hora.
* Solo cuentan los estados que ocupan el horario (`EstadoTurno.bloqueaHorario()` lo expresa en código); un turno cancelado o vencido libera el horario.
* El rango es semiabierto: dos turnos consecutivos (18:00–19:00 y 19:00–20:00) no chocan.
* Requiere la extensión `btree_gist`, que la migración crea.

## Tests

```bash
cd backend/turno-service
./mvnw test     # corre todos los tests
./mvnw verify   # además genera el reporte de cobertura
```

* **Unitarios (`EstadoTurnoTest`):** prueban qué estados ocupan el horario, sin Spring ni base de datos.
* **Contexto (`TurnoServiceApplicationTests`):** levanta la aplicación contra un PostgreSQL de Testcontainers. Con `ddl-auto=validate`, comprueba que las entidades coinciden con el esquema que crea Flyway.
* **Esquema (`EsquemaTurnosIntegrationTest`):** verifica contra un Postgres real que las tablas existen y que el constraint rechaza solapamientos, deja pasar un turno sobre otro cancelado y acepta turnos consecutivos.
* **CI:** pipeline en GitHub Actions (`.github/workflows/turno-service-ci.yml`) que compila, ejecuta toda la suite y publica el reporte de cobertura como artefacto (`jacoco-turno-service`).

> **Nota:** los tests de integración usan `@Testcontainers(disabledWithoutDocker = true)`. Sin Docker se omiten localmente (figuran como *skipped*) y corren en CI.

## Endpoints

Todavía no hay endpoints implementados. El diseño prevé esta jerarquía:

| Recurso | Endpoints previstos |
|---|---|
| Rubros | `GET`, `POST` y `PUT` en `/api/rubros` |
| Locales | `GET`, `POST`, `PUT`/`PATCH` y `DELETE` (baja lógica) en `/api/locales` |
| Recursos | `POST /api/locales/{id}/recursos`, `PATCH` y `DELETE` en `/api/recursos/{id}` |
| Horarios | alta y cierre de reglas con vigencia, bajo `/api/recursos/{id}/horarios` |
| Disponibilidad | `GET /api/recursos/{id}/disponibilidad?fecha=` |
| Turnos | reservar, confirmar, cancelar y marcar ausente, como acciones (`POST /api/turnos/{id}/confirmar`, etc.) |

## Próximos pasos

- [x] Base técnica: dependencias, Lombok y MapStruct, JaCoCo y CI propio
- [x] Esquema con Flyway y constraint contra doble reserva
- [x] Entidades JPA, enum de estados y repositories
- [ ] CRUD de rubros, locales y recursos, con manejo de errores `ProblemDetail`
- [ ] Horarios con vigencia
- [ ] Cálculo de disponibilidad
- [ ] Reservas: reservar, confirmar, cancelar y marcar ausente (409 ante doble reserva)
- [ ] Integración con `usuario-service` (validar usuarios) y baja lógica
- [ ] Tareas programadas: vencimiento de turnos sin confirmar, recordatorios y cierre de jornada
- [ ] Mínimo de cobertura exigido en el build