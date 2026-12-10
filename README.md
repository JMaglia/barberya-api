# BarberYA API

Backend de BarberYA: turnos online para barberos. Cómo trabajar en el proyecto: [CLAUDE.md](CLAUDE.md).

## Datos de prueba

Con el perfil `demo`, al arrancar la app carga en la base local una barbería completa para probar el front
sin cargar nada a mano: servicios, horarios, un bloqueo, clientes, turnos pasados (completados con su cobro
y alguno "no vino"), turnos de hoy y de los próximos días, y gastos fijos y variables del mes.

- Nunca corre con el perfil `prod`, aunque también esté activo `demo`, ni en los tests comunes.
- Si la barbería `demo` ya existe, no carga nada (lo avisa en el log). Se puede reiniciar la app sin duplicar datos.
- Las fechas son relativas al día en que se cargó: con el tiempo los turnos "de hoy" quedan en el pasado.
  Para datos frescos, resetear la base (ver abajo).

### Cómo usarlo

Con las variables de `.env.example` cargadas (como siempre). La base de Docker Compose la levanta la app
sola, o a mano con `docker compose up -d postgres`.

```powershell
# PowerShell
.\mvnw spring-boot:run "-Dspring-boot.run.profiles=demo"
# o bien
$env:SPRING_PROFILES_ACTIVE="demo"; .\mvnw spring-boot:run
```

```bash
# bash
SPRING_PROFILES_ACTIVE=demo ./mvnw spring-boot:run
```

Al terminar, el log muestra un resumen con las cantidades cargadas.

| Quién | Mail | Contraseña |
|---|---|---|
| Barbero dueño | `demo@barberya.local` | `demo1234` |
| Clientes con cuenta | `cliente1@barberya.local` … `cliente5@barberya.local` | `demo1234` |

`cliente6` y `cliente7` son fichas cargadas a mano por el barbero, sin cuenta. El link público de la barbería
es `/demo`.

### Cómo resetear la base

Borra **todos** los datos locales, no solo los de prueba:

```bash
docker compose down -v
docker compose up -d postgres
```

Al arrancar, Flyway vuelve a crear el esquema y, con el perfil `demo`, se cargan datos nuevos.
