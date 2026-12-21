package com.barberya.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

import com.barberya.ApiIntegracionTest;

class HealthIntegracionTest extends ApiIntegracionTest {

	@Test
	void healthSinTokenYSinDetalles() throws Exception {
		mvc.perform(get("/actuator/health"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UP"))
				.andExpect(jsonPath("$.components").doesNotExist())
				.andExpect(jsonPath("$.details").doesNotExist());
	}

	@Test
	void otrosEndpointsDeActuatorNoSonPublicos() throws Exception {
		mvc.perform(get("/actuator/env"))
				.andExpect(status().isUnauthorized());
		mvc.perform(get("/actuator"))
				.andExpect(status().isUnauthorized());
	}

}
