import Page from '@valenced/components/Page'
import { ToastActionCreators } from '@valenced/discord/actions'
import { Design } from '@valenced/discord/design'
import { reloadApp } from '@valenced/modules/native/app'
import { useCallback, useEffect, useState } from 'react'
import { ScrollView } from 'react-native'
import { cancelRestore, getStatus, prepareRestore, saveBackup } from './native'
import type { PluginSettingsComponent } from '@valenced/plugins/types'
import type { ComponentProps } from 'react'
import type { RestoreInfo, RestoreResult } from './native'

const { Button, Stack, TableRow, TableRowGroup, Text } = Design

type Props = ComponentProps<PluginSettingsComponent>

function showErrorToast(e: unknown) {
	ToastActionCreators.open('APP_BACKUP_ERROR', {
		text: e instanceof Error ? e.message : String(e),
		variant: 'critical',
	})
}

function formatSize(bytes: number) {
	if (bytes < 1024) return `${bytes} B`
	const units = ['KB', 'MB', 'GB']
	let value = bytes / 1024
	let unit = 0
	while (value >= 1024 && unit < units.length - 1) {
		value /= 1024
		unit += 1
	}
	return `${value.toFixed(1)} ${units[unit]}`
}

export default function SettingsComponent(_props: Props) {
	const [busy, setBusy] = useState(false)
	const [pending, setPending] = useState<RestoreInfo | null>(null)
	const [result, setResult] = useState<RestoreResult | null>(null)

	const refresh = useCallback(() => {
		getStatus()
			.then(status => {
				setPending(status.hasPending ? status.pending : null)
				setResult(status.hasResult ? status.result : null)
			})
			.catch(showErrorToast)
	}, [])

	useEffect(() => {
		refresh()
	}, [refresh])

	const run = (task: () => Promise<void>) => {
		setBusy(true)
		task()
			.catch(showErrorToast)
			.finally(() => setBusy(false))
	}

	const backup = () =>
		run(async () => {
			const saved = await saveBackup()
			if (!saved) return
			ToastActionCreators.open('APP_BACKUP_SAVED', {
				text: `Backup saved: ${saved.files} files, ${formatSize(saved.bytes)}.`,
				variant: 'success',
			})
		})

	const pickRestore = () =>
		run(async () => {
			const picked = await prepareRestore()
			if (picked) setPending(picked)
		})

	const cancel = () =>
		run(async () => {
			await cancelRestore()
			setPending(null)
		})

	return (
		<ScrollView>
			<Page spacing={16}>
				<TableRowGroup title="Backup">
					<TableRow
						label="Save app data"
						subLabel="Pick where to save the backup ZIP file"
						arrow
						disabled={busy}
						onPress={backup}
					/>
					<TableRow
						label="Restore app data"
						subLabel="Pick a backup ZIP file from Valenced"
						arrow
						disabled={busy}
						onPress={pickRestore}
					/>
				</TableRowGroup>
				{pending ? (
					<>
						<TableRowGroup title="Restore is ready">
							<TableRow
								label={pending.fileName}
								subLabel="The app loads this backup on the next start. It replaces the current app data."
							/>
						</TableRowGroup>
						<Stack spacing={8}>
							<Button
								variant="primary"
								disabled={busy}
								text="Restart and restore"
								onPress={reloadApp}
							/>
							<Button
								variant="secondary"
								disabled={busy}
								text="Cancel restore"
								onPress={cancel}
							/>
						</Stack>
					</>
				) : null}
				{result ? (
					<TableRowGroup title="Last restore">
						<TableRow
							label={result.ok ? result.fileName : 'Restore failed'}
							subLabel={
								result.ok
									? result.note || `${result.files} files restored`
									: result.error || 'Could not restore the backup'
							}
						/>
					</TableRowGroup>
				) : null}
				<Stack spacing={8}>
					<Text variant="body-sm/medium" color="text-muted">
						The backup holds the app data folder, except caches. It includes
						login data, settings, and local files.
					</Text>
					<Text variant="body-sm/medium" color="text-muted">
						Keep the app open while the backup saves. Close other activity in
						the app for a cleaner copy of the databases.
					</Text>
					<Text variant="body-sm/medium" color="text-muted">
						A restore runs before the app opens its data on the next start. The
						app restarts when you tap the button above.
					</Text>
				</Stack>
			</Page>
		</ScrollView>
	)
}
