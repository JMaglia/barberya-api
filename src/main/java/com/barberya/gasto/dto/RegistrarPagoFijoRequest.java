package com.barberya.gasto.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Pago de un fijo en un mes. Sin {@code monto} se usa el de la plantilla; sin {@code fecha}, el día del mes de la
 * plantilla. Si viene {@code fecha}, tiene que caer dentro de {@code anio}/{@code mes}.
 */
public record RegistrarPagoFijoRequest(
		@NotNull(message = "Ingresá el año")
		@Min(value = 2000, message = "El año tiene que ser entre 2000 y 2100")
		@Max(value = 2100, message = "El año tiene que ser entre 2000 y 2100")
		Integer anio,

		@NotNull(message = "Ingresá el mes")
		@Min(value = 1, message = "El mes tiene que ser entre 1 y 12")
		@Max(value = 12, message = "El mes tiene que ser entre 1 y 12")
		Integer mes,

		@DecimalMin(value = "0", inclusive = false, message = "El monto tiene que ser mayor a 0")
		@Digits(integer = 10, fraction = 2, message = "El monto puede tener hasta 2 decimales")
		BigDecimal monto,

		LocalDate fecha) {
}
