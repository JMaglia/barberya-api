package com.barberya.suscripcion;

import java.util.Map;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import com.barberya.auth.UsuarioActual;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Corta con 402 a la barbería sin suscripción vigente y con 403 a la que tiene un plan sin la función. Las
 * excepciones las responde ManejadorErrores. Las rutas a las que se aplica cada modo están en {@link SuscripcionWebConfig}.
 */
class SuscripcionInterceptor {

	private SuscripcionInterceptor() {
	}

	/** Endpoints del barbero: mira la barbería del token. Un token sin barbería (cliente) no se controla acá. */
	static HandlerInterceptor delBarbero(SuscripcionService suscripcionService) {
		return new HandlerInterceptor() {
			@Override
			public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
				Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
				if (autenticacion instanceof JwtAuthenticationToken jwt && UsuarioActual.tieneBarberia(jwt.getToken())
						&& !suscripcionService.estaVigente(UsuarioActual.barberiaId(jwt.getToken()))) {
					throw new SuscripcionVencidaException();
				}
				return true;
			}
		};
	}

	/** Funciones que no están en todos los planes: mira el plan de la barbería del token. Va después de delBarbero. */
	static HandlerInterceptor porFuncion(SuscripcionService suscripcionService, Funcion funcion) {
		return new HandlerInterceptor() {
			@Override
			public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
				Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
				if (autenticacion instanceof JwtAuthenticationToken jwt && UsuarioActual.tieneBarberia(jwt.getToken())
						&& !suscripcionService.incluye(UsuarioActual.barberiaId(jwt.getToken()), funcion)) {
					throw new PlanInsuficienteException();
				}
				return true;
			}
		};
	}

	/** Horarios libres y reservas por el link: mira la barbería del slug de la ruta. */
	static HandlerInterceptor deReservas(SuscripcionService suscripcionService) {
		return new HandlerInterceptor() {
			@Override
			public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
				if (request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) instanceof Map<?, ?> variables
						&& variables.get("slug") instanceof String slug
						&& !suscripcionService.estaVigentePorSlug(slug)) {
					throw new ReservasSuspendidasException();
				}
				return true;
			}
		};
	}

}
