package com.barberya.gasto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.barberya.barberia.Barberia;
import com.barberya.barberia.BarberiaRepository;
import com.barberya.error.DatosInvalidosException;
import com.barberya.error.RecursoNoEncontradoException;
import com.barberya.gasto.dto.ActualizarGastoFijoRequest;
import com.barberya.gasto.dto.CrearGastoFijoRequest;
import com.barberya.gasto.dto.FijosDelMesResponse;
import com.barberya.gasto.dto.FijosDelMesResponse.Estado;
import com.barberya.gasto.dto.FijosDelMesResponse.FijoDelMes;
import com.barberya.gasto.dto.FijosDelMesResponse.Pago;
import com.barberya.gasto.dto.GastoFijoResponse;
import com.barberya.gasto.dto.GastoResponse;
import com.barberya.gasto.dto.RegistrarPagoFijoRequest;

/**
 * Plantillas de gastos fijos y sus pagos. Un fijo está pagado en un mes si tiene un gasto con su {@code gasto_fijo_id}
 * y fecha en ese mes; si no, está pendiente. Todo filtra por la barbería del token: lo ajeno da 404.
 */
@Service
public class GastoFijoService {

	private static final Sort POR_DIA = Sort.by(Sort.Order.asc("diaDelMes"), Sort.Order.asc("concepto").ignoreCase());
	private static final Comparator<GastoFijo> ORDEN_DEL_MES = Comparator.comparing(GastoFijo::getDiaDelMes)
			.thenComparing(GastoFijo::getConcepto, String.CASE_INSENSITIVE_ORDER)
			.thenComparing(GastoFijo::getId);

	private final GastoFijoRepository fijos;
	private final GastoRepository gastos;
	private final BarberiaRepository barberias;
	private final Clock reloj;

	public GastoFijoService(GastoFijoRepository fijos, GastoRepository gastos, BarberiaRepository barberias,
			Clock reloj) {
		this.fijos = fijos;
		this.gastos = gastos;
		this.barberias = barberias;
		this.reloj = reloj;
	}

	@Transactional(readOnly = true)
	public List<GastoFijoResponse> listar(Long barberiaId) {
		return fijos.findByBarberiaIdAndActivoTrue(barberiaId, POR_DIA).stream().map(GastoFijoResponse::de).toList();
	}

	@Transactional
	public GastoFijoResponse crear(Long barberiaId, CrearGastoFijoRequest request) {
		GastoFijo fijo = new GastoFijo(barberias.getReferenceById(barberiaId), request.concepto().trim(),
				plata(request.monto()), request.diaDelMes().shortValue());
		return GastoFijoResponse.de(fijos.save(fijo));
	}

	@Transactional
	public GastoFijoResponse actualizar(Long barberiaId, Long id, ActualizarGastoFijoRequest request) {
		GastoFijo fijo = buscarActivo(barberiaId, id);
		if (request.concepto() != null) {
			fijo.setConcepto(request.concepto().trim());
		}
		if (request.monto() != null) {
			fijo.setMonto(plata(request.monto()));
		}
		if (request.diaDelMes() != null) {
			fijo.setDiaDelMes(request.diaDelMes().shortValue());
		}
		return GastoFijoResponse.de(fijo);
	}

	/** Baja lógica: deja de aparecer como pendiente, pero sus pagos viejos quedan. */
	@Transactional
	public void darDeBaja(Long barberiaId, Long id) {
		buscarActivo(barberiaId, id).setActivo(false);
	}

