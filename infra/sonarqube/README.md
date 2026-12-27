# SonarQube infrastructure

The local SonarQube image is built from the official Community Build image. `compose.yaml` supplies the PostgreSQL connection and persistent data, extensions, and log volumes. Start it with `podman compose up --build -d sonarqube sonar-postgres`.

Open `http://localhost:9000`, complete the first admin password change, then create a project token for the `sonar-scanner` compose profile. SonarQube uses a dedicated PostgreSQL container and does not share the application database.
