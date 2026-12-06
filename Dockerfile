FROM eclipse-temurin:21-jdk AS build
WORKDIR /build
COPY .mvn .mvn
COPY pom.xml mvnw ./
COPY src/main src/main
RUN sed -i 's/\r$//' mvnw && sh ./mvnw -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre
RUN apt-get update && apt-get install -y --no-install-recommends curl sqlite3 && rm -rf /var/lib/apt/lists/* \
    && groupadd -g 10001 catalog && useradd -u 10001 -g catalog catalog \
    && install -d -o catalog -g catalog /var/lib/catalog \
    && touch /var/lib/catalog/.volume && chown catalog:catalog /var/lib/catalog/.volume
WORKDIR /app
COPY --from=build /build/target/catalog-consolidation-0.0.1-SNAPSHOT.jar app.jar
COPY docker/start.sh /app/start.sh
RUN sed -i 's/\r$//' /app/start.sh
USER 10001:10001
ENV SERVER_ADDRESS=0.0.0.0 CATALOG_DB_PATH=/var/lib/catalog/catalog.db
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --start-period=20s CMD curl -fsS http://127.0.0.1:8080/actuator/health || exit 1
ENTRYPOINT ["sh", "/app/start.sh"]
