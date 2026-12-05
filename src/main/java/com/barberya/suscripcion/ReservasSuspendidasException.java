package com.barberya.suscripcion;

/** 402: la barbería del link tiene la suscripción vencida y no toma reservas. */
public class ReservasSuspendidasException extends RuntimeException {

	public ReservasSuspendidasException() {
		super("Esta barbería no está tomando reservas online");
	}

}
