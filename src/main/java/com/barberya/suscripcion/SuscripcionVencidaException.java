package com.barberya.suscripcion;

/** 402: la barbería del token no tiene la suscripción vigente. */
public class SuscripcionVencidaException extends RuntimeException {

	public SuscripcionVencidaException() {
		super("Tu suscripción venció. Renovala para seguir usando BarberYA");
	}

}
