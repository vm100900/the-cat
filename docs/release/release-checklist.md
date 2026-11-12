# Release checklist (nothing has been uploaded)

Jar to upload: `<repo>/release/thecat-0.1.0-fabric-alpha.1.jar` (one jar for Minecraft 26.2 and 26.3)
Optional sources jar: `<repo>/release/thecat-0.1.0-alpha.1-sources.jar`

You need to provide or decide:
- [ ] CurseForge project ID (create the project first, paste the description from `curseforge-description.md`).
- [ ] CurseForge API token, supplied through an environment variable (never commit it or put it in the repo).
- [ ] Release type: **alpha**.
- [ ] Game versions: tick both Minecraft 26.2 and 26.3, if CurseForge lists them (check the version list; also pick the Fabric mod loader and Java 25).
- [ ] Dependencies: Fabric API (required); Fabric Loader >= 0.20.1 and Java 25 in the description.
- [ ] Whether to attach the sources jar (the licence is BSD-3-Clause, so it is allowed).
- [ ] Changelog text: use the 0.1.0-alpha.1 entry from `CHANGELOG.md`.
- [ ] Optional: a mod icon, homepage, sources and issue tracker URLs (none exist yet).
- [ ] If you play-test: create the world with the **Skyblock** world type (the mod does nothing in any other world type and only sends one chat message there), and check that a normal world really gets only that message.
- [ ] Make sure the CurseForge description keeps the "Skyblock worlds only" paragraph near the top.
