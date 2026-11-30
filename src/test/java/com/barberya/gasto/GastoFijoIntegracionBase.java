package com.barberya.gasto;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.barberya.ApiIntegracionTest;
import com.jayway.jsonpath.JsonPath;

/** Helpers de los tests de gastos fijos. */
abstract class GastoFijoIntegracionBase extends ApiIntegracionTest {

	protected static final String URL = "/api/v1/gastos-fijos";

	protected Long crearFijo(String token, String concepto, String monto, int dia) throws Exception {
		String respuesta = postCon(token, URL, """
				{"concepto":"%s","monto":%s,"diaDelMes":%d}
				""".formatted(concepto, monto, dia))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(respuesta, "$.id")).longValue();
	}

	protected Long pagar(String token, Long fijo, int anio, int mes) throws Exception {
		String respuesta = postCon(token, URL + "/" + fijo + "/pagos", """
				{"anio":%d,"mes":%d}
				""".formatted(anio, mes))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(respuesta, "$.id")).longValue();
	}

}
