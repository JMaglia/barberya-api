package com.barberya.suscripcion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Cada hora marca VENCIDA las suscripciones cuya fecha de fin ya pasó. El acceso no depende de esto (se calcula al
 * consultar); sirve para que la base refleje el estado real. En los tests está apagada (cron "-").
 */
@Component
public class VencimientoSuscripciones {

	private static final Logger log = LoggerFactory.getLogger(VencimientoSuscripciones.class);

	private final SuscripcionService suscripcionService;

	public VencimientoSuscripciones(SuscripcionService suscripcionService) {
		this.suscripcionService = suscripcionService;
	}

	@Scheduled(cron = "${barberya.suscripcion.vencimiento-cron:0 5 * * * *}")
	public void vencer() {
		int vencidas = suscripcionService.vencerAtrasadas();
		if (vencidas > 0) {
			log.info("Suscripciones vencidas: {}", vencidas);
		}
	}

}
