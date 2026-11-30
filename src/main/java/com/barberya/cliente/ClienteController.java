package com.barberya.cliente;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.barberya.auth.UsuarioActual;
import com.barberya.barberia.MiembroActual;
import com.barberya.cliente.dto.ActualizarClienteRequest;
import com.barberya.cliente.dto.ClienteBusquedaResponse;
import com.barberya.cliente.dto.ClienteListadoResponse;
import com.barberya.cliente.dto.CrearClienteRequest;
import com.barberya.cliente.dto.FichaClienteResponse;
import com.barberya.cliente.dto.TurnoHistorialResponse;
import com.barberya.comun.dto.PaginaResponse;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Fichas de clientes de la barbería del token; el rol DUENO lo exige SecurityConfig. */
@Tag(name = "Clientes", description = "Fichas de clientes de la barbería")
@RestController
@RequestMapping("/api/v1/clientes")
public class ClienteController {

	private final ClienteService clienteService;
	private final MiembroActual miembroActual;

	public ClienteController(ClienteService clienteService, MiembroActual miembroActual) {
		this.clienteService = clienteService;
		this.miembroActual = miembroActual;
	}

	/** Hasta 10 fichas activas por nombre o teléfono, ordenadas por nombre. {@code q}: al menos 2 caracteres. */
	@GetMapping("/buscar")
	public List<ClienteBusquedaResponse> buscar(@AuthenticationPrincipal Jwt jwt, @RequestParam String q) {
		miembroActual.obtener(jwt);
		return clienteService.buscar(UsuarioActual.barberiaId(jwt), q);
	}

	/** Fichas por nombre. Por defecto las activas; {@code activos=false}: solo las dadas de baja. */
	@GetMapping
	public PaginaResponse<ClienteListadoResponse> listar(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(defaultValue = "true") boolean activos,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
		miembroActual.obtener(jwt);
		return clienteService.listar(UsuarioActual.barberiaId(jwt), activos, page, size);
	}

	/** Datos, notas y resumen de turnos de la ficha. */
	@GetMapping("/{id}")
	public FichaClienteResponse ver(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		miembroActual.obtener(jwt);
		return clienteService.ver(UsuarioActual.barberiaId(jwt), id);
	}

	/** Alta manual: la ficha queda sin cuenta. */
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public FichaClienteResponse crear(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CrearClienteRequest request) {
		miembroActual.obtener(jwt);
		return clienteService.crear(UsuarioActual.barberiaId(jwt), request);
	}

	/** Edición parcial: null no cambia; un opcional vacío lo borra. No toca la cuenta del cliente. */
	@PatchMapping("/{id}")
	public FichaClienteResponse actualizar(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
			@Valid @RequestBody ActualizarClienteRequest request) {
		miembroActual.obtener(jwt);
		return clienteService.actualizar(UsuarioActual.barberiaId(jwt), id, request);
	}

	/** Baja lógica: la ficha no se borra. */
	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void darDeBaja(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		miembroActual.obtener(jwt);
		clienteService.darDeBaja(UsuarioActual.barberiaId(jwt), id);
	}

	@PostMapping("/{id}/reactivar")
	public FichaClienteResponse reactivar(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		miembroActual.obtener(jwt);
		return clienteService.reactivar(UsuarioActual.barberiaId(jwt), id);
	}

	/** Turnos de la ficha, más recientes primero. */
	@GetMapping("/{id}/turnos")
	public PaginaResponse<TurnoHistorialResponse> historial(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
		miembroActual.obtener(jwt);
		return clienteService.historial(UsuarioActual.barberiaId(jwt), id, page, size);
	}

}
