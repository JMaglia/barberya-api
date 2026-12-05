package com.barberya.gasto;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.barberya.ApiIntegracionTest;
import com.jayway.jsonpath.JsonPath;

class HistorialProveedorIntegracionTest extends ApiIntegracionTest {

	private String token;
	private Long categoria;
	private Long proveedor;

	@BeforeEach
	void barberiaConProveedor() throws Exception {
		token = duenoConBarberia("a@mail.com", "Barbería A");
		categoria = crearId(token, "/api/v1/categorias-gasto", "{\"nombre\":\"Productos\"}");
		proveedor = crearId(token, "/api/v1/proveedores", "{\"nombre\":\"Distribuidora Sur\"}");
	}

	@Test
	void historialConTotalYCantidadMasRecientesPrimero() throws Exception {
		gasto("Navajas", "1000", "2026-10-05", proveedor, 4);
		gasto("Gel", "2500.50", "2026-11-20", proveedor, null);
		gasto("Peines", "300", "2026-11-20", proveedor, 3);
		gasto("De otro proveedor", "9999", "2026-11-21", crearId(token, "/api/v1/proveedores", "{\"nombre\":\"Otro\"}"),
				null);
		gasto("Sin proveedor", "8888", "2026-11-21", null, null);

		getCon(token, url())
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.proveedor.id").value(proveedor))
				.andExpect(jsonPath("$.proveedor.nombre").value("Distribuidora Sur"))
				.andExpect(jsonPath("$.proveedor.activo").value(true))
				.andExpect(jsonPath("$.totalGastado").value(3800.5))
				.andExpect(jsonPath("$.cantidadCompras").value(3))
				.andExpect(jsonPath("$.gastos[*].descripcion", contains("Peines", "Gel", "Navajas")))
				.andExpect(jsonPath("$.gastos[0].precioUnitario").value(100))
				.andExpect(jsonPath("$.gastos[2].cantidad").value(4));
	}

	@Test
	void filtraPorFechasInclusivas() throws Exception {
		gasto("Septiembre", "100", "2026-09-30", proveedor, null);
		gasto("Octubre", "200", "2026-10-01", proveedor, null);
		gasto("Noviembre", "300", "2026-11-30", proveedor, null);
		gasto("Diciembre", "400", "2026-12-01", proveedor, null);

		getCon(token, url() + "?desde=2026-10-01&hasta=2026-11-30")
				.andExpect(jsonPath("$.gastos[*].descripcion", contains("Noviembre", "Octubre")))
				.andExpect(jsonPath("$.totalGastado").value(500))
				.andExpect(jsonPath("$.cantidadCompras").value(2));
		getCon(token, url() + "?desde=2026-11-01")
				.andExpect(jsonPath("$.gastos[*].descripcion", contains("Diciembre", "Noviembre")));
		getCon(token, url() + "?hasta=2026-09-30")
				.andExpect(jsonPath("$.gastos[*].descripcion", contains("Septiembre")));
	}

	@Test
	void sinComprasDaTotalCero() throws Exception {
		getCon(token, url())
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalGastado").value(0))
				.andExpect(jsonPath("$.cantidadCompras").value(0))
				.andExpect(jsonPath("$.gastos.length()").value(0));
	}

	@Test
	void proveedorDadoDeBajaConservaSuHistorial() throws Exception {
		gasto("Navajas", "1000", "2026-10-05", proveedor, null);
		deleteCon(token, "/api/v1/proveedores/" + proveedor).andExpect(status().isNoContent());

		getCon(token, url())
				.andExpect(jsonPath("$.proveedor.activo").value(false))
				.andExpect(jsonPath("$.cantidadCompras").value(1));
	}

	@Test
	void validaciones() throws Exception {
		getCon(token, url() + "?desde=2026-11-30&hasta=2026-11-01")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.hasta").value("La fecha \"hasta\" no puede ser anterior a \"desde\""));
		getCon(token, url() + "?desde=nada")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores.desde").exists());
		getCon(token, "/api/v1/proveedores/999999/gastos")
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("No encontramos ese proveedor"));
	}

	@Test
	void aNoVeElHistorialDeUnProveedorDeB() throws Exception {
		String tokenB = duenoConBarberia("b@mail.com", "Barbería B");
		Long proveedorB = crearId(tokenB, "/api/v1/proveedores", "{\"nombre\":\"Proveedor B\"}");
		Long categoriaB = crearId(tokenB, "/api/v1/categorias-gasto", "{\"nombre\":\"Insumos B\"}");
		postCon(tokenB, "/api/v1/gastos", """
				{"descripcion":"Compra B","monto":500,"fecha":"2026-11-10","categoriaId":%d,"proveedorId":%d}
				""".formatted(categoriaB, proveedorB)).andExpect(status().isCreated());

		getCon(token, "/api/v1/proveedores/" + proveedorB + "/gastos")
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("No encontramos ese proveedor"));
		getCon(tokenB, "/api/v1/proveedores/" + proveedorB + "/gastos")
				.andExpect(jsonPath("$.cantidadCompras").value(1));
	}

	@Test
	void sinBarberiaNoEntra() throws Exception {
		String sinBarberia = tokenDe(insertarUsuario("c@mail.com"));
		getCon(sinBarberia, url()).andExpect(status().isForbidden());
	}

	private String url() {
		return "/api/v1/proveedores/" + proveedor + "/gastos";
	}

	private void gasto(String descripcion, String monto, String fecha, Long proveedorId, Integer cantidad)
			throws Exception {
		String extra = (proveedorId == null ? "" : ",\"proveedorId\":" + proveedorId)
				+ (cantidad == null ? "" : ",\"cantidad\":" + cantidad);
		postCon(token, "/api/v1/gastos", """
				{"descripcion":"%s","monto":%s,"fecha":"%s","categoriaId":%d%s}
				""".formatted(descripcion, monto, fecha, categoria, extra)).andExpect(status().isCreated());
	}

	private Long crearId(String token, String url, String json) throws Exception {
		String respuesta = postCon(token, url, json)
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(respuesta, "$.id")).longValue();
	}

}
