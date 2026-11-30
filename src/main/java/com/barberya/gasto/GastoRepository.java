package com.barberya.gasto;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GastoRepository extends JpaRepository<Gasto, Long> {

	Optional<Gasto> findByIdAndBarberiaId(Long id, Long barberiaId);

	/** Los gastos fijos no se editan ni se borran desde los endpoints de gastos variables. */
	Optional<Gasto> findByIdAndBarberiaIdAndEsFijoFalse(Long id, Long barberiaId);

	/** Variables y fijos pagados. */
	@EntityGraph(attributePaths = { "categoria", "proveedor", "gastoFijo" })
	List<Gasto> findByBarberiaIdAndFechaBetween(Long barberiaId, LocalDate desde, LocalDate hasta, Sort orden);

	boolean existsByCategoriaId(Long categoriaId);

	// Gastos fijos

	boolean existsByGastoFijoIdAndFechaBetween(Long gastoFijoId, LocalDate desde, LocalDate hasta);

	@EntityGraph(attributePaths = "gastoFijo")
	List<Gasto> findByBarberiaIdAndGastoFijoIsNotNullAndFechaBetween(Long barberiaId, LocalDate desde, LocalDate hasta);

	Optional<Gasto> findByIdAndBarberiaIdAndGastoFijoId(Long id, Long barberiaId, Long gastoFijoId);

	// Historial por proveedor

	@EntityGraph(attributePaths = { "categoria", "proveedor", "gastoFijo" })
	List<Gasto> findByBarberiaIdAndProveedorIdAndFechaBetween(Long barberiaId, Long proveedorId, LocalDate desde,
			LocalDate hasta, Sort orden);

}
