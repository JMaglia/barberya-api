package com.barberya.gasto;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

public interface GastoFijoRepository extends JpaRepository<GastoFijo, Long> {

	Optional<GastoFijo> findByIdAndBarberiaId(Long id, Long barberiaId);

	/**
	 * {@code SELECT ... FOR UPDATE}: dos pagos simultáneos del mismo fijo se hacen uno después del otro, así el segundo
	 * ve el gasto del primero y no queda duplicado (la V1 no tiene un UNIQUE por fijo y mes).
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<GastoFijo> findConBloqueoByIdAndBarberiaId(Long id, Long barberiaId);

	List<GastoFijo> findByBarberiaIdAndActivoTrue(Long barberiaId, Sort orden);

}
