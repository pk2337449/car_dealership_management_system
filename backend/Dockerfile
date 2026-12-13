FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /project
COPY pom.xml .
COPY src/main src/main
RUN mvn -B -ntp package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /project/target/dealership-*.jar app.jar
RUN mkdir -p /var/data && chown 10001 /var/data
ENV SQLITE_PATH=/var/data/drivehub.db
USER 10001
ENTRYPOINT ["java","-jar","app.jar"]
