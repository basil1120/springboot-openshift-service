# Start with a base image containing a Java 21 runtime.
# Keep this reference identical to <jib.from.image> in pom.xml so the Docker and Jib
# image paths cannot drift. Pin immutably for a release with:
#   docker build --build-arg BASE_IMAGE=eclipse-temurin:21-jre@sha256:<digest> ...
ARG BASE_IMAGE=eclipse-temurin:21-jre
FROM ${BASE_IMAGE}

# Add Maintainer Info
LABEL maintainer="basiljereh@gmail.com"

# Add a volume pointing to /tmp
VOLUME /tmp

# Make port 8181 available to the world outside this container
EXPOSE 8181

# The application's jar file
ARG JAR_FILE=target/common-openshift-service-0.0.1.jar

# Add the application's jar to the container
ADD ${JAR_FILE} /common-openshift-service-0.0.1.jar

# Run the jar file
ENTRYPOINT ["java","-Djava.security.egd=file:/dev/./urandom","-jar","/common-openshift-service-0.0.1.jar"]
