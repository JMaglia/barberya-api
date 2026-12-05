package com.barberya.suscripcion.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.barberya.suscripcion.EstadoSuscripcion;

/**
 * Estado efectivo de la suscripción: si la fecha de fin ya pasó, dice VENCIDA aunque la tarea programada todavía
 * no la haya marcado. {@code fechaFin} es el último día con acceso, en la zona de la barbería.
 */
public record SuscripcionResponse(String plan, BigDecimal precioMensual, EstadoSuscripcion estado, LocalDate fechaFin,
		int diasRestantes, String zonaHoraria) {
}
