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

También hace falta al cambiar la versión de Postgres en `compose.yaml` (por ejemplo, al pasar de 16 a 18):
los datos de una versión no sirven para la otra.

## Deploy

Producción: contenedor Docker en Render (plan Free, 512 MB) y PostgreSQL 18 en Neon (São Paulo, con SSL).
Flyway crea el esquema al arrancar. Los tests no corren en el build de la imagen (necesitan Docker para
Testcontainers): correr `./mvnw test` antes de mergear.

### Variables de entorno

| Variable | Para qué sirve |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `prod`. Apaga Swagger y la integración con Docker Compose, y exige las variables de abajo. |
| `SPRING_DATASOURCE_URL` | JDBC de Neon con SSL: `jdbc:postgresql://<host>.sa-east-1.aws.neon.tech/<base>?sslmode=require`. Usar el host directo, no el `-pooler` (Flyway usa locks de sesión). |
| `SPRING_DATASOURCE_USERNAME` | Usuario de la base. |
| `SPRING_DATASOURCE_PASSWORD` | Contraseña de la base. |
| `JWT_SECRET` | Firma de los access tokens (HS256). Mínimo 32 bytes: `openssl rand -base64 48`. Cambiarlo cierra todas las sesiones. |
| `GOOGLE_CLIENT_ID` | Client ID de OAuth de Google (tipo web). Los ID tokens del login con Google tienen que traerlo. |
| `FRONT_URL` | Origen del front, sin `/` final. Se usa para CORS y para los links de los mails. |
| `MAIL_HOST` | Servidor SMTP. Obligatorio en `prod`: sin él la app no arranca. |
| `MAIL_PORT` | Puerto SMTP (587 con STARTTLS). |
| `MAIL_USERNAME` / `MAIL_PASSWORD` | Credenciales SMTP del proveedor. |
| `MAIL_SMTP_AUTH` | `true` si el SMTP pide usuario y contraseña. |
| `MAIL_STARTTLS` | `true` para exigir STARTTLS. |
| `MAIL_FROM` | Remitente, con dominio verificado en el proveedor. Ej.: `BarberYA <no-responder@barberya.app>`. |
| `PORT` | La pone Render; no cargarla. Sin ella, la app escucha en 8080. |

Nunca commitear valores reales: van solo en el panel de Render.

### Imagen en GitHub Container Registry

El workflow [`.github/workflows/imagen.yml`](.github/workflows/imagen.yml) construye la imagen con el `Dockerfile`
(`linux/amd64`) y la publica como `ghcr.io/jmaglia/barberya-api`, para que Lightsail la baje desde ahí.

- Corre en cada push a `main` y a mano desde Actions → **Imagen** → *Run workflow*.
- Tags: `latest` (solo desde `main`) y el sha corto del commit (ej.: `ghcr.io/jmaglia/barberya-api:0c42b8d`).
- No corre los tests: correr `./mvnw test` antes de mergear.
- El paquete se crea **privado**. Para que Lightsail lo baje, o se hace público en GitHub (Packages →
  `barberya-api` → Package settings → Change visibility), o se hace login en Lightsail con un token de solo
  lectura (`read:packages`):

```bash
echo "$TOKEN" | docker login ghcr.io -u <usuario de GitHub> --password-stdin
docker pull ghcr.io/jmaglia/barberya-api:latest
```

### Render

- Tipo: Web Service desde el `Dockerfile` de la raíz.
- Health check: `/actuator/health` (público, responde solo `{"status":"UP"}`; no consulta la base, para que
  Neon pueda suspenderse).
- La app toma la IP del cliente del primer valor de `X-Forwarded-For` (`server.forward-headers-strategy=framework`),
  y con ella aplica los límites de intentos por IP. **El proxy de Cloudflare que está adelante tiene que PISAR
  `X-Forwarded-For` con la IP real del cliente (`CF-Connecting-IP`), no agregarle valores**: si lo agrega, un
  cliente puede mandar uno inventado y esquivar los límites por IP.
- El front llama a la API por un proxy en su mismo sitio (`/api/*` → Render), sin reescribir el path: la cookie
  del refresh tiene `Path=/api/v1/auth` y no fija `Domain`.

### Probar la imagen en local

```powershell
docker build -t barberya-api .
docker compose up -d postgres mailpit
docker run --rm -p 10000:10000 `
  -e PORT=10000 -e SPRING_PROFILES_ACTIVE=prod `
  -e SPRING_DATASOURCE_URL=jdbc:postgresql://host.docker.internal:5433/barberya `
  -e SPRING_DATASOURCE_USERNAME=barberya -e SPRING_DATASOURCE_PASSWORD=barberya `
  -e JWT_SECRET=<secreto de prueba de 32 bytes o más> -e GOOGLE_CLIENT_ID=prueba `
  -e FRONT_URL=http://localhost:5173 -e MAIL_HOST=host.docker.internal -e MAIL_PORT=1025 `
  barberya-api
```

Y en otra terminal: `curl http://localhost:10000/actuator/health` → `{"status":"UP"}`.
