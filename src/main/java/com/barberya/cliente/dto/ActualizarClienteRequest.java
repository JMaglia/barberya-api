package com.barberya.cliente.dto;

import static com.barberya.cliente.dto.CrearClienteRequest.recortar;

import com.barberya.validacion.Telefono;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Edición parcial de la ficha: un campo en null no cambia; un opcional vacío lo borra. Los textos llegan recortados a
 * la validación. Nunca toca la cuenta del cliente.
 */
public record ActualizarClienteRequest(
		@Pattern(regexp = "(?s).*\\S.*", message = "Ingresá el nombre del cliente")
		@Size(max = 80, message = "El nombre puede tener hasta 80 caracteres")
		String nombre,

		@Pattern(regexp = Telefono.REGEX, message = Telefono.MENSAJE)
		String telefono,

		@Email(message = "El mail no es válido")
		@Size(max = 255, message = "El mail puede tener hasta 255 caracteres")
		String email,

		@Size(max = 1000, message = "Las notas pueden tener hasta 1000 caracteres")
		String notas) {

	public ActualizarClienteRequest {
		nombre = recortar(nombre);
		telefono = recortar(telefono);
		email = recortar(email);
		notas = recortar(notas);
	}

	/** Sin datos personales, por si termina en un log. */
	@Override
	public String toString() {
		return "ActualizarClienteRequest[]";
	}

}
