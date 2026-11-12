# Changelog

## 0.1.0-alpha.1 (initial alpha)

Minecraft 26.2 and 26.3 (one jar for both), Fabric Loader >= 0.20.1, Fabric API >= 0.161.0 (0.161.0+26.2 on 26.2, 0.165.2+26.3 on 26.3), Java 25.

### Features
- Skyblock worlds only: the mod only does anything in worlds created with its Skyblock world type. In any other world it does nothing (no island, cat, dog, chest, reset, respawn or world spawn changes, no sleep prizes) and a joining player gets one chat message saying so.
- Skyblock world preset (empty void overworld) and a 25x25 grass-and-dirt starter island with a real spruce tree, a chest with a guide book, and a pen for the dog.
- Special cat: very high health, damage immunity while calm (except the dog and starvation), no following or teleporting to the owner, void/stuck rescue with an emerge sequence, visible aura.
- Hunger bar, ordinary and premium cat foods with bond, and a 55% daily hostility roll when the cat goes unfed.
- Sleep prizes from a weighted pool that shifts with bond, plus a 2% wildcard raw-item prize.
- Immortal hostile dog that chews blocks, with sleep-by-bone (60 s), leash, fence confinement and a pen made of dog-pen dirt.
- Bloodline cats and the island reset when the whole bloodline dies (the owner dies and the island is deleted and rebuilt).
- Per-player islands 64 blocks apart, with personal respawn points.
- Verified by 159 unit tests and 72 gametests on both Minecraft 26.2 and 26.3; the same jar passes the gametest suite on both versions.

### Known limitations
- Bond does not decay when the cat goes unfed (undecided design choice).
- No mod icon and no homepage, sources or issue tracker links yet.
