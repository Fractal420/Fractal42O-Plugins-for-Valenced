import Page from '@valenced/components/Page'
import { ToastActionCreators } from '@valenced/discord/actions'
import { Design } from '@valenced/discord/design'
import { useState } from 'react'
import {
	Image,
	Linking,
	ScrollView,
	StyleSheet,
	TurboModuleRegistry,
	View,
} from 'react-native'
import { pinShortcut, saveIcon } from './native'
import type { PluginSettingsComponent } from '@valenced/plugins/types'
import type { ComponentProps } from 'react'
import type { TurboModule } from 'react-native'

const { Button, Stack, TableRow, TableRowGroup, Text, TextInput } = Design

export interface Settings {
	iconPath?: string
	shortcutLabel?: string
}

// react-native-image-crop-picker, which Discord bundles for its own image uploads
interface ImageCropPicker extends TurboModule {
	openPicker(options: object): Promise<{ path: string }>
}

type Props = ComponentProps<PluginSettingsComponent<{ jsonStorage: Settings }>>

function showErrorToast(e: unknown) {
	ToastActionCreators.open('FREE_APP_ICONS_ERROR', {
		text: e instanceof Error ? e.message : String(e),
		variant: 'critical',
	})
}

const CLONE_KEEPER_RELEASE_URL =
	'https://github.com/Fractal420/clone-keeper/releases/latest'

const styles = StyleSheet.create({
	preview: { width: 96, height: 96, borderRadius: 20 },
	previewRow: { alignItems: 'center', paddingVertical: 8 },
})

export default function SettingsComponent({ api }: Props) {
	const settings = api.jsonStorage.use() ?? {}
	const [busy, setBusy] = useState(false)
	const iconPath = settings.iconPath
	const label = settings.shortcutLabel ?? 'Discord'

	const run = (task: () => Promise<void>) => {
		setBusy(true)
		task()
			.catch(showErrorToast)
			.finally(() => setBusy(false))
	}

	const pickImage = async () => {
		const picker =
			TurboModuleRegistry.get<ImageCropPicker>('RNCImageCropPicker')
		if (!picker) throw new Error('Image picker is unavailable')

		let picked: { path: string }
		try {
			picked = await picker.openPicker({
				mediaType: 'photo',
				multiple: false,
				cropping: true,
				width: 512,
				height: 512,
				compressImageQuality: 1,
				forceJpg: false,
			})
		} catch (e) {
			if ((e as { code?: string }).code === 'E_PICKER_CANCELLED') return
			throw e
		}

		const path = await saveIcon(picked.path)
		api.jsonStorage.set({ iconPath: path })
	}

	const pin = async () => {
		const pinned = await pinShortcut(label.trim() || 'Discord')
		if (!pinned) throw new Error('The launcher did not pin the shortcut')
		ToastActionCreators.open('FREE_APP_ICONS_PINNED', {
			text: 'Shortcut pinned. Check your home screen.',
			variant: 'success',
		})
	}

	const openRelease = async () => {
		await Linking.openURL(CLONE_KEEPER_RELEASE_URL)
	}

	return (
		<ScrollView>
			<Page spacing={16}>
				<TableRowGroup title="Custom app icon">
					<TableRow
						label="Choose image"
						subLabel={
							iconPath ? 'Image saved' : 'Pick an image file for your shortcut'
						}
						arrow
						disabled={busy}
						onPress={() => run(pickImage)}
					/>
				</TableRowGroup>
				{iconPath ? (
					<View style={styles.previewRow}>
						<Image
							source={{
								uri: iconPath.startsWith('file://')
									? iconPath
									: `file://${iconPath}`,
							}}
							style={styles.preview}
						/>
					</View>
				) : null}
				<Stack spacing={8}>
					<TextInput
						label="Shortcut text"
						placeholder="Discord"
						value={label}
						maxLength={25}
						onChange={value => api.jsonStorage.set({ shortcutLabel: value })}
					/>
					<Button
						variant="primary"
						disabled={busy || !iconPath}
						text="Pin home screen shortcut"
						onPress={() => run(pin)}
					/>
					<Text variant="body-sm/medium" color="text-muted">
						Android cannot replace the real Discord app icon. This pins a home
						screen shortcut with your image that opens Discord.
					</Text>
					<Text variant="body-sm/medium" color="text-muted">
						Need a real custom app icon? Use my Clone Keeper app. It makes
						Discord clones with custom icons, which is better than a home screen
						shortcut.
					</Text>
					<Button
						variant="secondary"
						disabled={busy}
						text="Get latest Clone Keeper release"
						onPress={() => run(openRelease)}
					/>
				</Stack>
			</Page>
		</ScrollView>
	)
}
