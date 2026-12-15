package com.barberya.suscripcion;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.barberya.suscripcion.dto.PlanResponse;

import io.swagger.v3.oas.annotations.tags.Tag;

/** Planes para elegir desde el panel. Los permisos están en SecurityConfig; anda aunque la suscripción esté vencida. */
@Tag(name = "Planes", description = "Planes activos, con su precio y sus funciones")
@RestController
@RequestMapping("/api/v1/planes")
public class PlanController {

	private final SuscripcionService suscripcionService;

	public PlanController(SuscripcionService suscripcionService) {
		this.suscripcionService = suscripcionService;
	}

	/** Solo los activos, del más barato al más caro. */
	@GetMapping
	public List<PlanResponse> listar() {
		return suscripcionService.listarPlanes();
	}

}
