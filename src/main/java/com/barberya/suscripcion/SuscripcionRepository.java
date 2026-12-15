package com.barberya.suscripcion;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SuscripcionRepository extends JpaRepository<Suscripcion, Long> {

	Optional<Suscripcion> findByIdAndBarberiaId(Long id, Long barberiaId);

	/** La más reciente de la barbería: la viva si hay (como mucho una, por ux_suscripcion_viva) o la última vencida. */
	@Query("SELECT s FROM Suscripcion s JOIN FETCH s.plan JOIN FETCH s.barberia WHERE s.barberia.id = :barberiaId ORDER BY s.id DESC LIMIT 1")
	Optional<Suscripcion> findUltimaDeBarberia(@Param("barberiaId") Long barberiaId);

	/**
	 * Hay una suscripción viva y su fecha de fin (en la zona de la barbería) no pasó. Una ACTIVA sin fecha de fin
	 * cuenta como vigente: la completa el cobro con Mercado Pago.
	 */
	@Query(value = """
			SELECT EXISTS (
			    SELECT 1 FROM suscripciones s JOIN barberias b ON b.id = s.barberia_id
			    WHERE s.barberia_id = :barberiaId
			      AND s.estado IN ('PRUEBA', 'ACTIVA')
			      AND (s.fecha_fin IS NULL AND s.estado = 'ACTIVA'
			           OR s.fecha_fin >= (CAST(:ahora AS timestamptz) AT TIME ZONE b.zona_horaria)::date))
			""", nativeQuery = true)
	boolean estaVigente(@Param("barberiaId") Long barberiaId, @Param("ahora") Instant ahora);

	/** Plan de la suscripción viva. No mira la fecha de fin: de eso se ocupa {@link #estaVigente}. */
	@Query("SELECT p.codigo FROM Suscripcion s JOIN s.plan p WHERE s.barberia.id = :barberiaId AND s.estado IN (PRUEBA, ACTIVA)")
	Optional<CodigoPlan> findCodigoPlanVivo(@Param("barberiaId") Long barberiaId);

	@Query(value = "SELECT id FROM barberias WHERE slug = :slug", nativeQuery = true)
	Optional<Long> findIdDeBarberiaPorSlug(@Param("slug") String slug);

	/** Pasa a VENCIDA las vivas cuya fecha de fin ya pasó en la zona de su barbería. */
	@Modifying
	@Query(value = """
			UPDATE suscripciones s SET estado = 'VENCIDA'
			FROM barberias b
			WHERE b.id = s.barberia_id
			  AND s.estado IN ('PRUEBA', 'ACTIVA')
			  AND s.fecha_fin < (CAST(:ahora AS timestamptz) AT TIME ZONE b.zona_horaria)::date
			""", nativeQuery = true)
	int vencerAtrasadas(@Param("ahora") Instant ahora);

}
