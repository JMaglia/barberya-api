package com.barberya.turno;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.barberya.cobro.Cobro;
import com.barberya.cobro.CobroRepository;
import com.barberya.error.RecursoNoEncontradoException;
import com.barberya.error.Restricciones;
import com.barberya.turno.dto.TurnoAgendaResponse;

/**
 * Los turnos que terminan se completan solos ({@link CompletadoAutomatico}); acá el barbero marca la excepción ("No
 * vino"), completa a mano uno en curso, o revierte esas marcas. Antes de buscar el turno se completan los vencidos de
 * la barbería, así el turno bloqueado ya tiene su estado al día. La fila del turno queda bloqueada hasta el commit.
 * "Ahora" sale siempre del {@link Clock}.
 */
@Service
public class EstadoTurnoService {

	private static final String RESTRICCION_SUPERPOSICION = "turnos_sin_superposicion";
	private static final String RESTRICCION_COBRO_UNICO = "cobros_turno_id_key";

	private final TurnoRepository turnos;
	private final CobroRepository cobros;
	private final CompletadoAutomatico completadoAutomatico;
	private final Clock reloj;

	public EstadoTurnoService(TurnoRepository turnos, CobroRepository cobros, CompletadoAutomatico completadoAutomatico,
			Clock reloj) {
		this.turnos = turnos;
		this.cobros = cobros;
		this.completadoAutomatico = completadoAutomatico;
		this.reloj = reloj;
	}

	/**
	 * CONFIRMADO y ya empezado → COMPLETADO, con su cobro automático (precio del turno, sin medio de pago). Sirve para
	 * uno en curso: uno que ya terminó llega COMPLETADO y da ESTADO_INVALIDO.
	 */
	@Transactional
	public TurnoAgendaResponse completar(Long barberiaId, Long turnoId) {
		Turno turno = buscar(barberiaId, turnoId);
		Instant ahora = reloj.instant();
		exigirConfirmadoYEmpezado(turno, ahora);
		if (cobros.existsByTurnoId(turno.getId())) {
			throw yaCobrado();
		}
		turno.setEstado(EstadoTurno.COMPLETADO);
		Cobro cobro = new Cobro(turno.getBarberia(), turno.getPrecio(), ahora);
		cobro.setTurno(turno);
		try {
			cobros.saveAndFlush(cobro);
		}
		catch (DataIntegrityViolationException e) {
			if (Restricciones.es(e, RESTRICCION_COBRO_UNICO)) {
				throw yaCobrado();
			}
			throw e;
		}
		return respuesta(turno, ahora);
	}

	/**
	 * "No vino". CONFIRMADO ya empezado (en curso) → AUSENTE; COMPLETADO dentro de
	 * {@link CompletadoAutomatico#VENTANA_AUSENTE} después del fin → AUSENTE, borrando su cobro. Fuera de la ventana,
	 * FUERA_DE_PLAZO. Eso libera el horario.
	 */
	@Transactional
	public TurnoAgendaResponse marcarAusente(Long barberiaId, Long turnoId) {
		Turno turno = buscar(barberiaId, turnoId);
		Instant ahora = reloj.instant();
		switch (turno.getEstado()) {
			case CONFIRMADO -> exigirConfirmadoYEmpezado(turno, ahora);
			case COMPLETADO -> {
				exigirDentroDeVentana(turno, ahora, "completado");
				borrarCobro(turno, barberiaId);
			}
			default -> throw new ConflictoTurnoException(CodigoConflictoTurno.ESTADO_INVALIDO,
					"Solo se puede marcar como ausente un turno confirmado o completado");
		}
		turno.setEstado(EstadoTurno.AUSENTE);
		turnos.saveAndFlush(turno);
		return respuesta(turno, ahora);
	}

