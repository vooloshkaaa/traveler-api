# syntax=docker/dockerfile:1

# ============================================================
# build: збираємо jar і копіюємо залежності для консольного інструмента
# ============================================================
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package \
    && cp target/*.jar /build/app.jar \
    && mvn -B -q dependency:copy-dependencies -DoutputDirectory=/build/cli-lib -DincludeScope=runtime

# ============================================================
# migrator: одноразовий контейнер, що застосовує SQL до всіх 16 баз (ShardSqlTool)
# ============================================================
FROM eclipse-temurin:21-jre-alpine AS migrator
RUN addgroup -S app && adduser -S -G app -u 1000 app
COPY --from=build /build/target/classes /cli/classes
COPY --from=build /build/cli-lib /cli/lib
USER app
ENTRYPOINT ["java", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8", "-cp", "/cli/classes:/cli/lib/*", "ua.sumdu.traveler.shard.cli.ShardSqlTool"]

# ============================================================
# runtime: лише JRE і jar застосунку
# ============================================================
FROM eclipse-temurin:21-jre-alpine AS runtime
RUN addgroup -S app && adduser -S -G app -u 1000 app
WORKDIR /app
COPY --from=build --chown=app:app /build/app.jar /app/app.jar
USER app
EXPOSE 4567
ENV JAVA_OPTS="-Xms512m -Xmx1g"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
