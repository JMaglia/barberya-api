package com.barberya.estadistica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.barberya.turno.TurnoIntegracionBase;

/** Reloj fijo en el lunes 16/11/2026 09:00 de Buenos Aires (ver {@link TurnoIntegracionBase}). */
class EstadisticaIntegracionTest extends TurnoIntegracionBase {

	private static final String MES = "/api/v1/estadisticas/mes";
	private static final String HOY = "/api/v1/estadisticas/hoy";

	private Long clienteA;

	@BeforeEach
	void clienteDeA() {
		clienteA = insertarCliente(barberiaA, "Juan", "1144445555");
	}

	@Test
	void mesConTodoDaLosNumerosExactos() throws Exception {
		completadoConCobro(barberiaA, clienteA, servicioA, LocalDate.of(2026, 11, 2), "10:00", "5000.00");
		completadoConCobro(barberiaA, clienteA, servicioA, LocalDate.of(2026, 11, 9), "10:00", "3000.00");
		completadoConCobro(barberiaA, clienteA, servicioA, LocalDate.of(2026, 11, 13), "11:00", "4000.50");
		insertarTurno(barberiaA, clienteA, servicioA, LocalDate.of(2026, 11, 18), "10:00", "10:30", "CONFIRMADO", "5000");
		insertarTurno(barberiaA, clienteA, servicioA, LocalDate.of(2026, 11, 19), "10:00", "10:30", "CANCELADO", "5000");
		insertarTurno(barberiaA, clienteA, servicioA, LocalDate.of(2026, 11, 20), "10:00", "10:30", "CANCELADO", "5000");
		insertarTurno(barberiaA, clienteA, servicioA, LocalDate.of(2026, 11, 15), "10:00", "10:30", "AUSENTE", "5000");
		// Octubre: el mes anterior.
		completadoConCobro(barberiaA, clienteA, servicioA, LocalDate.of(2026, 10, 30), "10:00", "2000.00");

		Long alquiler = insertarFijo(barberiaA, "Alquiler", "10000.00", 5);
		insertarFijo(barberiaA, "Luz", "2500.50", 10);
		postCon(tokenA, "/api/v1/gastos-fijos/" + alquiler + "/pagos", "{\"anio\":2026,\"mes\":11}")
				.andExpect(status().isCreated());
		insertarVariable(barberiaA, "Navajas", "1500.00", LocalDate.of(2026, 11, 20));
		insertarVariable(barberiaA, "Gel", "500.00", LocalDate.of(2026, 11, 30));
		insertarVariable(barberiaA, "De diciembre", "999.00", LocalDate.of(2026, 12, 1));

		getCon(tokenA, MES + "?anio=2026&mes=11")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.anio").value(2026))
				.andExpect(jsonPath("$.mes").value(11))
				.andExpect(jsonPath("$.facturacion").value(12000.50))
				.andExpect(jsonPath("$.cortes").value(3))
				// 12000.50 / 3 = 4000.1666... → 4000.17
				.andExpect(jsonPath("$.ticketPromedio").value(4000.17))
				.andExpect(jsonPath("$.cancelados").value(2))
				.andExpect(jsonPath("$.noVinieron").value(1))
				.andExpect(jsonPath("$.diasConMasTurnos.length()").value(7))
				.andExpect(jsonPath("$.diasConMasTurnos[0].diaSemana").value(0))
				.andExpect(jsonPath("$.diasConMasTurnos[0].completados").value(0))
				.andExpect(jsonPath("$.diasConMasTurnos[1].diaSemana").value(1))
				.andExpect(jsonPath("$.diasConMasTurnos[1].completados").value(2))
				.andExpect(jsonPath("$.diasConMasTurnos[5].completados").value(1))
				.andExpect(jsonPath("$.diasConMasTurnos[6].completados").value(0))
				.andExpect(jsonPath("$.gastos.fijos.total").value(12500.50))
				.andExpect(jsonPath("$.gastos.fijos.pagado").value(10000))
				.andExpect(jsonPath("$.gastos.fijos.pendiente").value(2500.50))
				.andExpect(jsonPath("$.gastos.variables").value(2000))
				.andExpect(jsonPath("$.gastos.total").value(14500.50))
				.andExpect(jsonPath("$.resultado").value(-2500))
				// 12500.50 / 4000.17 = 3.12... → 4
				.andExpect(jsonPath("$.coberturaFijos.cortesParaCubrir").value(4))
				.andExpect(jsonPath("$.coberturaFijos.cortesRealizados").value(3))
				.andExpect(jsonPath("$.mesAnterior.anio").value(2026))
				.andExpect(jsonPath("$.mesAnterior.mes").value(10))
				.andExpect(jsonPath("$.mesAnterior.facturacion").value(2000))
				.andExpect(jsonPath("$.mesAnterior.cortes").value(1));
	}

