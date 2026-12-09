FROM eclipse-temurin:21-jdk AS build
WORKDIR /build

# Copy the Maven wrapper and the poms first so source edits do not
# invalidate the dependency layer.
COPY mvnw ./
COPY .mvn .mvn
COPY pom.xml ./
COPY core/pom.xml core/
COPY common/pom.xml common/
COPY catalog/pom.xml catalog/
COPY collection/pom.xml collection/
COPY identity/pom.xml identity/
COPY economy/pom.xml economy/
COPY trading/pom.xml trading/
COPY cosmetics/pom.xml cosmetics/
COPY matches/pom.xml matches/
COPY progression/pom.xml progression/
COPY application/pom.xml application/

RUN chmod +x mvnw

COPY core/src core/src
COPY common/src common/src
COPY catalog/src catalog/src
COPY collection/src collection/src
COPY identity/src identity/src
COPY economy/src economy/src
COPY trading/src trading/src
COPY cosmetics/src cosmetics/src
COPY matches/src matches/src
COPY progression/src progression/src
COPY application/src application/src

RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B -q -pl application -am package -DskipTests \
    && find application/target -maxdepth 1 -name 'fighters-program-application-*.jar' ! -name '*-plain.jar' -exec cp {} /build/fighters-program.jar \; \
    && test -s /build/fighters-program.jar

FROM eclipse-temurin:21-jre
RUN if ! command -v curl >/dev/null 2>&1; then \
        apt-get update \
        && apt-get install -y --no-install-recommends curl \
        && rm -rf /var/lib/apt/lists/*; \
    fi \
    && groupadd --gid 10001 fighters \
    && useradd --uid 10001 --gid fighters --no-create-home --shell /usr/sbin/nologin fighters \
    && mkdir -p /app /data/card-images \
    && chown 10001:10001 /app /data/card-images

COPY --from=build --chown=10001:10001 /build/fighters-program.jar /app/fighters-program.jar

ENV CARD_IMAGES_LOCATION=/data/card-images
VOLUME /data/card-images
USER 10001
WORKDIR /app
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/fighters-program.jar"]
