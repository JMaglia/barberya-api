package com.barberya.suscripcion;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.barberya.barberia.Barberia;
import com.barberya.error.RecursoNoEncontradoException;
import com.barberya.suscripcion.dto.SuscripcionResponse;

/**
 * Suscripción de cada barbería. El acceso lo decide la suscripción ({@code barberias.activa} es solo la suspensión
 * manual del admin). Vigente = PRUEBA o ACTIVA con la fecha de fin sin pasar en la zona de la barbería; la tarea
 * programada solo deja la base al día.
 */
@Service
public class SuscripcionService {

	static final String PLAN_INICIAL = "Independiente";
	static final int DIAS_PRUEBA = 30;

	private final SuscripcionRepository suscripciones;
	private final PlanRepository planes;
	private final Clock reloj;

	public SuscripcionService(SuscripcionRepository suscripciones, PlanRepository planes, Clock reloj) {
		this.suscripciones = suscripciones;
		this.planes = planes;
		this.reloj = reloj;
	}

	/** Prueba gratis desde hoy (en la zona de la barbería); el último día con acceso es hoy + 30. */
	@Transactional
	public void crearPrueba(Barberia barberia) {
		Plan plan = planes.findByNombre(PLAN_INICIAL)
				.orElseThrow(() -> new IllegalStateException("Falta el plan " + PLAN_INICIAL + " (migración V2)"));
		LocalDate hoy = hoy(barberia);
		Suscripcion suscripcion = new Suscripcion(barberia, plan, hoy);
		suscripcion.setFechaFin(hoy.plusDays(DIAS_PRUEBA));
		suscripciones.saveAndFlush(suscripcion);
	}

	@Transactional(readOnly = true)
	public SuscripcionResponse obtener(Long barberiaId) {
		Suscripcion suscripcion = suscripciones.findUltimaDeBarberia(barberiaId)
				.orElseThrow(() -> new RecursoNoEncontradoException("No encontramos tu suscripción"));
		Barberia barberia = suscripcion.getBarberia();
		LocalDate hoy = hoy(barberia);
		LocalDate fin = suscripcion.getFechaFin();
		boolean viva = suscripcion.getEstado() == EstadoSuscripcion.PRUEBA
				|| suscripcion.getEstado() == EstadoSuscripcion.ACTIVA;
		EstadoSuscripcion estado = viva && fin != null && hoy.isAfter(fin) ? EstadoSuscripcion.VENCIDA
				: suscripcion.getEstado();
		int diasRestantes = fin == null || estado == EstadoSuscripcion.VENCIDA || estado == EstadoSuscripcion.CANCELADA
				? 0 : (int) Math.max(0, ChronoUnit.DAYS.between(hoy, fin));
		return new SuscripcionResponse(suscripcion.getPlan().getNombre(), suscripcion.getPlan().getPrecioMensual(),
				estado, fin, diasRestantes, barberia.getZonaHoraria());
	}

	@Transactional(readOnly = true)
	public boolean estaVigente(Long barberiaId) {
		return suscripciones.estaVigente(barberiaId, reloj.instant());
	}

	/** Barbería del link público. Un slug que no existe da true, así el 404 lo sigue dando el controller. */
	@Transactional(readOnly = true)
	public boolean estaVigentePorSlug(String slug) {
		return suscripciones.findIdDeBarberiaPorSlug(slug).map(this::estaVigente).orElse(true);
	}

	/** Pasa a VENCIDA las que ya vencieron. Devuelve cuántas cambió. */
	@Transactional
	public int vencerAtrasadas() {
		return suscripciones.vencerAtrasadas(reloj.instant());
	}

	private LocalDate hoy(Barberia barberia) {
		return LocalDate.ofInstant(reloj.instant(), ZoneId.of(barberia.getZonaHoraria()));
	}

}
