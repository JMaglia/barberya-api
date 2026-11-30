package com.barberya.cliente.dto;

import java.time.Instant;

/** Fila de la consulta del listado; el servicio la pasa a {@link ClienteListadoResponse} con la zona de la barbería. */
public record FilaListadoCliente(
		Long id,
		String nombre,
		String telefono,
		Long usuarioId,
		Long completados,
		Instant ultimaVisita) {
}
