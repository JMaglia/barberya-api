package com.barberya.estadistica;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.barberya.barberia.Barberia;
import com.barberya.barberia.BarberiaRepository;
import com.barberya.error.DatosInvalidosException;
import com.barberya.error.RecursoNoEncontradoException;
import com.barberya.estadistica.EstadisticaRepository.CompletadosPorDia;
import com.barberya.estadistica.EstadisticaRepository.ConteoTurnos;
import com.barberya.estadistica.dto.EstadisticasHoyResponse;
import com.barberya.estadistica.dto.EstadisticasHoyResponse.ProximoTurno;
import com.barberya.estadistica.dto.EstadisticasHoyResponse.TurnosHoy;
import com.barberya.estadistica.dto.EstadisticasMesResponse;
import com.barberya.estadistica.dto.EstadisticasMesResponse.CoberturaFijos;
import com.barberya.estadistica.dto.EstadisticasMesResponse.DiaSemana;
import com.barberya.estadistica.dto.EstadisticasMesResponse.Fijos;
import com.barberya.estadistica.dto.EstadisticasMesResponse.Gastos;
import com.barberya.estadistica.dto.EstadisticasMesResponse.MesAnterior;
import com.barberya.gasto.GastoFijoService;
import com.barberya.gasto.dto.FijosDelMesResponse;
import com.barberya.turno.CompletadoAutomatico;

/**
 * Estadísticas del barbero. Los bordes de mes y día salen de la zona horaria de la barbería; "ahora", del
 * {@link Clock}. Las sumas y cuentas las hace la base; acá solo se combinan. Antes de leer se completan los turnos
 * vencidos ({@link CompletadoAutomatico}), así ingresos, cortes y ausentes ya cuentan los autocompletados.
 */
@Service
public class EstadisticaService {

	private final EstadisticaRepository estadisticas;
	private final BarberiaRepository barberias;
	private final GastoFijoService gastosFijos;
	private final CompletadoAutomatico completadoAutomatico;
	private final Clock reloj;

	public EstadisticaService(EstadisticaRepository estadisticas, BarberiaRepository barberias,
			GastoFijoService gastosFijos, CompletadoAutomatico completadoAutomatico, Clock reloj) {
		this.estadisticas = estadisticas;
		this.barberias = barberias;
		this.gastosFijos = gastosFijos;
		this.completadoAutomatico = completadoAutomatico;
		this.reloj = reloj;
	}

	/** Sin {@code anio}/{@code mes}, el mes actual en la zona de la barbería. */
	@Transactional
	public EstadisticasMesResponse delMes(Long barberiaId, Integer anio, Integer mes) {
		if ((anio == null) != (mes == null)) {
			String falta = anio == null ? "anio" : "mes";
			throw new DatosInvalidosException(falta, "Mandá el año y el mes juntos");
		}
		completadoAutomatico.completarVencidos(barberiaId);
		ZoneId zona = zonaDe(barberiaId);
		YearMonth periodo = anio == null ? YearMonth.now(reloj.withZone(zona)) : YearMonth.of(anio, mes);
		Instant desde = inicioDe(periodo, zona);
		Instant hasta = inicioDe(periodo.plusMonths(1), zona);

		ConteoTurnos conteo = estadisticas.conteoTurnos(barberiaId, desde, hasta);
		BigDecimal facturacion = plata(estadisticas.facturacion(barberiaId, desde, hasta));
		long cortes = conteo.getCompletados();
		BigDecimal ticket = ticketPromedio(facturacion, cortes);

		FijosDelMesResponse fijosDelMes = gastosFijos.delMes(barberiaId, periodo.getYear(), periodo.getMonthValue());
		BigDecimal totalFijos = plata(fijosDelMes.totalPagado().add(fijosDelMes.totalPendiente()));
		BigDecimal variables = plata(
				estadisticas.gastosVariables(barberiaId, periodo.atDay(1), periodo.atEndOfMonth()));
		Gastos gastos = new Gastos(new Fijos(totalFijos, plata(fijosDelMes.totalPagado()),
				plata(fijosDelMes.totalPendiente())), variables, totalFijos.add(variables));

		YearMonth anterior = periodo.minusMonths(1);
		ConteoTurnos conteoAnterior = estadisticas.conteoTurnos(barberiaId, inicioDe(anterior, zona), desde);
		BigDecimal facturacionAnterior = plata(estadisticas.facturacion(barberiaId, inicioDe(anterior, zona), desde));

		return new EstadisticasMesResponse(periodo.getYear(), periodo.getMonthValue(), facturacion, cortes, ticket,
				conteo.getCancelados(), conteo.getAusentes(),
				diasDeLaSemana(estadisticas.completadosPorDiaSemana(barberiaId, desde, hasta, zona.getId())), gastos,
				facturacion.subtract(gastos.total()), new CoberturaFijos(cortesParaCubrir(totalFijos, ticket), cortes),
				new MesAnterior(anterior.getYear(), anterior.getMonthValue(), facturacionAnterior,
						conteoAnterior.getCompletados()));
	}

