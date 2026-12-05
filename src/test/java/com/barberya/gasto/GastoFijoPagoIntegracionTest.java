package com.barberya.gasto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.barberya.RelojDeTest;

/** Pagos de gastos fijos, estado del mes y deshacer un pago. */
class GastoFijoPagoIntegracionTest extends GastoFijoIntegracionBase {

	private static final String NOVIEMBRE = URL + "/mes?anio=2026&mes=11";

	@Autowired
	private RelojDeTest reloj;

	private String token;
	private Long alquiler;

	@BeforeEach
	void barberiaConAlquiler() throws Exception {
		token = duenoConBarberia("a@mail.com", "Barbería A");
		alquiler = crearFijo(token, "Alquiler", "100000", 10);
		creadosHaceTiempo();
	}

	@AfterEach
	void relojReal() {
		reloj.usarReal();
	}

	// Registrar pago

	@Test
	void pagoConMontoYFechaDeLaPlantilla() throws Exception {
		postCon(token, URL + "/" + alquiler + "/pagos", "{\"anio\":2026,\"mes\":11}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").isNumber())
				.andExpect(jsonPath("$.descripcion").value("Alquiler"))
				.andExpect(jsonPath("$.monto").value(100000))
				.andExpect(jsonPath("$.fecha").value("2026-11-10"))
				.andExpect(jsonPath("$.esFijo").value(true))
				.andExpect(jsonPath("$.gastoFijoId").value(alquiler))
				.andExpect(jsonPath("$.categoria").doesNotExist())
				.andExpect(jsonPath("$.proveedor").doesNotExist());

