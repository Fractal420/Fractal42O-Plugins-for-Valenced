# valenced-plugins-settings-ui

Use this skill when adding or changing a plugin settings screen. Source: App Backup and Free App Icons settings screens.

## Steps

1. Put the screen in `plugins/<name>/js/settings.tsx` and register it in `js/index.ts` as `SettingsComponent`.
2. Use Valenced and Discord components, not custom UI:
   - `import Page from '@valenced/components/Page'`
   - `import { ToastActionCreators } from '@valenced/discord/actions'`
   - `import { Design } from '@valenced/discord/design'` and take `Button`, `Stack`, `TableRow`, `TableRowGroup`, `Text` (and `TextInput` if needed) from `Design`
   - `import { reloadApp } from '@valenced/modules/native/app'` for a restart button
   - `import { ScrollView } from 'react-native'` around `Page spacing={16}`
3. Follow the existing screen pattern:
   - `type Props = ComponentProps<PluginSettingsComponent<{ jsonStorage: Settings }>>` when the plugin has saved settings; use `ComponentProps<PluginSettingsComponent>` otherwise.
   - Read state with `api.jsonStorage.use() ?? {}` and write with `api.jsonStorage.set({ key: value })`. Persist no native paths elsewhere.
   - Load native status in `useEffect` with a `refresh` callback; set no state after unmount if you can avoid it.
   - Use one `run(task)` helper that sets `busy`, catches errors, and clears `busy` in `finally`. Pass `disabled={busy}` to rows and buttons.
   - Show errors with `ToastActionCreators.open('<PLUGIN>_ERROR', { text: message, variant: 'critical' })`. Show success with `variant: 'success'` and a short result line.
   - Use `TableRowGroup title="..."` and `TableRow label="..." subLabel="..." arrow disabled onPress` for actions and status. Use `Button variant="primary"` for the main action and `variant="secondary"` for cancel.
   - Text uses `Text variant="body-sm/medium" color="text-muted"`. Keep it short and say what the action changes.
4. For image picking, reuse Discord's bundled image crop picker through `TurboModuleRegistry.get('RNCImageCropPicker')`. Handle the cancel error code `E_PICKER_CANCELLED` as a normal return. Native `Image` URIs need a `file://` prefix when the stored path has none.
5. Restart: explain that the app must restart, then call `reloadApp`. Never hide a pending state.
6. Call native methods only through `js/native.ts` wrappers. If the app context is not ready, show the native error in a toast.
7. Error details: keep the full error text in state (`lastError`) and show a result error from native status as well. Add an `Error details` table row with a `Copy error` action that calls a native clipboard method (`ClipboardManager.setPrimaryClip` on the main thread), then shows a success toast. Toast text can cut off long errors; the settings section must show the full text.
8. Run `bun run lint` and `bun run lint:types`. If native methods changed, follow `valenced-plugins-android-native`.

## Pitfalls

- Do not import React Native `Text` or `Button` instead of `Design`.
- Do not leave a button promise uncaught; wrap it in `run`.
- Do not hardcode strings that duplicate status returned by native code.
- Test in Valenced when possible. If not tested, say so in the report.
