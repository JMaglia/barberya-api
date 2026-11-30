package com.barberya.cliente.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Totales de los turnos de una ficha. Sin turnos, los SUM vienen null. */
public record ResumenTurnosCliente(
		Long completados,
		Long ausentes,
		Long cancelados,
		BigDecimal totalCompletados,
		Instant ultimaVisita) {
}
