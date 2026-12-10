package com.barberya.demo;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.barberya.agenda.BloqueoService;
import com.barberya.agenda.HorarioService;
import com.barberya.agenda.dto.CrearBloqueoRequest;
import com.barberya.agenda.dto.FranjaHorariaRequest;
import com.barberya.auth.Usuario;
import com.barberya.auth.UsuarioRepository;
import com.barberya.barberia.Barberia;
import com.barberya.barberia.BarberiaRepository;
import com.barberya.barberia.BarberiaService;
import com.barberya.barberia.MiembroBarberia;
import com.barberya.barberia.MiembroBarberiaRepository;
import com.barberya.barberia.dto.ActualizarBarberiaRequest;
import com.barberya.barberia.dto.CrearBarberiaRequest;
import com.barberya.cliente.Cliente;
import com.barberya.cliente.ClienteRepository;
import com.barberya.cliente.ClienteService;
import com.barberya.cliente.dto.ActualizarClienteRequest;
import com.barberya.cliente.dto.CrearClienteRequest;
import com.barberya.cobro.Cobro;
import com.barberya.cobro.CobroRepository;
import com.barberya.disponibilidad.DisponibilidadService;
import com.barberya.disponibilidad.dto.DiaDisponibleResponse;
import com.barberya.gasto.CategoriaGastoService;
import com.barberya.gasto.GastoFijoService;
import com.barberya.gasto.GastoService;
import com.barberya.gasto.ProveedorService;
import com.barberya.gasto.dto.CategoriaGastoResponse;
import com.barberya.gasto.dto.CrearGastoFijoRequest;
import com.barberya.gasto.dto.CrearGastoRequest;
import com.barberya.gasto.dto.CrearProveedorRequest;
import com.barberya.gasto.dto.RegistrarPagoFijoRequest;
import com.barberya.servicio.Servicio;
import com.barberya.servicio.ServicioRepository;
import com.barberya.servicio.ServicioService;
import com.barberya.servicio.dto.CrearServicioRequest;
import com.barberya.turno.EstadoTurno;
import com.barberya.turno.Turno;
import com.barberya.turno.TurnoManualService;
import com.barberya.turno.TurnoRepository;
import com.barberya.turno.TurnoService;
import com.barberya.turno.dto.CargarTurnoRequest;
import com.barberya.turno.dto.ReservarTurnoRequest;

/**
 * Con el perfil {@code demo} (y nunca junto con {@code prod}) carga en una base vacía una barbería de prueba con
 * servicios, horarios, clientes, turnos y gastos, relativos al "ahora" del {@link Clock}. Si la barbería "demo" ya
 * existe no hace nada. Todo va en una transacción: si algo falla no queda nada a medias.
 * <p>
 * Usa los services para respetar las reglas de negocio. La excepción son los turnos ya pasados:
 * {@link TurnoManualService} no acepta los que empezaron hace más de 24 h, así que se guardan con los repositorios,
 * y acá se repite la regla "COMPLETADO → cobro con el precio del turno".
 */
@Component
@Profile(DatosDemo.PERFIL)
public class DatosDemo implements ApplicationRunner {

	static final String PERFIL = "demo & !prod";
	static final String SLUG = "demo";
	static final String PASSWORD = "demo1234";
	static final String EMAIL_DUENO = "demo@barberya.local";

	private static final Logger log = LoggerFactory.getLogger(DatosDemo.class);

	/** Turnos futuros: de hoy a hoy + este número de días. */
	private static final int DIAS_FUTUROS = 6;
	private static final int TURNOS_FUTUROS_POR_DIA = 3;
	private static final int DIAS_PASADOS = 14;
	/** Inicios de los turnos pasados: dentro del horario, fuera de la pausa y sin pisarse aunque duren 60 min. */
	private static final List<LocalTime> INICIOS_PASADOS = List.of(LocalTime.of(10, 0), LocalTime.of(11, 0),
			LocalTime.of(12, 30), LocalTime.of(15, 0), LocalTime.of(16, 30), LocalTime.of(18, 0), LocalTime.of(19, 0));
	/** Uno de cada tantos turnos pasados queda como "no vino". */
	private static final int CADA_CUANTOS_AUSENTE = 7;

