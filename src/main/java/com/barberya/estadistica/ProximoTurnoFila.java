package com.barberya.estadistica;

import java.time.Instant;

/** Fila de la consulta del próximo turno: inicio, nombre del cliente y del servicio. */
record ProximoTurnoFila(Instant inicio, String cliente, String servicio) {
}
