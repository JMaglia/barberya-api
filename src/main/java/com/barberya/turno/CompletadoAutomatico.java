package com.barberya.turno;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * La regla de los turnos que terminan, en un solo lugar: un turno CONFIRMADO cuyo fin ya pasó queda COMPLETADO, con su
 * cobro automático (precio del turno, sin medio de pago), sin que el barbero haga nada. El barbero solo marca la
 * excepción ("No vino") hasta {@link #VENTANA_AUSENTE} después del fin.
 * <p>
 * Se aplica de forma perezosa, al consultar: no hay job programado (el servidor puede estar dormido). Quien lee turnos
 * por estado o suma cobros llama a {@code completarVencidos*} <b>al principio de su transacción</b>, antes de cargar
 * entidades: la sentencia vacía el contexto de persistencia. Es idempotente y segura en concurrencia (el UPDATE espera
 * los turnos bloqueados y vuelve a evaluar el estado; el cobro se inserta con {@code ON CONFLICT DO NOTHING}).
 */
@Service
public class CompletadoAutomatico {

	/** Cuánto después del fin del turno el barbero todavía puede marcarlo como ausente (o deshacer el ausente). */
	public static final Duration VENTANA_AUSENTE = Duration.ofDays(7);

	private final TurnoRepository turnos;
	private final Clock reloj;

	public CompletadoAutomatico(TurnoRepository turnos, Clock reloj) {
		this.turnos = turnos;
		this.reloj = reloj;
	}

	/** Completa los turnos vencidos de la barbería. Devuelve cuántos cobros creó. */
	@Transactional(propagation = Propagation.MANDATORY)
	public int completarVencidos(Long barberiaId) {
		return turnos.completarVencidosDeBarberia(barberiaId, reloj.instant());
	}

	/** Completa los turnos vencidos de todas las fichas del usuario, en todas las barberías. */
	@Transactional(propagation = Propagation.MANDATORY)
	public int completarVencidosDeUsuario(Long usuarioId) {
		return turnos.completarVencidosDeUsuario(usuarioId, reloj.instant());
	}

	/** Hasta cuándo se puede marcar (o desmarcar) "No vino". Null para los cancelados. */
	public static Instant ausenteHasta(Turno turno) {
		return turno.getEstado() == EstadoTurno.CANCELADO ? null : turno.getFin().plus(VENTANA_AUSENTE);
	}

	/** Si {@code ahora} todavía está dentro de la ventana para marcar o desmarcar "No vino". */
	public static boolean dentroDeVentanaAusente(Turno turno, Instant ahora) {
		return ahora.isBefore(turno.getFin().plus(VENTANA_AUSENTE));
	}

	/** CONFIRMADO ya empezado (en curso), o COMPLETADO dentro de la ventana. */
	public static boolean puedeMarcarAusente(Turno turno, Instant ahora) {
		return switch (turno.getEstado()) {
			case CONFIRMADO -> !turno.getInicio().isAfter(ahora);
			case COMPLETADO -> dentroDeVentanaAusente(turno, ahora);
			default -> false;
		};
	}

}
