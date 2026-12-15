-- Planes Básico y Pro, y suscripción de prueba para las barberías que ya existían. Solo datos: no cambia el esquema.
-- Los 14 días de prueba los define SuscripcionService (planes no tiene columna para eso) y qué funciones incluye
-- cada plan, CodigoPlan.

INSERT INTO planes (codigo, nombre, precio_mensual, max_barberos) VALUES
    ('BASICO', 'Básico', 24000.00, 1),
    ('PRO', 'Pro', 40000.00, 1);

-- Barberías creadas antes de esta migración (datos de desarrollo): prueba de 14 días del plan Pro desde
-- hoy en su zona.
INSERT INTO suscripciones (barberia_id, plan_id, estado, fecha_inicio, fecha_fin)
SELECT b.id,
       p.id,
       'PRUEBA',
       (now() AT TIME ZONE b.zona_horaria)::date,
       (now() AT TIME ZONE b.zona_horaria)::date + 14
FROM barberias b
CROSS JOIN planes p
WHERE p.codigo = 'PRO'
  AND NOT EXISTS (
      SELECT 1 FROM suscripciones s
      WHERE s.barberia_id = b.id AND s.estado IN ('PRUEBA', 'ACTIVA'));
