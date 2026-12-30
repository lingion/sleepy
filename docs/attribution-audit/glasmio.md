# Glasmio dependency evidence

- Coordinate: `io.github.neoruaa.glasmio:glasmio-ui:0.1.7`
- Dependency declaration: `gradle/libs.versions.toml` and `app/build.gradle.kts`
- Upstream repository: https://github.com/NEORUAA/Glasmio
- Upstream license file: https://raw.githubusercontent.com/NEORUAA/Glasmio/main/LICENSE
- SPDX identifier: `Apache-2.0`
- Checked: 2026-12-04
- Verification: the upstream repository API reports Apache-2.0, and the referenced upstream LICENSE is the Apache License, Version 2.0.

The 2026-12-30 build resolves [SFCompose 0.1.2](https://repo.maven.apache.org/maven2/io/github/nevodev/sfcompose/0.1.2/sfcompose-0.1.2.pom)
through Glasmio icons. The published POM identifies Bill Heitbrink and declares
Apache-2.0 for the renderer. This check does not establish licensing for individual symbols.
The [build-time shrinker](../../third-party/uihelper-sfcompose/README.md) is maintained separately.
