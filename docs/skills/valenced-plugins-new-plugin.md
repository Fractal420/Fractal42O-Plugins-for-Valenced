# valenced-plugins-new-plugin

Use this skill when adding a new plugin. Source: this repository's plugin layout and AGENTS rules.

## Steps

1. Pick a short kebab-case folder name and a stable `id` with the `fractal420.` prefix, for example `fractal420.example`. Never reuse or change a published `id`.
2. Create `plugins/<name>/manifest.json` from this template:
   ```json
   {
     "format": 1,
     "id": "fractal420.example",
     "name": "Example",
     "description": "Short text. Use Settings → Example to do the thing.",
     "author": "Fractal420 (https://github.com/Fractal420 \"GitHub\")",
     "version": "1.0.0",
     "dependencies": {
       "valenced.api": { "version": ">=1 <2" },
       "discord": { "version": "*" }
     },
     "dist": {
       "script": "index.js"
     }
   }
   ```
   - Add `"icon": "ImageIcon"` only when the plugin needs it.
   - For Kotlin, add `"android": { "path": "plugin.jar", "class": "fractal420.valenced.<name>.<ClassName>" }` inside `dist`.
3. Add `plugins/<name>/tsconfig.json`:
   ```json
   {
     "extends": "../../tsconfig.base.json"
   }
   ```
4. Add JS files:
   - `js/index.ts`: `import SettingsComponent from './settings'` and `export default plugin({ start({ logger }) { logger?.log?.('<Name>: ready') }, SettingsComponent })`. If there are no settings, leave out `SettingsComponent`. For saved settings, use `plugin<{ jsonStorage: Settings }>({ jsonStorage: { load: true, default: {} }, ... })`.
   - `js/settings.tsx`: follow `valenced-plugins-settings-ui`.
   - `js/native.ts`: declare and wrap each native method. Follow `valenced-plugins-android-native`.
5. For Kotlin, add `plugins/<name>/src/main/kotlin/fractal420/valenced/<name>/<ClassName>.kt` and `src/main/AndroidManifest.xml`. Follow `valenced-plugins-android-native`.
6. Add a row under **Original** in `README.md`:
   `| **[Name](plugins/<name>)** | Short text. Use Settings → Name to ... |`
7. Run `bun run lint` and `bun run lint:types`. For Kotlin, compile locally if the toolchain exists; otherwise let CI compile it.
8. Commit as Freebuff and push to `main`. The release workflow publishes the new `1.0.0` ZIP.
9. Tell the user to refresh the repository in Valenced and enable the plugin. Say what was not tested on a phone.

## Pitfalls

- Do not add a plugin to the **Ported** table unless its code comes from another author.
- Do not ship a `1.0.0` ZIP with a changed manifest version that already exists in the pool.
- Do not forget the plugin `tsconfig.json`; `bun run lint:types` builds `plugins/*/tsconfig.json`.
- Do not hardcode settings in JS when `jsonStorage` fits.
