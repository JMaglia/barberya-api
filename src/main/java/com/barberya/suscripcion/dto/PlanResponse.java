package com.barberya.suscripcion.dto;

import java.math.BigDecimal;
import java.util.List;

import com.barberya.suscripcion.CodigoPlan;
import com.barberya.suscripcion.Funcion;

/** Plan que se puede contratar, para la pantalla "Elegir plan". */
public record PlanResponse(CodigoPlan codigo, String nombre, BigDecimal precioMensual, List<Funcion> funciones) {
}
