package com.barberya.suscripcion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import com.barberya.ApiIntegracionTest;
import com.barberya.RelojDeTest;

class SuscripcionIntegracionTest extends ApiIntegracionTest {

	private static final String URL = "/api/v1/suscripcion";
	private static final String VENCIDA = "Tu suscripción venció. Renovala para seguir usando BarberYA";
	/** Lunes 16/11/2026 09:00 en Buenos Aires: la prueba va del 16/11 al 30/11 inclusive. */
	private static final Instant AHORA = Instant.parse("2026-11-16T12:00:00Z");
	private static final LocalDate FIN_PRUEBA = LocalDate.of(2026, 11, 30);
	/** 01/12 00:00 en Buenos Aires: el primer instante sin acceso. */
	private static final Instant VENCIO = Instant.parse("2026-12-01T03:00:00Z");

	@Autowired
	private RelojDeTest reloj;
	@Autowired
	private SuscripcionService suscripcionService;

	@BeforeEach
	void fijarReloj() {
		reloj.fijar(AHORA);
	}

	@AfterEach
	void relojReal() {
		reloj.usarReal();
	}

	// --- Alta con la barbería ---

	@Test
	void crearLaBarberiaArrancaLaPruebaDe14DiasEnProYCreaLasCategoriasPorDefecto() throws Exception {
		duenoConBarberia("a@mail.com", "Barbería A");
		Long barberia = barberiaIdDeSlug("barberia-a");

		Map<String, Object> fila = jdbc.queryForMap("""
				SELECT p.codigo AS plan, s.estado, s.fecha_inicio, s.fecha_fin, s.proximo_cobro, s.mp_preapproval_id
				FROM suscripciones s JOIN planes p ON p.id = s.plan_id WHERE s.barberia_id = ?
				""", barberia);
		assertThat(fila)
				.containsEntry("plan", "PRO")
				.containsEntry("estado", "PRUEBA")
				.containsEntry("fecha_inicio", java.sql.Date.valueOf("2026-11-16"))
				.containsEntry("fecha_fin", java.sql.Date.valueOf("2026-11-30"))
				.containsEntry("proximo_cobro", null)
				.containsEntry("mp_preapproval_id", null);
		assertThat(jdbc.queryForList("SELECT nombre FROM categorias_gasto WHERE barberia_id = ? ORDER BY nombre",
				String.class, barberia)).containsExactly("Herramientas", "Insumos", "Limpieza", "Otros");
	}

	@Test
	void laFechaDeInicioEsLaDeLaZonaDeLaBarberia() throws Exception {
		// 01/12 02:00 UTC = 30/11 23:00 en Buenos Aires.
		reloj.fijar(Instant.parse("2026-12-01T02:00:00Z"));
		duenoConBarberia("a@mail.com", "Barbería A");

		assertThat(jdbc.queryForMap("SELECT fecha_inicio::text AS inicio, fecha_fin::text AS fin FROM suscripciones"))
				.containsEntry("inicio", "2026-11-30")
				.containsEntry("fin", "2026-12-14");
	}

	@Test
	void laV2CargaLosPlanesBasicoYPro() {
		assertThat(jdbc.queryForList(
				"SELECT codigo, nombre, precio_mensual, max_barberos, activo FROM planes ORDER BY precio_mensual"))
				.containsExactly(
						Map.of("codigo", "BASICO", "nombre", "Básico", "precio_mensual", new BigDecimal("24000.00"),
								"max_barberos", 1, "activo", true),
						Map.of("codigo", "PRO", "nombre", "Pro", "precio_mensual", new BigDecimal("40000.00"),
								"max_barberos", 1, "activo", true));
	}

	// --- GET /suscripcion ---

	@Test
	void devuelvePlanPrecioEstadoYDiasRestantes() throws Exception {
		String token = duenoConBarberia("a@mail.com", "Barbería A");

		getCon(token, URL)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.plan").value("Pro"))
				.andExpect(jsonPath("$.precioMensual").value(40000.0))
				.andExpect(jsonPath("$.codigoPlan").value("PRO"))
				.andExpect(jsonPath("$.funciones", contains("RESERVAS_ONLINE", "AGENDA", "TURNOS", "CLIENTES", "GASTOS",
						"PROVEEDORES", "CATEGORIAS_GASTO", "ESTADISTICAS_MES")))
				.andExpect(jsonPath("$.estado").value("PRUEBA"))
				.andExpect(jsonPath("$.fechaFin").value("2026-11-30"))
				.andExpect(jsonPath("$.diasRestantes").value(14))
				.andExpect(jsonPath("$.zonaHoraria").value("America/Argentina/Buenos_Aires"));

		reloj.fijar(AHORA.plusSeconds(10 * 86400));
		getCon(token, URL).andExpect(jsonPath("$.diasRestantes").value(4));

		// El último día todavía tiene acceso, con 0 días restantes.
		reloj.fijar(VENCIO.minusSeconds(1));
		getCon(token, URL)
				.andExpect(jsonPath("$.estado").value("PRUEBA"))
				.andExpect(jsonPath("$.diasRestantes").value(0));
		getCon(token, "/api/v1/servicios").andExpect(status().isOk());
	}

