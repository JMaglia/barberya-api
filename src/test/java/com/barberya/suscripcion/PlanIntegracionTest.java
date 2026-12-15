package com.barberya.suscripcion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import com.barberya.ApiIntegracionTest;
import com.barberya.RelojDeTest;
import com.jayway.jsonpath.JsonPath;

/** Qué puede usar cada plan y la lista de planes. El cambio a Básico va por SQL: todavía no hay endpoint. */
class PlanIntegracionTest extends ApiIntegracionTest {

	private static final String PLANES = "/api/v1/planes";
	private static final String RANGO = "?desde=2026-11-01&hasta=2026-11-30";
	/** Lunes 16/11/2026 09:00 en Buenos Aires: la prueba termina el 30/11. */
	private static final Instant AHORA = Instant.parse("2026-11-16T12:00:00Z");
	private static final Instant VENCIO = Instant.parse("2026-12-01T03:00:00Z");

	@Autowired
	private RelojDeTest reloj;

	@BeforeEach
	void fijarReloj() {
		reloj.fijar(AHORA);
	}

	@AfterEach
	void restaurar() {
		reloj.usarReal();
		// La limpieza común no toca planes.
		jdbc.update("UPDATE planes SET activo = TRUE");
	}

	// --- Bloqueo por plan ---

	@ParameterizedTest(name = "{0} {1}")
	@CsvSource({
			"GET, /api/v1/gastos?desde=2026-11-01&hasta=2026-11-30",
			"POST, /api/v1/gastos",
			"PATCH, /api/v1/gastos/1",
			"DELETE, /api/v1/gastos/1",
			"GET, /api/v1/gastos-fijos",
			"POST, /api/v1/gastos-fijos",
			"PATCH, /api/v1/gastos-fijos/1",
			"DELETE, /api/v1/gastos-fijos/1",
			"GET, /api/v1/gastos-fijos/mes",
			"POST, /api/v1/gastos-fijos/1/pagos",
			"DELETE, /api/v1/gastos-fijos/1/pagos/1",
			"GET, /api/v1/proveedores",
			"POST, /api/v1/proveedores",
			"PATCH, /api/v1/proveedores/1",
			"DELETE, /api/v1/proveedores/1",
			"POST, /api/v1/proveedores/1/reactivar",
			"GET, /api/v1/proveedores/1/gastos",
			"GET, /api/v1/categorias-gasto",
			"POST, /api/v1/categorias-gasto",
			"PATCH, /api/v1/categorias-gasto/1",
			"DELETE, /api/v1/categorias-gasto/1",
			"GET, /api/v1/estadisticas/mes" })
	void basicoRecibe403YVencida402(String metodo, String url) throws Exception {
		String token = duenoConBarberia("a@mail.com", "Barbería A");
		pasarABasico("barberia-a");

		planInsuficiente(pedir(token, metodo, url));

		// Vencida: el 402 va antes que el 403.
		reloj.fijar(VENCIO);
		pedir(token, metodo, url)
				.andExpect(status().isPaymentRequired())
				.andExpect(jsonPath("$.codigo").value("SUSCRIPCION_VENCIDA"));
	}

	@Test
	void basicoNoEscribeNadaAunqueElPedidoSeaValido() throws Exception {
		String token = duenoConBarberia("a@mail.com", "Barbería A");
		Long categoria = jdbc.queryForObject("SELECT id FROM categorias_gasto WHERE nombre = 'Insumos'", Long.class);
		pasarABasico("barberia-a");

		planInsuficiente(postCon(token, "/api/v1/gastos", gasto(categoria)));
		planInsuficiente(postCon(token, "/api/v1/proveedores", "{\"nombre\":\"Navajin\"}"));
		planInsuficiente(deleteCon(token, "/api/v1/categorias-gasto/" + categoria));

		assertThat(contar("gastos")).isZero();
		assertThat(contar("proveedores")).isZero();
		assertThat(contar("categorias_gasto")).isEqualTo(4);
	}

	@Test
	void basicoUsaTodoLoDemas() throws Exception {
		String token = duenoConBarberia("a@mail.com", "Barbería A");
		pasarABasico("barberia-a");

		for (String url : List.of("/api/v1/barberia", "/api/v1/servicios", "/api/v1/horarios", "/api/v1/clientes",
				"/api/v1/agenda?desde=2026-11-16&hasta=2026-11-22", "/api/v1/estadisticas/hoy", "/api/v1/suscripcion",
				PLANES, "/api/v1/me")) {
			getCon(token, url).andExpect(status().isOk());
		}
		postCon(token, "/api/v1/servicios", "{\"nombre\":\"Corte\",\"duracionMin\":30,\"precio\":5000}")
				.andExpect(status().isCreated());
		postCon(token, "/api/v1/clientes", "{\"nombre\":\"Juan\"}").andExpect(status().isCreated());
	}

