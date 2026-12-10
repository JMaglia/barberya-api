package com.barberya.demo;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Profiles;

/**
 * Los datos demo nunca se cargan en producción ni en los tests comunes. Sin Docker: el {@code @Profile} se evalúa
 * antes de crear el bean, así que si no aplica ni siquiera hacen falta sus dependencias.
 */
class DatosDemoPerfilTest {

	private final ApplicationContextRunner contexto = new ApplicationContextRunner()
			.withUserConfiguration(DatosDemo.class);

	@Test
	void conProdNoSeCargaAunqueEsteDemo() {
		contexto.withPropertyValues("spring.profiles.active=demo,prod")
				.run(ctx -> assertThat(ctx).hasNotFailed().doesNotHaveBean(DatosDemo.class));
	}

	@Test
	void sinPerfilComoEnLosTestsNoSeCarga() {
		contexto.run(ctx -> assertThat(ctx).hasNotFailed().doesNotHaveBean(DatosDemo.class));
	}

	@Test
	void soloAplicaConDemoSinProd() {
		Profiles perfil = Profiles.of(DatosDemo.class.getAnnotation(Profile.class).value());

		assertThat(perfil.matches(p -> p.equals("demo"))).isTrue();
		assertThat(perfil.matches(p -> p.equals("demo") || p.equals("prod"))).isFalse();
		assertThat(perfil.matches(p -> p.equals("prod"))).isFalse();
		assertThat(perfil.matches(p -> false)).isFalse();
	}

}
