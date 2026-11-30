package com.barberya.cliente.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneId;

import com.barberya.servicio.Servicio;
import com.barberya.turno.CanceladoPor;
import com.barberya.turno.EstadoTurno;
import com.barberya.turno.Turno;
import com.barberya.turno.dto.TurnoClienteResponse.ServicioTurno;

/** Un turno en el historial de la ficha. Fechas con el offset de la barbería; {@code canceladoPor} null salvo cancelados. */
public record TurnoHistorialResponse(
		Long id,
		OffsetDateTime inicio,
		OffsetDateTime fin,
		EstadoTurno estado,
		BigDecimal precio,
		ServicioTurno servicio,
		CanceladoPor canceladoPor) {

	public static TurnoHistorialResponse de(Turno t, ZoneId zona) {
		Servicio s = t.getServicio();
		return new TurnoHistorialResponse(t.getId(), t.getInicio().atZone(zona).toOffsetDateTime(),
				t.getFin().atZone(zona).toOffsetDateTime(), t.getEstado(), t.getPrecio(),
				new ServicioTurno(s.getNombre(), s.getDuracionMin()), t.getCanceladoPor());
	}

}
