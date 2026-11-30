package com.barberya.gasto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** ABM de las plantillas de gastos fijos. */
class GastoFijoIntegracionTest extends GastoFijoIntegracionBase {

	private String token;

	@BeforeEach
	void barberia() throws Exception {
		token = duenoConBarberia("a@mail.com", "Barbería A");
	}

	@Test
	void crearYListarPorDiaDelMes() throws Exception {
		postCon(token, URL, """
				{"concepto":"  Alquiler  ","monto":150000.5,"diaDelMes":10}
				""")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").isNumber())
				.andExpect(jsonPath("$.concepto").value("Alquiler"))
				.andExpect(jsonPath("$.monto").value(150000.5))
				.andExpect(jsonPath("$.diaDelMes").value(10))
				.andExpect(jsonPath("$.activo").value(true));
		crearFijo(token, "Luz", "20000", 5);
		crearFijo(token, "Internet", "15000", 28);

		getCon(token, URL)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].concepto", contains("Luz", "Alquiler", "Internet")));

		assertThat(jdbc.queryForObject("SELECT monto FROM gastos_fijos WHERE concepto = 'Alquiler'", BigDecimal.class))
				.isEqualByComparingTo("150000.50");
		assertThat(jdbc.queryForObject("SELECT barberia_id FROM gastos_fijos WHERE concepto = 'Alquiler'", Long.class))
				.isEqualTo(barberiaIdDeSlug("barberia-a"));
	}

	@Test
	void editarCambiaSoloLoQueVieneYNoTocaLosPagos() throws Exception {
		Long id = crearFijo(token, "Alquiler", "100000", 10);
		Long pago = pagar(token, id, 2026, 10);

		patchCon(token, URL + "/" + id, "{\"monto\":120000}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.concepto").value("Alquiler"))
				.andExpect(jsonPath("$.monto").value(120000))
				.andExpect(jsonPath("$.diaDelMes").value(10));
		patchCon(token, URL + "/" + id, "{\"concepto\":\" Alquiler local \",\"diaDelMes\":1}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.concepto").value("Alquiler local"))
				.andExpect(jsonPath("$.diaDelMes").value(1));

		assertThat(jdbc.queryForObject("SELECT monto FROM gastos WHERE id = ?", BigDecimal.class, pago))
				.isEqualByComparingTo("100000");
	}

	@Test
	void bajaLogicaConservaLosPagos() throws Exception {
		Long id = crearFijo(token, "Alquiler", "100000", 10);
		pagar(token, id, 2026, 10);

		deleteCon(token, URL + "/" + id).andExpect(status().isNoContent());

		getCon(token, URL).andExpect(jsonPath("$.length()").value(0));
		assertThat(jdbc.queryForObject("SELECT activo FROM gastos_fijos WHERE id = ?", Boolean.class, id)).isFalse();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM gastos WHERE gasto_fijo_id = ?", Integer.class, id)).isOne();

		// Dado de baja ya no se edita ni se vuelve a dar de baja.
		patchCon(token, URL + "/" + id, "{\"monto\":1}")
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("No encontramos ese gasto fijo"));
		deleteCon(token, URL + "/" + id).andExpect(status().isNotFound());
	}

	@Test
	void validaciones() throws Exception {
		Map<String, String> invalidos = Map.of(
				"{\"monto\":100,\"diaDelMes\":1}", "concepto",
				"{\"concepto\":\"   \",\"monto\":100,\"diaDelMes\":1}", "concepto",
				"{\"concepto\":\"%s\",\"monto\":100,\"diaDelMes\":1}".formatted("x".repeat(201)), "concepto",
				"{\"concepto\":\"Luz\",\"diaDelMes\":1}", "monto",
				"{\"concepto\":\"Luz\",\"monto\":0,\"diaDelMes\":1}", "monto",
				"{\"concepto\":\"Luz\",\"monto\":10.123,\"diaDelMes\":1}", "monto",
				"{\"concepto\":\"Luz\",\"monto\":100}", "diaDelMes",
				"{\"concepto\":\"Luz\",\"monto\":100,\"diaDelMes\":0}", "diaDelMes",
				"{\"concepto\":\"Luz\",\"monto\":100,\"diaDelMes\":29}", "diaDelMes");
		for (Map.Entry<String, String> caso : invalidos.entrySet()) {
			postCon(token, URL, caso.getKey())
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errores." + caso.getValue()).exists());
		}

		Long id = crearFijo(token, "Luz", "100", 1);
		patchCon(token, URL + "/" + id, "{\"concepto\":\"  \"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.concepto").value("Ingresá el concepto"));
		patchCon(token, URL + "/" + id, "{\"monto\":-1}").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.monto").exists());
		patchCon(token, URL + "/" + id, "{\"diaDelMes\":31}").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.diaDelMes").value("El día del mes tiene que ser entre 1 y 28"));

		assertThat(jdbc.queryForObject("SELECT count(*) FROM gastos_fijos", Integer.class)).isOne();
	}

	@Test
	void aNoVeNiTocaLosFijosDeB() throws Exception {
		String tokenB = duenoConBarberia("b@mail.com", "Barbería B");
		Long deB = crearFijo(tokenB, "Alquiler B", "500", 3);
		crearFijo(token, "Alquiler A", "700", 3);

		getCon(token, URL).andExpect(jsonPath("$[*].concepto", contains("Alquiler A")));
		patchCon(token, URL + "/" + deB, "{\"monto\":1}")
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("No encontramos ese gasto fijo"));
		deleteCon(token, URL + "/" + deB).andExpect(status().isNotFound());

		assertThat(jdbc.queryForMap("SELECT monto, activo FROM gastos_fijos WHERE id = ?", deB))
				.containsEntry("activo", true);
		assertThat(jdbc.queryForObject("SELECT monto FROM gastos_fijos WHERE id = ?", BigDecimal.class, deB))
				.isEqualByComparingTo("500");
	}

	@Test
	void sinBarberiaNoEntra() throws Exception {
		String sinBarberia = tokenDe(insertarUsuario("c@mail.com"));

		getCon(sinBarberia, URL).andExpect(status().isForbidden());
		postCon(sinBarberia, URL, "{\"concepto\":\"Luz\",\"monto\":100,\"diaDelMes\":1}").andExpect(status().isForbidden());
		getCon(sinBarberia, URL + "/mes").andExpect(status().isForbidden());
	}

}
