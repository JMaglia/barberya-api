package com.barberya.cliente;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;

import com.barberya.turno.TurnoIntegracionBase;

/** GET /api/v1/clientes: listado paginado de fichas de la barbería del token. */
class ClienteListadoIntegracionTest extends TurnoIntegracionBase {

	@Test
	void ordenaPorNombreSinDistinguirMayusculas() throws Exception {
		insertarCliente(barberiaA, "carla", null);
		insertarCliente(barberiaA, "Beto", "1144445555");
		insertarCliente(barberiaA, "ana", null);

		getCon(tokenA, "/api/v1/clientes")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido[*].nombre", Matchers.contains("ana", "Beto", "carla")))
				.andExpect(jsonPath("$.contenido[1].telefono").value("1144445555"))
				.andExpect(jsonPath("$.totalElementos").value(3))
				.andExpect(jsonPath("$.pagina").value(0))
				.andExpect(jsonPath("$.tamanio").value(20));
	}

	@Test
	void porDefectoSoloActivasYConActivosFalseSoloLasDadasDeBaja() throws Exception {
		Long activa = insertarCliente(barberiaA, "Activa", null);
		Long baja = insertarCliente(barberiaA, "Dada de baja", null);
		jdbc.update("UPDATE clientes SET activo = FALSE WHERE id = ?", baja);

		getCon(tokenA, "/api/v1/clientes")
				.andExpect(jsonPath("$.contenido[*].id", Matchers.contains(activa.intValue())));
		getCon(tokenA, "/api/v1/clientes?activos=true")
				.andExpect(jsonPath("$.contenido[*].id", Matchers.contains(activa.intValue())));
		getCon(tokenA, "/api/v1/clientes?activos=false")
				.andExpect(jsonPath("$.contenido[*].id", Matchers.contains(baja.intValue())));
	}

	@Test
	void fichaManualSinCuentaApareceConTieneCuentaFalse() throws Exception {
		Long manual = insertarCliente(barberiaA, "Zoe Manual", null);
		reservarOk(tokenDe(clienteConPerfil("ana@mail.com")), LUNES, "10:00");

		getCon(tokenA, "/api/v1/clientes")
				.andExpect(jsonPath("$.totalElementos").value(2))
				.andExpect(jsonPath("$.contenido[0].nombre").value("Ana Gómez"))
				.andExpect(jsonPath("$.contenido[0].tieneCuenta").value(true))
				.andExpect(jsonPath("$.contenido[1].id").value(manual))
				.andExpect(jsonPath("$.contenido[1].tieneCuenta").value(false));
	}

	@Test
	void unConfirmadoQueTerminoCuentaComoVisita() throws Exception {
		Long pedro = insertarCliente(barberiaA, "Pedro", null);
		insertarTurno(barberiaA, pedro, servicioA, LUNES.minusDays(1), "10:00", "10:30", "CONFIRMADO", "5000.00");
		insertarTurno(barberiaA, pedro, servicioA, MARTES, "10:00", "10:30", "CONFIRMADO", "5000.00");

		getCon(tokenA, "/api/v1/clientes")
				.andExpect(jsonPath("$.contenido[0].turnosCompletados").value(1))
				.andExpect(jsonPath("$.contenido[0].ultimaVisita").value("2026-11-15T10:00:00-03:00"));
	}

	@Test
	void cuentaCompletadosYUltimaVisita() throws Exception {
		Long pedro = insertarCliente(barberiaA, "Pedro", null);
		Long nuevo = insertarCliente(barberiaA, "Sin turnos", null);
		insertarTurno(barberiaA, pedro, servicioA, LUNES.minusDays(14), "10:00", "10:30", "COMPLETADO", "4000.00");
		insertarTurno(barberiaA, pedro, servicioA, LUNES.minusDays(7), "10:00", "10:30", "COMPLETADO", "5000.00");
		insertarTurno(barberiaA, pedro, servicioA, LUNES.minusDays(3), "10:00", "10:30", "AUSENTE", "5000.00");
		insertarTurno(barberiaA, pedro, servicioA, LUNES.minusDays(2), "10:00", "10:30", "CANCELADO", "5000.00");
		insertarTurno(barberiaA, pedro, servicioA, MARTES, "10:00", "10:30", "CONFIRMADO", "5000.00");

		getCon(tokenA, "/api/v1/clientes")
				.andExpect(jsonPath("$.contenido[0].id").value(pedro))
				.andExpect(jsonPath("$.contenido[0].turnosCompletados").value(2))
				.andExpect(jsonPath("$.contenido[0].ultimaVisita").value("2026-11-09T10:00:00-03:00"))
				.andExpect(jsonPath("$.contenido[1].id").value(nuevo))
				.andExpect(jsonPath("$.contenido[1].turnosCompletados").value(0))
				.andExpect(jsonPath("$.contenido[1].ultimaVisita").doesNotExist());
	}

	@Test
	void pagina() throws Exception {
		for (int i = 1; i <= 5; i++) {
			insertarCliente(barberiaA, "Cliente %02d".formatted(i), null);
		}

		getCon(tokenA, "/api/v1/clientes?page=1&size=2")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido[*].nombre", Matchers.contains("Cliente 03", "Cliente 04")))
				.andExpect(jsonPath("$.totalElementos").value(5))
				.andExpect(jsonPath("$.totalPaginas").value(3));
	}

	@Test
	void paginadoInvalidoDa400() throws Exception {
		getCon(tokenA, "/api/v1/clientes?size=0").andExpect(status().isBadRequest());
		getCon(tokenA, "/api/v1/clientes?size=51").andExpect(status().isBadRequest());
		getCon(tokenA, "/api/v1/clientes?page=-1").andExpect(status().isBadRequest());
		getCon(tokenA, "/api/v1/clientes?activos=quizas").andExpect(status().isBadRequest());
	}

	@Test
	void noListaFichasDeOtraBarberia() throws Exception {
		insertarCliente(barberiaA, "Pedro de A", null);
		String tokenB = duenoConBarberia("b@mail.com", "Barbería B");
		Long pedroB = insertarCliente(barberiaIdDeSlug("barberia-b"), "Pedro de B", null);

		getCon(tokenB, "/api/v1/clientes")
				.andExpect(jsonPath("$.contenido[*].id", Matchers.contains(pedroB.intValue())))
				.andExpect(jsonPath("$.totalElementos").value(1));
	}

	@Test
	void unClienteSinRolDa403() throws Exception {
		getCon(tokenDe(clienteConPerfil("ana@mail.com")), "/api/v1/clientes").andExpect(status().isForbidden());
	}

}
