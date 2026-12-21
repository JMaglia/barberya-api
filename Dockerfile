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
    && cp "$1" app.jar

# --- Runtime ---
FROM eclipse-temurin:21-jre
RUN groupadd --system app && useradd --system --gid app --no-create-home app
WORKDIR /app
COPY --from=build /app/app.jar app.jar
USER app

# Render Free tiene 512 MB. La app corre en UTC.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60 -XX:+UseSerialGC -Xss512k -Duser.timezone=UTC"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
