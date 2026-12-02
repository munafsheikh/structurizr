#!/usr/bin/env bash
# Runs the Structurizr MCP server (now the "mcp" command of the main application).
exec java --enable-native-access=ALL-UNNAMED -jar structurizr-application/target/structurizr-*.war mcp "$@"
