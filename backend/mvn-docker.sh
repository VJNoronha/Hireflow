#!/bin/bash
CMD=${*:-"clean package"}
docker run --rm \
  -v "$(pwd):/app" \
  -v "hireflow-maven-repo:/root/.m2" \
  -w /app \
  maven:3.9.6-eclipse-temurin-21 \
  mvn $CMD
