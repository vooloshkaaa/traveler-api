# syntax=docker/dockerfile:1

# ============================================================
# Етап 1 (build): збираємо jar з вихідного коду
# ============================================================
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

# Спочатку копіюємо ТІЛЬКИ pom.xml і качаємо залежності.
# Цей шар кешується: поки pom.xml не змінився, Maven не качає все наново.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

# Тепер копіюємо код і збираємо jar (тести пропускаємо: вони потребують БД)
COPY src ./src
RUN mvn -B -q package -DskipTests

# ============================================================
# Етап 2 (runtime): легкий образ тільки з JRE і готовим jar
# ============================================================
FROM eclipse-temurin:21-jre-alpine AS runtime

# Користувач без прав root (best practice №10)
RUN addgroup -S app && adduser -S app -G app

WORKDIR /app
COPY --from=build /build/target/*.jar app.jar

USER app
EXPOSE 4567

# Формат exec (без shell): JVM отримує сигнали зупинки напряму
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