	/**
	 * Sin {@code anio}/{@code mes} se usa el mes actual en la zona horaria de la barbería. Entran las plantillas activas
	 * creadas hasta el fin de ese mes y cualquier plantilla (aunque esté dada de baja) que tenga un pago en ese mes.
	 */
	@Transactional(readOnly = true)
	public FijosDelMesResponse delMes(Long barberiaId, Integer anio, Integer mes) {
		if ((anio == null) != (mes == null)) {
			String falta = anio == null ? "anio" : "mes";
			throw new DatosInvalidosException(falta, "Mandá el año y el mes juntos");
		}
		Barberia barberia = barberias.findById(barberiaId)
				.orElseThrow(() -> new RecursoNoEncontradoException("No encontramos tu barbería"));
		ZoneId zona = ZoneId.of(barberia.getZonaHoraria());
		YearMonth periodo = anio == null ? YearMonth.now(reloj.withZone(zona)) : YearMonth.of(anio, mes);
		Instant finDelMes = periodo.plusMonths(1).atDay(1).atStartOfDay(zona).toInstant();

		Map<Long, Gasto> pagoPorFijo = new HashMap<>();
		Map<Long, GastoFijo> incluidos = new LinkedHashMap<>();
		for (Gasto pago : gastos.findByBarberiaIdAndGastoFijoIsNotNullAndFechaBetween(barberiaId, periodo.atDay(1),
				periodo.atEndOfMonth())) {
			pagoPorFijo.putIfAbsent(pago.getGastoFijo().getId(), pago);
			incluidos.putIfAbsent(pago.getGastoFijo().getId(), pago.getGastoFijo());
		}
		for (GastoFijo fijo : fijos.findByBarberiaIdAndActivoTrue(barberiaId, POR_DIA)) {
			if (fijo.getCreadoEn().isBefore(finDelMes)) {
				incluidos.putIfAbsent(fijo.getId(), fijo);
			}
		}

		BigDecimal totalPagado = BigDecimal.ZERO.setScale(2);
		BigDecimal totalPendiente = BigDecimal.ZERO.setScale(2);
		List<FijoDelMes> lista = new ArrayList<>();
		for (GastoFijo fijo : incluidos.values().stream().sorted(ORDEN_DEL_MES).toList()) {
			Gasto pago = pagoPorFijo.get(fijo.getId());
			if (pago != null) {
				totalPagado = totalPagado.add(pago.getMonto());
			}
			else {
				totalPendiente = totalPendiente.add(fijo.getMonto());
			}
			lista.add(new FijoDelMes(fijo.getId(), fijo.getConcepto(), fijo.getMonto(), fijo.getDiaDelMes(),
					fijo.isActivo(), pago == null ? Estado.PENDIENTE : Estado.PAGADO,
					pago == null ? null : new Pago(pago.getId(), pago.getMonto(), pago.getFecha())));
		}
		return new FijosDelMesResponse(periodo.getYear(), periodo.getMonthValue(), totalPagado, totalPendiente, lista);
	}

	/**
	 * Crea el gasto del mes ({@code es_fijo}, sin categoría ni proveedor). La plantilla se bloquea con
	 * {@code FOR UPDATE} antes de chequear si ya hay pago, así dos requests simultáneas no lo duplican.
	 */
	@Transactional
	public GastoResponse registrarPago(Long barberiaId, Long id, RegistrarPagoFijoRequest request) {
		YearMonth periodo = YearMonth.of(request.anio(), request.mes());
		if (request.fecha() != null && !YearMonth.from(request.fecha()).equals(periodo)) {
			throw new DatosInvalidosException("fecha", "La fecha tiene que ser del mes que estás pagando");
		}
		GastoFijo fijo = fijos.findConBloqueoByIdAndBarberiaId(id, barberiaId)
				.filter(GastoFijo::isActivo)
				.orElseThrow(GastoFijoService::noEncontrado);
		if (gastos.existsByGastoFijoIdAndFechaBetween(fijo.getId(), periodo.atDay(1), periodo.atEndOfMonth())) {
			throw ConflictoGastoException.fijoYaRegistrado();
		}

		BigDecimal monto = request.monto() == null ? fijo.getMonto() : plata(request.monto());
		LocalDate fecha = request.fecha() != null ? request.fecha()
				: periodo.atDay(Math.min(fijo.getDiaDelMes(), periodo.lengthOfMonth()));
		Gasto gasto = new Gasto(fijo.getBarberia(), fijo.getConcepto(), monto, fecha);
		gasto.setEsFijo(true);
		gasto.setGastoFijo(fijo);
		return GastoResponse.de(gastos.save(gasto));
	}

	/** El fijo vuelve a quedar pendiente en ese mes. Anda aunque la plantilla esté dada de baja. */
	@Transactional
	public void deshacerPago(Long barberiaId, Long id, Long gastoId) {
		Gasto pago = gastos.findByIdAndBarberiaIdAndGastoFijoId(gastoId, barberiaId, id)
				.orElseThrow(() -> new RecursoNoEncontradoException("No encontramos ese pago"));
		gastos.delete(pago);
	}

	private GastoFijo buscarActivo(Long barberiaId, Long id) {
		return fijos.findByIdAndBarberiaId(id, barberiaId)
				.filter(GastoFijo::isActivo)
				.orElseThrow(GastoFijoService::noEncontrado);
	}

	private static RecursoNoEncontradoException noEncontrado() {
		return new RecursoNoEncontradoException("No encontramos ese gasto fijo");
	}

	/** Ya validado con @Digits(fraction = 2): el redondeo no cambia el valor, solo normaliza la escala. */
	private static BigDecimal plata(BigDecimal valor) {
		return valor.setScale(2, RoundingMode.HALF_UP);
	}

}
