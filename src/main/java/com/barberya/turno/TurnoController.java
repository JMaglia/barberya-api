package com.barberya.turno;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.barberya.auth.UsuarioActual;
import com.barberya.barberia.MiembroActual;
import com.barberya.turno.dto.CargarTurnoRequest;
import com.barberya.turno.dto.TurnoAgendaResponse;
import com.barberya.turno.dto.TurnoCargadoResponse;
import com.barberya.turno.dto.TurnoClienteResponse;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Turnos de la barbería del token; el rol DUENO lo exige SecurityConfig. */
@Tag(name = "Turnos", description = "Cargar turnos a mano, cancelarlos y marcarlos como completados o ausentes")
@RestController
@RequestMapping("/api/v1/turnos")
public class TurnoController {

	private final TurnoService turnoService;
	private final EstadoTurnoService estadoTurnoService;
	private final TurnoManualService turnoManualService;
	private final MiembroActual miembroActual;

	public TurnoController(TurnoService turnoService, EstadoTurnoService estadoTurnoService,
			TurnoManualService turnoManualService, MiembroActual miembroActual) {
		this.turnoService = turnoService;
		this.estadoTurnoService = estadoTurnoService;
		this.turnoManualService = turnoManualService;
		this.miembroActual = miembroActual;
	}

	/**
	 * El barbero carga un turno en su agenda: solo no puede pisar otro turno (409 HORARIO_OCUPADO). Fuera de horario o
	 * sobre un bloqueo se guarda igual y vuelve como advertencia.
	 */
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public TurnoCargadoResponse cargar(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CargarTurnoRequest request) {
		Long miembroId = miembroActual.obtener(jwt).getId();
		return turnoManualService.cargar(UsuarioActual.barberiaId(jwt), miembroId, request);
	}

	/** Sin límite de horas, pero solo turnos que todavía no empezaron. */
	@PostMapping("/{id}/cancelar")
	public TurnoClienteResponse cancelar(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		miembroActual.obtener(jwt);
		return turnoService.cancelarComoBarbero(UsuarioActual.barberiaId(jwt), id);
	}

	/**
	 * Un turno confirmado en curso pasa a completado y se crea su cobro. Los que terminan se completan solos: uno ya
	 * terminado da 409 ESTADO_INVALIDO.
	 */
	@PostMapping("/{id}/completar")
	public TurnoAgendaResponse completar(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		miembroActual.obtener(jwt);
		return estadoTurnoService.completar(UsuarioActual.barberiaId(jwt), id);
	}

	/**
	 * "No vino": un turno confirmado en curso, o completado hasta 7 días después de su fin (se borra su cobro), pasa a
	 * ausente y el horario queda libre. Pasados los 7 días, 409 FUERA_DE_PLAZO.
	 */
	@PostMapping("/{id}/ausente")
	public TurnoAgendaResponse ausente(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		miembroActual.obtener(jwt);
		return estadoTurnoService.marcarAusente(UsuarioActual.barberiaId(jwt), id);
	}

	/**
	 * Deshace la marca. Un completado que todavía no terminó vuelve a confirmado y se borra su cobro (uno terminado da 409
	 * ESTADO_INVALIDO). Un ausente, dentro de los 7 días después de su fin (si no, 409 FUERA_DE_PLAZO), vuelve a ocupar
	 * su horario: confirmado si no terminó, o completado con su cobro si ya terminó.
	 */
	@PostMapping("/{id}/revertir")
	public TurnoAgendaResponse revertir(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		miembroActual.obtener(jwt);
		return estadoTurnoService.revertir(UsuarioActual.barberiaId(jwt), id);
	}

}
