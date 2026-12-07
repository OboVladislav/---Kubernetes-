FROM maven:3.9.9-eclipse-temurin-21-alpine AS build
WORKDIR /src
COPY pom.xml .
COPY src src
RUN mvn -B clean package
RUN jlink --add-modules java.base,java.logging,java.naming,java.management,java.instrument,java.security.jgss,java.sql,java.xml,java.desktop,java.net.http,jdk.unsupported,jdk.crypto.ec,jdk.management,jdk.zipfs \
    --strip-debug --no-header-files --no-man-pages --compress=2 --output /opt/runtime
FROM alpine:3.22
RUN apk add --no-cache libstdc++ zlib ca-certificates && addgroup -S app && adduser -S -G app app
COPY --from=build /opt/runtime /opt/java
COPY --from=build /src/target/sentiment.jar /app/sentiment.jar
USER app
EXPOSE 8080
ENTRYPOINT ["/opt/java/bin/java","-XX:MaxRAMPercentage=65.0","-Djava.awt.headless=true","-jar","/app/sentiment.jar"]
