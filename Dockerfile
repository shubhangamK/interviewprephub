# ---------- BUILD STAGE ----------
FROM maven:3.9-eclipse-temurin-17 AS build

WORKDIR /app

COPY pom.xml .
RUN mvn -q dependency:go-offline

COPY src ./src
RUN mvn -q clean package -DskipTests


# ---------- RUNTIME STAGE ----------
# A full JDK (not just a JRE) because the coding editor compiles Java with javac,
# plus Python, Node.js and g++ for the other languages the editor offers.
FROM eclipse-temurin:17-jdk

RUN apt-get update \
    && apt-get install -y --no-install-recommends python3 nodejs g++ procps util-linux tini \
    && rm -rf /var/lib/apt/lists/*

# User code runs as "coderunner" (see docker/run-sandboxed). It has no home, no shell, and can't
# read the app or the server process. The server itself needs root only to switch to that user.
RUN useradd --system --no-create-home --shell /usr/sbin/nologin coderunner

COPY docker/run-sandboxed /usr/local/bin/run-sandboxed
RUN sed -i 's/\r$//' /usr/local/bin/run-sandboxed \
    && chmod 755 /usr/local/bin/run-sandboxed \
    && mkdir -p /tmp/code-execution && chmod 711 /tmp/code-execution

WORKDIR /app

COPY --from=build /app/target/backend-0.0.1-SNAPSHOT.jar app.jar
RUN chmod 700 /app && chmod 600 /app/app.jar

ENV CODING_TEMP_DIR=/tmp/code-execution

EXPOSE 8080

# tini as PID 1 reaps the processes the sandbox kills; without it they pile up as zombies
# and eventually hit the process limit for every user.
ENTRYPOINT ["/usr/bin/tini", "--", "java", "-jar", "app.jar"]
