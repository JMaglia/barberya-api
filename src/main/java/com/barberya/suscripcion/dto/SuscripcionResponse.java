package com.barberya.suscripcion.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.barberya.suscripcion.CodigoPlan;
import com.barberya.suscripcion.EstadoSuscripcion;
import com.barberya.suscripcion.Funcion;

/**
 * Estado efectivo de la suscripción: si la fecha de fin ya pasó, dice VENCIDA aunque la tarea programada todavía
 * no la haya marcado. {@code fechaFin} es el último día con acceso, en la zona de la barbería.
 * {@code plan} es el nombre para mostrar; para decidir se usan {@code codigoPlan} y {@code funciones}.
 */
public record SuscripcionResponse(String plan, BigDecimal precioMensual, EstadoSuscripcion estado, LocalDate fechaFin,
		int diasRestantes, String zonaHoraria, CodigoPlan codigoPlan, List<Funcion> funciones) {
}
