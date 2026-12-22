# --- Build ---
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app

# Dependencias en una capa aparte: solo se vuelven a bajar si cambia el pom.
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline

# Sin tests: necesitan Docker (Testcontainers) y en el build no hay. Se corren antes, con ./mvnw test.
COPY src src
RUN ./mvnw -B -q package -DskipTests \
    && set -- $(ls target/*.jar | grep -v -- '-plain\.jar$') \
    && if [ "$#" -ne 1 ]; then echo "Se esperaba un solo jar ejecutable en target/ y hay $#: $*" >&2; exit 1; fi \
    && java -Djarmode=tools -jar "$1" extract --destination extraido --application-filename app.jar

# --- Runtime ---
FROM eclipse-temurin:21-jre
RUN groupadd --system app && useradd --system --gid app --no-create-home app
WORKDIR /app

# Render Free tiene 512 MB. La app corre en UTC.
# TieredStopAtLevel=1 (solo el compilador C1) acelera el arranque con la poca CPU de Render Free, a costa de
# rendimiento pico. Revisarlo al pasar a un plan con más CPU (Fly.io).
# Va antes del training run de CDS: el archivo se genera con las mismas opciones de JVM con las que corre la app.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60 -XX:+UseSerialGC -Xss512k -XX:TieredStopAtLevel=1 -Duser.timezone=UTC"

# Jar extraído en el build (arranca más rápido que el fat jar y es lo que necesita CDS).
COPY --from=build /app/extraido extraido

# CDS: training run que levanta el contexto de Spring y sale (spring.context.exit=onRefresh), y guarda las
# clases cargadas en app.jsa. Corre sin base: Flyway y el validate de Hibernate se apagan y las variables
# obligatorias llevan valores falsos, SOLO en este paso. La app corre con su configuración normal.
RUN java -XX:ArchiveClassesAtExit=app.jsa -Dspring.context.exit=onRefresh \
        -Dspring.profiles.active=prod \
        -Dspring.datasource.url=jdbc:postgresql://localhost:5432/entrenamiento-cds \
        -Dspring.datasource.username=cds -Dspring.datasource.password=cds \
        -Dspring.flyway.enabled=false \
        -Dspring.jpa.hibernate.ddl-auto=none \
        -Dspring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect \
        -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
        -Dbarberya.jwt.secret=entrenamiento-cds-entrenamiento-cds-entrenamiento-cds \
        -Dbarberya.google.client-id=entrenamiento-cds \
        -Dspring.mail.host=localhost \
        -jar extraido/app.jar \
    && test -s app.jsa

USER app
EXPOSE 8080
ENTRYPOINT ["java", "-XX:SharedArchiveFile=app.jsa", "-jar", "extraido/app.jar"]
