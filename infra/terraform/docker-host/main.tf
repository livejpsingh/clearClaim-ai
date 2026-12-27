locals {
  web_url      = "${var.public_scheme}://${var.public_host}:${var.web_port}"
  keycloak_url = "${var.public_scheme}://${var.public_host}:${var.keycloak_port}"
  images = {
    api             = "${var.image_namespace}/api:${var.image_tag}"
    gateway         = "${var.image_namespace}/gateway:${var.image_tag}"
    profile_service = "${var.image_namespace}/profile-service:${var.image_tag}"
    analyzer        = "${var.image_namespace}/analyzer:${var.image_tag}"
    token_validator = "${var.image_namespace}/token-validator:${var.image_tag}"
    web             = "${var.image_namespace}/web:${var.image_tag}"
    keycloak        = "${var.image_namespace}/keycloak:${var.image_tag}"
    dapr            = "${var.image_namespace}/dapr-runtime:${var.image_tag}"
    kafka           = "${var.image_namespace}/kafka:${var.image_tag}"
    prometheus      = "${var.image_namespace}/prometheus:${var.image_tag}"
    grafana         = "${var.image_namespace}/grafana:${var.image_tag}"
  }
}

resource "docker_network" "clearclaim" {
  name = "clearclaim"
}

resource "docker_volume" "data" {
  for_each = toset(["postgres", "kafka", "sonar-postgres", "sonarqube-data", "sonarqube-extensions", "sonarqube-logs", "splunk-var", "splunk-etc", "grafana"])
  name     = "clearclaim-${each.key}"
}

resource "docker_image" "api" { name = local.images.api }
resource "docker_image" "gateway" { name = local.images.gateway }
resource "docker_image" "profile_service" { name = local.images.profile_service }
resource "docker_image" "analyzer" { name = local.images.analyzer }
resource "docker_image" "token_validator" { name = local.images.token_validator }
resource "docker_image" "web" { name = local.images.web }
resource "docker_image" "keycloak" { name = local.images.keycloak }
resource "docker_image" "dapr" { name = local.images.dapr }
resource "docker_image" "kafka" { name = local.images.kafka }
resource "docker_image" "prometheus" { name = local.images.prometheus }
resource "docker_image" "grafana" { name = local.images.grafana }
resource "docker_image" "postgres" { name = "pgvector/pgvector:pg16" }
resource "docker_image" "plain_postgres" { name = "postgres:16-alpine" }
resource "docker_image" "redis" { name = "redis:7-alpine" }
resource "docker_image" "sonarqube" { name = "sonarqube:26.12.0.136340-community" }
resource "docker_image" "splunk" { name = "splunk/splunk:latest" }

resource "docker_container" "kafka" {
  name    = "clearclaim-kafka"
  image   = docker_image.kafka.image_id
  restart = "unless-stopped"
  env = [
    "KAFKA_NODE_ID=1",
    "KAFKA_PROCESS_ROLES=broker,controller",
    "KAFKA_LISTENERS=PLAINTEXT://:9092,CONTROLLER://:9093",
    "KAFKA_ADVERTISED_LISTENERS=PLAINTEXT://kafka:9092",
    "KAFKA_CONTROLLER_LISTENER_NAMES=CONTROLLER",
    "KAFKA_LISTENER_SECURITY_PROTOCOL_MAP=CONTROLLER:PLAINTEXT,PLAINTEXT:PLAINTEXT",
    "KAFKA_CONTROLLER_QUORUM_VOTERS=1@kafka:9093",
    "KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR=1",
    "KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR=1",
    "KAFKA_TRANSACTION_STATE_LOG_MIN_ISR=1",
    "KAFKA_GROUP_INITIAL_REBALANCE_DELAY_MS=0",
    "KAFKA_LOG_DIRS=/var/lib/kafka/data"
  ]
  volumes {
    volume_name    = docker_volume.data["kafka"].name
    container_path = "/var/lib/kafka/data"
  }
  networks_advanced {
    name    = docker_network.clearclaim.name
    aliases = ["kafka"]
  }
}

resource "docker_container" "postgres" {
  name    = "clearclaim-postgres"
  image   = docker_image.postgres.image_id
  restart = "unless-stopped"
  env     = ["POSTGRES_DB=clearclaim", "POSTGRES_USER=clearclaim", "POSTGRES_PASSWORD=${var.db_password}"]
  volumes {
    volume_name    = docker_volume.data["postgres"].name
    container_path = "/var/lib/postgresql/data"
  }
  networks_advanced {
    name    = docker_network.clearclaim.name
    aliases = ["postgres"]
  }
  healthcheck {
    test     = ["CMD-SHELL", "pg_isready -U clearclaim -d clearclaim"]
    interval = "5s"
    timeout  = "3s"
    retries  = 20
  }
}

