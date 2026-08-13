param (
    [string]$Command = "clean package"
)

# Replace backslashes with forward slashes for Docker volume mounting compatibility
$pwdPath = $PWD.ProviderPath.Replace('\', '/')

Write-Host "Running: mvn $Command inside Docker (maven:3.9.6-eclipse-temurin-21)..."

docker run --rm `
  -v "${pwdPath}:/app" `
  -v "hireflow-maven-repo:/root/.m2" `
  -w /app `
  maven:3.9.6-eclipse-temurin-21 `
  mvn $Command
