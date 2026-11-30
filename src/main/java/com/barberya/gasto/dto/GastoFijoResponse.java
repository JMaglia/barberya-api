package com.barberya.gasto.dto;

import java.math.BigDecimal;

import com.barberya.gasto.GastoFijo;

public record GastoFijoResponse(Long id, String concepto, BigDecimal monto, int diaDelMes, boolean activo) {

	public static GastoFijoResponse de(GastoFijo f) {
		return new GastoFijoResponse(f.getId(), f.getConcepto(), f.getMonto(), f.getDiaDelMes(), f.isActivo());
	}

}
