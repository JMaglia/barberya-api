package com.barberya.cliente;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.barberya.turno.TurnoIntegracionBase;
import com.jayway.jsonpath.JsonPath;

/** Ficha, alta, edición, baja lógica, reactivación e historial de /api/v1/clientes/{id}. */
class ClienteFichaIntegracionTest extends TurnoIntegracionBase {

	private String tokenB;
	private Long barberiaB;
	private Long fichaB;

	@BeforeEach
	void prepararBarberiaB() throws Exception {
		tokenB = duenoConBarberia("b@mail.com", "Barbería B");
		barberiaB = barberiaIdDeSlug("barberia-b");
		fichaB = insertarCliente(barberiaB, "Pedro de B", "1144445555");
		jdbc.update("UPDATE clientes SET notas = 'Nota de B' WHERE id = ?", fichaB);
	}

	// ---- GET /{id} ----

	@Test
	void verFichaConResumen() throws Exception {
		Long pedro = insertarCliente(barberiaA, "Pedro", "1144443333");
		jdbc.update("UPDATE clientes SET email = 'pedro@mail.com', notas = 'Degradé bajo' WHERE id = ?", pedro);
		insertarTurno(barberiaA, pedro, servicioA, LUNES.minusDays(14), "10:00", "10:30", "COMPLETADO", "4000.00");
		insertarTurno(barberiaA, pedro, servicioA, LUNES.minusDays(7), "10:00", "10:30", "COMPLETADO", "5000.50");
		insertarTurno(barberiaA, pedro, servicioA, LUNES.minusDays(3), "10:00", "10:30", "AUSENTE", "5000.00");
		insertarTurno(barberiaA, pedro, servicioA, LUNES.minusDays(2), "10:00", "10:30", "CANCELADO", "5000.00");
		insertarTurno(barberiaA, pedro, servicioA, MARTES, "10:00", "10:30", "CONFIRMADO", "5000.00");

		getCon(tokenA, "/api/v1/clientes/" + pedro)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(pedro))
				.andExpect(jsonPath("$.nombre").value("Pedro"))
				.andExpect(jsonPath("$.telefono").value("1144443333"))
				.andExpect(jsonPath("$.email").value("pedro@mail.com"))
				.andExpect(jsonPath("$.notas").value("Degradé bajo"))
				.andExpect(jsonPath("$.activo").value(true))
				.andExpect(jsonPath("$.tieneCuenta").value(false))
				.andExpect(jsonPath("$.creadoEn").exists())
				.andExpect(jsonPath("$.resumen.turnosCompletados").value(2))
				.andExpect(jsonPath("$.resumen.ausencias").value(1))
				.andExpect(jsonPath("$.resumen.cancelados").value(1))
				.andExpect(jsonPath("$.resumen.totalGastado").value(9000.50))
				.andExpect(jsonPath("$.resumen.ultimaVisita").value("2026-11-09T10:00:00-03:00"));
	}

	@Test
	void unConfirmadoQueTerminoCuentaEnElResumenYElHistorial() throws Exception {
		Long pedro = insertarCliente(barberiaA, "Pedro", null);
		Long terminado = insertarTurno(barberiaA, pedro, servicioA, LUNES.minusDays(1), "10:00", "10:30", "CONFIRMADO",
				"5000.00");
		Long futuro = insertarTurno(barberiaA, pedro, servicioA, MARTES, "10:00", "10:30", "CONFIRMADO", "5000.00");

		getCon(tokenA, "/api/v1/clientes/" + pedro)
				.andExpect(jsonPath("$.resumen.turnosCompletados").value(1))
				.andExpect(jsonPath("$.resumen.totalGastado").value(5000.0))
				.andExpect(jsonPath("$.resumen.ultimaVisita").value("2026-11-15T10:00:00-03:00"));
		getCon(tokenA, "/api/v1/clientes/" + pedro + "/turnos")
				.andExpect(jsonPath("$.contenido[0].id").value(futuro))
				.andExpect(jsonPath("$.contenido[0].estado").value("CONFIRMADO"))
				.andExpect(jsonPath("$.contenido[1].id").value(terminado))
				.andExpect(jsonPath("$.contenido[1].estado").value("COMPLETADO"));
	}

	@Test
	void fichaSinTurnosTieneResumenEnCero() throws Exception {
		Long nuevo = insertarCliente(barberiaA, "Nuevo", null);

		getCon(tokenA, "/api/v1/clientes/" + nuevo)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.resumen.turnosCompletados").value(0))
				.andExpect(jsonPath("$.resumen.ausencias").value(0))
				.andExpect(jsonPath("$.resumen.cancelados").value(0))
				.andExpect(jsonPath("$.resumen.totalGastado").value(0.0))
				.andExpect(jsonPath("$.resumen.ultimaVisita").doesNotExist());
	}

	@Test
	void verFichaInexistenteODeOtraBarberiaDa404() throws Exception {
		getCon(tokenA, "/api/v1/clientes/" + fichaB)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("No encontramos ese cliente"));
		getCon(tokenA, "/api/v1/clientes/999999").andExpect(status().isNotFound());
	}

	// ---- POST ----

	@Test
	void altaManualConNotasYMailNormalizado() throws Exception {
		String json = postCon(tokenA, "/api/v1/clientes", """
				{"nombre":"  Juan Pérez  ","telefono":"11 5555-6666","email":"  JUAN@Mail.COM ","notas":"Viene con el hijo"}
				""")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.nombre").value("Juan Pérez"))
				.andExpect(jsonPath("$.email").value("juan@mail.com"))
				.andExpect(jsonPath("$.notas").value("Viene con el hijo"))
				.andExpect(jsonPath("$.tieneCuenta").value(false))
				.andExpect(jsonPath("$.activo").value(true))
				.andExpect(jsonPath("$.resumen.turnosCompletados").value(0))
				.andReturn().getResponse().getContentAsString();

		Map<String, Object> ficha = jdbc.queryForMap("SELECT * FROM clientes WHERE barberia_id = ?", barberiaA);
		assertThat(ficha.get("id")).isEqualTo(((Number) JsonPath.read(json, "$.id")).longValue());
		assertThat(ficha.get("usuario_id")).isNull();
		assertThat(ficha.get("telefono")).isEqualTo("11 5555-6666");
		assertThat(ficha.get("email")).isEqualTo("juan@mail.com");
		assertThat(ficha.get("notas")).isEqualTo("Viene con el hijo");
	}

	@Test
	void altaSoloConNombreDejaLosOpcionalesEnNull() throws Exception {
		postCon(tokenA, "/api/v1/clientes", """
				{"nombre":"Juan","telefono":"","email":"  ","notas":""}
				""")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.telefono").doesNotExist())
				.andExpect(jsonPath("$.email").doesNotExist())
				.andExpect(jsonPath("$.notas").doesNotExist());
	}

	@Test
	void altaInvalidaDa400() throws Exception {
		postCon(tokenA, "/api/v1/clientes", "{}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.nombre").value("Ingresá el nombre del cliente"));
		postCon(tokenA, "/api/v1/clientes", "{\"nombre\":\"   \"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.nombre").exists());
		postCon(tokenA, "/api/v1/clientes", "{\"nombre\":\"%s\"}".formatted("a".repeat(81)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.nombre").exists());
		postCon(tokenA, "/api/v1/clientes", "{\"nombre\":\"Juan\",\"telefono\":\"abc\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.telefono").exists());
		postCon(tokenA, "/api/v1/clientes", "{\"nombre\":\"Juan\",\"email\":\"no-es-mail\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.email").value("El mail no es válido"));
		postCon(tokenA, "/api/v1/clientes", "{\"nombre\":\"Juan\",\"notas\":\"%s\"}".formatted("a".repeat(1001)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.notas").exists());

		assertThat(contar("SELECT count(*) FROM clientes WHERE barberia_id = ?", barberiaA)).isZero();
	}

	@Test
	void altaQuedaEnLaBarberiaDelToken() throws Exception {
		postCon(tokenB, "/api/v1/clientes", "{\"nombre\":\"Juan de B\"}").andExpect(status().isCreated());

		assertThat(contar("SELECT count(*) FROM clientes WHERE barberia_id = ?", barberiaA)).isZero();
		assertThat(contar("SELECT count(*) FROM clientes WHERE barberia_id = ? AND nombre = 'Juan de B'", barberiaB))
				.isOne();
	}

	// ---- PATCH ----

	@Test
	void editarCambiaSoloLoEnviado() throws Exception {
		Long pedro = insertarCliente(barberiaA, "Pedro", "1144443333");
		jdbc.update("UPDATE clientes SET email = 'pedro@mail.com', notas = 'Degradé' WHERE id = ?", pedro);

		patchCon(tokenA, "/api/v1/clientes/" + pedro, "{\"nombre\":\" Pedro Gómez \",\"email\":\" PEDRO@Gmail.com \"}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.nombre").value("Pedro Gómez"))
				.andExpect(jsonPath("$.email").value("pedro@gmail.com"))
				.andExpect(jsonPath("$.telefono").value("1144443333"))
				.andExpect(jsonPath("$.notas").value("Degradé"));

		Map<String, Object> ficha = jdbc.queryForMap("SELECT * FROM clientes WHERE id = ?", pedro);
		assertThat(ficha.get("nombre")).isEqualTo("Pedro Gómez");
		assertThat(ficha.get("email")).isEqualTo("pedro@gmail.com");
		assertThat(ficha.get("telefono")).isEqualTo("1144443333");
	}

	@Test
	void editarConTextoVacioBorraLosOpcionales() throws Exception {
		Long pedro = insertarCliente(barberiaA, "Pedro", "1144443333");
		jdbc.update("UPDATE clientes SET email = 'pedro@mail.com', notas = 'Degradé' WHERE id = ?", pedro);

		patchCon(tokenA, "/api/v1/clientes/" + pedro, "{\"telefono\":\"\",\"email\":\"  \",\"notas\":\"\"}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.nombre").value("Pedro"));

		Map<String, Object> ficha = jdbc.queryForMap("SELECT * FROM clientes WHERE id = ?", pedro);
		assertThat(ficha.get("telefono")).isNull();
		assertThat(ficha.get("email")).isNull();
		assertThat(ficha.get("notas")).isNull();
	}

	@Test
	void editarInvalidoDa400() throws Exception {
		Long pedro = insertarCliente(barberiaA, "Pedro", null);

		patchCon(tokenA, "/api/v1/clientes/" + pedro, "{\"nombre\":\"\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.nombre").value("Ingresá el nombre del cliente"));
		patchCon(tokenA, "/api/v1/clientes/" + pedro, "{\"nombre\":\"%s\"}".formatted("a".repeat(81)))
				.andExpect(status().isBadRequest());
		patchCon(tokenA, "/api/v1/clientes/" + pedro, "{\"telefono\":\"12\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.telefono").exists());
		patchCon(tokenA, "/api/v1/clientes/" + pedro, "{\"email\":\"pedro@\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.email").exists());

		assertThat(jdbc.queryForObject("SELECT nombre FROM clientes WHERE id = ?", String.class, pedro))
				.isEqualTo("Pedro");
	}

	@Test
	void editarFichaDeOtraBarberiaDa404YNoLaCambia() throws Exception {
		patchCon(tokenA, "/api/v1/clientes/" + fichaB, "{\"nombre\":\"Hackeado\",\"notas\":\"\"}")
				.andExpect(status().isNotFound());

		Map<String, Object> ficha = jdbc.queryForMap("SELECT * FROM clientes WHERE id = ?", fichaB);
		assertThat(ficha.get("nombre")).isEqualTo("Pedro de B");
		assertThat(ficha.get("notas")).isEqualTo("Nota de B");
	}

	@Test
	void editarLaFichaDeUnClienteConCuentaNoCambiaSuUsuario() throws Exception {
		Long usuario = clienteConPerfil("ana@mail.com");
		reservarOk(tokenDe(usuario), LUNES, "10:00");
		Long ficha = contar("SELECT id FROM clientes WHERE usuario_id = ?", usuario);

		patchCon(tokenA, "/api/v1/clientes/" + ficha, """
				{"nombre":"Anita (la de los rulos)","telefono":"1199998888","email":"otra@mail.com","notas":"Rulos"}
				""")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.tieneCuenta").value(true))
				.andExpect(jsonPath("$.nombre").value("Anita (la de los rulos)"));

		Map<String, Object> u = jdbc.queryForMap("SELECT * FROM usuarios WHERE id = ?", usuario);
		assertThat(u.get("email")).isEqualTo("ana@mail.com");
		assertThat(u.get("nombre")).isEqualTo("Ana");
		assertThat(u.get("apellido")).isEqualTo("Gómez");
		assertThat(u.get("telefono")).isEqualTo("1155556666");
		assertThat(contar("SELECT usuario_id FROM clientes WHERE id = ?", ficha)).isEqualTo(usuario);
	}

	// ---- DELETE y reactivar ----

	@Test
	void bajaLogicaYReactivacion() throws Exception {
		Long pedro = insertarCliente(barberiaA, "Pedro", null);
		insertarTurno(barberiaA, pedro, servicioA, LUNES.minusDays(7), "10:00", "10:30", "COMPLETADO", "5000.00");

		deleteCon(tokenA, "/api/v1/clientes/" + pedro).andExpect(status().isNoContent());
		deleteCon(tokenA, "/api/v1/clientes/" + pedro).andExpect(status().isNoContent());

		assertThat(jdbc.queryForObject("SELECT activo FROM clientes WHERE id = ?", Boolean.class, pedro)).isFalse();
		assertThat(contar("SELECT count(*) FROM turnos WHERE cliente_id = ?", pedro)).isOne();
		getCon(tokenA, "/api/v1/clientes/" + pedro)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.activo").value(false))
				.andExpect(jsonPath("$.resumen.turnosCompletados").value(1));

		postCon(tokenA, "/api/v1/clientes/" + pedro + "/reactivar")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.activo").value(true));
		assertThat(jdbc.queryForObject("SELECT activo FROM clientes WHERE id = ?", Boolean.class, pedro)).isTrue();
	}

	@Test
	void bajaYReactivarDeOtraBarberiaDa404() throws Exception {
		deleteCon(tokenA, "/api/v1/clientes/" + fichaB).andExpect(status().isNotFound());
		assertThat(jdbc.queryForObject("SELECT activo FROM clientes WHERE id = ?", Boolean.class, fichaB)).isTrue();

		jdbc.update("UPDATE clientes SET activo = FALSE WHERE id = ?", fichaB);
		postCon(tokenA, "/api/v1/clientes/" + fichaB + "/reactivar").andExpect(status().isNotFound());
		assertThat(jdbc.queryForObject("SELECT activo FROM clientes WHERE id = ?", Boolean.class, fichaB)).isFalse();
	}

	@Test
	void reservarDespuesDeUnaBajaReactivaLaFichaSinPisarNombreNiNotas() throws Exception {
		Long usuario = clienteConPerfil("ana@mail.com");
		String tokenCliente = tokenDe(usuario);
		reservarOk(tokenCliente, LUNES, "10:00");
		Long ficha = contar("SELECT id FROM clientes WHERE usuario_id = ?", usuario);
		patchCon(tokenA, "/api/v1/clientes/" + ficha, "{\"nombre\":\"Anita\",\"notas\":\"Prefiere tijera\"}")
				.andExpect(status().isOk());
		deleteCon(tokenA, "/api/v1/clientes/" + ficha).andExpect(status().isNoContent());

		reservarOk(tokenCliente, LUNES, "11:00");

		assertThat(contar("SELECT count(*) FROM clientes")).isEqualTo(2); // la de B y la de Ana
		Map<String, Object> fila = jdbc.queryForMap("SELECT * FROM clientes WHERE id = ?", ficha);
		assertThat(fila.get("activo")).isEqualTo(true);
		assertThat(fila.get("nombre")).isEqualTo("Anita");
		assertThat(fila.get("notas")).isEqualTo("Prefiere tijera");
		assertThat(contar("SELECT count(*) FROM turnos WHERE cliente_id = ?", ficha)).isEqualTo(2);
	}

	// ---- GET /{id}/turnos ----

	@Test
	void historialOrdenadoPorInicioDescendente() throws Exception {
		Long pedro = insertarCliente(barberiaA, "Pedro", null);
		Long otro = insertarCliente(barberiaA, "Otro", null);
		Long completado = insertarTurno(barberiaA, pedro, servicioA, LUNES.minusDays(7), "10:00", "10:30",
				"COMPLETADO", "4500.00");
		Long cancelado = insertarTurno(barberiaA, pedro, servicioA, LUNES.minusDays(2), "10:00", "10:30", "CANCELADO",
				"5000.00");
		Long confirmado = insertarTurno(barberiaA, pedro, servicioA, MARTES, "10:00", "10:30", "CONFIRMADO", "5000.00");
		insertarTurno(barberiaA, otro, servicioA, MARTES, "11:00", "11:30", "CONFIRMADO", "5000.00");

		getCon(tokenA, "/api/v1/clientes/" + pedro + "/turnos")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElementos").value(3))
				.andExpect(jsonPath("$.contenido[*].id",
						Matchers.contains(confirmado.intValue(), cancelado.intValue(), completado.intValue())))
				.andExpect(jsonPath("$.contenido[0].inicio").value("2026-11-17T10:00:00-03:00"))
				.andExpect(jsonPath("$.contenido[0].fin").value("2026-11-17T10:30:00-03:00"))
				.andExpect(jsonPath("$.contenido[0].estado").value("CONFIRMADO"))
				.andExpect(jsonPath("$.contenido[0].servicio.nombre").value("Corte"))
				.andExpect(jsonPath("$.contenido[0].servicio.duracionMin").value(30))
				.andExpect(jsonPath("$.contenido[0].canceladoPor").doesNotExist())
				.andExpect(jsonPath("$.contenido[1].estado").value("CANCELADO"))
				.andExpect(jsonPath("$.contenido[1].canceladoPor").value("BARBERO"))
				.andExpect(jsonPath("$.contenido[2].precio").value(4500.00));

		getCon(tokenA, "/api/v1/clientes/" + pedro + "/turnos?page=1&size=2")
				.andExpect(jsonPath("$.contenido[*].id", Matchers.contains(completado.intValue())))
				.andExpect(jsonPath("$.totalPaginas").value(2));
	}

	@Test
	void historialConPaginadoInvalidoDa400() throws Exception {
		Long pedro = insertarCliente(barberiaA, "Pedro", null);

		getCon(tokenA, "/api/v1/clientes/" + pedro + "/turnos?page=-1").andExpect(status().isBadRequest());
		getCon(tokenA, "/api/v1/clientes/" + pedro + "/turnos?size=51").andExpect(status().isBadRequest());
	}

	@Test
	void historialDeFichaDeOtraBarberiaDa404() throws Exception {
		Long servicioB = insertarServicio(barberiaB, "Corte B", 30, "3000.00", true);
		insertarTurno(barberiaB, fichaB, servicioB, MARTES, "10:00", "10:30", "CONFIRMADO", "3000.00");

		getCon(tokenA, "/api/v1/clientes/" + fichaB + "/turnos").andExpect(status().isNotFound());
		getCon(tokenB, "/api/v1/clientes/" + fichaB + "/turnos").andExpect(jsonPath("$.totalElementos").value(1));
	}

	@Test
	void unClienteSinRolNoAccedeALaFicha() throws Exception {
		Long pedro = insertarCliente(barberiaA, "Pedro", null);
		String token = tokenDe(clienteConPerfil("ana@mail.com"));

		getCon(token, "/api/v1/clientes/" + pedro).andExpect(status().isForbidden());
		postCon(token, "/api/v1/clientes", "{\"nombre\":\"Juan\"}").andExpect(status().isForbidden());
		patchCon(token, "/api/v1/clientes/" + pedro, "{\"nombre\":\"X\"}").andExpect(status().isForbidden());
		deleteCon(token, "/api/v1/clientes/" + pedro).andExpect(status().isForbidden());
		getCon(token, "/api/v1/clientes/" + pedro + "/turnos").andExpect(status().isForbidden());
	}

}
