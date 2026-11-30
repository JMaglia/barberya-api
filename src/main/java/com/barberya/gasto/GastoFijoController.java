package com.barberya.gasto;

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
import com.barberya.gasto.dto.ActualizarGastoFijoRequest;
import com.barberya.gasto.dto.CrearGastoFijoRequest;
import com.barberya.gasto.dto.FijosDelMesResponse;
import com.barberya.gasto.dto.GastoFijoResponse;
import com.barberya.gasto.dto.GastoResponse;
import com.barberya.gasto.dto.RegistrarPagoFijoRequest;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Gastos fijos de la barbería del token: plantillas, estado del mes y pagos. Los permisos están en SecurityConfig. */
@Tag(name = "Gastos fijos", description = "Plantillas de gastos mensuales, pendientes del mes y registro de pagos")
@RestController
@RequestMapping("/api/v1/gastos-fijos")
public class GastoFijoController {

	private final GastoFijoService gastoFijoService;

	public GastoFijoController(GastoFijoService gastoFijoService) {
		this.gastoFijoService = gastoFijoService;
	}

	/** Plantillas activas, por día del mes. Sin paginar. */
	@GetMapping
	public List<GastoFijoResponse> listar(@AuthenticationPrincipal Jwt jwt) {
		return gastoFijoService.listar(UsuarioActual.barberiaId(jwt));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public GastoFijoResponse crear(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CrearGastoFijoRequest request) {
		return gastoFijoService.crear(UsuarioActual.barberiaId(jwt), request);
	}

	@PatchMapping("/{id}")
	public GastoFijoResponse actualizar(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
			@Valid @RequestBody ActualizarGastoFijoRequest request) {
		return gastoFijoService.actualizar(UsuarioActual.barberiaId(jwt), id, request);
	}

	/** Baja lógica: los pagos ya registrados quedan. */
	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void darDeBaja(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		gastoFijoService.darDeBaja(UsuarioActual.barberiaId(jwt), id);
	}

	/** Cada fijo con su estado (PAGADO / PENDIENTE) y los totales. Sin año y mes: el mes actual de la barbería. */
	@GetMapping("/mes")
	public FijosDelMesResponse delMes(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) @Min(value = 2000, message = "El año tiene que ser entre 2000 y 2100")
			@Max(value = 2100, message = "El año tiene que ser entre 2000 y 2100") Integer anio,
			@RequestParam(required = false) @Min(value = 1, message = "El mes tiene que ser entre 1 y 12")
			@Max(value = 12, message = "El mes tiene que ser entre 1 y 12") Integer mes) {
		return gastoFijoService.delMes(UsuarioActual.barberiaId(jwt), anio, mes);
	}

	/** Registra el pago del mes. Un solo pago por fijo y mes: si ya está, 409. */
	@PostMapping("/{id}/pagos")
	@ResponseStatus(HttpStatus.CREATED)
	public GastoResponse registrarPago(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
			@Valid @RequestBody RegistrarPagoFijoRequest request) {
		return gastoFijoService.registrarPago(UsuarioActual.barberiaId(jwt), id, request);
	}

	/** Borra el pago: el fijo vuelve a quedar pendiente en ese mes. */
	@DeleteMapping("/{id}/pagos/{gastoId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void deshacerPago(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @PathVariable Long gastoId) {
		gastoFijoService.deshacerPago(UsuarioActual.barberiaId(jwt), id, gastoId);
	}

}