	@Test
	void sinTokenDa401YSinBarberiaDa403() throws Exception {
		mvc.perform(get(URL)).andExpect(status().isUnauthorized());
		getCon(tokenDe(insertarUsuario("cliente@mail.com")), URL)
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.detail").value("Primero creá tu barbería"));
	}

	// --- Vencida ---

	@Test
	void vencidaBloqueaLosEndpointsDelBarberoYDejaLosPermitidos() throws Exception {
		String token = duenoConBarberia("a@mail.com", "Barbería A");
		reloj.fijar(VENCIO);

		for (String url : new String[] { "/api/v1/servicios", "/api/v1/barberia", "/api/v1/gastos",
				"/api/v1/agenda?desde=2026-12-14&hasta=2026-12-20", "/api/v1/estadisticas/hoy", "/api/v1/clientes" }) {
			bloqueada(getCon(token, url));
		}
		bloqueada(postCon(token, "/api/v1/servicios", "{\"nombre\":\"Corte\",\"duracionMin\":30,\"precio\":5000}"));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM servicios", Integer.class)).isZero();

		getCon(token, URL)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.estado").value("VENCIDA"))
				.andExpect(jsonPath("$.fechaFin").value(FIN_PRUEBA.toString()))
				.andExpect(jsonPath("$.diasRestantes").value(0));
		getCon(token, "/api/v1/me").andExpect(status().isOk());
		getCon(token, "/api/v1/mis-turnos").andExpect(status().isOk());
		mvc.perform(get("/api/v1/public/barberias/barberia-a")).andExpect(status().isOk());
		mvc.perform(get("/api/v1/public/barberias/barberia-a/servicios")).andExpect(status().isOk());
		mvc.perform(get("/api/v1/public/barberias/barberia-a/horarios")).andExpect(status().isOk());
		getCon(token, "/v3/api-docs").andExpect(status().isOk());
	}

	@Test
	void unaBarberiaSinSuscripcionQuedaBloqueada() throws Exception {
		String token = duenoConBarberia("a@mail.com", "Barbería A");
		jdbc.update("DELETE FROM suscripciones");

		bloqueada(getCon(token, "/api/v1/servicios"));
		getCon(token, URL).andExpect(status().isNotFound());
	}

	@Test
	void elLinkPublicoDeUnaVencidaSeVePeroNoTomaReservas() throws Exception {
		String tokenA = duenoConBarberia("a@mail.com", "Barbería A");
		Long servicio = servicioConHorario(tokenA);
		String cliente = clienteConPerfil("cliente@mail.com");
		reloj.fijar(VENCIO);

		mvc.perform(get("/api/v1/public/barberias/barberia-a/disponibilidad?servicioId=" + servicio
				+ "&desde=2026-12-21&hasta=2026-12-21"))
				.andExpect(status().isPaymentRequired())
				.andExpect(jsonPath("$.detail").value("Esta barbería no está tomando reservas online"))
				.andExpect(jsonPath("$.codigo").value("RESERVAS_SUSPENDIDAS"));
		postCon(cliente, "/api/v1/barberias/barberia-a/turnos", """
				{"servicioId":%d,"inicio":"2026-12-21T10:00:00-03:00"}
				""".formatted(servicio))
				.andExpect(status().isPaymentRequired())
				.andExpect(jsonPath("$.codigo").value("RESERVAS_SUSPENDIDAS"));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM turnos", Integer.class)).isZero();
		mvc.perform(get("/api/v1/public/barberias/barberia-a")).andExpect(status().isOk());
		// Un slug que no existe sigue dando 404.
		mvc.perform(get("/api/v1/public/barberias/no-existe/disponibilidad?servicioId=1&desde=2026-12-21&hasta=2026-12-21"))
				.andExpect(status().isNotFound());
	}

	// --- Aislamiento ---

