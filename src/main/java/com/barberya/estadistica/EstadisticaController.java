package com.barberya.estadistica;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.barberya.auth.UsuarioActual;
import com.barberya.estadistica.dto.EstadisticasHoyResponse;
import com.barberya.estadistica.dto.EstadisticasMesResponse;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Estadísticas de la barbería del token. Los permisos están en SecurityConfig. */
@Tag(name = "Estadísticas", description = "Resumen del mes (facturación, cortes, gastos, resultado) y del día")
@RestController
@RequestMapping("/api/v1/estadisticas")
public class EstadisticaController {

	private final EstadisticaService estadisticaService;

	public EstadisticaController(EstadisticaService estadisticaService) {
		this.estadisticaService = estadisticaService;
	}

	/** Sin año y mes: el mes actual de la barbería. */
	@GetMapping("/mes")
	public EstadisticasMesResponse delMes(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) @Min(value = 2000, message = "El año tiene que ser entre 2000 y 2100")
			@Max(value = 2100, message = "El año tiene que ser entre 2000 y 2100") Integer anio,
			@RequestParam(required = false) @Min(value = 1, message = "El mes tiene que ser entre 1 y 12")
			@Max(value = 12, message = "El mes tiene que ser entre 1 y 12") Integer mes) {
		return estadisticaService.delMes(UsuarioActual.barberiaId(jwt), anio, mes);
	}

	/** Turnos de hoy, lo facturado hoy y el próximo turno. */
	@GetMapping("/hoy")
	public EstadisticasHoyResponse hoy(@AuthenticationPrincipal Jwt jwt) {
		return estadisticaService.hoy(UsuarioActual.barberiaId(jwt));
	}

}