	private final UsuarioRepository usuarios;
	private final PasswordEncoder passwordEncoder;
	private final BarberiaRepository barberias;
	private final BarberiaService barberiaService;
	private final MiembroBarberiaRepository miembros;
	private final ServicioService servicioService;
	private final ServicioRepository servicios;
	private final HorarioService horarioService;
	private final BloqueoService bloqueoService;
	private final ClienteService clienteService;
	private final ClienteRepository clientes;
	private final DisponibilidadService disponibilidadService;
	private final TurnoService turnoService;
	private final TurnoManualService turnoManualService;
	private final TurnoRepository turnos;
	private final CobroRepository cobros;
	private final ProveedorService proveedorService;
	private final CategoriaGastoService categoriaGastoService;
	private final GastoService gastoService;
	private final GastoFijoService gastoFijoService;
	private final Clock reloj;

	public DatosDemo(UsuarioRepository usuarios, PasswordEncoder passwordEncoder, BarberiaRepository barberias,
			BarberiaService barberiaService, MiembroBarberiaRepository miembros, ServicioService servicioService,
			ServicioRepository servicios, HorarioService horarioService, BloqueoService bloqueoService,
			ClienteService clienteService, ClienteRepository clientes, DisponibilidadService disponibilidadService,
			TurnoService turnoService, TurnoManualService turnoManualService, TurnoRepository turnos,
			CobroRepository cobros, ProveedorService proveedorService, CategoriaGastoService categoriaGastoService,
			GastoService gastoService, GastoFijoService gastoFijoService, Clock reloj) {
		this.usuarios = usuarios;
		this.passwordEncoder = passwordEncoder;
		this.barberias = barberias;
		this.barberiaService = barberiaService;
		this.miembros = miembros;
		this.servicioService = servicioService;
		this.servicios = servicios;
		this.horarioService = horarioService;
		this.bloqueoService = bloqueoService;
		this.clienteService = clienteService;
		this.clientes = clientes;
		this.disponibilidadService = disponibilidadService;
		this.turnoService = turnoService;
		this.turnoManualService = turnoManualService;
		this.turnos = turnos;
		this.cobros = cobros;
		this.proveedorService = proveedorService;
		this.categoriaGastoService = categoriaGastoService;
		this.gastoService = gastoService;
		this.gastoFijoService = gastoFijoService;
		this.reloj = reloj;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		if (barberias.existsBySlug(SLUG)) {
			log.info("Datos demo: la barbería '{}' ya existe, no se carga nada", SLUG);
			return;
		}
		new Carga().ejecutar();
	}

	/** El estado de una carga: ids creados y contadores para el resumen. */
	private final class Carga {

		/** Semilla fija: los mismos datos en cada carga (salvo por la fecha). */
		private final Random azar = new Random(42);

		private Barberia barberia;
		private MiembroBarberia miembro;
		private ZoneId zona;
		private Instant ahora;
		private LocalDate hoy;
		private List<Servicio> listaServicios;
		/** Clientes en el orden en que se cargan: primero los que tienen cuenta. */
		private final List<ClienteDemo> listaClientes = new ArrayList<>();

		private int completados;
		private int ausentes;
		private int confirmados;
		private int cancelados;
		private int gastosVariables;
		private int gastosFijos;
		private int fijosPagados;

		void ejecutar() {
			Usuario dueno = crearUsuario(EMAIL_DUENO, "Martín", "Suárez", "11 5555-0100");
			Long barberiaId = barberiaService.crear(dueno.getId(),
					new CrearBarberiaRequest("Barbería Demo", "11 4444-0000", "Av. Corrientes 1234, CABA", SLUG, null))
					.barberia().id();
			barberiaService.actualizar(barberiaId,
					new ActualizarBarberiaRequest(null, null, null, null, null, null, null, 60, null));
			barberia = barberias.findById(barberiaId).orElseThrow();
			miembro = miembros.findFirstByUsuarioIdAndActivoTrue(dueno.getId()).orElseThrow();
			zona = ZoneId.of(barberia.getZonaHoraria());
			ahora = reloj.instant();
			hoy = LocalDate.ofInstant(ahora, zona);

			crearServicios();
			crearHorarios();
			crearBloqueo();
			crearClientes();
			crearTurnosFuturos();
			cargarNotasDeClientesConCuenta();
			crearTurnosPasados();
			crearGastos();

			long conCuenta = listaClientes.stream().filter(c -> c.usuarioId() != null).count();
			log.info("Datos demo cargados en la barbería '{}': {} clientes ({} con cuenta), {} servicios, {} turnos "
					+ "({} completados, {} ausentes, {} confirmados, {} cancelados), {} cobros, {} gastos variables, "
					+ "{} gastos fijos ({} pagados este mes)", SLUG, listaClientes.size(), conCuenta,
					listaServicios.size(), completados + ausentes + confirmados + cancelados, completados, ausentes,
					confirmados, cancelados, completados, gastosVariables, gastosFijos, fijosPagados);
		}

