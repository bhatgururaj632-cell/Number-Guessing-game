FROM eclipse-temurin:21-jdk AS build

WORKDIR /app
COPY App.java .
RUN javac --add-modules jdk.httpserver -encoding UTF-8 -d out App.java

FROM eclipse-temurin:21-jre

WORKDIR /app
COPY --from=build /app/out ./out
ENV APP_HOST=0.0.0.0
EXPOSE 8080
CMD ["sh", "-c", "exec java --add-modules jdk.httpserver -cp out App \"${PORT:-8080}\""]