	@Test
	void sinParametrosEsElMesActualDeLaBarberia() throws Exception {
		completadoConCobro(barberiaA, clienteA, servicioA, LocalDate.of(2026, 11, 2), "10:00", "5000.00");

		getCon(tokenA, MES)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.anio").value(2026))
				.andExpect(jsonPath("$.mes").value(11))
				.andExpect(jsonPath("$.cortes").value(1));
	}

	@Test
	void mesVacioDaCerosYNulls() throws Exception {
		String json = getCon(tokenA, MES + "?anio=2026&mes=11")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.cortes").value(0))
				.andExpect(jsonPath("$.ticketPromedio").doesNotExist())
				.andExpect(jsonPath("$.cancelados").value(0))
				.andExpect(jsonPath("$.noVinieron").value(0))
				.andExpect(jsonPath("$.diasConMasTurnos.length()").value(7))
				.andExpect(jsonPath("$.diasConMasTurnos[*].completados").value(
						org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is(0))))
				.andExpect(jsonPath("$.coberturaFijos.cortesParaCubrir").doesNotExist())
				.andExpect(jsonPath("$.coberturaFijos.cortesRealizados").value(0))
				.andExpect(jsonPath("$.mesAnterior.cortes").value(0))
				.andReturn().getResponse().getContentAsString();
		assertThat(json).contains("\"facturacion\":0.00", "\"resultado\":0.00", "\"variables\":0.00",
				"\"total\":0.00", "\"pagado\":0.00", "\"pendiente\":0.00");
	}

	@Test
	void losBordesDelMesSonLosDeLaZonaDeLaBarberia() throws Exception {
		// 30/11 23:30 ARG = 01/12 02:30 UTC, y se completó (cobro) recién el 01/12 a las 00:10 ARG.
		Long ultimo = insertarTurno(barberiaA, clienteA, servicioA, LocalDate.of(2026, 11, 30), "23:30", "23:59",
				"COMPLETADO", "5000");
		insertarCobro(barberiaA, ultimo, "5000.00", Instant.parse("2026-12-01T03:10:00Z"));
		// 01/11 00:00 ARG entra en noviembre; 31/10 23:30 ARG queda en octubre.
		completadoConCobro(barberiaA, clienteA, servicioA, LocalDate.of(2026, 11, 1), "00:00", "1000.00");
		completadoConCobro(barberiaA, clienteA, servicioA, LocalDate.of(2026, 10, 31), "23:30", "700.00");

		getCon(tokenA, MES + "?anio=2026&mes=11")
				.andExpect(jsonPath("$.facturacion").value(6000))
				.andExpect(jsonPath("$.cortes").value(2))
				// Domingo 01/11 y lunes 30/11 locales (en UTC el segundo sería martes).
				.andExpect(jsonPath("$.diasConMasTurnos[0].completados").value(1))
				.andExpect(jsonPath("$.diasConMasTurnos[1].completados").value(1))
				.andExpect(jsonPath("$.diasConMasTurnos[2].completados").value(0))
				.andExpect(jsonPath("$.mesAnterior.facturacion").value(700))
				.andExpect(jsonPath("$.mesAnterior.cortes").value(1));

		getCon(tokenA, MES + "?anio=2026&mes=12")
				.andExpect(jsonPath("$.facturacion").value(0))
				.andExpect(jsonPath("$.cortes").value(0))
				.andExpect(jsonPath("$.mesAnterior.facturacion").value(6000))
				.andExpect(jsonPath("$.mesAnterior.cortes").value(2));
	}

	@Test
	void unConfirmadoQueTerminoCuentaSoloYMarcarloNoVinoLoSaca() throws Exception {
		Long turno = insertarTurno(barberiaA, clienteA, servicioA, LUNES, "08:00", "08:30", "CONFIRMADO", "5000");
		insertarTurno(barberiaA, clienteA, servicioA, LUNES, "10:00", "10:30", "CONFIRMADO", "5000");

		getCon(tokenA, MES)
				.andExpect(jsonPath("$.facturacion").value(5000))
				.andExpect(jsonPath("$.cortes").value(1))
				.andExpect(jsonPath("$.noVinieron").value(0));
		getCon(tokenA, HOY)
				.andExpect(jsonPath("$.facturado").value(5000))
				.andExpect(jsonPath("$.turnos.total").value(2))
				.andExpect(jsonPath("$.turnos.completados").value(1))
				.andExpect(jsonPath("$.turnos.pendientes").value(1));

		postCon(tokenA, "/api/v1/turnos/" + turno + "/ausente").andExpect(status().isOk());

		getCon(tokenA, MES)
				.andExpect(jsonPath("$.facturacion").value(0))
				.andExpect(jsonPath("$.cortes").value(0))
				.andExpect(jsonPath("$.noVinieron").value(1));
		getCon(tokenA, HOY)
				.andExpect(jsonPath("$.facturado").value(0))
				.andExpect(jsonPath("$.turnos.completados").value(0));
	}

	@Test
	void revertirUnCompletadoEnCursoLoSacaDeLaFacturacion() throws Exception {
		// 09:00 a 09:30: en curso, se completa a mano antes de que termine.
		Long turno = insertarTurno(barberiaA, clienteA, servicioA, LUNES, "09:00", "09:30", "CONFIRMADO", "5000");
		postCon(tokenA, "/api/v1/turnos/" + turno + "/completar").andExpect(status().isOk());

		getCon(tokenA, MES)
				.andExpect(jsonPath("$.facturacion").value(5000))
				.andExpect(jsonPath("$.cortes").value(1));

		postCon(tokenA, "/api/v1/turnos/" + turno + "/revertir").andExpect(status().isOk());

		getCon(tokenA, MES)
				.andExpect(jsonPath("$.facturacion").value(0))
				.andExpect(jsonPath("$.cortes").value(0))
				.andExpect(jsonPath("$.ticketPromedio").doesNotExist());
		getCon(tokenA, HOY).andExpect(jsonPath("$.facturado").value(0));
	}

	@Test
	void mesYAnioInvalidosDan400() throws Exception {
		getCon(tokenA, MES + "?anio=2026&mes=13")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.title").value("Datos inválidos"))
				.andExpect(jsonPath("$.errores.mes").value("El mes tiene que ser entre 1 y 12"));
		getCon(tokenA, MES + "?anio=2026&mes=0")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.mes").value("El mes tiene que ser entre 1 y 12"));
		getCon(tokenA, MES + "?anio=1999&mes=5")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.anio").value("El año tiene que ser entre 2000 y 2100"));
		getCon(tokenA, MES + "?mes=5")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.anio").value("Mandá el año y el mes juntos"));
		getCon(tokenA, MES + "?anio=2026&mes=abc")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.mes").value("El parámetro mes no es válido"));
	}

	@Test
	void hoyResumeElDiaConElReloj() throws Exception {
		completadoConCobro(barberiaA, clienteA, servicioA, LUNES, "08:00", "5000.00");
		insertarTurno(barberiaA, clienteA, servicioA, LUNES, "08:30", "09:00", "AUSENTE", "5000");
		insertarTurno(barberiaA, clienteA, servicioA, LUNES, "10:00", "10:30", "CANCELADO", "5000");
		Long otroCliente = insertarCliente(barberiaA, "Pedro", null);
		Long barba = insertarServicio(barberiaA, "Barba", 20, "3000.00", true);
		insertarTurno(barberiaA, otroCliente, barba, LUNES, "11:00", "11:20", "CONFIRMADO", "3000");
		insertarTurno(barberiaA, clienteA, servicioA, LUNES, "12:00", "12:30", "CONFIRMADO", "5000");
		// Ayer y mañana no cuentan.
		completadoConCobro(barberiaA, clienteA, servicioA, LUNES.minusDays(1), "10:00", "4000.00");
		insertarTurno(barberiaA, clienteA, servicioA, MARTES, "10:00", "10:30", "CONFIRMADO", "5000");

		getCon(tokenA, HOY)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fecha").value("2026-11-16"))
				.andExpect(jsonPath("$.turnos.total").value(4))
				.andExpect(jsonPath("$.turnos.completados").value(1))
				.andExpect(jsonPath("$.turnos.pendientes").value(2))
				.andExpect(jsonPath("$.facturado").value(5000))
				.andExpect(jsonPath("$.proximoTurno.inicio").value("2026-11-16T11:00:00-03:00"))
				.andExpect(jsonPath("$.proximoTurno.cliente").value("Pedro"))
				.andExpect(jsonPath("$.proximoTurno.servicio").value("Barba"));
	}

	@Test
	void hoySinTurnosQueVenganNoTieneProximo() throws Exception {
		// Mañana sí hay, pero no es de hoy.
		insertarTurno(barberiaA, clienteA, servicioA, MARTES, "10:00", "10:30", "CONFIRMADO", "5000");

		String json = getCon(tokenA, HOY)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.turnos.total").value(0))
				.andExpect(jsonPath("$.turnos.completados").value(0))
				.andExpect(jsonPath("$.turnos.pendientes").value(0))
				.andExpect(jsonPath("$.proximoTurno").doesNotExist())
				.andReturn().getResponse().getContentAsString();
		assertThat(json).contains("\"facturado\":0.00");
	}

	@Test
	void losDatosDeOtraBarberiaNoSuman() throws Exception {
		String tokenB = duenoConBarberia("b@mail.com", "Barbería B");
		Long barberiaB = barberiaIdDeSlug("barberia-b");
		Long servicioB = insertarServicio(barberiaB, "Corte B", 30, "9000.00", true);
		Long clienteB = insertarCliente(barberiaB, "Cliente B", null);
		completadoConCobro(barberiaB, clienteB, servicioB, LUNES, "08:00", "9000.00");
		completadoConCobro(barberiaB, clienteB, servicioB, LocalDate.of(2026, 10, 5), "10:00", "9000.00");
		insertarTurno(barberiaB, clienteB, servicioB, LUNES, "11:00", "11:30", "CONFIRMADO", "9000");
		insertarTurno(barberiaB, clienteB, servicioB, MARTES, "11:00", "11:30", "CANCELADO", "9000");
		insertarFijo(barberiaB, "Alquiler B", "50000.00", 1);
		insertarVariable(barberiaB, "Insumos B", "800.00", LocalDate.of(2026, 11, 10));

		getCon(tokenA, MES)
				.andExpect(jsonPath("$.facturacion").value(0))
				.andExpect(jsonPath("$.cortes").value(0))
				.andExpect(jsonPath("$.cancelados").value(0))
				.andExpect(jsonPath("$.gastos.total").value(0))
				.andExpect(jsonPath("$.mesAnterior.facturacion").value(0));
		getCon(tokenA, HOY)
				.andExpect(jsonPath("$.turnos.total").value(0))
				.andExpect(jsonPath("$.facturado").value(0))
				.andExpect(jsonPath("$.proximoTurno").doesNotExist());

		// Y B ve lo suyo.
		getCon(tokenB, MES)
				.andExpect(jsonPath("$.facturacion").value(9000))
				.andExpect(jsonPath("$.gastos.total").value(50800));
	}

	@Test
	void sinRolDa403YSinTokenDa401() throws Exception {
		String sinBarberia = tokenDe(insertarUsuario("cliente@mail.com"));
		getCon(sinBarberia, MES).andExpect(status().isForbidden());
		getCon(sinBarberia, HOY).andExpect(status().isForbidden());
		mvc.perform(get(MES)).andExpect(status().isUnauthorized());
		mvc.perform(get(HOY)).andExpect(status().isUnauthorized());
	}

	// Helpers

	/** Turno COMPLETADO de 30 min con su cobro; el cobro se registra al terminar el turno. */
	private Long completadoConCobro(Long barberiaId, Long clienteId, Long servicioId, LocalDate dia, String hora,
			String monto) {
		String fin = java.time.LocalTime.parse(hora).plusMinutes(29).toString();
		Long turno = insertarTurno(barberiaId, clienteId, servicioId, dia, hora, fin, "COMPLETADO", monto);
		insertarCobro(barberiaId, turno, monto, instante(dia, hora).plusSeconds(30 * 60));
		return turno;
	}

	private void insertarCobro(Long barberiaId, Long turnoId, String monto, Instant cobradoEn) {
		jdbc.update("INSERT INTO cobros (barberia_id, turno_id, monto, cobrado_en) VALUES (?, ?, ?::numeric, ?)",
				barberiaId, turnoId, monto, java.sql.Timestamp.from(cobradoEn));
	}

	/** Creado en octubre: si no, el {@code now()} real de la base podría dejarlo afuera de noviembre. */
	private Long insertarFijo(Long barberiaId, String concepto, String monto, int dia) {
		return jdbc.queryForObject("""
				INSERT INTO gastos_fijos (barberia_id, concepto, monto, dia_del_mes, creado_en)
				VALUES (?, ?, ?::numeric, ?, '2026-10-01T12:00:00Z') RETURNING id
				""", Long.class, barberiaId, concepto, monto, dia);
	}

	private void insertarVariable(Long barberiaId, String descripcion, String monto, LocalDate fecha) {
		jdbc.update("INSERT INTO gastos (barberia_id, descripcion, monto, fecha) VALUES (?, ?, ?::numeric, ?)",
				barberiaId, descripcion, monto, fecha);
	}

}
