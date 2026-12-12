# Универсальный многоэтапный Dockerfile для микросервисов BizFlow.
# Сборка: docker build -f docker/service.Dockerfile --build-arg SERVICE=order-service -t bizflow/order-service .
# Этап 1 собирает весь многомодульный проект Maven (общая библиотека common нужна всем сервисам).

FROM maven:3.10.0-eclipse-temurin-27 AS build
WORKDIR /build
COPY pom.xml .
# повторы при HTTP 429/503 от Maven Central (параллельные сборки в CI)
COPY .mvn .mvn
COPY common/pom.xml common/
COPY discovery-server/pom.xml discovery-server/
COPY api-gateway/pom.xml api-gateway/
COPY auth-service/pom.xml auth-service/
COPY crm-service/pom.xml crm-service/
COPY order-service/pom.xml order-service/
COPY inventory-service/pom.xml inventory-service/
COPY procurement-service/pom.xml procurement-service/
COPY workflow-service/pom.xml workflow-service/
COPY integration-service/pom.xml integration-service/
COPY report-service/pom.xml report-service/
# кеширование зависимостей отдельным слоем
RUN mvn -B -q dependency:go-offline -DskipTests || true
COPY . .
ARG SERVICE
RUN mvn -B -q -pl ${SERVICE} -am package -DskipTests

# Этап 2: минимальный образ JRE, запуск от непривилегированного пользователя
FROM eclipse-temurin:17-jre
ARG SERVICE
RUN groupadd --system bizflow && useradd --system --gid bizflow bizflow \
    && apt-get update && apt-get install -y --no-install-recommends curl fontconfig && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /build/${SERVICE}/target/${SERVICE}-*.jar app.jar
USER bizflow
ENV JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+UseG1GC -Duser.timezone=Asia/Almaty -Dfile.encoding=UTF-8"
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
