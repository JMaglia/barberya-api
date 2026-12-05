package com.barberya.suscripcion;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Bloqueo por suscripción vencida. Para el barbero se listan las rutas permitidas, así cada endpoint nuevo queda
 * bloqueado por defecto. Las rutas de cliente (reservar, mis turnos) no dependen de la barbería del token.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class SuscripcionWebConfig implements WebMvcConfigurer {

	private final SuscripcionService suscripcionService;

	public SuscripcionWebConfig(SuscripcionService suscripcionService) {
		this.suscripcionService = suscripcionService;
	}

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(SuscripcionInterceptor.delBarbero(suscripcionService))
				.addPathPatterns("/api/v1/**")
				.excludePathPatterns("/api/v1/auth/**", "/api/v1/me", "/api/v1/me/**", "/api/v1/suscripcion",
						"/api/v1/suscripcion/**", "/api/v1/public/**", "/api/v1/barberias/*/turnos",
						"/api/v1/mis-turnos/**");
		registry.addInterceptor(SuscripcionInterceptor.deReservas(suscripcionService))
				.addPathPatterns("/api/v1/public/barberias/*/disponibilidad", "/api/v1/barberias/*/turnos");
	}

}
