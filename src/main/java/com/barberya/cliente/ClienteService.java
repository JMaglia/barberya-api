package com.barberya.cliente;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.barberya.barberia.Barberia;
import com.barberya.barberia.BarberiaRepository;
import com.barberya.cliente.dto.ActualizarClienteRequest;
import com.barberya.cliente.dto.ClienteBusquedaResponse;
import com.barberya.cliente.dto.ClienteListadoResponse;
import com.barberya.cliente.dto.CrearClienteRequest;
import com.barberya.cliente.dto.FichaClienteResponse;
import com.barberya.cliente.dto.FichaClienteResponse.ResumenFicha;
import com.barberya.cliente.dto.ResumenTurnosCliente;
import com.barberya.cliente.dto.TurnoHistorialResponse;
import com.barberya.comun.dto.PaginaResponse;
import com.barberya.error.DatosInvalidosException;
import com.barberya.error.RecursoNoEncontradoException;
import com.barberya.turno.CompletadoAutomatico;
import com.barberya.turno.TurnoRepository;

/**
 * Fichas de clientes de la barbería del token. El {@code barberiaId} llega siempre resuelto desde el token. Lo que
 * devuelve visitas, última visita o historial completa antes los turnos vencidos ({@link CompletadoAutomatico}).
 */
@Service
public class ClienteService {

	static final int MINIMO_BUSQUEDA = 2;
	static final int MAXIMO_RESULTADOS = 10;

	private static final Pattern MARCAS = Pattern.compile("\\p{M}");
	/** Lo que alguien escribe al buscar un teléfono: dígitos, espacios, +, guiones y paréntesis. */
	private static final Pattern PARECE_TELEFONO = Pattern.compile("[0-9 +()-]*[0-9][0-9 +()-]*");

	private final ClienteRepository clientes;
	private final TurnoRepository turnos;
	private final BarberiaRepository barberias;
	private final CompletadoAutomatico completadoAutomatico;

	public ClienteService(ClienteRepository clientes, TurnoRepository turnos, BarberiaRepository barberias,
			CompletadoAutomatico completadoAutomatico) {
		this.clientes = clientes;
		this.turnos = turnos;
		this.barberias = barberias;
		this.completadoAutomatico = completadoAutomatico;
	}

	/**
	 * Fichas activas cuyo nombre contenga {@code q} (sin distinguir mayúsculas ni tildes) o, si {@code q} parece un
	 * teléfono, cuyo teléfono contenga esos dígitos sin importar el formato.
	 */
	@Transactional(readOnly = true)
	public List<ClienteBusquedaResponse> buscar(Long barberiaId, String q) {
		String texto = q == null ? "" : q.strip();
		if (texto.length() < MINIMO_BUSQUEDA) {
			throw new DatosInvalidosException("q", "Escribí al menos " + MINIMO_BUSQUEDA + " caracteres para buscar");
		}
		String digitos = PARECE_TELEFONO.matcher(texto).matches() ? texto.replaceAll("[^0-9]", "") : "";
		return clientes.buscar(barberiaId, contiene(normalizar(texto)), digitos.isEmpty() ? "" : contiene(digitos),
				MAXIMO_RESULTADOS).stream()
				.map(ClienteBusquedaResponse::de)
				.toList();
	}

	/** Ficha cargada a mano por el barbero: sin usuario. Los vacíos quedan null y el mail en minúsculas. */
	@Transactional
	public Cliente crearManual(Barberia barberia, String nombre, String telefono, String email) {
		Cliente ficha = new Cliente(barberia, nombre.strip());
		ficha.setTelefono(textoOpcional(telefono));
		String mail = textoOpcional(email);
		ficha.setEmail(mail == null ? null : mail.toLowerCase(Locale.ROOT));
		return clientes.saveAndFlush(ficha);
	}

	/** La ficha de la barbería (404 si no existe o es de otra), reactivada si estaba dada de baja. */
	@Transactional
	public Cliente buscarYReactivar(Long barberiaId, Long clienteId) {
		Cliente ficha = clientes.findByIdAndBarberiaId(clienteId, barberiaId)
				.orElseThrow(() -> new RecursoNoEncontradoException("No encontramos ese cliente"));
		ficha.setActivo(true);
		return ficha;
	}

	/** Fichas activas (o solo las dadas de baja), por nombre sin distinguir mayúsculas. */
	@Transactional
	public PaginaResponse<ClienteListadoResponse> listar(Long barberiaId, boolean activos, int page, int size) {
		completadoAutomatico.completarVencidos(barberiaId);
		ZoneId zona = zonaDe(barberiaId);
		return PaginaResponse.de(clientes.listar(barberiaId, activos, PageRequest.of(page, size))
				.map(f -> new ClienteListadoResponse(f.id(), f.nombre(), f.telefono(), f.usuarioId() != null,
						cantidad(f.completados()), enZona(f.ultimaVisita(), zona))));
	}

