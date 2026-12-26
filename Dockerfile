# Builds the API and checks it against the blueprint, then packs only what is needed to run it.
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
COPY tools tools
COPY blueprint blueprint
COPY src src
RUN --mount=type=cache,target=/root/.m2 mvn -q -B verify \
    org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies \
    -DincludeScope=runtime -DoutputDirectory=target/lib

FROM eclipse-temurin:17-jre
RUN useradd --system --uid 10001 --no-create-home dentalfront \
    && install -d -o dentalfront -m 700 /data
WORKDIR /app
COPY --from=build /build/target/lib lib
COPY --from=build /build/target/dentalfront-*.jar dentalfront.jar
COPY deploy/local.yml deploy/start.sh ./
USER dentalfront
VOLUME /data
EXPOSE 8443
CMD ["sh", "/app/start.sh"]
