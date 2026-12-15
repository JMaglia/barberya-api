package com.barberya.suscripcion;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.barberya.barberia.Barberia;
import com.barberya.error.RecursoNoEncontradoException;
import com.barberya.suscripcion.dto.PlanResponse;
import com.barberya.suscripcion.dto.SuscripcionResponse;

/**
 * Suscripción de cada barbería. El acceso lo decide la suscripción ({@code barberias.activa} es solo la suspensión
 * manual del admin). Vigente = PRUEBA o ACTIVA con la fecha de fin sin pasar en la zona de la barbería; la tarea
 * programada solo deja la base al día.
 */
@Service
public class SuscripcionService {

	/** La prueba es del plan Pro, para que prueben todo. */
	static final CodigoPlan PLAN_PRUEBA = CodigoPlan.PRO;
	static final int DIAS_PRUEBA = 14;

	private final SuscripcionRepository suscripciones;
	private final PlanRepository planes;
	private final Clock reloj;

	public SuscripcionService(SuscripcionRepository suscripciones, PlanRepository planes, Clock reloj) {
		this.suscripciones = suscripciones;
		this.planes = planes;
		this.reloj = reloj;
	}

	/** Prueba gratis desde hoy (en la zona de la barbería); el último día con acceso es hoy + 14. */
	@Transactional
	public void crearPrueba(Barberia barberia) {
		Plan plan = planes.findByCodigo(PLAN_PRUEBA)
				.orElseThrow(() -> new IllegalStateException("Falta el plan " + PLAN_PRUEBA + " (migración V2)"));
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
		Plan plan = suscripcion.getPlan();
		LocalDate hoy = hoy(barberia);
		LocalDate fin = suscripcion.getFechaFin();
		boolean viva = suscripcion.getEstado() == EstadoSuscripcion.PRUEBA
				|| suscripcion.getEstado() == EstadoSuscripcion.ACTIVA;
		EstadoSuscripcion estado = viva && fin != null && hoy.isAfter(fin) ? EstadoSuscripcion.VENCIDA
				: suscripcion.getEstado();
		int diasRestantes = fin == null || estado == EstadoSuscripcion.VENCIDA || estado == EstadoSuscripcion.CANCELADA
				? 0 : (int) Math.max(0, ChronoUnit.DAYS.between(hoy, fin));
		return new SuscripcionResponse(plan.getNombre(), plan.getPrecioMensual(), estado, fin, diasRestantes,
				barberia.getZonaHoraria(), plan.getCodigo(), plan.getCodigo().funciones());
	}

	@Transactional(readOnly = true)
	public boolean estaVigente(Long barberiaId) {
		return suscripciones.estaVigente(barberiaId, reloj.instant());
	}

	/** El plan de la suscripción viva incluye la función. No controla el vencimiento: ver {@link #estaVigente}. */
	@Transactional(readOnly = true)
	public boolean incluye(Long barberiaId, Funcion funcion) {
		return suscripciones.findCodigoPlanVivo(barberiaId).map(plan -> plan.incluye(funcion)).orElse(false);
	}

	/** Planes que se pueden contratar, del más barato al más caro. */
	@Transactional(readOnly = true)
	public List<PlanResponse> listarPlanes() {
		return planes.findByActivoTrueOrderByPrecioMensualAsc().stream()
				.map(p -> new PlanResponse(p.getCodigo(), p.getNombre(), p.getPrecioMensual(), p.getCodigo().funciones()))
				.toList();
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
