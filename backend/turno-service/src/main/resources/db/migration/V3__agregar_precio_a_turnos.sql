-- Copia del precio del horario al momento de reservar: un cambio posterior de precio no altera el historial ni los informes
ALTER TABLE turnos ADD COLUMN precio NUMERIC(12, 2) NOT NULL DEFAULT 0;
ALTER TABLE turnos ALTER COLUMN precio DROP DEFAULT;
ALTER TABLE turnos ADD CONSTRAINT ck_turnos_precio CHECK (precio >= 0);