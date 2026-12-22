# valenced-plugins-settings-ui

Use this skill when changing a plugin settings screen or adding a settings UI.

## Steps

1. Put the screen in `plugins/<name>/js/settings.tsx` and register it in `js/index.ts` as `SettingsComponent`.
2. Use Valenced and Discord components, not custom UI:
   - `import Page from '@valenced/components/Page'`
   - `import { Design } from '@valenced/discord/design'` and take `Button`, `Stack`, `TableRow`, `TableRowGroup`, `Text` from `Design`
   - `ToastActionCreators.open('ID', { text, variant: 'success' | 'critical' })` from `@valenced/discord/actions`
   - `reloadApp` from `@valenced/modules/native/app` for a restart button
   - Wrap the page in `ScrollView` and `Page spacing={16}`.
3. Keep the pattern from `plugins/app-backup/js/settings.tsx`:
   - `SettingsComponent` takes `PluginSettingsComponent` props.
   - `useEffect` loads status on mount; `useCallback` for refresh; `busy` disables rows and buttons while a native call runs.
   - Show errors with a critical toast. Catch every promise and return a clear message.
   - Use `TableRowGroup` with `TableRow` for actions and status. Use `Button variant="primary"` for the main action and `variant="secondary"` for cancel.
   - Tell the user when the app must restart. Do not hide a pending state.
4. Keep text short and plain. Explain what the action does and what it changes.
5. Call native methods only through wrappers in `js/native.ts`. Do not call a method before the app context is ready; show the native error in a toast instead.
6. Run `bun run lint` and `bun run lint:types`. If you change native methods too, follow `valenced-plugins-android-native`.
7. Test the screen in Valenced when possible. If not tested, say so.
