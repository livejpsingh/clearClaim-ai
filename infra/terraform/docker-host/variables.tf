variable "docker_host" {
  description = "Docker-compatible Engine API endpoint; e.g. unix:///var/run/docker.sock or a TLS-protected cloud VM endpoint."
  type        = string
  default     = ""
}
variable "docker_ca" {
  type      = string
  sensitive = true
  default   = ""
}
variable "docker_cert" {
  type      = string
  sensitive = true
  default   = ""
}
variable "docker_key" {
  type      = string
  sensitive = true
  default   = ""
}
variable "image_namespace" {
  description = "Container registry namespace containing the CI-published ClearClaim images."
  type        = string
}
variable "image_tag" {
  description = "Immutable release tag published by CI."
  type        = string
}
variable "public_host" {
  description = "DNS name or IP clients use to reach the deployed Docker host."
  type        = string
  default     = "localhost"
}
variable "public_scheme" {
  description = "Public scheme for app and Keycloak URLs; use https behind a TLS proxy."
  type        = string
  default     = "http"
}
variable "db_password" {
  type      = string
  sensitive = true
}
variable "sonar_db_password" {
  type      = string
  sensitive = true
}
variable "keycloak_admin_password" {
  type      = string
  sensitive = true
}
variable "splunk_password" {
  type      = string
  sensitive = true
}
variable "splunk_hec_token" {
  type      = string
  sensitive = true
}
variable "grafana_admin_password" {
  type      = string
  sensitive = true
}
variable "dapr_api_token" {
  type      = string
  sensitive = true
}
variable "app_api_token" {
  type      = string
  sensitive = true
}
variable "web_port" {
  type    = number
  default = 5173
}
variable "api_port" {
  type    = number
  default = 8081
}
variable "keycloak_port" {
  type    = number
  default = 8080
}
variable "sonarqube_port" {
  type    = number
  default = 9000
}
variable "splunk_web_port" {
  type    = number
  default = 8000
}
variable "splunk_hec_port" {
  type    = number
  default = 8088
}
variable "prometheus_port" {
  type    = number
  default = 9090
}
variable "grafana_port" {
  type    = number
  default = 3000
}
