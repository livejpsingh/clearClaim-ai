terraform {
  required_version = ">= 1.6.0"
  required_providers {
    docker = {
      source  = "kreuzwerker/docker"
      version = "4.7.0"
    }
  }
}

provider "docker" {
  host          = var.docker_host == "" ? null : var.docker_host
  ca_material   = var.docker_ca
  cert_material = var.docker_cert
  key_material  = var.docker_key
}
