FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -q -DskipTests package

FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /app/target/Dactilo-CHD-RMV-1.0-SNAPSHOT.jar /app/dactilo.jar
COPY src/main/resources/dactilo.txt /app/dactilo.txt

ENTRYPOINT ["java", "-jar", "/app/dactilo.jar"]