resource "docker_container" "sonar_postgres" {
  name    = "clearclaim-sonar-postgres"
  image   = docker_image.plain_postgres.image_id
  restart = "unless-stopped"
  env     = ["POSTGRES_DB=sonar", "POSTGRES_USER=sonar", "POSTGRES_PASSWORD=${var.sonar_db_password}"]
  volumes {
    volume_name    = docker_volume.data["sonar-postgres"].name
    container_path = "/var/lib/postgresql/data"
  }
  networks_advanced {
    name    = docker_network.clearclaim.name
    aliases = ["sonar-postgres"]
  }
  healthcheck {
    test     = ["CMD-SHELL", "pg_isready -U sonar -d sonar"]
    interval = "5s"
    timeout  = "3s"
    retries  = 20
  }
}

resource "docker_container" "redis" {
  name    = "clearclaim-redis"
  image   = docker_image.redis.image_id
  restart = "unless-stopped"
  networks_advanced {
    name    = docker_network.clearclaim.name
    aliases = ["redis"]
  }
}

resource "docker_container" "keycloak" {
  name    = "clearclaim-keycloak"
  image   = docker_image.keycloak.image_id
  command = ["start-dev", "--import-realm", "--http-port=8080"]
  env     = ["KC_BOOTSTRAP_ADMIN_USERNAME=admin", "KC_BOOTSTRAP_ADMIN_PASSWORD=${var.keycloak_admin_password}", "CLEARCLAIM_PUBLIC_URL=${local.web_url}", "KC_HOSTNAME=${local.keycloak_url}", "KC_PROXY_HEADERS=xforwarded", "KC_HTTP_ENABLED=true"]
  ports {
    internal = 8080
    external = var.keycloak_port
  }
  networks_advanced {
    name    = docker_network.clearclaim.name
    aliases = ["keycloak"]
  }
  restart = "unless-stopped"
}

resource "docker_container" "splunk" {
  name    = "clearclaim-splunk"
  image   = docker_image.splunk.image_id
  restart = "unless-stopped"
  env = [
    "SPLUNK_START_ARGS=--accept-license",
    "SPLUNK_GENERAL_TERMS=--accept-sgt-current-at-splunk-com",
    "SPLUNK_PASSWORD=${var.splunk_password}",
    "SPLUNK_HEC_TOKEN=${var.splunk_hec_token}",
    "SPLUNK_HEC_SSL=false"
  ]
  ports {
    internal = 8000
    external = var.splunk_web_port
    ip       = "127.0.0.1"
  }
  ports {
    internal = 8088
    external = var.splunk_hec_port
    ip       = "127.0.0.1"
  }
  volumes {
    volume_name    = docker_volume.data["splunk-var"].name
    container_path = "/opt/splunk/var"
  }
  volumes {
    volume_name    = docker_volume.data["splunk-etc"].name
    container_path = "/opt/splunk/etc"
  }
  networks_advanced {
    name    = docker_network.clearclaim.name
    aliases = ["splunk"]
  }
  healthcheck {
    test         = ["CMD-SHELL", "curl -fsS -H \"Authorization: Splunk $${SPLUNK_HEC_TOKEN}\" http://localhost:8088/services/collector/health/1.0"]
    interval     = "10s"
    timeout      = "5s"
    retries      = 30
    start_period = "75s"
  }
}

resource "docker_container" "sonarqube" {
  name    = "clearclaim-sonarqube"
  image   = docker_image.sonarqube.image_id
  restart = "unless-stopped"
  env = [
    "SONAR_JDBC_URL=jdbc:postgresql://sonar-postgres:5432/sonar",
    "SONAR_JDBC_USERNAME=sonar",
    "SONAR_JDBC_PASSWORD=${var.sonar_db_password}"
  ]
  ports {
    internal = 9000
    external = var.sonarqube_port
    ip       = "127.0.0.1"
  }
  volumes {
    volume_name    = docker_volume.data["sonarqube-data"].name
    container_path = "/opt/sonarqube/data"
  }
  volumes {
    volume_name    = docker_volume.data["sonarqube-extensions"].name
    container_path = "/opt/sonarqube/extensions"
  }
  volumes {
    volume_name    = docker_volume.data["sonarqube-logs"].name
    container_path = "/opt/sonarqube/logs"
  }
  networks_advanced {
    name    = docker_network.clearclaim.name
    aliases = ["sonarqube"]
  }
  depends_on = [docker_container.sonar_postgres]
}

