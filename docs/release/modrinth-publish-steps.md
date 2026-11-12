# Publishing The Cat on Modrinth: step by step

Everything you need is in the `release/` folder. Modrinth takes Markdown, so `modrinth-description.md` can be pasted as is.

## 1. Make an account
1. Go to https://modrinth.com and click **Sign in** (GitHub, Discord, Google, GitLab, Steam or email all work).
2. Open your profile menu and choose **Projects**.

## 2. Create the project
1. Click **Create a project** (the + button).
2. **Name:** The Cat
3. **URL slug:** `the-cat` (becomes modrinth.com/mod/the-cat; pick another if it is taken)
4. **Visibility:** Draft for now, so you can check everything before it goes public.
5. **Summary** (one line, max 256 characters):
   > A skyblock start with a nearly immortal sleep-prize cat and a hostile immortal dog you must contain.
6. Click **Create project**.

## 3. Fill in the project page
On the project, open **Settings**:

**General**
- **Icon:** upload `release/icon-128.png` (or `logo-512.png`).

**Description**
- Open `release/modrinth-description.md`, copy everything and paste it into the description box. Check the preview.

**Tags**
- Categories: Adventure, Game Mechanics (add Mobs if offered).
- Environments: Client **Required**, Server **Required** (the mod is needed on both).
- Loader and game version tags come from the version you upload in step 5.

**License**
- Choose **BSD-3-Clause** from the list.

**Links** (optional, none exist yet): source, issues, wiki, Discord.

**Gallery**
- Upload a few in-game screenshots (the first image can be featured). None are in `release/` yet; take them in your client.

## 4. Dependencies
Fabric API must be a **required dependency** of the version (set in step 5). Search "Fabric API" in the dependency box and choose Required.

## 5. Upload the version
1. Open the **Versions** tab and click **Create a version**.
2. **Upload file:** `release/thecat-0.1.0-fabric-alpha.1.jar` as the primary file.
   - Optional: also add `thecat-0.1.0-alpha.1-sources.jar` as an additional file (mark it as "Sources jar" if asked).
3. **Version number:** `0.1.0-alpha.1`
4. **Version title:** `0.1.0-alpha.1 (alpha)`
5. **Release channel:** **Alpha**
6. **Changelog:** paste `release/CHANGELOG.md` (the 0.1.0-alpha.1 section).
7. **Loaders:** Fabric
8. **Game versions:** 26.2 and 26.3 (the same jar works on both)
9. **Dependencies:** Fabric API, Required.
10. Click **Create version**. Modrinth scans the jar and fills in the loader and version tags.

## 6. Submit for review and publish
1. Go back to the project **Settings** and check the **Publishing checklist** at the top. It lists anything missing (description, icon, license, a version, and so on).
2. Click **Submit for review**. Modrinth moderators approve it, usually within a few days. After approval, set visibility to **Public** if it isn't already.

## 7. After publishing
- Add real screenshots to the Gallery once you have them.
- For future versions, repeat step 5 with a new version number.
- Keep the alpha notice until you consider the mod stable.

## Quick facts to copy
| Field | Value |
|---|---|
| Name | The Cat |
| Mod id | thecat |
| Version | 0.1.0-alpha.1 (Alpha) |
| Loader | Fabric (Loader 0.20.1 or newer) |
| Minecraft | 26.2, 26.3 |
| Java | 25 |
| Dependency | Fabric API (required) |
| Side | Client and server, both required |
| License | BSD-3-Clause |
