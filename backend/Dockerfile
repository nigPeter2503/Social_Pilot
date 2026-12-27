FROM eclipse-temurin:21-jdk AS build
WORKDIR /src

COPY gradlew build.gradle settings.gradle ./
COPY gradle/ ./gradle/
COPY src/ ./src/
RUN sed -i 's/\r$//' gradlew && sh ./gradlew --no-daemon bootJar

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/build/libs/socialpilot-backend-0.1.0.jar ./app.jar

ENV SERVER_ADDRESS=0.0.0.0 PORT=10000
EXPOSE 10000
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
