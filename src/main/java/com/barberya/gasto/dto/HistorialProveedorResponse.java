package com.barberya.gasto.dto;

import java.math.BigDecimal;
import java.util.List;

/** Compras a un proveedor, más recientes primero. {@code cantidadCompras} = cantidad de gastos. */
public record HistorialProveedorResponse(GastoResponse.ProveedorResumen proveedor, BigDecimal totalGastado,
		int cantidadCompras, List<GastoResponse> gastos) {
}
