FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /tmp/fhir-console

COPY pom.xml .
RUN mvn -ntp -B dependency:go-offline

COPY src/ /tmp/fhir-console/src/
RUN mvn -ntp -B clean package

FROM eclipse-temurin:21-jre

# Pick up the latest OS security patches at build time
RUN apt-get update \
    && apt-get upgrade -y \
    && rm -rf /var/lib/apt/lists/*

RUN useradd --system --uid 1001 --no-create-home fhir-console

WORKDIR /app
COPY --from=build /tmp/fhir-console/target/ROOT.war /app/ROOT.war

USER 1001

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/ROOT.war"]
