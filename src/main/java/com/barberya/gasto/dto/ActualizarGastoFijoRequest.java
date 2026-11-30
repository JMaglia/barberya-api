package com.barberya.gasto.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Edición parcial: un campo en null no cambia. No toca los pagos ya registrados. */
public record ActualizarGastoFijoRequest(
		@Pattern(regexp = "(?s).*\\S.*", message = "Ingresá el concepto")
		@Size(max = 200, message = "El concepto puede tener hasta 200 caracteres")
		String concepto,

		@DecimalMin(value = "0", inclusive = false, message = "El monto tiene que ser mayor a 0")
		@Digits(integer = 10, fraction = 2, message = "El monto puede tener hasta 2 decimales")
		BigDecimal monto,

		@Min(value = 1, message = "El día del mes tiene que ser entre 1 y 28")
		@Max(value = 28, message = "El día del mes tiene que ser entre 1 y 28")
		Integer diaDelMes) {
}