	@Test
	void proAccedeATodo() throws Exception {
		String token = duenoConBarberia("a@mail.com", "Barbería A");

		Long categoria = id(postCon(token, "/api/v1/categorias-gasto", "{\"nombre\":\"Local\"}"));
		Long proveedor = id(postCon(token, "/api/v1/proveedores", "{\"nombre\":\"Navajin\"}"));
		id(postCon(token, "/api/v1/gastos", gasto(categoria)));
		id(postCon(token, "/api/v1/gastos-fijos", "{\"concepto\":\"Alquiler\",\"monto\":50000,\"diaDelMes\":10}"));

		for (String url : List.of("/api/v1/gastos" + RANGO, "/api/v1/gastos-fijos", "/api/v1/gastos-fijos/mes",
				"/api/v1/proveedores", "/api/v1/proveedores/" + proveedor + "/gastos", "/api/v1/categorias-gasto",
				"/api/v1/estadisticas/mes", "/api/v1/estadisticas/hoy", "/api/v1/servicios", "/api/v1/clientes",
				"/api/v1/suscripcion", PLANES)) {
			getCon(token, url).andExpect(status().isOk());
		}
	}

	@Test
	void elPlanDeUnaBarberiaNoAfectaALaOtra() throws Exception {
		String tokenA = duenoConBarberia("a@mail.com", "Barbería A");
		String tokenB = duenoConBarberia("b@mail.com", "Barbería B");
		pasarABasico("barberia-a");

		getCon(tokenB, "/api/v1/proveedores").andExpect(status().isOk());
		// Un barberiaId del front se ignora: manda el del token.
		planInsuficiente(getCon(tokenA, "/api/v1/proveedores?barberiaId=" + barberiaIdDeSlug("barberia-b")));
		getCon(tokenA, "/api/v1/suscripcion?barberiaId=" + barberiaIdDeSlug("barberia-b"))
				.andExpect(jsonPath("$.codigoPlan").value("BASICO"));
	}

	// --- GET /suscripcion ---

	@Test
	void laSuscripcionBasicaTraeSuCodigoYSusFunciones() throws Exception {
		String token = duenoConBarberia("a@mail.com", "Barbería A");
		pasarABasico("barberia-a");

		getCon(token, "/api/v1/suscripcion")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.plan").value("Básico"))
				.andExpect(jsonPath("$.precioMensual").value(24000.0))
				.andExpect(jsonPath("$.estado").value("PRUEBA"))
				.andExpect(jsonPath("$.codigoPlan").value("BASICO"))
				.andExpect(jsonPath("$.funciones", contains("RESERVAS_ONLINE", "AGENDA", "TURNOS", "CLIENTES")));
	}

	// --- GET /planes ---

	@Test
	void listaLosPlanesDelMasBaratoAlMasCaroAunqueEsteVencida() throws Exception {
		String token = duenoConBarberia("a@mail.com", "Barbería A");
		reloj.fijar(VENCIO);

		getCon(token, PLANES)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(2)))
				.andExpect(jsonPath("$[0].codigo").value("BASICO"))
				.andExpect(jsonPath("$[0].nombre").value("Básico"))
				.andExpect(jsonPath("$[0].precioMensual").value(24000.0))
				.andExpect(jsonPath("$[0].funciones", contains("RESERVAS_ONLINE", "AGENDA", "TURNOS", "CLIENTES")))
				.andExpect(jsonPath("$[1].codigo").value("PRO"))
				.andExpect(jsonPath("$[1].nombre").value("Pro"))
				.andExpect(jsonPath("$[1].precioMensual").value(40000.0))
				.andExpect(jsonPath("$[1].funciones", contains("RESERVAS_ONLINE", "AGENDA", "TURNOS", "CLIENTES",
						"GASTOS", "PROVEEDORES", "CATEGORIAS_GASTO", "ESTADISTICAS_MES")));
	}

	@Test
	void noListaLosInactivos() throws Exception {
		String token = duenoConBarberia("a@mail.com", "Barbería A");
		jdbc.update("UPDATE planes SET activo = FALSE WHERE codigo = 'BASICO'");

		getCon(token, PLANES)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].codigo", contains("PRO")));
	}

	@Test
	void losPlanesSonSoloParaElDueno() throws Exception {
		mvc.perform(get(PLANES)).andExpect(status().isUnauthorized());
		getCon(tokenDe(insertarUsuario("cliente@mail.com")), PLANES).andExpect(status().isForbidden());
	}

	private void pasarABasico(String slug) {
		assertThat(jdbc.update("""
				UPDATE suscripciones SET plan_id = (SELECT id FROM planes WHERE codigo = 'BASICO') WHERE barberia_id = ?
				""", barberiaIdDeSlug(slug))).isEqualTo(1);
	}

	private ResultActions pedir(String token, String metodo, String url) throws Exception {
		return mvc.perform(request(HttpMethod.valueOf(metodo), url)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"));
	}

	private static void planInsuficiente(ResultActions resultado) throws Exception {
		resultado
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.title").value("Plan insuficiente"))
				.andExpect(jsonPath("$.detail").value("Esta función es del plan Pro"))
				.andExpect(jsonPath("$.codigo").value("PLAN_INSUFICIENTE"));
	}

	private static Long id(ResultActions creado) throws Exception {
		String respuesta = creado.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(respuesta, "$.id")).longValue();
	}

	private static String gasto(Long categoriaId) {
		return """
				{"descripcion":"Navajas","monto":15000,"fecha":"2026-11-12","categoriaId":%d}
				""".formatted(categoriaId);
	}

	private int contar(String tabla) {
		return jdbc.queryForObject("SELECT count(*) FROM " + tabla, Integer.class);
	}

}
