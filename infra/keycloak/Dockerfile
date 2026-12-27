FROM quay.io/keycloak/keycloak:26.3
COPY --chown=1000:0 clearclaim-realm.json /opt/keycloak/data/import/clearclaim-realm.json
COPY entrypoint.sh /usr/local/bin/clearclaim-keycloak-entrypoint
USER root
RUN chmod +x /usr/local/bin/clearclaim-keycloak-entrypoint
USER 1000
ENTRYPOINT ["/usr/local/bin/clearclaim-keycloak-entrypoint"]
