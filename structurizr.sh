#!/usr/bin/env bash
exec java --enable-native-access=ALL-UNNAMED -jar structurizr-application/target/structurizr-*.war "$@"
