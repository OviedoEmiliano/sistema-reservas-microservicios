-- Precio de cada turno de la franja (por ejemplo: $40000 por 1 hora).
-- Se agrega con DEFAULT 0 para que la migración funcione aunque la tabla tenga filas,
-- y se quita el DEFAULT después: de ahora en más el precio hay que indicarlo siempre.
ALTER TABLE horarios
    ADD COLUMN precio NUMERIC(12, 2) NOT NULL DEFAULT 0;

ALTER TABLE horarios
    ALTER COLUMN precio DROP DEFAULT;

ALTER TABLE horarios
    ADD CONSTRAINT ck_horarios_precio CHECK (precio >= 0);