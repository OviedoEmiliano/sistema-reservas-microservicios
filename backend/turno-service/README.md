# turno-service

![turno-service CI](https://github.com/OviedoEmiliano/sistema-reservas-microservicios/actions/workflows/turno-service-ci.yml/badge.svg)

Microservicio de turnos y reservas del sistema de Reservas. Es un sistema genérico, organizado por rubros (canchas, peluquerías, etc.) y locales; cada local tiene recursos (una cancha, un peluquero) con su propia agenda.

## Estado

🚧 **En desarrollo.** Ya están la base técnica, el esquema de base de datos con Flyway, las entidades JPA, los tests de integración del esquema, el CI y el CRUD de rubros, locales y recursos y los horarios, con manejo de errores `ProblemDetail` y documentación Swagger. También están los horarios con vigencia y precio y el cálculo de turnos libres la reserva de turnos con su precio y el ciclo de vida del turno (confirmar, cancelar, completar y marcar ausente, con sus plazos). Lo próximo son las tareas programadas y la integración con `usuario-service`.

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

`V2__agregar_precio_a_horarios.sql` agrega la columna `precio NUMERIC(12,2)` a `horarios`, con `CHECK (precio >= 0)`.

`V3__agregar_precio_a_turnos.sql` agrega la misma columna a `turnos`, donde se guarda una copia del precio al reservar.

## Modelo de datos

Cada rubro agrupa locales, cada local ofrece recursos, y cada recurso tiene sus reglas de disponibilidad (horarios) y recibe las reservas (turnos). Por ejemplo: el rubro "Canchas" → el local "Club Norte" → el recurso "Cancha 1" → el horario "lunes a viernes de 18 a 23" y el turno "Juan, lunes 19:00".

```mermaid
erDiagram
    RUBRO ||--o{ LOCAL : "clasifica"
    LOCAL ||--o{ RECURSO : "ofrece"
    RECURSO ||--o{ HORARIO : "define su agenda"
    RECURSO ||--o{ TURNO : "recibe"
    USUARIO ||..o{ LOCAL : "dueno_id (sin FK)"
    USUARIO ||..o{ TURNO : "usuario_id (sin FK)"

    RUBRO {
        bigint id PK
        varchar nombre UK
        int minutos_limite_confirmacion
        int minutos_anticipacion_cancelacion
    }
    LOCAL {
        bigint id PK
        bigint rubro_id FK
        bigint dueno_id
        varchar nombre
        varchar direccion
        boolean activo
        int minutos_limite_confirmacion "opcional: pisa al rubro"
        int minutos_anticipacion_cancelacion "opcional: pisa al rubro"
    }
    RECURSO {
        bigint id PK
        bigint local_id FK
        varchar nombre
        boolean activo
    }
    HORARIO {
        bigint id PK
        bigint recurso_id FK
        varchar dia_semana
        time hora_inicio
        time hora_fin
        int duracion_minutos
        numeric precio
        date vigente_desde
        date vigente_hasta "nulo: sin fecha de cierre"
    }
    TURNO {
        bigint id PK
        bigint recurso_id FK
        bigint usuario_id
        date fecha_jornada
        timestamp fecha_hora_inicio
        timestamp fecha_hora_fin
        varchar estado
        numeric precio "copia del horario al reservar"
    }
    USUARIO {
        bigint id PK "vive en usuario-service"
    }
```

Las líneas punteadas son las referencias a `usuario-service`: `dueno_id` y `usuario_id` son números sin clave foránea, porque cada servicio tiene su propia base. `USUARIO` se dibuja solo para mostrar de dónde vienen esos ids. El diagrama resume las columnas principales y omite las de auditoría.

| Entidad | Qué representa | Detalles |
|---|---|---|
| `Rubro` | Categoría de negocio (canchas, peluquerías) | Define las políticas por defecto: `minutosLimiteConfirmacion` y `minutosAnticipacionCancelacion` |
| `Local` | Un negocio, con su dueño | `duenoId` apunta a `usuario-service`; puede pisar las políticas del rubro; baja lógica con `activo` |
| `Recurso` | Lo que se reserva (Cancha 1, Peluquero Juan) | Un local atiende varios turnos en paralelo, uno por recurso |
| `Horario` | Regla semanal de disponibilidad | Día, franja, duración del turno, precio por turno y vigencia (`vigenteDesde`, `vigenteHasta`); si `horaFin` es menor que `horaInicio`, la franja cruza la medianoche |
| `Turno` | Una reserva | `usuarioId` apunta a `usuario-service`; inicio y fin como `TIMESTAMP`, más `fechaJornada`; estado y precio (copia del horario al reservar) |

### Estados del turno

`SOLICITADO`, `CONFIRMADO`, `CANCELADO`, `VENCIDO`, `COMPLETADO`, `AUSENTE`. Los turnos libres no se guardan: se calculan al consultar a partir de los horarios, así que solo se persisten las reservas.

```mermaid
stateDiagram-v2
    [*] --> SOLICITADO: reservar
    [*] --> CONFIRMADO: reservar fuera del plazo de confirmación
    SOLICITADO --> CONFIRMADO: confirmar
    SOLICITADO --> CANCELADO: cancelar
    SOLICITADO --> VENCIDO: vencer (tarea programada)
    CONFIRMADO --> CANCELADO: cancelar
    CONFIRMADO --> COMPLETADO: completar
    CONFIRMADO --> AUSENTE: marcar ausente
    CANCELADO --> [*]
    VENCIDO --> [*]
    COMPLETADO --> [*]
    AUSENTE --> [*]
```

* **Estados finales:** `CANCELADO`, `VENCIDO`, `COMPLETADO` y `AUSENTE` no tienen salida. En particular, un turno cancelado o vencido no se revive: libera su lugar y otra persona pudo haberlo reservado.
* **Qué ocupa el lugar:** `SOLICITADO`, `CONFIRMADO`, `COMPLETADO` y `AUSENTE`. Cancelar o vencer un turno libera el horario.
* **Una sola fuente de verdad:** la tabla de transiciones vive en el enum `EstadoTurno` y el `Turno` solo cambia de estado mediante sus acciones (`confirmar()`, `cancelar()`, etc.), que rechazan con `409` lo que la tabla no permite.

### Decisiones de diseño

* **Sin claves foráneas hacia usuarios:** `duenoId` y `usuarioId` son `Long` simples. Cada servicio tiene su propia base (*database per service*), y la integridad entre servicios la maneja la aplicación.
* **Hora de pared:** los turnos usan `TIMESTAMP` sin zona y `LocalDateTime`, porque un turno es una hora del local (por ejemplo, "sábado 18:00") y no un instante global. Esto permite turnos pasada la medianoche.
* **Un horario no se edita:** se cierra con `vigenteHasta` y se crea uno nuevo, para que los reportes de meses anteriores queden exactos.
* **El precio vive en el horario:** cada franja tiene su precio por turno (permite precios distintos según el horario). Se guarda como `NUMERIC(12,2)` y se maneja como `BigDecimal`. Al reservar, cada turno guarda una copia del precio, para que un cambio posterior del horario no altere el historial ni los informes.
* **Sin registro de cobros:** los pagos se hacen en el local y el sistema no los registra; el estado `COMPLETADO` indica que el servicio se prestó y se cobró.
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

* **Unitarios (`EstadoTurnoTest`, `TurnoTest`):** prueban qué estados ocupan el horario, la tabla de transiciones y las acciones de la entidad, sin Spring ni base de datos.
* **Contexto (`TurnoServiceApplicationTests`):** levanta la aplicación contra un PostgreSQL de Testcontainers. Con `ddl-auto=validate`, comprueba que las entidades coinciden con el esquema que crea Flyway.
* **Esquema (`EsquemaTurnosIntegrationTest`):** verifica contra un Postgres real que las tablas existen y que el constraint rechaza solapamientos, deja pasar un turno sobre otro cancelado y acepta turnos consecutivos.
* **Servicios (`RubroServiceTest`, `LocalServiceTest`, `RecursoServiceTest`, `HorarioServiceTest`, `DisponibilidadServiceTest`, `TurnoServiceTest`, `TurnoServiceEstadosTest`):** con Mockito, cubren las reglas de negocio y los errores 404 y 409 sin Spring ni base de datos.
* **Capa web (`*ControllerWebTest`):** `@WebMvcTest` con el service simulado; verifican rutas, códigos de estado, validaciones y el header `Location`.
* **Integración de controllers (`*ControllerIntegrationTest`):** flujo completo por HTTP contra PostgreSQL real, incluidos los ciclos de baja y reactivación y la carga de relaciones sin errores de lazy loading.
* **Manejo de errores (`GlobalExceptionHandlerTest`):** formato de las respuestas `ProblemDetail`.
* **CI:** pipeline en GitHub Actions (`.github/workflows/turno-service-ci.yml`) que compila, ejecuta toda la suite y publica el reporte de cobertura como artefacto (`jacoco-turno-service`).

> **Nota:** los tests de integración usan `@Testcontainers(disabledWithoutDocker = true)`. Sin Docker se omiten localmente (figuran como *skipped*) y corren en CI.

## Documentación de la API

Con el servicio levantado, Swagger UI está disponible en:

- Swagger UI: http://localhost:8082/swagger-ui/index.html
- Especificación OpenAPI (JSON): http://localhost:8082/v3/api-docs

## Endpoints

### Rubros

| Método | Endpoint | Descripción |
|---|---|---|
| `GET` | `/api/rubros` | Lista todos los rubros, ordenados por nombre |
| `GET` | `/api/rubros/{id}` | Obtiene un rubro por id |
| `POST` | `/api/rubros` | Crea un rubro (`201` con header `Location`); `409` si el nombre ya existe |
| `PUT` | `/api/rubros/{id}` | Reemplaza el nombre y las políticas por defecto; `409` si el nombre pertenece a otro rubro |

### Locales

| Método | Endpoint | Descripción |
|---|---|---|
| `GET` | `/api/locales?rubroId=&page=&size=&sort=` | Lista paginada de locales activos, con filtro opcional por rubro. Orden permitido: `id`, `nombre`, `direccion` (otro campo devuelve `400`) |
| `GET` | `/api/locales/{id}` | Obtiene un local (también si está dado de baja) |
| `POST` | `/api/locales` | Crea un local en un rubro existente (`201` con `Location`; `404` si el rubro no existe) |
| `PUT` | `/api/locales/{id}` | Reemplaza nombre, dirección y políticas; `409` si el local está dado de baja |
| `DELETE` | `/api/locales/{id}` | Baja lógica (`204`) |
| `POST` | `/api/locales/{id}/reactivar` | Reactiva un local dado de baja |

### Recursos

| Método | Endpoint | Descripción |
|---|---|---|
| `POST` | `/api/locales/{localId}/recursos` | Crea un recurso (`201` con `Location`); `404` si el local no existe, `409` si está dado de baja |
| `GET` | `/api/locales/{localId}/recursos` | Lista los recursos activos del local, ordenados por nombre |
| `GET` | `/api/recursos/{id}` | Obtiene un recurso (también si está dado de baja) |
| `PUT` | `/api/recursos/{id}` | Cambia el nombre; `409` si el recurso o su local están dados de baja |
| `DELETE` | `/api/recursos/{id}` | Baja lógica (`204`, idempotente) |
| `POST` | `/api/recursos/{id}/reactivar` | Reactiva un recurso; `409` si su local está dado de baja |

### Horarios

| Método | Endpoint | Descripción |
|---|---|---|
| `POST` | `/api/recursos/{recursoId}/horarios` | Crea una regla por cada día indicado, con la misma franja, duración, precio y vigencia (`201` con la lista creada); `404` si el recurso no existe, `409` si está dado de baja o la franja se superpone |
| `GET` | `/api/recursos/{recursoId}/horarios?incluirCerrados=` | Lista ordenada por día de la semana y hora; por defecto no incluye las reglas ya cerradas |
| `POST` | `/api/horarios/{id}/cerrar?fecha=` | Fija el fin de vigencia (por defecto hoy, formato `AAAA-MM-DD`); `409` si la fecha es anterior al inicio o posterior a un cierre ya establecido |

Ejemplo de alta (lunes a viernes, turnos de una hora de $40.000):

```json
{
  "dias": ["MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY"],
  "horaInicio": "18:00",
  "horaFin": "23:00",
  "duracionMinutos": 60,
  "precio": 40000,
  "vigenteDesde": "2027-01-01"
}
```

### Disponibilidad

| Método | Endpoint | Descripción |
|---|---|---|
| `GET` | `/api/recursos/{recursoId}/disponibilidad?fecha=` | Turnos libres del recurso en esa fecha (formato `AAAA-MM-DD`), ordenados por inicio; `400` si la fecha falta o está mal formateada, `404` si el recurso no existe |

Ejemplo de respuesta para `?fecha=2027-03-15`:

```json
[
  { "inicio": "2027-03-15T18:00:00", "fin": "2027-03-15T19:00:00", "precio": 40000.00 },
  { "inicio": "2027-03-15T20:00:00", "fin": "2027-03-15T21:00:00", "precio": 40000.00 }
]
```

### Turnos

| Método | Endpoint | Descripción |
|---|---|---|
| `POST` | `/api/recursos/{recursoId}/turnos` | Reserva un turno libre (`201` con `Location`, estado `SOLICITADO`); `400` si el body es inválido, `404` si el recurso no existe, `409` si el turno no está disponible o ya fue ocupado |
| `GET` | `/api/turnos/{id}` | Obtiene un turno; `404` si no existe |
| `GET` | `/api/turnos?usuarioId=` | Lista los turnos de un usuario, del más reciente al más antiguo, en cualquier estado |
| `POST` | `/api/turnos/{id}/confirmar` | `SOLICITADO` a `CONFIRMADO`, hasta cierta cantidad de minutos antes del inicio; `404` si no existe, `409` si el estado no lo permite o el plazo venció |
| `POST` | `/api/turnos/{id}/cancelar` | `SOLICITADO` o `CONFIRMADO` a `CANCELADO`, con una anticipación mínima; libera el lugar; `404` y `409` |
| `POST` | `/api/turnos/{id}/completar` | `CONFIRMADO` a `COMPLETADO`, una vez que el turno empezó; `404` y `409` |
| `POST` | `/api/turnos/{id}/marcar-ausente` | `CONFIRMADO` a `AUSENTE`, una vez que el turno empezó; `404` y `409` |

Las cuatro acciones no llevan body y devuelven el turno actualizado (`200`).

Ejemplo de reserva (los datos tienen que coincidir exactamente con un turno que devuelve la disponibilidad):

```json
{
  "usuarioId": 5,
  "fecha": "2030-03-04",
  "inicio": "2030-03-04T19:00:00",
  "fin": "2030-03-04T20:00:00"
}
```

### Reglas de negocio

**Horarios**

* **Se cierran, no se editan:** para cambiar un horario se lo cierra con `vigenteHasta` y se crea otro desde el día siguiente, así el historial queda exacto. Un horario ya cerrado solo puede acortarse, no extenderse.
* **Franja y duración:** si la hora de fin es menor que la de inicio, la franja cruza la medianoche; si son iguales, se rechaza (un local de 24 horas se carga con dos franjas). La duración es múltiplo de 15 minutos y divide exactamente la franja. Estas validaciones devuelven `400` con el detalle por campo.
* **Sin solapamientos:** dos reglas del mismo recurso no pueden pisarse dentro de la semana (incluidas las franjas que cruzan la medianoche y la vuelta del domingo al lunes) si sus vigencias coinciden: `409`. Terminar y empezar a la misma hora no se considera solapamiento, y el último día de vigencia cuenta como vigente.
* **Varios horarios por día:** un recurso puede tener más de una franja el mismo día (por ejemplo, mañana y tarde) mientras no se superpongan.
* **Recurso y local activos:** no se crean horarios en un recurso o local dado de baja (`409`).

**Disponibilidad**

* **Se calcula, no se guarda:** los turnos libres salen de los horarios vigentes en la fecha consultada, menos los turnos ya reservados. Cada turno trae el precio de su franja.
* **Qué ocupa el lugar:** los turnos `SOLICITADO`, `CONFIRMADO`, `COMPLETADO` y `AUSENTE`. Los `CANCELADO` y `VENCIDO` lo liberan, igual que en el constraint de la base. Una reserva más larga que un turno (por ejemplo, de tres horas) saca todos los turnos que cubre.
* **Franjas que cruzan la medianoche:** pertenecen al día en que empiezan; sus turnos de madrugada llevan la fecha del día siguiente.
* **Lista vacía, no error:** si la fecha ya pasó, si no hay horarios vigentes ese día o si el recurso o su local están dados de baja, responde `200` con `[]`. Solo un recurso inexistente devuelve `404`.
* **Hoy:** no se ofrecen los turnos que ya empezaron.

**Estados del turno**

* **Plazos por política:** cada local define sus plazos o, si no lo hace, rige el de su rubro. `minutosLimiteConfirmacion` es la cantidad de minutos antes del inicio hasta la que se puede confirmar, y `minutosAnticipacionCancelacion`, la anticipación mínima para cancelar (turnos `SOLICITADO` y `CONFIRMADO`). Los límites son inclusivos.
* **Completar y marcar ausente:** solo después de que el turno empezó.
* **Reserva fuera del plazo de confirmación:** si al reservar ya pasó el momento límite para confirmar, el turno nace `CONFIRMADO` en lugar de quedar esperando una confirmación que ya no llega a tiempo.
* **Primero el estado, después el tiempo:** si la acción no corresponde al estado actual, el `409` habla del estado; si el estado lo permite pero el plazo no se cumple, la transacción se revierte y el turno queda como estaba.
* **Cancelar dos veces da `409`:** los estados finales no admiten más acciones.
* **Pendiente:** hoy cualquiera puede ejecutar cualquier acción. Con JWT y roles, el cliente cancelará su propio turno con el plazo de anticipación, y el dueño del local podrá confirmar, completar, marcar ausente y cancelar sin restricción de plazo. El vencimiento automático de turnos sin confirmar (`vencer()`) queda para las tareas programadas, y el control de concurrencia (columna `version`) para más adelante; mientras tanto el front bloquea las acciones hasta que termina la operación.

**Reservas**

* **Tiene que ser un turno de la disponibilidad:** la reserva se valida contra los turnos libres que calcula la disponibilidad, con `fecha`, `inicio` y `fin` exactos. Hay una sola regla de qué es un turno válido.
* **El precio no lo manda el cliente:** se copia del turno libre al reservar y queda guardado en el turno. El turno queda `SOLICITADO`, salvo que ya no quede tiempo para esperar la confirmación del local: en ese caso nace `CONFIRMADO`.
* **Un solo `409` para todo lo no disponible:** un horario inexistente, un turno ya ocupado, y un recurso o local dados de baja devuelven el mismo mensaje.
* **Doble reserva:** además de la verificación contra la disponibilidad, el constraint de la base rechaza los solapamientos. Si dos personas reservan a la vez, una consigue el turno y la otra recibe `409`.
* **Jornada:** un turno de madrugada de una franja que cruza la medianoche se guarda con la jornada del día en que empezó la franja.
* **Pendiente:** `usuarioId` se recibe en el body y no se valida contra `usuario-service`; saldrá del token cuando exista autenticación con JWT, y entonces solo podrán ver un turno quien lo reservó o el dueño del local. El listado todavía no está paginado.

**Rubros, locales y recursos**

* **Política efectiva:** cada local puede definir sus propios `minutosLimiteConfirmacion` y `minutosAnticipacionCancelacion`; si no los define (o los envía vacíos en un `PUT`), vale la del rubro. La respuesta expone el valor ya resuelto (`...Efectivo`).
* **Baja lógica:** locales y recursos no se borran, quedan con `activo = false`, desaparecen de los listados y conservan su historial. Un local o recurso dado de baja no se puede modificar, y se reactiva con una acción explícita.
* **Coherencia entre local y recursos:** no se pueden crear recursos en un local dado de baja, ni reactivar un recurso mientras su local siga dado de baja.
* **Errores:** respuestas `ProblemDetail` (RFC 9457). Las validaciones devuelven `400` con el detalle por campo en `errores`.
* **Pendiente:** `duenoId` se recibe en el cuerpo del alta de locales solo de forma temporal; saldrá del token cuando exista autenticación con JWT.

## Próximos pasos

- [x] Base técnica: dependencias, Lombok y MapStruct, JaCoCo y CI propio
- [x] Esquema con Flyway y constraint contra doble reserva
- [x] Entidades JPA, enum de estados y repositories
- [x] CRUD de rubros, locales y recursos, con manejo de errores `ProblemDetail` y Swagger
- [x] Horarios con vigencia y precio, con control de solapamientos
- [x] Cálculo de disponibilidad de turnos libres
- [x] Reservar y consultar turnos, con el precio copiado y `409` ante doble reserva
- [x] Estados del turno: confirmar, cancelar, completar y marcar ausente, con plazos por política y diagrama de estados
- [ ] Integración con `usuario-service` (validar usuarios) y baja lógica
- [ ] Tareas programadas: vencimiento de turnos sin confirmar, recordatorios y cierre de jornada
- [ ] Control de concurrencia en los turnos (columna `version`) y autorización por rol con JWT
- [ ] Mínimo de cobertura exigido en el build