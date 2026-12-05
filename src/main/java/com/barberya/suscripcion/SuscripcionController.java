package com.barberya.suscripcion;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.barberya.auth.UsuarioActual;
import com.barberya.suscripcion.dto.SuscripcionResponse;

import io.swagger.v3.oas.annotations.tags.Tag;

/** Suscripción de la barbería del token. Los permisos están en SecurityConfig; anda aunque esté vencida. */
@Tag(name = "Suscripción", description = "Plan, estado y días restantes de la suscripción")
@RestController
@RequestMapping("/api/v1/suscripcion")
public class SuscripcionController {

	private final SuscripcionService suscripcionService;

	public SuscripcionController(SuscripcionService suscripcionService) {
		this.suscripcionService = suscripcionService;
	}

	@GetMapping
	public SuscripcionResponse obtener(@AuthenticationPrincipal Jwt jwt) {
		return suscripcionService.obtener(UsuarioActual.barberiaId(jwt));
	}

}
