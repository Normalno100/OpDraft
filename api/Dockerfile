# Dockerfile для модуля api (собранного jar'ом).
# Контекст сборки — корень репозитория:
#   mvn -B clean package -DskipTests && docker build -f api/Dockerfile -t opdraft-api .
FROM eclipse-temurin:21-jre

RUN useradd --system --uid 10001 opdraft
WORKDIR /app

COPY api/target/opdraft-api-*.jar app.jar
USER 10001

EXPOSE 8080
ENV JAVA_OPTS=""
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
