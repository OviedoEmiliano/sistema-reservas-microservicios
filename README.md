# Sistema de Reservas — Arquitectura de Microservicios

![usuario-service CI](https://github.com/OviedoEmiliano/sistema-reservas-microservicios/actions/workflows/usuario-service-ci.yml/badge.svg)
![turno-service CI](https://github.com/OviedoEmiliano/sistema-reservas-microservicios/actions/workflows/turno-service-ci.yml/badge.svg)

Proyecto backend de práctica orientado a portfolio, construido con Spring Boot y arquitectura de microservicios. El objetivo es implementar un sistema de gestión de usuarios y turnos/reservas, con un API Gateway como punto de entrada único.

## Estado del proyecto

🚧 **En desarrollo activo.**

| Servicio | Estado | Descripción |
|---|---|---|
| [`usuario-service`](backend/usuario-service/README.md) | ✅ Completo | CRUD de usuarios con contraseñas hasheadas (BCrypt), documentación Swagger, migraciones con Flyway, tests unitarios, de capa web y de integración, cobertura con JaCoCo y CI |
| [`turno-service`](backend/turno-service/README.md) | 🚧 En desarrollo | Lógica core de turnos/reservas. Hecho: esquema con Flyway (con constraint contra doble reserva), entidades JPA, CRUD de rubros, locales y recursos con baja lógica, horarios con vigencia y precio, cálculo de turnos libres, reserva de turnos con su precio, ciclo de vida del turno (confirmar, cancelar, completar y marcar ausente), Swagger, tests y CI. Próximo: tareas programadas |
| `api-gateway` | 🚧 Scaffolding inicial | Punto de entrada único, ruteo hacia los microservicios |
| `frontend` (React) | ⏳ Pendiente | Se desarrollará una vez completo el backend |

## Arquitectura

```
Cliente → API Gateway → usuario-service (puerto 8081)
                       → turno-service  (puerto 8082)
```

Cada microservicio tiene su propia base de datos PostgreSQL, siguiendo el patrón *database per service*.

## Stack técnico

- **Java 25** / **Spring Boot 4.1.1**
- **Spring Data JPA** + **PostgreSQL**
- **Flyway** — migraciones versionadas de base de datos (en usuario-service y turno-service)
- **MapStruct** — mapeo entre entidades y DTOs
- **Lombok** — reducción de boilerplate
- **Bean Validation** (`spring-boot-starter-validation`)
- **Spring Security Crypto** — hashing de contraseñas con BCrypt (sin activar Spring Security completo)
- **Springdoc OpenAPI** — documentación interactiva con Swagger UI
- Manejo global de excepciones con `@RestControllerAdvice` y respuestas `ProblemDetail` (RFC 9457)
- **Testing:** JUnit 5, Mockito, AssertJ, MockMvc (`@WebMvcTest`) y Testcontainers
- **Cobertura:** JaCoCo, con mínimo exigido en el build
- **CI:** GitHub Actions
- **Maven** como gestor de dependencias y build

## Estructura del repositorio

```
Reservas/
├── .github/workflows/     # CI con GitHub Actions
├── backend/
│   ├── usuario-service/
│   ├── turno-service/
│   └── api-gateway/
├── frontend/              (próximamente)
└── README.md
```

## Cómo correr el proyecto

### Requisitos previos

- Java 25
- Maven (o usar el wrapper `mvnw` incluido en cada servicio)
- PostgreSQL corriendo localmente
- Variable de entorno `DB_PASSWORD` configurada con la contraseña de tu usuario de PostgreSQL
- Docker: necesario para los tests de integración con Testcontainers y para alcanzar el mínimo de cobertura en `./mvnw verify`

### Bases de datos necesarias

Cada servicio espera su propia base ya creada en PostgreSQL:

| Servicio | Base de datos |
|---|---|
| `usuario-service` | `reservas_usuarios_db` |
| `turno-service` | `reservas_turnos_db` |

En ambos servicios el esquema lo crea Flyway al arrancar (migraciones en `src/main/resources/db/migration`) y Hibernate solo lo valida (`ddl-auto=validate`). Las bases tienen que existir y estar vacías.

### Levantar un servicio

```bash
cd backend/usuario-service   # o backend/turno-service
./mvnw spring-boot:run
```

`usuario-service` corre en el puerto `8081` y `turno-service` en el `8082`.

### Correr los tests

```bash
cd backend/usuario-service   # o backend/turno-service
./mvnw test     # corre todos los tests
./mvnw verify   # además genera el reporte de cobertura y exige el mínimo
```

Los tests unitarios y de capa web no requieren base de datos. Los de integración usan Testcontainers y necesitan Docker: si no está disponible, se omiten localmente y se ejecutan en CI (GitHub Actions).

### Cobertura de código

`./mvnw verify` genera el reporte de JaCoCo en `target/site/jacoco/index.html`. En `usuario-service` además falla si la cobertura baja de los mínimos definidos; en `turno-service` el mínimo se agrega cuando haya código de negocio que medir. En CI el reporte se publica como artefacto de cada ejecución. Sin Docker, la cobertura local es menor que la real porque se omiten los tests de integración.

## Documentación de la API

Con cada servicio levantado, Swagger UI está disponible en:

| Servicio | Swagger UI | OpenAPI (JSON) |
|---|---|---|
| `usuario-service` | http://localhost:8081/swagger-ui/index.html | http://localhost:8081/v3/api-docs |
| `turno-service` | http://localhost:8082/swagger-ui/index.html | http://localhost:8082/v3/api-docs |

## Endpoints disponibles (usuario-service)

| Método | Endpoint | Descripción |
|---|---|---|
| `POST` | `/api/usuarios` | Crear un usuario |
| `GET` | `/api/usuarios/{id}` | Obtener un usuario por id |
| `GET` | `/api/usuarios?page=&size=&sort=` | Listado paginado (orden restringido a una lista de campos permitidos) |
| `PUT` | `/api/usuarios/{id}` | Actualización completa |
| `PATCH` | `/api/usuarios/{id}` | Actualización parcial |
| `DELETE` | `/api/usuarios/{id}` | Eliminar un usuario |

Detalle completo (DTOs, validaciones, errores y decisiones de diseño) en el [README de `usuario-service`](backend/usuario-service/README.md).

## Endpoints disponibles (turno-service)

| Recurso | Endpoints |
|---|---|
| Rubros | `GET /api/rubros`, `GET /api/rubros/{id}`, `POST /api/rubros`, `PUT /api/rubros/{id}` |
| Locales | `GET /api/locales` (paginado, filtro por rubro), `GET`, `POST`, `PUT` y `DELETE` (baja lógica) en `/api/locales/{id}`, `POST /api/locales/{id}/reactivar` |
| Recursos | `POST` y `GET /api/locales/{localId}/recursos`, `GET`, `PUT` y `DELETE` (baja lógica) en `/api/recursos/{id}`, `POST /api/recursos/{id}/reactivar` |
| Horarios | `POST` y `GET /api/recursos/{recursoId}/horarios` (alta por varios días y listado), `POST /api/horarios/{id}/cerrar` |
| Disponibilidad | `GET /api/recursos/{recursoId}/disponibilidad?fecha=AAAA-MM-DD` (turnos libres del día) |
| Turnos | `POST /api/recursos/{recursoId}/turnos` (reservar), `GET /api/turnos/{id}`, `GET /api/turnos?usuarioId=`, `POST /api/turnos/{id}/confirmar`, `/cancelar`, `/completar` y `/marcar-ausente` |

Detalle de cada endpoint y de las reglas de negocio en el [README de `turno-service`](backend/turno-service/README.md).

## Flujo de trabajo

- `main` está protegida: los cambios entran por Pull Request y requieren el check de CI en verde.
- Cada servicio tiene su propio workflow de CI, con la caché de Maven separada por servicio.
- Una rama por tema (`feat/`, `fix/`, `test/`, `chore/`, `ci/`, `docs/`) y commits con formato `tipo(alcance): descripción`.

## Próximos pasos

- [x] Tests unitarios de `usuario-service` (JUnit + Mockito)
- [x] Integración continua con GitHub Actions
- [x] Tests de integración (`@SpringBootTest` + `MockMvc` + Testcontainers)
- [x] Tests de capa web (`@WebMvcTest`)
- [x] Encriptación de contraseñas con BCrypt
- [x] Documentación interactiva con Swagger UI
- [x] Migraciones de base de datos con Flyway en usuario-service
- [x] Reporte de cobertura con JaCoCo y mínimo exigido en CI
- [x] Flyway en turno-service, desde su primera tabla
- [x] CI propio de turno-service y caché de Maven por servicio
- [x] Esquema y entidades de `turno-service`, con constraint contra doble reserva
- [x] CRUD de rubros, locales y recursos en `turno-service`, con baja lógica
- [x] Horarios con vigencia y precio en `turno-service`
- [x] Cálculo de disponibilidad en `turno-service`
- [x] Reservar y consultar turnos en `turno-service`
- [x] Estados del turno (confirmar, cancelar, completar, ausente) en `turno-service`
- [ ] Tareas programadas en `turno-service` (vencimiento de turnos sin confirmar)
- [ ] Baja lógica de usuarios y rol de dueño en `usuario-service`
- [ ] Configuración del `api-gateway` con ruteo hacia ambos servicios
- [ ] Autenticación y autorización con JWT, validado en el Gateway y en cada servicio
- [ ] Frontend en React consumiendo la API

## Autor

Emiliano Oviedo