		private void crearServicios() {
			listaServicios = List.of(
					servicio("Corte", "Corte con máquina y tijera", 30, "8000"),
					servicio("Corte + barba", "Corte completo y perfilado de barba", 60, "12000"),
					servicio("Barba", "Perfilado y arreglo de barba", 20, "5000"),
					servicio("Niño", "Corte para menores de 12 años", 30, "6500"));
		}

		private Servicio servicio(String nombre, String descripcion, int duracionMin, String precio) {
			Long id = servicioService.crear(barberia.getId(),
					new CrearServicioRequest(nombre, descripcion, duracionMin, new BigDecimal(precio))).id();
			return servicios.findByIdAndBarberiaId(id, barberia.getId()).orElseThrow();
		}

		/** Lunes a sábado, 10 a 20 con pausa de 14 a 15. */
		private void crearHorarios() {
			List<FranjaHorariaRequest> franjas = new ArrayList<>();
			for (int dia = 1; dia <= 6; dia++) {
				franjas.add(new FranjaHorariaRequest(dia, LocalTime.of(10, 0), LocalTime.of(14, 0)));
				franjas.add(new FranjaHorariaRequest(dia, LocalTime.of(15, 0), LocalTime.of(20, 0)));
			}
			horarioService.reemplazar(miembro.getId(), franjas);
		}

		/** El miércoles de la semana que viene a la tarde. Va antes de los turnos futuros, que así lo respetan. */
		private void crearBloqueo() {
			LocalDate miercoles = hoy.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).plusDays(2);
			bloqueoService.crear(miembro.getId(), new CrearBloqueoRequest(enZona(miercoles, LocalTime.of(15, 0)),
					enZona(miercoles, LocalTime.of(20, 0)), "Trámite personal"));
		}

		private void crearClientes() {
			clienteConCuenta(1, "Lucas", "Fernández", "11 5555-0101", "Degradé, número 1 a los costados");
			clienteConCuenta(2, "Sofía", "Romero", "11 5555-0102", "Trae a su hijo para el corte de niño");
			clienteConCuenta(3, "Diego", "Acosta", "11 5555-0103", null);
			clienteConCuenta(4, "Tomás", "Benítez", "11 5555-0104", "Prefiere tijera, sin máquina");
			clienteConCuenta(5, "Nicolás", "Herrera", "11 5555-0105", null);
			clienteManual(6, "Javier Morales", "11 5555-0106", "Suele venir sin turno los sábados");
			clienteManual(7, "Matías Giménez", "11 5555-0107", "Piel sensible: usar productos neutros");
		}

		/** El usuario ya; la ficha la crea su primera reserva, como pasa con un cliente real. */
		private void clienteConCuenta(int numero, String nombre, String apellido, String celular, String notas) {
			Usuario usuario = crearUsuario(emailCliente(numero), nombre, apellido, celular);
			listaClientes.add(new ClienteDemo(usuario.getId(), notas));
		}

		/** Ficha cargada a mano por el barbero, sin cuenta. */
		private void clienteManual(int numero, String nombre, String celular, String notas) {
			Long fichaId = clienteService.crear(barberia.getId(),
					new CrearClienteRequest(nombre, celular, emailCliente(numero), notas)).id();
			ClienteDemo cliente = new ClienteDemo(null, notas);
			cliente.fichaId = fichaId;
			listaClientes.add(cliente);
		}

