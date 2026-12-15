package com.barberya.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import com.barberya.IntegracionConLimpiezaTest;
import com.barberya.RelojDeTest;
import com.barberya.auth.DoblesDeTestConfig;
import com.barberya.suscripcion.SuscripcionService;

/**
 * El runner ya corre una vez al levantar el contexto (con la hora real); la limpieza de la base lo borra antes de
 * cada test, y cada test lo vuelve a correr con el reloj fijado.
 */
@ActiveProfiles("demo")
@Import(DoblesDeTestConfig.class)
@ExtendWith(OutputCaptureExtension.class)
class DatosDemoIntegracionTest extends IntegracionConLimpiezaTest {

	/** Miércoles 9/12/2026, 11:00 en Buenos Aires. */
	private static final Instant MIERCOLES_A_LA_MANANA = Instant.parse("2026-12-09T14:00:00Z");
	/** Domingo 13/12/2026, 23:00 en Buenos Aires: hoy no se atiende y no quedan horarios. */
	private static final Instant DOMINGO_A_LA_NOCHE = Instant.parse("2026-12-14T02:00:00Z");

	private static final List<String> TABLAS = List.of("usuarios", "barberias", "miembros_barberia", "suscripciones",
			"servicios", "horarios_atencion", "bloqueos_agenda", "clientes", "turnos", "cobros", "proveedores",
			"categorias_gasto", "gastos", "gastos_fijos");

	@Autowired
	private DatosDemo datosDemo;
	@Autowired
	private RelojDeTest reloj;
	@Autowired
	private PasswordEncoder passwordEncoder;
	@Autowired
	private SuscripcionService suscripcionService;

	@BeforeEach
	void fijarReloj() {
		reloj.fijar(MIERCOLES_A_LA_MANANA);
	}

	@AfterEach
	void soltarReloj() {
		reloj.usarReal();
	}