	/**
	 * COMPLETADO → CONFIRMADO solo si el turno todavía no terminó (se completó a mano antes de tiempo), borrando su
	 * cobro: uno terminado se completaría solo de nuevo. AUSENTE → CONFIRMADO dentro de la ventana y si su horario sigue
	 * libre, porque vuelve a ocuparlo; si ya terminó, se completa en la misma transacción y vuelve COMPLETADO.
	 */
	@Transactional
	public TurnoAgendaResponse revertir(Long barberiaId, Long turnoId) {
		Turno turno = buscar(barberiaId, turnoId);
		Instant ahora = reloj.instant();
		switch (turno.getEstado()) {
			case COMPLETADO -> {
				if (!turno.getFin().isAfter(ahora)) {
					throw new ConflictoTurnoException(CodigoConflictoTurno.ESTADO_INVALIDO,
							"Este turno ya terminó: si no vino, marcalo como ausente");
				}
				borrarCobro(turno, barberiaId);
				turno.setEstado(EstadoTurno.CONFIRMADO);
				turnos.saveAndFlush(turno);
			}
			case AUSENTE -> {
				exigirDentroDeVentana(turno, ahora, "ausente");
				if (turnos.existeSuperpuesto(turno.getMiembro().getId(), turno.getInicio(), turno.getFin(),
						turno.getId())) {
					throw horarioOcupado();
				}
				turno.setEstado(EstadoTurno.CONFIRMADO);
				try {
					turnos.saveAndFlush(turno);
				}
				catch (DataIntegrityViolationException e) {
					if (Restricciones.es(e, RESTRICCION_SUPERPOSICION)) {
						throw horarioOcupado();
					}
					throw e;
				}
				if (!turno.getFin().isAfter(ahora)) {
					completadoAutomatico.completarVencidos(barberiaId);
					turno = buscar(barberiaId, turnoId);
				}
			}
			default -> throw new ConflictoTurnoException(CodigoConflictoTurno.ESTADO_INVALIDO,
					"Solo se puede revertir un turno completado o ausente");
		}
		return respuesta(turno, ahora);
	}

	/** Completa los vencidos de la barbería y después busca (y bloquea) el turno. De otra barbería, 404. */
	private Turno buscar(Long barberiaId, Long turnoId) {
		completadoAutomatico.completarVencidos(barberiaId);
		return turnos.findParaModificarDeBarberia(turnoId, barberiaId)
				.orElseThrow(() -> new RecursoNoEncontradoException("No encontramos ese turno"));
	}

	/** Como entidad, así el cambio del turno no se pierde. */
	private void borrarCobro(Turno turno, Long barberiaId) {
		cobros.findByTurnoIdAndBarberiaId(turno.getId(), barberiaId).ifPresent(cobros::delete);
	}

	/** El estado va primero: completar dos veces da ESTADO_INVALIDO aunque el turno no haya empezado. */
	private static void exigirConfirmadoYEmpezado(Turno turno, Instant ahora) {
		if (turno.getEstado() != EstadoTurno.CONFIRMADO) {
			throw new ConflictoTurnoException(CodigoConflictoTurno.ESTADO_INVALIDO,
					"Solo se puede marcar un turno confirmado");
		}
		if (turno.getInicio().isAfter(ahora)) {
			throw new ConflictoTurnoException(CodigoConflictoTurno.TODAVIA_NO_EMPEZO, "Este turno todavía no empezó");
		}
	}

	private static void exigirDentroDeVentana(Turno turno, Instant ahora, String quedaComo) {
		if (!CompletadoAutomatico.dentroDeVentanaAusente(turno, ahora)) {
			throw new ConflictoTurnoException(CodigoConflictoTurno.FUERA_DE_PLAZO, "Pasaron más de "
					+ CompletadoAutomatico.VENTANA_AUSENTE.toDays() + " días: el turno queda como " + quedaComo);
		}
	}

	private static TurnoAgendaResponse respuesta(Turno turno, Instant ahora) {
		return TurnoAgendaResponse.de(turno, ZoneId.of(turno.getBarberia().getZonaHoraria()), ahora);
	}

	private static ConflictoTurnoException yaCobrado() {
		return new ConflictoTurnoException(CodigoConflictoTurno.ESTADO_INVALIDO, "Este turno ya tiene un cobro");
	}

	private static ConflictoTurnoException horarioOcupado() {
		return new ConflictoTurnoException(CodigoConflictoTurno.HORARIO_OCUPADO, "Ese horario ya lo ocupa otro turno");
	}

}
