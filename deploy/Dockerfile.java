# Um só Dockerfile para todos os serviços Java; o contexto é cactus-erp-sistema.
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /src
COPY . .
# cache das dependências entre builds: atualizar o código não baixa tudo de novo
RUN --mount=type=cache,target=/root/.m2 MAVEN_OPTS=-Xmx1g mvn -q -B -DskipTests package

FROM eclipse-temurin:25-jre
ARG SERVICE
RUN useradd --system --uid 10001 cactus && mkdir -p /dados/ged /dados/loja /dados/produto-imagens && chown -R cactus /dados
COPY --from=build /src/${SERVICE}/target/${SERVICE}-0.1.0-SNAPSHOT.jar /app.jar
USER cactus
ENTRYPOINT ["java", "-jar", "/app.jar"]
