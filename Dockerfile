FROM docker.io/library/eclipse-temurin:17-jdk AS build
WORKDIR /src
COPY gradlew build.gradle.kts settings.gradle.kts gradle.properties ./
COPY gradle gradle
RUN ./gradlew --no-daemon dependencies >/dev/null 2>&1 || true
COPY src src
# No git in the build image: skip the task that installs the local git hooks.
RUN ./gradlew --no-daemon -x test -x installGitHooks bootJar

FROM docker.io/library/eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /src/build/libs/*-SNAPSHOT.jar app.jar
USER 1000
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
