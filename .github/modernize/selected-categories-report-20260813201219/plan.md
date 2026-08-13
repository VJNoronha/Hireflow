# Modernization Plan: HireFlow (Selected Categories)

- Generated: 2026-08-13
- Source Report: report-20260813201219
- Scope: Selected categories only
- Language: Java

## Scope Included

1. Database Migration (PostgreSQL)
2. Local Credential
3. Messaging Service Migration (Kafka)
4. Remote Communication (Hardcoded Urls)
5. Remote Communication (Secure Protocols)
6. Local Resource Access (Localhost)
7. Java Version Upgrade

## Phase Breakdown

### Phase 1: Security and Secrets

- Local Credential: Migrate from Plaintext Credentials to Azure Key Vault
- Remote Communication (Secure Protocols): Use Secure Protocols

### Phase 2: Data and Messaging

- Database Migration (PostgreSQL): Secure Azure Database for PostgreSQL with Managed Identity
- Messaging Service Migration (Kafka): Migrate from Kafka to Azure Event Hubs for Apache Kafka

### Phase 3: Connectivity and Endpoint Hygiene

- Remote Communication (Hardcoded Urls): Check hardcoded URLs
- Local Resource Access (Localhost): Migrate the Local Resource to Azure

### Phase 4: Runtime Upgrade

- Java Version Upgrade: Upgrade Java Version

## Execution Tasks

1. Secure Azure Database for PostgreSQL with Managed Identity
- Identify PostgreSQL connection usage in application and deployment settings.
- Move authentication to managed identity where supported.
- Remove direct password dependency for app-to-database access.

2. Migrate from Plaintext Credentials to Azure Key Vault
- Inventory plaintext credentials in configuration files.
- Move secrets to Azure Key Vault and use application-side secret resolution.
- Ensure no credentials remain in committed config.

3. Migrate from Kafka to Azure Event Hubs for Apache Kafka
- Replace Kafka bootstrap/config endpoints with Event Hubs Kafka-compatible endpoints.
- Migrate authentication approach to secure identity/secret handling.
- Validate producer/consumer compatibility.

4. Check hardcoded URLs
- Find and catalog hardcoded HTTP/HTTPS URLs in source and configuration.
- Replace with configuration-driven endpoints where appropriate.
- Verify environment-specific URL injection for cloud deployments.

5. Use Secure Protocols
- Replace insecure protocol usage with secure alternatives (for example HTTPS/SFTP where applicable).
- Confirm tests and configuration no longer rely on insecure URI usage.

6. Migrate the Local Resource to Azure
- Replace localhost-based dependencies with cloud-accessible resources.
- Externalize host resolution and environment routing.

7. Upgrade Java Version
- Upgrade project runtime target to the latest LTS supported by the modernization workflow.
- Verify build and test compatibility after upgrade.

## Success Criteria

- Build passes after each phase.
- Unit tests pass for all impacted modules.
- Security tasks remove plaintext credentials and insecure protocol use.
- Messaging and database connectivity work with Azure-aligned services.
- No localhost-only runtime dependency remains for cloud deployment.
