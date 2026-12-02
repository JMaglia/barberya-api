package com.barberya.estadistica.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Resumen del día local de la barbería. {@code proximoTurno} es null si no queda ningún turno confirmado hoy. */
public record EstadisticasHoyResponse(LocalDate fecha, TurnosHoy turnos, BigDecimal facturado,
		ProximoTurno proximoTurno) {

	/** {@code total} no cuenta los cancelados; {@code pendientes} son los CONFIRMADO. */
	public record TurnosHoy(long total, long completados, long pendientes) {
	}

	/** {@code inicio} con el offset de la barbería. */
	public record ProximoTurno(OffsetDateTime inicio, String cliente, String servicio) {
	}

}
