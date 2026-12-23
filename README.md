![Fractal420](FractalLogo.jpg)

# Valenced Plugins

**A collection of plugins by [Fractal420](https://github.com/Fractal420).**

Plugins I've built and brought over to Valenced.

## Installation

Add this repository through **Settings → General → Plugins → Add Repository**.

```text
https://fractal420.github.io/Fractal42O-Plugins-for-Valenced/
```

---

## What's Inside

### ✦ Original

Plugins developed for this repository.

| Plugin | About |
|:--|:--|
| **[App Backup](plugins/app-backup)** | Saves the app data folder to a ZIP file and restores it on the next start, so you can move your data to another install of Valenced. Use Settings → App Backup. |
| **[Free App Icons](plugins/free-app-icons)** | Unlocks Discord's official alternate app icons without Nitro, and pins a home screen shortcut with your own image and text. The settings screen also points to my Clone Keeper app for Discord clones with custom app icons and links to its latest release. Use Settings → App Icon after enabling. |
| **[Chat Bubbles](plugins/chat-bubbles)** | Adds side chat bubbles with Aurora, Glass and Neon styles, a custom color picker, gradient colors, grouped tails, per-person colors, rounded avatars and tap-for-time. Own messages keep the default left layout and use the accent bubble color. Use Settings → Chat Bubbles. |

### ❖ Ported

Plugins originally developed by other authors and adapted for Valenced.

| Plugin | About | Credits |
|:--|:--|:--|
| _No plugins yet._ | Ported plugins will be listed here. | |

---

## Development

Using an AI agent? Read [`AGENTS.md`](AGENTS.md) and the skills in [`docs/skills/`](docs/skills).

Requirements: Node 22.18+ (or Bun / Deno 2), JDK 25, and a GitHub token with `read:packages` access for the Valenced API.

```bash
bun install
bun run build:dev
bun run lint
bun run lint:types
```

Each plugin lives in `plugins/<name>/` with a `manifest.json`. Plugins with `src/main` contain Kotlin code. Plugins with `js/` contain TypeScript code.

Pushes to `main` trigger the release workflow. It builds new plugin versions, publishes them to the `gh-pages` branch, and regenerates `index.json`.

Set these repository secrets and variables in GitHub before the first release:

- Secret `READ_PACKAGES_TOKEN`: a token that can read packages only.
- Variable `ACKNOWLEDGE_PR_SECURITY_WARNING`: set to `true` after you require approval for external pull requests.
