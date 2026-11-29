FROM eclipse-temurin:25-jdk AS build

ARG GITHUB_USER

WORKDIR /workspace

# copy "static" files first to improve layer caching
COPY gradle/ gradle/
COPY gradlew build.gradle.kts settings.gradle.kts .release-please-manifest.json ./
COPY src/ src/
COPY dialogue-content/ dialogue-content/

# Use locked caches to avoid corruption on parallel builds
RUN --mount=type=cache,target=/root/.gradle/caches,sharing=locked \
    --mount=type=cache,target=/root/.gradle/wrapper,sharing=locked \
    --mount=type=secret,id=github_token,required=true \
    --mount=type=secret,id=gradle_init,target=/root/.gradle/init.d/grounds-maven-mirror.init.gradle.kts,required=false \
    /bin/sh -euc '\
      : "${GITHUB_USER:?GITHUB_USER build arg is required}"; \
      token="$(cat /run/secrets/github_token)"; \
      ./gradlew --no-daemon --stacktrace \
        -Pgithub.user="${GITHUB_USER}" \
        -Pgithub.token="${token}" \
        shadowJar \
    '

FROM gcr.io/distroless/java25-debian13 AS runtime

WORKDIR /minestom

USER nonroot:nonroot

COPY --from=build --chown=nonroot:nonroot /workspace/build/libs/*-all.jar /minestom/minestom-lobby.jar
COPY --chown=nonroot:nonroot lobby/ /minestom/lobby/

EXPOSE 25565
ENTRYPOINT ["java", "-jar", "/minestom/minestom-lobby.jar"]
