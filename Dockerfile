FROM eclipse-temurin:25-jdk-noble AS build

WORKDIR /workspace

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl unzip \
    && rm -rf /var/lib/apt/lists/*

COPY .mvn/ .mvn/
COPY --chmod=0755 mvnw ./mvnw
COPY pom.xml ./pom.xml
RUN ./mvnw -B -ntp dependency:go-offline

COPY src/ src/
COPY data/productos.csv data/productos.csv
RUN ./mvnw -B -ntp -DskipTests package

FROM eclipse-temurin:25-jre-noble AS runtime

RUN groupadd --gid 10001 grid \
    && useradd --uid 10001 --gid grid --no-create-home --shell /usr/sbin/nologin grid \
    && mkdir -p /app/db \
    && chown 10001:10001 /app/db

WORKDIR /app
COPY --from=build /workspace/target/grid-service-*.jar /app/app.jar

USER 10001:10001
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
