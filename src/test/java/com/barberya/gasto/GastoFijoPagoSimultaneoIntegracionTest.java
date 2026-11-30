package com.barberya.gasto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

/**
 * Varias requests pagan a la vez el mismo fijo y mes. Los tests no son @Transactional, así que cada request corre en su
 * propia transacción: sin el bloqueo de la plantilla todas pasarían el chequeo y quedarían pagos duplicados.
 */
class GastoFijoPagoSimultaneoIntegracionTest extends GastoFijoIntegracionBase {

	private static final int REQUESTS = 5;

	@Test
	void pagosSimultaneosDejanUnSoloGasto() throws Exception {
		String token = duenoConBarberia("a@mail.com", "Barbería A");
		Long fijo = crearFijo(token, "Alquiler", "100000", 10);
		String url = URL + "/" + fijo + "/pagos";

		CyclicBarrier largada = new CyclicBarrier(REQUESTS);
		ExecutorService hilos = Executors.newFixedThreadPool(REQUESTS);
		List<Integer> estados = new ArrayList<>();
		try {
			List<Future<Integer>> resultados = new ArrayList<>();
			for (int i = 0; i < REQUESTS; i++) {
				resultados.add(hilos.submit(() -> {
					largada.await(10, TimeUnit.SECONDS);
					return postCon(token, url, "{\"anio\":2026,\"mes\":11}").andReturn().getResponse().getStatus();
				}));
			}
			for (Future<Integer> resultado : resultados) {
				estados.add(resultado.get(30, TimeUnit.SECONDS));
			}
		}
		finally {
			hilos.shutdownNow();
		}

		assertThat(estados).containsOnly(201, 409);
		assertThat(estados).filteredOn(e -> e == 201).hasSize(1);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM gastos WHERE gasto_fijo_id = ?", Integer.class, fijo))
				.isOne();
	}

}