	@Test
	void laVencidaDeAnoAfectaABNiDejaVerSuSuscripcion() throws Exception {
		String tokenA = duenoConBarberia("a@mail.com", "Barbería A");
		reloj.fijar(AHORA.plusSeconds(7 * 86400));
		String tokenB = duenoConBarberia("b@mail.com", "Barbería B");
		Long servicioB = servicioConHorario(tokenB);
		reloj.fijar(VENCIO);

		bloqueada(getCon(tokenA, "/api/v1/servicios"));
		getCon(tokenB, "/api/v1/servicios").andExpect(status().isOk());
		getCon(tokenB, URL)
				.andExpect(jsonPath("$.estado").value("PRUEBA"))
				.andExpect(jsonPath("$.fechaFin").value("2026-12-07"));
		// Un barberiaId del front se ignora: cada uno ve la suya.
		getCon(tokenA, URL + "?barberiaId=" + barberiaIdDeSlug("barberia-b"))
				.andExpect(jsonPath("$.estado").value("VENCIDA"))
				.andExpect(jsonPath("$.fechaFin").value(FIN_PRUEBA.toString()));

		// El dueño de la vencida sigue pudiendo reservar como cliente en otra barbería vigente.
		jdbc.update("UPDATE usuarios SET apellido = 'Gómez', telefono = '1155556666' WHERE email = 'a@mail.com'");
		postCon(tokenA, "/api/v1/barberias/barberia-b/turnos", """
				{"servicioId":%d,"inicio":"2026-12-21T10:00:00-03:00"}
				""".formatted(servicioB)).andExpect(status().isCreated());
	}

	@Test
	void queBEsteVencidaNoBloqueaA() throws Exception {
		String tokenA = duenoConBarberia("a@mail.com", "Barbería A");
		String tokenB = duenoConBarberia("b@mail.com", "Barbería B");
		jdbc.update("UPDATE suscripciones SET fecha_fin = '2026-11-15' WHERE barberia_id = ?", barberiaIdDeSlug("barberia-b"));

		bloqueada(getCon(tokenB, "/api/v1/servicios"));
		getCon(tokenA, "/api/v1/servicios").andExpect(status().isOk());
		getCon(tokenA, URL).andExpect(jsonPath("$.estado").value("PRUEBA"));
	}

	// --- Tarea de vencimiento ---

	@Test
	void vencerAtrasadasMarcaSoloLasVencidasSegunLaZonaDeCadaBarberia() throws Exception {
		duenoConBarberia("a@mail.com", "Barbería A");
		duenoConBarberia("b@mail.com", "Barbería B");
		duenoConBarberia("c@mail.com", "Barbería C");
		Long a = barberiaIdDeSlug("barberia-a");
		Long b = barberiaIdDeSlug("barberia-b");
		Long c = barberiaIdDeSlug("barberia-c");
		jdbc.update("UPDATE suscripciones SET fecha_fin = '2026-12-10'");
		jdbc.update("UPDATE barberias SET zona_horaria = 'Pacific/Auckland' WHERE id = ?", b);
		jdbc.update("UPDATE suscripciones SET estado = 'CANCELADA' WHERE barberia_id = ?", c);
		// 10/12 12:00 UTC: en Buenos Aires sigue siendo el 10/12; en Auckland ya es el 11/12.
		reloj.fijar(Instant.parse("2026-12-10T12:00:00Z"));

		assertThat(suscripcionService.vencerAtrasadas()).isEqualTo(1);

		assertThat(estadoDe(a)).isEqualTo("PRUEBA");
		assertThat(estadoDe(b)).isEqualTo("VENCIDA");
		assertThat(estadoDe(c)).isEqualTo("CANCELADA");

		reloj.fijar(Instant.parse("2026-12-11T03:00:00Z"));
		assertThat(suscripcionService.vencerAtrasadas()).isEqualTo(1);
		assertThat(estadoDe(a)).isEqualTo("VENCIDA");
	}

	private String estadoDe(Long barberiaId) {
		return jdbc.queryForObject("SELECT estado FROM suscripciones WHERE barberia_id = ?", String.class, barberiaId);
	}

	private static void bloqueada(ResultActions resultado) throws Exception {
		resultado
				.andExpect(status().isPaymentRequired())
				.andExpect(jsonPath("$.title").value("Suscripción vencida"))
				.andExpect(jsonPath("$.detail").value(VENCIDA))
				.andExpect(jsonPath("$.codigo").value("SUSCRIPCION_VENCIDA"));
	}

	/** Lunes de 09:00 a 13:00 y un servicio de 30 minutos; devuelve el id del servicio. */
	private Long servicioConHorario(String token) throws Exception {
		putCon(token, "/api/v1/horarios", """
				[{"diaSemana":1,"horaInicio":"09:00","horaFin":"13:00"}]
				""").andExpect(status().isOk());
		String respuesta = postCon(token, "/api/v1/servicios", "{\"nombre\":\"Corte\",\"duracionMin\":30,\"precio\":5000}")
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return ((Number) com.jayway.jsonpath.JsonPath.read(respuesta, "$.id")).longValue();
	}

	private String clienteConPerfil(String email) {
		Long id = insertarUsuario(email);
		jdbc.update("UPDATE usuarios SET apellido = 'Gómez', telefono = '1155556666' WHERE id = ?", id);
		return tokenDe(id);
	}

}
