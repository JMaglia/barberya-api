package com.barberya.estadistica;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.barberya.estadistica.EstadisticaRepository.CompletadosPorDia;
import com.barberya.estadistica.dto.EstadisticasMesResponse.DiaSemana;

class EstadisticaServiceTest {

	@Test
	void ticketPromedioRedondeaHalfUpADosDecimales() {
		assertThat(EstadisticaService.ticketPromedio(new BigDecimal("12000.50"), 3)).isEqualByComparingTo("4000.17");
		assertThat(EstadisticaService.ticketPromedio(new BigDecimal("10.00"), 4)).isEqualByComparingTo("2.50");
		// 0.125 → 0.13 con HALF_UP (con HALF_EVEN sería 0.12).
		assertThat(EstadisticaService.ticketPromedio(new BigDecimal("0.25"), 2)).isEqualByComparingTo("0.13");
		assertThat(EstadisticaService.ticketPromedio(new BigDecimal("10.00"), 4).scale()).isEqualTo(2);
	}

	@Test
	void ticketPromedioSinCortesEsNull() {
		assertThat(EstadisticaService.ticketPromedio(new BigDecimal("0.00"), 0)).isNull();
	}

	@Test
	void cortesParaCubrirRedondeaHaciaArriba() {
		assertThat(EstadisticaService.cortesParaCubrir(new BigDecimal("10000.00"), new BigDecimal("5000.00"))).isEqualTo(2L);
		assertThat(EstadisticaService.cortesParaCubrir(new BigDecimal("10000.01"), new BigDecimal("5000.00"))).isEqualTo(3L);
		assertThat(EstadisticaService.cortesParaCubrir(new BigDecimal("12500.50"), new BigDecimal("4000.17"))).isEqualTo(4L);
	}

	@Test
	void cortesParaCubrirSinFijosEsCeroYSinTicketEsNull() {
		assertThat(EstadisticaService.cortesParaCubrir(new BigDecimal("0.00"), new BigDecimal("5000.00"))).isZero();
		assertThat(EstadisticaService.cortesParaCubrir(new BigDecimal("1000.00"), null)).isNull();
		assertThat(EstadisticaService.cortesParaCubrir(new BigDecimal("1000.00"), new BigDecimal("0.00"))).isNull();
	}

	@Test
	void diasDeLaSemanaRellenaLosQueFaltan() {
		List<DiaSemana> dias = EstadisticaService.diasDeLaSemana(List.of(fila(1, 3), fila(6, 2)));

		assertThat(dias).extracting(DiaSemana::diaSemana).containsExactly(0, 1, 2, 3, 4, 5, 6);
		assertThat(dias).extracting(DiaSemana::completados).containsExactly(0L, 3L, 0L, 0L, 0L, 0L, 2L);
	}

	private static CompletadosPorDia fila(int dia, long cantidad) {
		return new CompletadosPorDia() {
			@Override
			public int getDia() {
				return dia;
			}

			@Override
			public long getCantidad() {
				return cantidad;
			}
		};
	}

}