resource "docker_container" "analyzer" {
  name    = "clearclaim-analyzer"
  image   = docker_image.analyzer.image_id
  restart = "unless-stopped"
  env     = ["APP_API_TOKEN=${var.app_api_token}", "SPLUNK_HEC_URL=http://splunk:8088/services/collector/event", "SPLUNK_HEC_TOKEN=${var.splunk_hec_token}"]
  networks_advanced {
    name    = docker_network.clearclaim.name
    aliases = ["analyzer"]
  }
  depends_on = [docker_container.splunk]
}

resource "docker_container" "token_validator" {
  name    = "clearclaim-token-validator"
  image   = docker_image.token_validator.image_id
  restart = "unless-stopped"
  env     = ["APP_API_TOKEN=${var.app_api_token}", "APP_JWK_SET_URI=http://keycloak:8080/realms/clearclaim/protocol/openid-connect/certs", "APP_ISSUER=${local.keycloak_url}/realms/clearclaim"]
  networks_advanced {
    name    = docker_network.clearclaim.name
    aliases = ["token-validator"]
  }
  depends_on = [docker_container.keycloak]
}

resource "docker_container" "profile_service" {
  name    = "clearclaim-profile-service"
  image   = docker_image.profile_service.image_id
  restart = "unless-stopped"
  env = [
    "SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/clearclaim",
    "SPRING_DATASOURCE_USERNAME=clearclaim",
    "SPRING_DATASOURCE_PASSWORD=${var.db_password}",
    "APP_JWK_SET_URI=http://keycloak:8080/realms/clearclaim/protocol/openid-connect/certs",
    "APP_ISSUER=${local.keycloak_url}/realms/clearclaim",
    "APP_API_TOKEN=${var.app_api_token}"
  ]
  networks_advanced {
    name    = docker_network.clearclaim.name
    aliases = ["profile-service"]
  }
  depends_on = [docker_container.postgres, docker_container.keycloak]
}

resource "docker_container" "gateway" {
  name    = "clearclaim-gateway"
  image   = docker_image.gateway.image_id
  restart = "unless-stopped"
  env = [
    "APP_JWK_SET_URI=http://keycloak:8080/realms/clearclaim/protocol/openid-connect/certs",
    "APP_ISSUER=${local.keycloak_url}/realms/clearclaim",
    "APP_DAPR_URL=http://dapr-gateway:3503",
    "APP_DAPR_API_TOKEN=${var.dapr_api_token}",
    "APP_CLAIMS_APP_ID=clearclaim-api",
    "APP_PROFILE_APP_ID=clearclaim-profile"
  ]
  ports {
    internal = 8081
    external = var.api_port
  }
  networks_advanced {
    name    = docker_network.clearclaim.name
    aliases = ["gateway"]
  }
  depends_on = [docker_container.keycloak]
}

resource "docker_container" "dapr_api" {
  name    = "clearclaim-dapr-api"
  image   = docker_image.dapr.image_id
  restart = "unless-stopped"
  command = ["./daprd", "--app-id", "clearclaim-api", "--app-port", "8083", "--app-channel-address", "api", "--app-protocol", "http", "--dapr-http-port", "3500", "--resources-path", "/components"]
  env     = ["DAPR_API_TOKEN=${var.dapr_api_token}", "APP_API_TOKEN=${var.app_api_token}"]
  networks_advanced {
    name    = docker_network.clearclaim.name
    aliases = ["dapr-api"]
  }
  depends_on = [docker_container.api, docker_container.redis, docker_container.kafka]
}

resource "docker_container" "dapr_gateway" {
  name    = "clearclaim-dapr-gateway"
  image   = docker_image.dapr.image_id
  restart = "unless-stopped"
  command = ["./daprd", "--app-id", "clearclaim-gateway", "--app-port", "8081", "--app-channel-address", "gateway", "--app-protocol", "http", "--dapr-http-port", "3503", "--resources-path", "/components"]
  env     = ["DAPR_API_TOKEN=${var.dapr_api_token}", "APP_API_TOKEN=${var.app_api_token}"]
  networks_advanced {
    name    = docker_network.clearclaim.name
    aliases = ["dapr-gateway"]
  }
  depends_on = [docker_container.gateway, docker_container.redis, docker_container.kafka]
}

resource "docker_container" "dapr_profile" {
  name    = "clearclaim-dapr-profile"
  image   = docker_image.dapr.image_id
  restart = "unless-stopped"
  command = ["./daprd", "--app-id", "clearclaim-profile", "--app-port", "8084", "--app-channel-address", "profile-service", "--app-protocol", "http", "--dapr-http-port", "3504", "--resources-path", "/components"]
  env     = ["APP_API_TOKEN=${var.app_api_token}"]
  networks_advanced {
    name    = docker_network.clearclaim.name
    aliases = ["dapr-profile"]
  }
  depends_on = [docker_container.profile_service, docker_container.redis]
}

