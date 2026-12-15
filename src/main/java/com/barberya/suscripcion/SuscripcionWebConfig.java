package com.barberya.suscripcion;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Bloqueo por suscripción vencida (402) y por plan (403). Para el barbero se listan las rutas permitidas al vencer, así
 * cada endpoint nuevo queda bloqueado por defecto. Las rutas de cliente (reservar, mis turnos) no dependen de la
 * barbería del token.
 * Los interceptores corren en el orden en que se registran: el de vencida va primero, así el 402 gana sobre el 403.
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
						"/api/v1/suscripcion/**", "/api/v1/planes", "/api/v1/public/**", "/api/v1/barberias/*/turnos",
						"/api/v1/mis-turnos/**");
		exigirFuncion(registry, Funcion.GASTOS, "/api/v1/gastos/**", "/api/v1/gastos-fijos/**");
		exigirFuncion(registry, Funcion.PROVEEDORES, "/api/v1/proveedores/**");
		exigirFuncion(registry, Funcion.CATEGORIAS_GASTO, "/api/v1/categorias-gasto/**");
		// /estadisticas/hoy es de todos los planes: lo usa Inicio.
		exigirFuncion(registry, Funcion.ESTADISTICAS_MES, "/api/v1/estadisticas/mes");
		registry.addInterceptor(SuscripcionInterceptor.deReservas(suscripcionService))
				.addPathPatterns("/api/v1/public/barberias/*/disponibilidad", "/api/v1/barberias/*/turnos");
	}

	private void exigirFuncion(InterceptorRegistry registry, Funcion funcion, String... rutas) {
		registry.addInterceptor(SuscripcionInterceptor.porFuncion(suscripcionService, funcion)).addPathPatterns(rutas);
	}

}
