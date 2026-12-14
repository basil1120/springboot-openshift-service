# Start with a base image containing a Java 21 runtime.
# Keep this reference identical to <jib.from.image> in pom.xml so the Docker and Jib
# image paths cannot drift. Pin immutably for a release (a tag is mutable, a digest is not):
#   docker build --build-arg BASE_IMAGE=eclipse-temurin:21-jre@sha256:<digest> ...
# Get the current digest with: docker buildx imagetools inspect eclipse-temurin:21-jre
ARG BASE_IMAGE=eclipse-temurin:21-jre # Mutable tag on purpose — override with a digest at build time. See pom.xml <jib.from.image> for the pinned digest.
FROM ${BASE_IMAGE}

# Add Maintainer Info
LABEL maintainer="basiljereh@gmail.com"

# Add a volume pointing to /tmp
VOLUME /tmp

# Make port 8181 available to the world outside this container
EXPOSE 8181

# The application's jar file. The glob matches whatever version/finalName the Maven build
# produces (spring-boot-maven-plugin repackage: target/*.jar is the Boot jar, the plain jar
# is written as target/*.jar.original), so renaming the artifact cannot break the image.
# Build via the `docker` profile so the Jib layout and this Dockerfile stay in lockstep.
ARG JAR_FILE=target/*.jar

# Add the application's jar to the container under a version-independent name
ADD ${JAR_FILE} /app.jar

# Run the jar file. -Djava.security.egd=file:/dev/./urandom was dropped: it worked around
# SecureRandom entropy starvation on old JDKs/containers and is obsolete on JDK 21, which
# uses the default (/dev/urandom-backed) SecureRandom. Tune heap via MAX_RAM_PERCENTAGE if
# the container memory limit differs from the JVM default.
ENTRYPOINT ["java","-jar","/app.jar"]
