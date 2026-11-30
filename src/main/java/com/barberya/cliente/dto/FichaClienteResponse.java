package com.barberya.cliente.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * La ficha vista por el barbero, con un resumen de sus turnos. Fechas con el offset de la barbería.
 * {@code totalGastado}: suma del precio de los turnos COMPLETADO. {@code ultimaVisita}: inicio del último COMPLETADO.
 */
public record FichaClienteResponse(
		Long id,
		String nombre,
		String telefono,
		String email,
		String notas,
		boolean activo,
		boolean tieneCuenta,
		OffsetDateTime creadoEn,
		ResumenFicha resumen) {

	public record ResumenFicha(
			long turnosCompletados,
			long ausencias,
			long cancelados,
			BigDecimal totalGastado,
			OffsetDateTime ultimaVisita) {
	}

}
