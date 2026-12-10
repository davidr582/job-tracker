# syntax=docker/dockerfile:1
# =====================================================================
# Docker-Image der App, in zwei Stufen ("Multi-Stage-Build")
#
#   Bauen:    docker build -t job-tracker .
#   Starten:  siehe compose.prod.yaml (braucht eine Datenbank und Secrets)
#
# Stufe 1 hat alles zum Bauen (JDK, Maven, Quellcode). Stufe 2 bekommt nur das
# fertige Ergebnis und eine schlanke Java-Laufzeit (JRE). Werkzeuge und Quellcode
# landen so nie im ausgelieferten Image: Es ist kleiner und bietet Angreifern
# weniger Material.
# =====================================================================

# ---------- Stufe 1: bauen ----------
# Das Image gibt es für zwei Prozessorarten: amd64 (Intel/AMD, z. B. dein PC) und
# arm64 (z. B. der Oracle-Gratis-Server). "--platform=$BUILDPLATFORM" heißt: Diese
# Stufe läuft immer auf dem Prozessor des Build-Rechners. Das ist erlaubt, weil ein
# JAR überall gleich ist (Java-Bytecode). So muss Maven nicht in einer langsamen
# ARM-Emulation laufen; nur Stufe 2 wird pro Prozessorart gebaut.
FROM --platform=$BUILDPLATFORM eclipse-temurin:25-jdk-alpine AS build
WORKDIR /workspace

# Zuerst NUR die Build-Beschreibung kopieren und die Bibliotheken laden.
# Docker merkt sich jede Stufe als "Layer". Solange sich pom.xml nicht ändert,
# wird dieser langsame Schritt beim nächsten Build aus dem Cache genommen,
# auch wenn sich der Java-Code geändert hat.
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN ./mvnw -B -q dependency:go-offline

# Jetzt den Quellcode und das JAR bauen. Die Tests laufen schon in der CI
# (mit Testcontainers, das braucht Docker und geht hier drin nicht).
COPY src src
RUN ./mvnw -B -q package -DskipTests

# Das JAR in Schichten zerlegen: Bibliotheken (ändern sich selten) und eigener
# Code (ändert sich oft). Im fertigen Image wird jede Schicht ein eigener Layer.
# Bei einem Update muss der Server dann nur die paar hundert KB eigenen Code
# neu herunterladen statt des ganzen JARs.
RUN java -Djarmode=tools -jar target/job-tracker-*.jar extract --layers --launcher --destination extracted

# ---------- Stufe 2: ausführen ----------
FROM eclipse-temurin:25-jre-alpine

# Aus welchem Git-Commit wurde das Image gebaut? Die CI übergibt das mit
# --build-arg GIT_REVISION=...; /actuator/info zeigt es dann als app.revision an.
ARG GIT_REVISION=unknown
ENV INFO_APP_REVISION=${GIT_REVISION}

# Nicht als root laufen: Sollte jemand eine Lücke in der App ausnutzen,
# hat er im Container nur die Rechte dieses einfachen Benutzers.
RUN addgroup -S app && adduser -S app -G app
WORKDIR /app

# Reihenfolge: was sich am seltensten ändert, zuerst
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./

USER app
EXPOSE 8080

# Im Container immer das Profil "prod".
# MaxRAMPercentage: Java nimmt sich bis zu 75 % des Speichers, den der Container
# bekommt (statt eines festen -Xmx, der nicht zum Server passt).
ENV SPRING_PROFILES_ACTIVE=prod \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"

# Docker fragt alle 30 s nach, ob die App noch lebt. "docker ps" zeigt dann
# "healthy" oder "unhealthy". wget ist in Alpine eingebaut.
HEALTHCHECK --interval=30s --timeout=3s --start-period=60s --retries=3 \
    CMD wget -q -O /dev/null http://localhost:8080/actuator/health/liveness || exit 1

ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
