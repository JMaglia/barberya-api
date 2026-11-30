package com.barberya.gasto.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Plantilla de un gasto mensual (alquiler, luz, internet). El día va de 1 a 28 para que exista en todos los meses. */
public record CrearGastoFijoRequest(
		@NotBlank(message = "Ingresá el concepto")
		@Size(max = 200, message = "El concepto puede tener hasta 200 caracteres")
		String concepto,

		@NotNull(message = "Ingresá el monto")
		@DecimalMin(value = "0", inclusive = false, message = "El monto tiene que ser mayor a 0")
		@Digits(integer = 10, fraction = 2, message = "El monto puede tener hasta 2 decimales")
		BigDecimal monto,

		@NotNull(message = "Ingresá el día del mes")
		@Min(value = 1, message = "El día del mes tiene que ser entre 1 y 28")
		@Max(value = 28, message = "El día del mes tiene que ser entre 1 y 28")
		Integer diaDelMes) {
}
