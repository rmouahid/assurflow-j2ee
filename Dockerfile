# Étape 1 : compiler l'application. Le pom.xml est copié seul d'abord, pour que
# les dépendances Maven restent en cache tant qu'il ne change pas.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B package -DskipTests

# Étape 2 : Tomcat avec l'application déployée à la racine (http://localhost:8080/).
FROM tomcat:10.1-jdk21-temurin
RUN rm -rf /usr/local/tomcat/webapps/ROOT
COPY --from=build /build/target/assurflow.war /usr/local/tomcat/webapps/ROOT.war
EXPOSE 8080
