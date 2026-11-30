package com.barberya.gasto.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Estado de los gastos fijos en un mes. {@code totalPagado} suma lo que se pagó; {@code totalPendiente} suma el monto
 * de la plantilla de los que faltan.
 */
public record FijosDelMesResponse(int anio, int mes, BigDecimal totalPagado, BigDecimal totalPendiente,
		List<FijoDelMes> fijos) {

	public enum Estado {
		PAGADO, PENDIENTE
	}

	/** {@code monto} y {@code diaDelMes} son los de la plantilla; {@code pago} es null si está pendiente. */
	public record FijoDelMes(Long gastoFijoId, String concepto, BigDecimal monto, int diaDelMes, boolean activo,
			Estado estado, Pago pago) {
	}

	public record Pago(Long gastoId, BigDecimal monto, LocalDate fecha) {
	}

}