	@Test
	void cargaLosDatos() {
		cargar();

		Long barberiaId = jdbc.queryForObject("SELECT id FROM barberias WHERE slug = 'demo'", Long.class);
		assertThat(jdbc.queryForObject("SELECT reserva_min_minutos FROM barberias WHERE id = ?", Integer.class,
				barberiaId)).isEqualTo(60);

		Map<String, Object> dueno = jdbc.queryForMap(
				"SELECT u.password_hash, u.email_verificado, m.rol FROM usuarios u "
						+ "JOIN miembros_barberia m ON m.usuario_id = u.id WHERE u.email = ?", DatosDemo.EMAIL_DUENO);
		assertThat(dueno.get("email_verificado")).isEqualTo(true);
		assertThat(dueno.get("rol")).isEqualTo("DUENO");
		assertThat(passwordEncoder.matches(DatosDemo.PASSWORD, (String) dueno.get("password_hash"))).isTrue();

		assertThat(jdbc.queryForObject("SELECT estado FROM suscripciones WHERE barberia_id = ?", String.class,
				barberiaId)).isEqualTo("PRUEBA");
		assertThat(suscripcionService.estaVigente(barberiaId)).isTrue();
		assertThat(jdbc.queryForObject("SELECT p.codigo FROM suscripciones s JOIN planes p ON p.id = s.plan_id "
				+ "WHERE s.barberia_id = ?", String.class, barberiaId)).isEqualTo("PRO");

		assertThat(contar("servicios")).isEqualTo(4);
		assertThat(contar("horarios_atencion")).isEqualTo(12);
		assertThat(contar("bloqueos_agenda")).isEqualTo(1);
		assertThat(contar("clientes")).isEqualTo(7);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM clientes WHERE usuario_id IS NOT NULL", Long.class))
				.isEqualTo(5);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM clientes WHERE notas IS NOT NULL", Long.class))
				.isPositive();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM usuarios WHERE email_verificado AND nombre IS NOT NULL "
				+ "AND telefono IS NOT NULL", Long.class)).isEqualTo(6);

		Instant ahora = MIERCOLES_A_LA_MANANA;
		assertThat(turnos("COMPLETADO", "inicio < ?", ahora)).isPositive();
		assertThat(turnos("AUSENTE", "inicio < ?", ahora)).isPositive();
		assertThat(turnos("CONFIRMADO", "inicio > ?", ahora)).isPositive();
		assertThat(turnos("CANCELADO", "inicio > ?", ahora)).isEqualTo(1);
		assertThat(turnos("COMPLETADO", "inicio > ?", ahora)).isZero();
		assertThat(turnos("CONFIRMADO", "inicio < ?", ahora)).isZero();
		// Hay turnos de hoy: alguno que ya pasó y alguno reservado para más tarde.
		assertThat(turnos("COMPLETADO", "inicio >= ?", Instant.parse("2026-12-09T03:00:00Z"))
				+ turnos("AUSENTE", "inicio >= ?", Instant.parse("2026-12-09T03:00:00Z"))).isPositive();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM turnos WHERE estado = 'CONFIRMADO' AND inicio > ? "
				+ "AND inicio < ?", Long.class, Timestamp.from(ahora),
				Timestamp.from(Instant.parse("2026-12-10T03:00:00Z")))).isPositive();

		// Cada completado tiene su cobro, por el precio del turno; nada más tiene cobro.
		assertThat(contar("cobros")).isEqualTo(turnos("COMPLETADO", "TRUE", null));
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cobros c JOIN turnos t ON t.id = c.turno_id "
				+ "WHERE t.estado = 'COMPLETADO' AND c.monto = t.precio", Long.class)).isEqualTo(contar("cobros"));

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM gastos WHERE NOT es_fijo AND proveedor_id IS NOT NULL",
				Long.class)).isEqualTo(6);
		assertThat(contar("gastos_fijos")).isEqualTo(4);
		// El 9 del mes ya pasó el día 5 (alquiler); los del 10, 15 y 20 quedan pendientes.
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM gastos WHERE es_fijo", Long.class)).isEqualTo(1);
	}

	@Test
	void correrDosVecesNoDuplica(CapturedOutput salida) {
		cargar();
		Map<String, Long> primera = conteos();

		cargar();

		assertThat(conteos()).isEqualTo(primera);
		// Solo ASCII: en Windows la consola puede cambiar las tildes de la salida capturada.
		assertThat(salida).contains("'demo' ya existe, no se carga nada");
	}

	@Test
	void andaUnDomingoALaNoche() {
		reloj.fijar(DOMINGO_A_LA_NOCHE);

		cargar();

		assertThat(turnos("CONFIRMADO", "inicio > ?", DOMINGO_A_LA_NOCHE)).isPositive();
		assertThat(turnos("COMPLETADO", "inicio < ?", DOMINGO_A_LA_NOCHE)).isPositive();
		// Del 1 al 13 ya pasaron los días 5 y 10.
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM gastos WHERE es_fijo", Long.class)).isEqualTo(2);
	}

	@Test
	void elResumenNoLogueaDatosPersonales(CapturedOutput salida) {
		cargar();

		assertThat(salida).contains("Datos demo cargados", "'demo': 7 clientes (5 con cuenta)");
		assertThat(salida).doesNotContain("@barberya.local", "5555-01", DatosDemo.PASSWORD);
	}

	private void cargar() {
		datosDemo.run(new DefaultApplicationArguments());
	}

	private long contar(String tabla) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM " + tabla, Long.class);
	}

	private Map<String, Long> conteos() {
		Map<String, Long> conteos = new LinkedHashMap<>();
		TABLAS.forEach(tabla -> conteos.put(tabla, contar(tabla)));
		return conteos;
	}

	private long turnos(String estado, String condicion, Instant instante) {
		String sql = "SELECT COUNT(*) FROM turnos WHERE estado = ? AND " + condicion;
		return instante == null ? jdbc.queryForObject(sql, Long.class, estado)
				: jdbc.queryForObject(sql, Long.class, estado, Timestamp.from(instante));
	}

}