		assertThat(jdbc.queryForMap("SELECT es_fijo, gasto_fijo_id, categoria_id, barberia_id FROM gastos"))
				.containsEntry("es_fijo", true)
				.containsEntry("gasto_fijo_id", alquiler)
				.containsEntry("categoria_id", null)
				.containsEntry("barberia_id", barberiaIdDeSlug("barberia-a"));
	}

	@Test
	void pagoConMontoYFechaPropios() throws Exception {
		postCon(token, URL + "/" + alquiler + "/pagos", """
				{"anio":2026,"mes":2,"monto":105000.5,"fecha":"2026-02-28"}
				""")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.monto").value(105000.5))
				.andExpect(jsonPath("$.fecha").value("2026-02-28"));

		assertThat(jdbc.queryForObject("SELECT monto FROM gastos", BigDecimal.class)).isEqualByComparingTo("105000.50");
		// La plantilla no cambia.
		assertThat(jdbc.queryForObject("SELECT monto FROM gastos_fijos WHERE id = ?", BigDecimal.class, alquiler))
				.isEqualByComparingTo("100000");
	}

	@Test
	void unSoloPagoPorMes() throws Exception {
		pagar(token, alquiler, 2026, 11);

		postCon(token, URL + "/" + alquiler + "/pagos", "{\"anio\":2026,\"mes\":11,\"fecha\":\"2026-11-30\"}")
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.title").value("Gasto fijo ya registrado"))
				.andExpect(jsonPath("$.detail").value("Ese gasto fijo ya está registrado este mes"));
		// Otro mes, y otro fijo el mismo mes, sí.
		pagar(token, alquiler, 2026, 12);
		pagar(token, crearFijo(token, "Luz", "20000", 10), 2026, 11);

		assertThat(jdbc.queryForObject("SELECT count(*) FROM gastos WHERE gasto_fijo_id = ?", Integer.class, alquiler))
				.isEqualTo(2);
	}

	@Test
	void validacionesDelPago() throws Exception {
		Map<String, String> invalidos = Map.of(
				"{\"mes\":11}", "anio",
				"{\"anio\":1999,\"mes\":11}", "anio",
				"{\"anio\":2026}", "mes",
				"{\"anio\":2026,\"mes\":13}", "mes",
				"{\"anio\":2026,\"mes\":11,\"monto\":0}", "monto",
				"{\"anio\":2026,\"mes\":11,\"monto\":10.123}", "monto");
		for (Map.Entry<String, String> caso : invalidos.entrySet()) {
			postCon(token, URL + "/" + alquiler + "/pagos", caso.getKey())
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errores." + caso.getValue()).exists());
		}
		postCon(token, URL + "/" + alquiler + "/pagos", "{\"anio\":2026,\"mes\":11,\"fecha\":\"2026-12-01\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.fecha").value("La fecha tiene que ser del mes que estás pagando"));

		postCon(token, URL + "/999999/pagos", "{\"anio\":2026,\"mes\":11}")
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("No encontramos ese gasto fijo"));
		deleteCon(token, URL + "/" + alquiler).andExpect(status().isNoContent());
		postCon(token, URL + "/" + alquiler + "/pagos", "{\"anio\":2026,\"mes\":11}").andExpect(status().isNotFound());

		assertThat(jdbc.queryForObject("SELECT count(*) FROM gastos", Integer.class)).isZero();
	}

	// Fijos del mes

	@Test
	void fijosDelMesConEstadoYTotales() throws Exception {
		Long luz = crearFijo(token, "Luz", "20000", 5);
		Long viejo = crearFijo(token, "Seguro", "5000", 15);
		crearFijo(token, "Dado de baja sin pago", "999", 1);
		creadosHaceTiempo();
		postCon(token, URL + "/" + alquiler + "/pagos", "{\"anio\":2026,\"mes\":11,\"monto\":110000}")
				.andExpect(status().isCreated());
		Long pagoViejo = pagar(token, viejo, 2026, 11);
		deleteCon(token, URL + "/" + viejo).andExpect(status().isNoContent());
		jdbc.update("UPDATE gastos_fijos SET activo = FALSE WHERE concepto = 'Dado de baja sin pago'");

		getCon(token, NOVIEMBRE)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.anio").value(2026))
				.andExpect(jsonPath("$.mes").value(11))
				.andExpect(jsonPath("$.totalPagado").value(115000))
				.andExpect(jsonPath("$.totalPendiente").value(20000))
				.andExpect(jsonPath("$.fijos[*].concepto", contains("Luz", "Alquiler", "Seguro")))
				.andExpect(jsonPath("$.fijos[0].gastoFijoId").value(luz))
				.andExpect(jsonPath("$.fijos[0].estado").value("PENDIENTE"))
				.andExpect(jsonPath("$.fijos[0].monto").value(20000))
				.andExpect(jsonPath("$.fijos[0].pago").doesNotExist())
				.andExpect(jsonPath("$.fijos[1].estado").value("PAGADO"))
				.andExpect(jsonPath("$.fijos[1].monto").value(100000))
				.andExpect(jsonPath("$.fijos[1].pago.monto").value(110000))
				.andExpect(jsonPath("$.fijos[1].pago.fecha").value("2026-11-10"))
				.andExpect(jsonPath("$.fijos[2].estado").value("PAGADO"))
				.andExpect(jsonPath("$.fijos[2].activo").value(false))
				.andExpect(jsonPath("$.fijos[2].pago.gastoId").value(pagoViejo));

		// En octubre no hay pagos: los activos pendientes, el dado de baja no aparece.
		getCon(token, URL + "/mes?anio=2026&mes=10")
				.andExpect(jsonPath("$.totalPagado").value(0))
				.andExpect(jsonPath("$.totalPendiente").value(120000))
				.andExpect(jsonPath("$.fijos[*].concepto", contains("Luz", "Alquiler")));
	}

	@Test
	void unaPlantillaNoApareceEnLosMesesAnterioresASuCreacion() throws Exception {
		Long luz = crearFijo(token, "Luz", "20000", 5);
		// 01/11 00:00 en Buenos Aires: ya es noviembre, no aparece en octubre.
		jdbc.update("UPDATE gastos_fijos SET creado_en = '2026-11-01T03:00:00Z' WHERE id = ?", luz);
		getCon(token, URL + "/mes?anio=2026&mes=10").andExpect(jsonPath("$.fijos[*].concepto", contains("Alquiler")));
		getCon(token, NOVIEMBRE).andExpect(jsonPath("$.fijos[*].concepto", contains("Luz", "Alquiler")));

		// 31/10 23:59 en Buenos Aires (ya 01/11 en UTC): sí aparece en octubre.
		jdbc.update("UPDATE gastos_fijos SET creado_en = '2026-11-01T02:59:00Z' WHERE id = ?", luz);
		getCon(token, URL + "/mes?anio=2026&mes=10").andExpect(jsonPath("$.fijos[*].concepto", contains("Luz", "Alquiler")));
	}

	@Test
	void sinAnioNiMesEsElMesActualDeLaBarberia() throws Exception {
		// 01/12 02:00 UTC = 30/11 23:00 en Buenos Aires.
		reloj.fijar(Instant.parse("2026-12-01T02:00:00Z"));
		getCon(token, URL + "/mes")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.anio").value(2026))
				.andExpect(jsonPath("$.mes").value(11));

		reloj.fijar(Instant.parse("2026-12-01T03:00:00Z"));
		getCon(token, URL + "/mes").andExpect(jsonPath("$.mes").value(12));
	}

	@Test
	void validacionesDelMes() throws Exception {
		getCon(token, URL + "/mes?anio=2026&mes=13")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.mes").value("El mes tiene que ser entre 1 y 12"));
		getCon(token, URL + "/mes?anio=1999&mes=1")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.anio").exists());
		getCon(token, URL + "/mes?anio=2026")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.mes").value("Mandá el año y el mes juntos"));
		getCon(token, URL + "/mes?anio=2026&mes=nada")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.mes").exists());
	}

	// Deshacer pago

	@Test
	void deshacerVuelveAPendiente() throws Exception {
		Long pago = pagar(token, alquiler, 2026, 11);

		deleteCon(token, URL + "/" + alquiler + "/pagos/" + pago).andExpect(status().isNoContent());

		getCon(token, NOVIEMBRE)
				.andExpect(jsonPath("$.fijos[0].estado").value("PENDIENTE"))
				.andExpect(jsonPath("$.totalPagado").value(0));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM gastos", Integer.class)).isZero();
		deleteCon(token, URL + "/" + alquiler + "/pagos/" + pago)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("No encontramos ese pago"));
		// Se puede volver a pagar.
		pagar(token, alquiler, 2026, 11);
	}

	@Test
	void deshacerAndaConLaPlantillaDadaDeBaja() throws Exception {
		Long pago = pagar(token, alquiler, 2026, 11);
		deleteCon(token, URL + "/" + alquiler).andExpect(status().isNoContent());

		deleteCon(token, URL + "/" + alquiler + "/pagos/" + pago).andExpect(status().isNoContent());
		assertThat(jdbc.queryForObject("SELECT count(*) FROM gastos", Integer.class)).isZero();
	}

	@Test
	void deshacerSoloBorraPagosDeEsaPlantilla() throws Exception {
		Long luz = crearFijo(token, "Luz", "20000", 5);
		Long pagoLuz = pagar(token, luz, 2026, 11);
		Long categoria = jdbc.queryForObject(
				"INSERT INTO categorias_gasto (barberia_id, nombre) VALUES (?, 'Productos') RETURNING id", Long.class,
				barberiaIdDeSlug("barberia-a"));
		Long variable = jdbc.queryForObject("""
				INSERT INTO gastos (barberia_id, categoria_id, descripcion, monto, fecha) VALUES (?, ?, 'Navajas', 10, '2026-11-02')
				RETURNING id
				""", Long.class, barberiaIdDeSlug("barberia-a"), categoria);

		deleteCon(token, URL + "/" + alquiler + "/pagos/" + pagoLuz).andExpect(status().isNotFound());
		deleteCon(token, URL + "/" + alquiler + "/pagos/" + variable).andExpect(status().isNotFound());

		assertThat(jdbc.queryForObject("SELECT count(*) FROM gastos", Integer.class)).isEqualTo(2);
	}

	@Test
	void elListadoDeGastosIncluyeElPago() throws Exception {
		Long pago = pagar(token, alquiler, 2026, 11);

		getCon(token, "/api/v1/gastos?desde=2026-11-01&hasta=2026-11-30")
				.andExpect(jsonPath("$[*].id", contains(pago.intValue())))
				.andExpect(jsonPath("$[0].esFijo").value(true))
				.andExpect(jsonPath("$[0].gastoFijoId").value(alquiler));
		// Pero no se edita ni se borra por ahí.
		patchCon(token, "/api/v1/gastos/" + pago, "{\"monto\":1}").andExpect(status().isNotFound());
		deleteCon(token, "/api/v1/gastos/" + pago).andExpect(status().isNotFound());
	}

	// Aislamiento

	@Test
	void aNoPagaNiDeshaceNiVeLosFijosDeB() throws Exception {
		String tokenB = duenoConBarberia("b@mail.com", "Barbería B");
		Long fijoB = crearFijo(tokenB, "Alquiler B", "500", 3);
		creadosHaceTiempo();
		Long pagoB = pagar(tokenB, fijoB, 2026, 11);
		Long otroFijoB = crearFijo(tokenB, "Luz B", "300", 3);

		postCon(token, URL + "/" + otroFijoB + "/pagos", "{\"anio\":2026,\"mes\":11}")
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("No encontramos ese gasto fijo"));
		deleteCon(token, URL + "/" + fijoB + "/pagos/" + pagoB)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("No encontramos ese pago"));
		// Ni mezclando su plantilla con el pago de B.
		deleteCon(token, URL + "/" + alquiler + "/pagos/" + pagoB).andExpect(status().isNotFound());
		getCon(token, NOVIEMBRE)
				.andExpect(jsonPath("$.fijos[*].concepto", contains("Alquiler")))
				.andExpect(jsonPath("$.totalPagado").value(0));

		assertThat(jdbc.queryForObject("SELECT count(*) FROM gastos WHERE gasto_fijo_id = ?", Integer.class, fijoB))
				.isOne();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM gastos WHERE gasto_fijo_id = ?", Integer.class, otroFijoB))
				.isZero();
	}

	/** Las plantillas se crean con la hora real de la base: se las lleva atrás para que entren en cualquier mes del test. */
	private void creadosHaceTiempo() {
		jdbc.update("UPDATE gastos_fijos SET creado_en = '2020-01-01T00:00:00Z'");
	}

}
