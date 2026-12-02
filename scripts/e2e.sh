#!/usr/bin/env bash
# Build the application WAR and run the end-to-end suite against it.
#   scripts/e2e.sh [extra maven args]
# Screenshots land in docs/screenshots/. Set PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH to reuse a
# pre-installed Chromium instead of letting Playwright download one.
set -euo pipefail
cd "$(dirname "$0")/.."
MVN="${MVN:-mvn}"
# include-playwright is activeByDefault, so it must be listed explicitly alongside e2e.
exec "$MVN" -B -pl structurizr-application -am \
  -Pinclude-playwright,e2e \
  -Dgpg.skip -Dmaven.javadoc.skip=true \
  -DexcludedGroups=IntegrationTest \
  -Dsurefire.failIfNoSpecifiedTests=false \
  verify "$@"
