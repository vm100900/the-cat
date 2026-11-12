# Release prep report (0.1.0-alpha.1)

Changed: gradle.properties (mod_version), build.gradle (jar includes LICENSE), src/main/resources/fabric.mod.json (authors, description, BSD-3-Clause, fabric-api >=0.165.2+26.3), docs/superpowers/plans/2026-11-05-the-cat.md (version mention).
Created: LICENSE, docs/release/{curseforge-description.md,CHANGELOG.md,release-checklist.md}.
Jar: build/libs/thecat-0.1.0-alpha.1.jar, SHA-256 3d0a7ead2e25bf0221fff13192d82b78a08f43f5d54ecd98838f8e0fc151dc0e
Build: passed (151 unit tests, 65 gametests). Stale 0.1.0 jars removed from build/libs.
License: LICENSE (BSD-3-Clause, Copyright (c) 2026, Viren Vijay Mane) is in the jar as LICENSE_thecat. CC0 no longer appears anywhere.
Jar verified: fabric.mod.json version 0.1.0-alpha.1, assets (dog_pen_dirt, sleep_z particle json+png), data (skyblock preset, pen loot table, prize_pool, food_tiers), client classes.
Fabric dependency: the dedicated-server gametest loaded the mod (log lists thecat 0.1.0-alpha.1) with ">=0.165.2+26.3", so the loader accepts it.
Not verified: real client behaviour; no icon exists; no URLs added; CurseForge game-version availability.
