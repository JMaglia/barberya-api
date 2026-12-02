package com.barberya.estadistica.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Estadísticas de un mes en la zona horaria de la barbería. {@code ticketPromedio} es null si no hubo cortes;
 * {@code diasConMasTurnos} trae siempre los 7 días (0 = domingo) con los turnos completados de cada uno.
 */
public record EstadisticasMesResponse(
		int anio,
		int mes,
		BigDecimal facturacion,
		long cortes,
		BigDecimal ticketPromedio,
		long cancelados,
		long noVinieron,
		List<DiaSemana> diasConMasTurnos,
		Gastos gastos,
		BigDecimal resultado,
		CoberturaFijos coberturaFijos,
		MesAnterior mesAnterior) {

	public record DiaSemana(int diaSemana, long completados) {
	}

	/** {@code total} = fijos + variables. */
	public record Gastos(Fijos fijos, BigDecimal variables, BigDecimal total) {
	}

	/** {@code pagado} suma lo pagado; {@code pendiente}, el monto de la plantilla de los que faltan. */
	public record Fijos(BigDecimal total, BigDecimal pagado, BigDecimal pendiente) {
	}

	/** "Llevás {@code cortesRealizados} de {@code cortesParaCubrir}". {@code cortesParaCubrir} es null sin ticket promedio. */
	public record CoberturaFijos(Long cortesParaCubrir, long cortesRealizados) {
	}

	public record MesAnterior(int anio, int mes, BigDecimal facturacion, long cortes) {
	}

}