	@Transactional
	public FichaClienteResponse ver(Long barberiaId, Long id) {
		completadoAutomatico.completarVencidos(barberiaId);
		return fichaConResumen(buscarFicha(barberiaId, id));
	}

	/** Alta manual: la ficha de {@link #crearManual} más las notas, en la misma transacción. */
	@Transactional
	public FichaClienteResponse crear(Long barberiaId, CrearClienteRequest request) {
		Cliente ficha = crearManual(barberias.getReferenceById(barberiaId), request.nombre(), request.telefono(),
				request.email());
		ficha.setNotas(textoOpcional(request.notas()));
		return fichaConResumen(ficha);
	}

	/** La ficha es del barbero aunque el cliente tenga cuenta: no se toca su usuario. */
	@Transactional
	public FichaClienteResponse actualizar(Long barberiaId, Long id, ActualizarClienteRequest request) {
		completadoAutomatico.completarVencidos(barberiaId);
		Cliente ficha = buscarFicha(barberiaId, id);
		if (request.nombre() != null) {
			ficha.setNombre(request.nombre());
		}
		if (request.telefono() != null) {
			ficha.setTelefono(textoOpcional(request.telefono()));
		}
		if (request.email() != null) {
			String mail = textoOpcional(request.email());
			ficha.setEmail(mail == null ? null : mail.toLowerCase(Locale.ROOT));
		}
		if (request.notas() != null) {
			ficha.setNotas(textoOpcional(request.notas()));
		}
		return fichaConResumen(clientes.saveAndFlush(ficha));
	}

	/** Baja lógica: la ficha y sus turnos quedan; deja de aparecer en el listado y la búsqueda. */
	@Transactional
	public void darDeBaja(Long barberiaId, Long id) {
		buscarFicha(barberiaId, id).setActivo(false);
	}

	@Transactional
	public FichaClienteResponse reactivar(Long barberiaId, Long id) {
		completadoAutomatico.completarVencidos(barberiaId);
		return fichaConResumen(buscarYReactivar(barberiaId, id));
	}

	/** Turnos de la ficha, más recientes primero. */
	@Transactional
	public PaginaResponse<TurnoHistorialResponse> historial(Long barberiaId, Long id, int page, int size) {
		completadoAutomatico.completarVencidos(barberiaId);
		buscarFicha(barberiaId, id);
		ZoneId zona = zonaDe(barberiaId);
		return PaginaResponse.de(turnos.findHistorialDeCliente(barberiaId, id, PageRequest.of(page, size))
				.map(t -> TurnoHistorialResponse.de(t, zona)));
	}

	private Cliente buscarFicha(Long barberiaId, Long id) {
		return clientes.findByIdAndBarberiaId(id, barberiaId)
				.orElseThrow(() -> new RecursoNoEncontradoException("No encontramos ese cliente"));
	}

	private FichaClienteResponse fichaConResumen(Cliente ficha) {
		Long barberiaId = ficha.getBarberia().getId();
		ZoneId zona = zonaDe(barberiaId);
		ResumenTurnosCliente r = turnos.resumenDeCliente(barberiaId, ficha.getId());
		BigDecimal total = r.totalCompletados() == null ? BigDecimal.ZERO : r.totalCompletados();
		ResumenFicha resumen = new ResumenFicha(cantidad(r.completados()), cantidad(r.ausentes()),
				cantidad(r.cancelados()), total.setScale(2, RoundingMode.UNNECESSARY), enZona(r.ultimaVisita(), zona));
		return new FichaClienteResponse(ficha.getId(), ficha.getNombre(), ficha.getTelefono(), ficha.getEmail(),
				ficha.getNotas(), ficha.isActivo(), ficha.getUsuario() != null, enZona(ficha.getCreadoEn(), zona),
				resumen);
	}

	private ZoneId zonaDe(Long barberiaId) {
		Barberia barberia = barberias.findById(barberiaId)
				.orElseThrow(() -> new RecursoNoEncontradoException("No encontramos tu barbería"));
		return ZoneId.of(barberia.getZonaHoraria());
	}

	private static long cantidad(Long valor) {
		return valor == null ? 0 : valor;
	}

	private static OffsetDateTime enZona(Instant instante, ZoneId zona) {
		return instante == null ? null : instante.atZone(zona).toOffsetDateTime();
	}

	/** Minúsculas y sin tildes; tiene que coincidir con el {@code translate} de {@link ClienteRepository#buscar}. */
	static String normalizar(String texto) {
		return MARCAS.matcher(Normalizer.normalize(texto.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)).replaceAll("");
	}

	/** Patrón LIKE "contiene", con los comodines del texto escapados. */
	private static String contiene(String texto) {
		return "%" + texto.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
	}

	private static String textoOpcional(String valor) {
		return valor == null || valor.isBlank() ? null : valor.strip();
	}

}