	@Transactional
	public EstadisticasHoyResponse hoy(Long barberiaId) {
		completadoAutomatico.completarVencidos(barberiaId);
		ZoneId zona = zonaDe(barberiaId);
		Instant ahora = reloj.instant();
		LocalDate hoy = LocalDate.ofInstant(ahora, zona);
		Instant desde = hoy.atStartOfDay(zona).toInstant();
		Instant hasta = hoy.plusDays(1).atStartOfDay(zona).toInstant();

		ConteoTurnos conteo = estadisticas.conteoTurnos(barberiaId, desde, hasta);
		TurnosHoy turnos = new TurnosHoy(conteo.getConfirmados() + conteo.getCompletados() + conteo.getAusentes(),
				conteo.getCompletados(), conteo.getConfirmados());
		BigDecimal facturado = plata(estadisticas.facturacion(barberiaId, desde, hasta));
		ProximoTurno proximo = estadisticas.confirmadosDesde(barberiaId, ahora, hasta, PageRequest.of(0, 1)).stream()
				.findFirst()
				.map(f -> new ProximoTurno(f.inicio().atZone(zona).toOffsetDateTime(), f.cliente(), f.servicio()))
				.orElse(null);
		return new EstadisticasHoyResponse(hoy, turnos, facturado, proximo);
	}

	/** Facturación / cortes, a 2 decimales (HALF_UP). Null sin cortes. */
	static BigDecimal ticketPromedio(BigDecimal facturacion, long cortes) {
		if (cortes == 0) {
			return null;
		}
		return facturacion.divide(BigDecimal.valueOf(cortes), 2, RoundingMode.HALF_UP);
	}

	/** Cortes al ticket promedio que hacen falta para cubrir los fijos, redondeado hacia arriba. Null sin ticket. */
	static Long cortesParaCubrir(BigDecimal totalFijos, BigDecimal ticket) {
		if (ticket == null || ticket.signum() == 0) {
			return null;
		}
		return totalFijos.divide(ticket, 0, RoundingMode.CEILING).longValueExact();
	}

	/** Los 7 días (0 = domingo), con 0 en los que no tuvieron turnos completados. */
	static List<DiaSemana> diasDeLaSemana(List<CompletadosPorDia> filas) {
		long[] cantidades = new long[7];
		for (CompletadosPorDia fila : filas) {
			cantidades[fila.getDia()] = fila.getCantidad();
		}
		List<DiaSemana> dias = new ArrayList<>(7);
		for (int dia = 0; dia < 7; dia++) {
			dias.add(new DiaSemana(dia, cantidades[dia]));
		}
		return dias;
	}

	private ZoneId zonaDe(Long barberiaId) {
		Barberia barberia = barberias.findById(barberiaId)
				.orElseThrow(() -> new RecursoNoEncontradoException("No encontramos tu barbería"));
		return ZoneId.of(barberia.getZonaHoraria());
	}

	private static Instant inicioDe(YearMonth periodo, ZoneId zona) {
		return periodo.atDay(1).atStartOfDay(zona).toInstant();
	}

	private static BigDecimal plata(BigDecimal valor) {
		return valor.setScale(2, RoundingMode.HALF_UP);
	}

}
