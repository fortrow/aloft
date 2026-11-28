package io.extendedweb.aloft.server.compiler.codegen.docker;

import io.extendedweb.aloft.lib.application.config.BuildConfig;
import io.extendedweb.aloft.server.compiler.codegen.AloftTargetEmitter;
import io.extendedweb.aloft.server.compiler.ir.AloftAppIR;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Rapid-deployment Docker export for the AOT-compiled Java 25 Aloft server application.
 *
 * <p>Docker is NOT a separate {@code ::project} build type — it wraps the compiled Java backend
 * ({@code dist/backend}) in a hardened multi-stage JDK 25 {@code Dockerfile}, {@code .dockerignore},
 * {@code docker-compose.yml}, and one-command {@code deploy.sh} script for fast production rollout.
 */
public final class DockerEmitter implements AloftTargetEmitter {

    @Override
    public String targetName() {
        return "docker";
    }

    @Override
    public List<Path> emit(AloftAppIR ir, Path outDir) throws IOException {
        List<Path> written = new ArrayList<>();
        Files.createDirectories(outDir);

        BuildConfig.DockerTargetConfig docker = ir.getBuildConfig().getDocker();
        BuildConfig.BackendTargetConfig backend = ir.getBuildConfig().getBackend();

        String dockerfile = buildDockerfile(ir, docker, backend);
        String dockerignore = buildDockerignore();

        written.add(write(outDir.resolve("Dockerfile"), dockerfile));
        written.add(write(outDir.resolve(".dockerignore"), dockerignore));

        // Also mirror Dockerfile next to dist/backend when present so `docker build dist/backend` works directly
        Path siblingBackend = outDir.getParent() != null ? outDir.getParent().resolve("backend") : null;
        if (siblingBackend != null && Files.isDirectory(siblingBackend)) {
            written.add(write(siblingBackend.resolve("Dockerfile"), dockerfile));
            written.add(write(siblingBackend.resolve(".dockerignore"), dockerignore));
        }

        if (docker.isCompose()) {
            written.add(write(outDir.resolve("docker-compose.yml"), buildComposeYml(ir, docker, backend)));
        }
        Path deploySh = write(outDir.resolve("deploy.sh"), buildRapidDeployScript(ir, docker));
        deploySh.toFile().setExecutable(true);
        written.add(deploySh);
        return written;
    }

