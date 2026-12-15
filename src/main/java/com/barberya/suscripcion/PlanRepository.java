package com.barberya.suscripcion;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanRepository extends JpaRepository<Plan, Long> {

	Optional<Plan> findByCodigo(CodigoPlan codigo);

	List<Plan> findByActivoTrueOrderByPrecioMensualAsc();

}
