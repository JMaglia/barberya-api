package com.barberya.suscripcion;

import java.util.List;

/** Valores del CHECK de planes.codigo, con las funciones que incluye cada plan. El nombre y el precio están en la base. */
public enum CodigoPlan {

	BASICO(List.of(Funcion.RESERVAS_ONLINE, Funcion.AGENDA, Funcion.TURNOS, Funcion.CLIENTES)),
	PRO(List.of(Funcion.values()));

	private final List<Funcion> funciones;

	CodigoPlan(List<Funcion> funciones) {
		this.funciones = funciones;
	}

	public List<Funcion> funciones() {
		return funciones;
	}

	public boolean incluye(Funcion funcion) {
		return funciones.contains(funcion);
	}

}