		/**
		 * Los inicios salen del cálculo de horarios libres, así respetan horario, anticipación mínima y bloqueo. Los
		 * clientes con cuenta reservan como desde el link; las fichas manuales las carga el barbero. El último turno
		 * reservado por un cliente con cuenta lo cancela el barbero.
		 */
		private void crearTurnosFuturos() {
			int siguiente = 0;
			Long ultimoReservado = null;
			for (int d = 0; d <= DIAS_FUTUROS; d++) {
				LocalDate fecha = hoy.plusDays(d);
				for (int k = 0; k < TURNOS_FUTUROS_POR_DIA; k++) {
					Servicio servicio = servicioAlAzar();
					List<OffsetDateTime> libres = libres(servicio, fecha);
					if (libres.isEmpty()) {
						continue;
					}
					// Repartidos en el día: cerca del principio, del medio y del final de lo que queda libre.
					OffsetDateTime inicio = libres.get((2 * k + 1) * libres.size() / (2 * TURNOS_FUTUROS_POR_DIA));
					ClienteDemo cliente = listaClientes.get(siguiente++ % listaClientes.size());
					if (cliente.usuarioId() != null) {
						ultimoReservado = turnoService.reservar(cliente.usuarioId(), SLUG,
								new ReservarTurnoRequest(servicio.getId(), inicio)).id();
						if (cliente.fichaId == null) {
							cliente.fichaId = clientes.findParaReservar(barberia.getId(), cliente.usuarioId())
									.map(Cliente::getId).orElseThrow();
						}
					}
					else {
						turnoManualService.cargar(barberia.getId(), miembro.getId(),
								new CargarTurnoRequest(servicio.getId(), inicio, cliente.fichaId, null, null));
					}
					confirmados++;
				}
			}
			if (ultimoReservado != null) {
				turnoService.cancelarComoBarbero(barberia.getId(), ultimoReservado);
				confirmados--;
				cancelados++;
			}
		}

		private List<OffsetDateTime> libres(Servicio servicio, LocalDate fecha) {
			return disponibilidadService.listar(SLUG, servicio.getId(), fecha, fecha).dias().stream()
					.map(DiaDisponibleResponse::horarios)
					.findFirst()
					.orElse(List.of());
		}

		/** Las notas de la ficha son del barbero: se cargan cuando la ficha ya existe. */
		private void cargarNotasDeClientesConCuenta() {
			for (ClienteDemo cliente : listaClientes) {
				if (cliente.usuarioId() != null && cliente.fichaId != null && cliente.notas() != null) {
					clienteService.actualizar(barberia.getId(), cliente.fichaId,
							new ActualizarClienteRequest(null, null, null, cliente.notas()));
				}
			}
		}

		/**
		 * Últimos días de lunes a sábado, más los de hoy que ya terminaron. Se guardan con los repositorios (ver la
		 * nota de la clase). No pisan a los futuros: esos empiezan después de ahora + la anticipación mínima.
		 */
		private void crearTurnosPasados() {
			List<ClienteDemo> conFicha = listaClientes.stream().filter(c -> c.fichaId != null).toList();
			if (conFicha.isEmpty()) {
				return;
			}
			int n = 0;
			for (int d = DIAS_PASADOS; d >= 0; d--) {
				LocalDate fecha = hoy.minusDays(d);
				if (fecha.getDayOfWeek() == DayOfWeek.SUNDAY) {
					continue;
				}
				for (int j = 0; j < INICIOS_PASADOS.size(); j++) {
					// 3 o 4 turnos por día, alternando qué horarios se usan.
					if ((j + d) % 2 != 0) {
						continue;
					}
					Servicio servicio = servicioAlAzar();
					Instant inicio = enZona(fecha, INICIOS_PASADOS.get(j)).toInstant();
					Instant fin = inicio.plus(Duration.ofMinutes(servicio.getDuracionMin()));
					if (fin.isAfter(ahora)) {
						continue;
					}
					Cliente ficha = clientes.getReferenceById(conFicha.get(n % conFicha.size()).fichaId);
					Turno turno = new Turno(barberia, miembro, ficha, servicio, inicio, fin, servicio.getPrecio());
					boolean ausente = n % CADA_CUANTOS_AUSENTE == CADA_CUANTOS_AUSENTE / 2;
					turno.setEstado(ausente ? EstadoTurno.AUSENTE : EstadoTurno.COMPLETADO);
					turno = turnos.save(turno);
					if (ausente) {
						ausentes++;
					}
					else {
						Cobro cobro = new Cobro(barberia, turno.getPrecio(), fin);
						cobro.setTurno(turno);
						cobros.save(cobro);
						completados++;
					}
					n++;
				}
			}
			turnos.flush();
		}

