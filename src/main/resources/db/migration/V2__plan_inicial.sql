-- Plan inicial y suscripción de prueba para las barberías que ya existían. Solo datos: no cambia el esquema.
-- Los 30 días de prueba los define SuscripcionService (planes no tiene columna para eso).

INSERT INTO planes (nombre, precio_mensual, max_barberos) VALUES ('Independiente', 9900.00, 1);

-- Barberías creadas antes de esta migración (datos de desarrollo): prueba de 30 días desde hoy en su zona.
INSERT INTO suscripciones (barberia_id, plan_id, estado, fecha_inicio, fecha_fin)
SELECT b.id,
       p.id,
       'PRUEBA',
       (now() AT TIME ZONE b.zona_horaria)::date,
       (now() AT TIME ZONE b.zona_horaria)::date + 30
FROM barberias b
CROSS JOIN planes p
WHERE p.nombre = 'Independiente'
  AND NOT EXISTS (
      SELECT 1 FROM suscripciones s
      WHERE s.barberia_id = b.id AND s.estado IN ('PRUEBA', 'ACTIVA'));
