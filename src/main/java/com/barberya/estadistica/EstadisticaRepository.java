package com.barberya.estadistica;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.barberya.turno.Turno;

/**
 * Consultas agregadas de las estadísticas: todo se suma o cuenta en la base. Los rangos son [desde, hasta) sobre el
 * inicio del turno. Un cobro cae en el período del inicio de su turno ({@code cobrado_en} solo si no tiene turno), así
 * facturación y cortes usan el mismo borde.
 */
interface EstadisticaRepository extends Repository<Turno, Long> {

	interface ConteoTurnos {

		long getCompletados();

		long getConfirmados();

		long getCancelados();

		long getAusentes();

	}

	interface CompletadosPorDia {

		int getDia();

		long getCantidad();

	}

	@Query(value = """
			SELECT count(*) FILTER (WHERE estado = 'COMPLETADO') AS completados,
			       count(*) FILTER (WHERE estado = 'CONFIRMADO') AS confirmados,
			       count(*) FILTER (WHERE estado = 'CANCELADO') AS cancelados,
			       count(*) FILTER (WHERE estado = 'AUSENTE') AS ausentes
			FROM turnos
			WHERE barberia_id = :barberiaId AND inicio >= :desde AND inicio < :hasta
			""", nativeQuery = true)
	ConteoTurnos conteoTurnos(@Param("barberiaId") Long barberiaId, @Param("desde") Instant desde,
			@Param("hasta") Instant hasta);

	@Query(value = """
			SELECT COALESCE(SUM(c.monto), 0)
			FROM cobros c LEFT JOIN turnos t ON t.id = c.turno_id
			WHERE c.barberia_id = :barberiaId
			  AND COALESCE(t.inicio, c.cobrado_en) >= :desde AND COALESCE(t.inicio, c.cobrado_en) < :hasta
			""", nativeQuery = true)
	BigDecimal facturacion(@Param("barberiaId") Long barberiaId, @Param("desde") Instant desde,
			@Param("hasta") Instant hasta);

	/** Día de la semana local (0 = domingo) de los turnos COMPLETADO. Solo vienen los días con al menos uno. */
	@Query(value = """
			SELECT CAST(EXTRACT(DOW FROM inicio AT TIME ZONE :zona) AS INT) AS dia, count(*) AS cantidad
			FROM turnos
			WHERE barberia_id = :barberiaId AND estado = 'COMPLETADO' AND inicio >= :desde AND inicio < :hasta
			GROUP BY 1
			""", nativeQuery = true)
	List<CompletadosPorDia> completadosPorDiaSemana(@Param("barberiaId") Long barberiaId, @Param("desde") Instant desde,
			@Param("hasta") Instant hasta, @Param("zona") String zona);

	/** Gastos variables: los fijos pagados ({@code es_fijo}) se cuentan aparte. Fechas inclusive. */
	@Query(value = """
			SELECT COALESCE(SUM(monto), 0) FROM gastos
			WHERE barberia_id = :barberiaId AND es_fijo = FALSE AND fecha BETWEEN :desde AND :hasta
			""", nativeQuery = true)
	BigDecimal gastosVariables(@Param("barberiaId") Long barberiaId, @Param("desde") LocalDate desde,
			@Param("hasta") LocalDate hasta);

	/** Turnos CONFIRMADO que empiezan en [desde, hasta), del más cercano al más lejano. */
	@Query("""
			SELECT new com.barberya.estadistica.ProximoTurnoFila(t.inicio, c.nombre, s.nombre)
			FROM Turno t JOIN t.cliente c JOIN t.servicio s
			WHERE t.barberia.id = :barberiaId AND t.estado = com.barberya.turno.EstadoTurno.CONFIRMADO
			  AND t.inicio >= :desde AND t.inicio < :hasta
			ORDER BY t.inicio ASC, t.id ASC
			""")
	List<ProximoTurnoFila> confirmadosDesde(@Param("barberiaId") Long barberiaId, @Param("desde") Instant desde,
			@Param("hasta") Instant hasta, Pageable pageable);

}