    private static String buildRapidDeployScript(AloftAppIR ir, BuildConfig.DockerTargetConfig docker) {
        String slug = ir.getProjectId().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]+", "-");
        String image = docker.getImageName().isBlank() ? slug + ":" + ir.getVersion() : docker.getImageName() + ":" + ir.getVersion();
        return """
                #!/usr/bin/env bash
                set -euo pipefail
                # Rapid Docker deployment export for Aloft Java 25 Server (%s)
                DIR="$(cd "$(dirname "$0")" && pwd)"
                cd "$DIR"
                if command -v docker >/dev/null 2>&1 && [ -f docker-compose.yml ]; then
                  echo "Building and deploying %s via docker compose..."
                  docker compose up --build -d
                else
                  echo "Building Docker image %s from ../backend..."
                  docker build -t "%s" -f Dockerfile ../backend
                  docker run -d --name "%s" -p 8080:8080 "%s"
                fi
                """.formatted(ir.getDisplayName(), image, image, image, slug, image);
    }

    private static String buildDockerfile(AloftAppIR ir, BuildConfig.DockerTargetConfig docker, BuildConfig.BackendTargetConfig backend) {
        StringBuilder expose = new StringBuilder("EXPOSE ").append(backend.getHttpPort());
        if (backend.isHttps()) expose.append(" ").append(backend.getHttpsPort());
        return """
                # syntax=docker/dockerfile:1
                FROM %s AS build
                WORKDIR /workspace
                COPY pom.xml .
                COPY src ./src
                RUN mvn -B -q package -DskipTests

                FROM %s
                RUN addgroup -S aloft && adduser -S aloft -G aloft
                WORKDIR /app
                COPY --from=build /workspace/target/*-backend-*.jar /app/app.jar
                RUN mkdir -p /data && chown -R aloft:aloft /app /data
                USER aloft
                ENV ALOFT_PORT=%d
                ENV ALOFT_SQLITE_PATH=/data/aloft-app.sqlite
                %s
                HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \\
                  CMD wget -qO- http://127.0.0.1:%d/health || exit 1
                ENTRYPOINT ["java", "-XX:+UseZGC", "-jar", "/app/app.jar"]
                """.formatted(
                docker.getBuildImage(),
                docker.getBaseImage(),
                backend.getHttpPort(),
                expose.toString(),
                backend.getHttpPort()
        );
    }

    private static String buildDockerignore() {
        return """
                target/
                *.sqlite
                *.sqlite-wal
                *.sqlite-shm
                .git/
                .idea/
                *.iml
                """;
    }

    private static String buildComposeYml(AloftAppIR ir, BuildConfig.DockerTargetConfig docker, BuildConfig.BackendTargetConfig backend) {
        String serviceName = ir.getProjectId().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]+", "-");
        String imageName = docker.getImageName().isBlank() ? serviceName + ":" + ir.getVersion() : docker.getImageName() + ":" + ir.getVersion();

        boolean hasMysql = false;
        boolean hasRedis = false;
        for (HashMap<String, Object> db : ir.getDbConfigs().values()) {
            String type = db.get("type") != null ? String.valueOf(db.get("type")).toLowerCase(Locale.ROOT) : "";
            if ("mysql".equals(type) || "mariadb".equals(type)) hasMysql = true;
            if ("redis".equals(type)) hasRedis = true;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("services:\n");
        sb.append("  ").append(serviceName).append(":\n");
        sb.append("    image: ").append(imageName).append("\n");
        sb.append("    build:\n");
        sb.append("      context: ../backend\n");
        sb.append("      dockerfile: Dockerfile\n");
        sb.append("    restart: unless-stopped\n");
        sb.append("    ports:\n");
        sb.append("      - \"").append(backend.getHttpPort()).append(":").append(backend.getHttpPort()).append("\"\n");
        if (backend.isHttps()) {
            sb.append("      - \"").append(backend.getHttpsPort()).append(":").append(backend.getHttpsPort()).append("\"\n");
        }
        sb.append("    environment:\n");
        sb.append("      ALOFT_PORT: \"").append(backend.getHttpPort()).append("\"\n");
        sb.append("      ALOFT_SQLITE_PATH: \"/data/aloft-app.sqlite\"\n");
        sb.append("    volumes:\n");
        sb.append("      - aloft_data:/data\n");
        if (backend.isHttps()) {
            sb.append("      - ./certs:/certs:ro\n");
        }
        if (hasMysql || hasRedis) {
            sb.append("    depends_on:\n");
            if (hasMysql) sb.append("      - mysql\n");
            if (hasRedis) sb.append("      - redis\n");
        }
        if (hasMysql) {
            sb.append("\n  mysql:\n");
            sb.append("    image: mysql:8.4\n");
            sb.append("    restart: unless-stopped\n");
            sb.append("    environment:\n");
            sb.append("      MYSQL_ROOT_PASSWORD: ${MYSQL_ROOT_PASSWORD:-aloft}\n");
            sb.append("      MYSQL_DATABASE: ${MYSQL_DATABASE:-aloft}\n");
            sb.append("    volumes:\n");
            sb.append("      - mysql_data:/var/lib/mysql\n");
        }
        if (hasRedis) {
            sb.append("\n  redis:\n");
            sb.append("    image: redis:7-alpine\n");
            sb.append("    restart: unless-stopped\n");
        }
        sb.append("\nvolumes:\n");
        sb.append("  aloft_data:\n");
        if (hasMysql) sb.append("  mysql_data:\n");
        return sb.toString();
    }

    private static Path write(Path path, String content) throws IOException {
        Files.createDirectories(path.getParent());
        Files.writeString(path, content, StandardCharsets.UTF_8);
        return path;
    }
}
