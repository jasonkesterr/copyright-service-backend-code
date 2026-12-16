# Copyright Vault UK

This repository combines the local registration portal with the Copyrights UK REST API. Use fictional data only. Payment confirmation uses a local simulator. No live money moves.

| Directory | Contents |
| --- | --- |
| [front end](front%20end/) | React, Vite, TypeScript, public pages, motion assets and signed-in workflows |
| [back end code](back%20end%20code/) | Java 25, Spring Boot, Spring Modulith, PostgreSQL, Flyway, Keycloak provider and tests |
| [infrastructure](infrastructure/) | Compose settings for the integrated local services |
| [scripts](scripts/) | Same-origin development gateway and payment simulator |
| [tests](tests/) | Playwright browser journey using generated accounts and local email |

## Start on Linux

Install JDK 25, Docker with Compose v2, Node.js 22 or 24, npm, Python 3, OpenSSL and curl. Point `COPYRIGHT_JAVA_HOME` at your JDK if it is outside `~/.local/share/copyright-toolchain/jdk-25`. Keep the backend-only stack stopped while using the integrated launcher because both use the same ports.

```bash
git clone --branch codex/integrated-web-application https://github.com/jasonkesterr/copyright-service-backend-code.git
cd copyright-service-backend-code
./start-local.sh
```

Open [the local app](http://127.0.0.1:4180/) and register with a fictional address ending in `@example.test`. Get the verification code from [Mailpit](http://127.0.0.1:8025/). Sign in, start a work, upload a sample and review the server quote. The local policy supports five or ten years. The lifetime offer is unavailable.

The first run downloads dependencies, builds the service and identity extension, creates private local credentials and starts containers sequentially. The services remain running together. Keep the generated secrets with the local volumes. Press Ctrl+C in the launcher terminal, then run `./start-local.sh stop` to stop the containers without deleting data.

## Contracts and checks

The [client route map](front%20end/src/portal/endpoints.json) uses the numeric IDs from the [backend traceability matrix](back%20end%20code/API_TRACEABILITY_MATRIX.csv). See the [API documents](back%20end%20code/docs/contracts/), [backend instructions](back%20end%20code/README.md) and [database design](back%20end%20code/DATABASE_DESIGN.md). Management endpoints remain on a separate protected port.

Run these checks separately. The browser test requires the integrated stack and a local Brave or Chromium executable. It creates persistent synthetic records. Set `BROWSER_BIN` if Brave is outside `/usr/bin/brave-browser`.

```bash
(cd 'front end' && npm ci && ./node_modules/.bin/tsc --noEmit -p tsconfig.app.json && npm run build)
# With the application stopped and Docker available
(cd 'back end code' && source scripts/use-java25.sh && ./mvnw clean verify)
# With the local stack running
npm install --no-save --package-lock=false playwright
node tests/journey.cjs
```

This is a development setup. The loopback gateway, test identity realm, test certificate authority and simulated payment peer are for local testing. Provider acceptance and production policy configuration remain separate work.
