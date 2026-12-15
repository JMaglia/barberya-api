package com.barberya.suscripcion;

/** Funciones que puede incluir un plan. El front las recibe como códigos y les pone el texto. */
public enum Funcion {
	RESERVAS_ONLINE, AGENDA, TURNOS, CLIENTES,
	/** Gastos variables y fijos. */
	GASTOS,
	PROVEEDORES, CATEGORIAS_GASTO, ESTADISTICAS_MES
}
