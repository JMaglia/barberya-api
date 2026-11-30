package com.barberya.cliente.dto;

import java.time.OffsetDateTime;

/** Una ficha en el listado. {@code ultimaVisita}: inicio del último turno COMPLETADO, con el offset de la barbería. */
public record ClienteListadoResponse(
		Long id,
		String nombre,
		String telefono,
		boolean tieneCuenta,
		long turnosCompletados,
		OffsetDateTime ultimaVisita) {
}
