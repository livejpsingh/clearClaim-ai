output "dashboard_url" {
  value = "${var.public_scheme}://${var.public_host}:${var.web_port}"
}
output "keycloak_url" {
  value = "${var.public_scheme}://${var.public_host}:${var.keycloak_port}"
}
output "api_gateway_url" {
  value = "${var.public_scheme}://${var.public_host}:${var.api_port}/api"
}
output "sonarqube_url" {
  value = "http://${var.public_host}:${var.sonarqube_port}"
}
output "splunk_url" {
  value = "http://${var.public_host}:${var.splunk_web_port}"
}
output "prometheus_url" {
  value = "http://${var.public_host}:${var.prometheus_port}"
}
output "grafana_url" {
  value = "http://${var.public_host}:${var.grafana_port}"
}
