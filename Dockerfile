FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY src src
COPY testes/exemplo.json testes/exemplo.json
RUN mvn -B -ntp package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/target/meta.jar /app/meta.jar
ENV ENDERECO=0.0.0.0 PORTA=8095
USER 10001:10001
EXPOSE 8095
ENTRYPOINT ["java","-Xms32m","-Xmx224m","-XX:ActiveProcessorCount=2","-jar","/app/meta.jar"]
