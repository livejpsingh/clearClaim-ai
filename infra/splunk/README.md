# Splunk infrastructure

The local Splunk image is built from the official Splunk Enterprise container. `compose.yaml` enables HEC, configures the HEC token and local terms acceptance, and persists Splunk state in named volumes. Start it with `podman compose up --build -d splunk`.

Spring Boot publishes workflow events (`service=clearclaim-api`) through the outbox and Kafka; the Python analyzer consumes them and forwards them together with request events (`service=clearclaim-analyzer`) to Splunk HEC under `source=clearclaim-analyzer`. In Splunk Search, use `index=main service=clearclaim-api` or `index=main source=clearclaim-analyzer`. The root path `http://localhost:8088/` returns `404 Not Found` by design; use `http://localhost:8088/services/collector/health` to check HEC health.
