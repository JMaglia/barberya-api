package com.barberya.suscripcion;

/** 403: la suscripción está vigente, pero su plan no incluye la función. */
public class PlanInsuficienteException extends RuntimeException {

	public PlanInsuficienteException() {
		super("Esta función es del plan Pro");
	}

}