		private void crearGastos() {
			Long barberiaId = barberia.getId();
			Long insumosProv = proveedorService.crear(barberiaId, new CrearProveedorRequest("Distribuidora Filo",
					"Insumos de barbería", "11 4000-1001", "ventas@filo.local", "Entrega los martes")).id();
			Long limpiezaProv = proveedorService.crear(barberiaId, new CrearProveedorRequest("Limpieza Total",
					"Artículos de limpieza", "11 4000-1002", null, null)).id();
			Long ferreteriaProv = proveedorService.crear(barberiaId, new CrearProveedorRequest("Ferretería El Tornillo",
					"Ferretería", "11 4000-1003", null, null)).id();

			Map<String, Long> categorias = categoriaGastoService.listar(barberiaId).stream()
					.collect(Collectors.toMap(CategoriaGastoResponse::nombre, CategoriaGastoResponse::id));
			LocalDate inicioMes = hoy.withDayOfMonth(1);
			variable(inicioMes, 0, "Hojas de afeitar x100", "9500", categorias.get("Insumos"), insumosProv, 1);
			variable(inicioMes, 1, "Cera para peinar", "4200", categorias.get("Insumos"), insumosProv, 6);
			variable(inicioMes, 3, "Lavandina y desinfectante", "3800", categorias.get("Limpieza"), limpiezaProv, null);
			variable(inicioMes, 6, "Toallas descartables", "6100", categorias.get("Limpieza"), limpiezaProv, 2);
			variable(inicioMes, 9, "Peine de carbono", "2500", categorias.get("Herramientas"), insumosProv, 3);
			variable(inicioMes, 12, "Alargue y lamparita", "5300", categorias.get("Herramientas"), ferreteriaProv, null);

			fijo("Alquiler del local", "350000", 5);
			fijo("Luz", "42000", 10);
			fijo("Internet", "18000", 15);
			fijo("Monotributo", "38000", 20);
		}

		/** Con fecha a {@code dias} del 1° del mes, pero nunca después de hoy. */
		private void variable(LocalDate inicioMes, int dias, String descripcion, String monto, Long categoriaId,
				Long proveedorId, Integer cantidad) {
			LocalDate fecha = inicioMes.plusDays(dias);
			gastoService.crear(barberia.getId(), new CrearGastoRequest(descripcion, new BigDecimal(monto),
					fecha.isAfter(hoy) ? hoy : fecha, categoriaId, proveedorId, cantidad));
			gastosVariables++;
		}

		/** Pagado este mes si su día ya pasó; si no, queda pendiente. */
		private void fijo(String concepto, String monto, int diaDelMes) {
			Long id = gastoFijoService.crear(barberia.getId(),
					new CrearGastoFijoRequest(concepto, new BigDecimal(monto), diaDelMes)).id();
			gastosFijos++;
			if (diaDelMes <= hoy.getDayOfMonth()) {
				gastoFijoService.registrarPago(barberia.getId(), id,
						new RegistrarPagoFijoRequest(hoy.getYear(), hoy.getMonthValue(), null, null));
				fijosPagados++;
			}
		}

		private Usuario crearUsuario(String email, String nombre, String apellido, String celular) {
			Usuario usuario = new Usuario(email, nombre);
			usuario.setApellido(apellido);
			usuario.setTelefono(celular);
			usuario.setPasswordHash(passwordEncoder.encode(PASSWORD));
			usuario.setEmailVerificado(true);
			return usuarios.saveAndFlush(usuario);
		}

		private Servicio servicioAlAzar() {
			return listaServicios.get(azar.nextInt(listaServicios.size()));
		}

		private OffsetDateTime enZona(LocalDate fecha, LocalTime hora) {
			return fecha.atTime(hora).atZone(zona).toOffsetDateTime();
		}

	}

	static String emailCliente(int numero) {
		return "cliente" + numero + "@barberya.local";
	}

	/** {@code usuarioId} null = ficha manual. {@code fichaId} se completa cuando la ficha existe. */
	private static final class ClienteDemo {

		private final Long usuarioId;
		private final String notas;
		private Long fichaId;

		ClienteDemo(Long usuarioId, String notas) {
			this.usuarioId = usuarioId;
			this.notas = notas;
		}

		Long usuarioId() {
			return usuarioId;
		}

		String notas() {
			return notas;
		}

	}

}