resource "docker_container" "dapr_analyzer" {
  name    = "clearclaim-dapr-analyzer"
  image   = docker_image.dapr.image_id
  restart = "unless-stopped"
  command = ["./daprd", "--app-id", "clearclaim-analyzer", "--app-port", "8000", "--app-channel-address", "analyzer", "--app-protocol", "http", "--dapr-http-port", "3501", "--resources-path", "/components"]
  env     = ["APP_API_TOKEN=${var.app_api_token}"]
  networks_advanced {
    name    = docker_network.clearclaim.name
    aliases = ["dapr-analyzer"]
  }
  depends_on = [docker_container.analyzer, docker_container.redis, docker_container.kafka]
}

resource "docker_container" "dapr_validator" {
  name    = "clearclaim-dapr-validator"
  image   = docker_image.dapr.image_id
  restart = "unless-stopped"
  command = ["./daprd", "--app-id", "clearclaim-token-validator", "--app-port", "8082", "--app-channel-address", "token-validator", "--app-protocol", "http", "--dapr-http-port", "3502", "--resources-path", "/components"]
  env     = ["APP_API_TOKEN=${var.app_api_token}"]
  networks_advanced {
    name    = docker_network.clearclaim.name
    aliases = ["dapr-validator"]
  }
  depends_on = [docker_container.token_validator, docker_container.redis]
}

resource "docker_container" "api" {
  name    = "clearclaim-api"
  image   = docker_image.api.image_id
  restart = "unless-stopped"
  env = [
    "SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/clearclaim",
    "SPRING_DATASOURCE_USERNAME=clearclaim",
    "SPRING_DATASOURCE_PASSWORD=${var.db_password}",
    "SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_ISSUER_URI=${local.keycloak_url}/realms/clearclaim",
    "APP_JWK_SET_URI=http://keycloak:8080/realms/clearclaim/protocol/openid-connect/certs",
    "APP_DAPR_URL=http://dapr-api:3500",
    "APP_TOKEN_VALIDATOR_ID=clearclaim-token-validator",
    "APP_DAPR_API_TOKEN=${var.dapr_api_token}",
    "APP_API_TOKEN=${var.app_api_token}",
    "SPRING_APPLICATION_NAME=clearclaim-api"
  ]
  networks_advanced {
    name    = docker_network.clearclaim.name
    aliases = ["api"]
  }
  healthcheck {
    test     = ["CMD", "curl", "-f", "http://localhost:8083/api/health"]
    interval = "10s"
    timeout  = "4s"
    retries  = 15
  }
  depends_on = [docker_container.postgres, docker_container.keycloak, docker_container.analyzer, docker_container.token_validator]
}

resource "docker_container" "prometheus" {
  name    = "clearclaim-prometheus"
  image   = docker_image.prometheus.image_id
  restart = "unless-stopped"
  ports {
    internal = 9090
    external = var.prometheus_port
    ip       = "127.0.0.1"
  }
  networks_advanced {
    name    = docker_network.clearclaim.name
    aliases = ["prometheus"]
  }
  depends_on = [docker_container.api, docker_container.gateway, docker_container.profile_service, docker_container.analyzer]
}

resource "docker_container" "grafana" {
  name    = "clearclaim-grafana"
  image   = docker_image.grafana.image_id
  restart = "unless-stopped"
  env     = ["GF_SECURITY_ADMIN_USER=admin", "GF_SECURITY_ADMIN_PASSWORD=${var.grafana_admin_password}", "GF_USERS_ALLOW_SIGN_UP=false"]
  ports {
    internal = 3000
    external = var.grafana_port
    ip       = "127.0.0.1"
  }
  volumes {
    volume_name    = docker_volume.data["grafana"].name
    container_path = "/var/lib/grafana"
  }
  networks_advanced {
    name    = docker_network.clearclaim.name
    aliases = ["grafana"]
  }
  depends_on = [docker_container.prometheus]
}

resource "docker_container" "web" {
  name    = "clearclaim-web"
  image   = docker_image.web.image_id
  restart = "unless-stopped"
  env     = ["CLEARCLAIM_KEYCLOAK_URL=${local.keycloak_url}"]
  ports {
    internal = 80
    external = var.web_port
  }
  networks_advanced {
    name    = docker_network.clearclaim.name
    aliases = ["web"]
  }
  depends_on = [docker_container.gateway]
}
