# --- Étape 1 : build du client React (Vite) ---
FROM node:20-alpine AS front
WORKDIR /front
COPY web-client/frontend/package*.json ./
RUN npm ci
COPY web-client/frontend/ ./
# Le build est écrit dans ../src/main/resources/static (voir vite.config.js)
RUN npm run build -- --outDir /static --emptyOutDir

# --- Étape 2 : compilation Maven (Java 17) ---
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY . .
RUN rm -rf web-client/src/main/resources/static
COPY --from=front /static web-client/src/main/resources/static
RUN mvn -q -pl web-client -am package -DskipTests

# --- Étape 3 : image d'exécution légère ---
FROM eclipse-temurin:17-jre
COPY --from=build /src/web-client/target/web-client-1.0.0.jar /app.jar
EXPOSE 3000
ENTRYPOINT ["java","-jar","/app.jar"]
