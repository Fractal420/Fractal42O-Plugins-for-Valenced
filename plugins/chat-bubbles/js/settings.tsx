import Page from '@valenced/components/Page'
import { Design } from '@valenced/discord/design'
import { useEffect, useState } from 'react'
import { ScrollView, TouchableOpacity, View } from 'react-native'
import { DEFAULTS } from './defaults'
import {
	colorIntToHex,
	colorIntToHsv,
	colorIntToRgb,
	hexToColorInt,
	hsvToColorInt,
	hsvToHex,
	isLightColor,
	PRESET_COLORS,
} from './lib/colorPicker'
import { updateBubbleAppearance } from './lib/manager'
import { argbToRgba, buildNativeConfig } from './lib/theme'
import { getBubbleStatus } from './native'
import type { PluginSettingsComponent } from '@valenced/plugins/types'
import type { ComponentProps } from 'react'
import type { HsvColor } from './lib/colorPicker'
import type { BubbleStyle, ChatBubblesStorage } from './types'

const { Card, Slider, TableRowGroup, TableSwitchRow, Text, TextInput } = Design

const STYLE_OPTIONS: Array<{ id: BubbleStyle; label: string; hint: string }> = [
	{ id: 'aurora', label: 'Aurora', hint: 'Glow gradient' },
	{ id: 'glass', label: 'Glass', hint: 'Soft and clear' },
	{ id: 'neon', label: 'Neon', hint: 'Bright outline' },
]

type Props = ComponentProps<
	PluginSettingsComponent<{ jsonStorage: ChatBubblesStorage }>
>

export default function SettingsComponent({ api }: Props) {
	const stored = api.jsonStorage.use() ?? {}
	const settings: ChatBubblesStorage = { ...DEFAULTS, ...stored }
	const currentAccent =
		typeof settings.accentColor === 'number' ? settings.accentColor : 0x5865f2
	const [hexText, setHexText] = useState(() => colorIntToHex(currentAccent))
	const [hsv, setHsv] = useState(() => colorIntToHsv(currentAccent))
	const [status, setStatus] = useState('Checking bubble engine...')
	const hexIsValid = hexText.trim() === '' || hexToColorInt(hexText) !== null

	useEffect(() => {
		const hex = colorIntToHex(currentAccent)
		setHsv(prev =>
			hsvToHex(prev) === hex ? prev : colorIntToHsv(currentAccent),
		)
	}, [currentAccent])

	useEffect(() => {
		let alive = true
		void getBubbleStatus()
			.then(result => {
				if (!alive) return
				if (result?.hooked) {
					const count = typeof result.styled === 'number' ? result.styled : 0
					setStatus(`Active — ${count} messages styled`)
				} else {
					setStatus(`Not active${result?.error ? `: ${result.error}` : ''}`)
				}
			})
			.catch(() => {
				if (alive) setStatus('Not active: native status unavailable')
			})
		return () => {
			alive = false
		}
	}, [])

	const update = (patch: Partial<ChatBubblesStorage>) => {
		api.jsonStorage.set(patch)
		updateBubbleAppearance({ ...settings, ...patch })
	}

	const applyAccent = (color: number) => {
		setHexText(colorIntToHex(color))
		setHsv(colorIntToHsv(color))
		update({ accentColor: color })
	}

	const applyHsv = (patch: Partial<HsvColor>) => {
		const next = { ...hsv, ...patch }
		setHsv(next)
		const color = hsvToColorInt(next)
		setHexText(colorIntToHex(color))
		update({ accentColor: color })
	}

	const palette = buildNativeConfig(settings)
	const rgb = colorIntToRgb(currentAccent)

	return (
		<ScrollView>
			<Page spacing={16}>
				<TableRowGroup title="Live preview">
					<Card style={{ padding: 16, gap: 12 }}>
						<View style={{ gap: 8 }}>
							<View
								style={{
									alignSelf: 'flex-start',
									maxWidth: '80%',
									backgroundColor: argbToRgba(palette.otherBg),
									borderColor: argbToRgba(palette.otherBorder),
									borderWidth: palette.borderWidth,
									borderRadius: settings.bubbleRadius,
									paddingHorizontal: 12,
									paddingVertical: 8,
								}}
							>
								<Text variant="body-md/normal" style={{ color: '#F2F3F5' }}>
									Hey! New bubble look.
								</Text>
							</View>
							<View
								style={{
									alignSelf: 'flex-end',
									maxWidth: '80%',
									backgroundColor: argbToRgba(palette.ownTop),
									borderColor: argbToRgba(palette.ownBorder),
									borderWidth: palette.borderWidth,
									borderRadius: settings.bubbleRadius,
									borderBottomRightRadius: 6,
									paddingHorizontal: 12,
									paddingVertical: 8,
								}}
							>
								<Text variant="body-md/normal" style={{ color: '#FFFFFF' }}>
									Rebuilt for the new Valenced.
								</Text>
							</View>
						</View>
					</Card>
				</TableRowGroup>

				<TableRowGroup title="Bubble style">
					<Card style={{ padding: 12, gap: 10 }}>
						<View style={{ flexDirection: 'row', gap: 8 }}>
							{STYLE_OPTIONS.map(option => {
								const selected = settings.style === option.id
								return (
									<TouchableOpacity
										key={option.id}
										onPress={() => update({ style: option.id })}
										style={{
											flex: 1,
											padding: 12,
											borderRadius: 12,
											borderWidth: selected ? 2 : 1,
											borderColor: selected
												? '#5865F2'
												: 'rgba(255,255,255,0.16)',
											backgroundColor: 'rgba(255,255,255,0.04)',
										}}
									>
										<Text variant="body-md/semibold" color="text-strong">
											{option.label}
										</Text>
										<Text
											variant="body-sm/medium"
											color="text-muted"
											style={{ marginTop: 4 }}
										>
											{option.hint}
										</Text>
									</TouchableOpacity>
								)
							})}
						</View>
						<View style={{ gap: 8 }}>
							<Text variant="body-sm/semibold" color="text-muted">
								BUBBLE ROUNDNESS: {Math.round(settings.bubbleRadius)} dp
							</Text>
							<Slider
								value={settings.bubbleRadius}
								minValue={6}
								maxValue={28}
								step={1}
								onChange={(val: number) => update({ bubbleRadius: val })}
							/>
						</View>
						<View style={{ gap: 8 }}>
							<Text variant="body-sm/semibold" color="text-muted">
								MAX BUBBLE WIDTH: {Math.round(settings.maxWidth)}%
							</Text>
							<Slider
								value={settings.maxWidth}
								minValue={55}
								maxValue={90}
								step={1}
								onChange={(val: number) => update({ maxWidth: val })}
							/>
						</View>
						<View style={{ gap: 8 }}>
							<Text variant="body-sm/semibold" color="text-muted">
								OPACITY: {Math.round(settings.bubbleOpacity)}%
							</Text>
							<Slider
								value={settings.bubbleOpacity}
								minValue={30}
								maxValue={100}
								step={5}
								onChange={(val: number) => update({ bubbleOpacity: val })}
							/>
						</View>
					</Card>
				</TableRowGroup>

				<TableRowGroup title="Extras">
					<TableSwitchRow
						label="Bubble tails"
						subLabel="Show a small tail on the last bubble of a group"
						value={settings.tails}
						onValueChange={(val: boolean) => update({ tails: val })}
					/>
					<TableSwitchRow
						label="Tap bubble for time"
						subLabel="Tap a bubble to show the message time"
						value={settings.tapForTime}
						onValueChange={(val: boolean) => update({ tapForTime: val })}
					/>
					<TableSwitchRow
						label="Color by person"
						subLabel="Give each person a different bubble color"
						value={settings.colorByPerson}
						onValueChange={(val: boolean) => update({ colorByPerson: val })}
					/>
					<TableSwitchRow
						label="Show in servers"
						subLabel="Turn off to keep bubbles only in DMs and group DMs"
						value={settings.showInServers}
						onValueChange={(val: boolean) => update({ showInServers: val })}
					/>
				</TableRowGroup>

				<TableRowGroup title="Accent and avatars">
					<TableSwitchRow
						label="Custom accent color"
						subLabel="Tint your bubbles and outlines with your own color"
						value={settings.customAccent}
						onValueChange={(val: boolean) => {
							if (val) {
								setHexText(colorIntToHex(currentAccent))
								setHsv(colorIntToHsv(currentAccent))
							}
							update({ customAccent: val })
						}}
					/>
					<TableSwitchRow
						label="Rounded avatars"
						subLabel="Change the shape of profile pictures in chat"
						value={settings.avatarRadius > 0}
						onValueChange={(val: boolean) =>
							update({ avatarRadius: val ? 12 : 0 })
						}
					/>
					<Card style={{ padding: 16, gap: 16 }}>
						<View style={{ gap: 8 }}>
							<Text variant="body-sm/semibold" color="text-muted">
								AVATAR CORNERS: {Math.round(settings.avatarRadius)} dp
							</Text>
							<Slider
								value={settings.avatarRadius}
								minValue={0}
								maxValue={24}
								step={1}
								onChange={(val: number) => update({ avatarRadius: val })}
							/>
						</View>
						{settings.customAccent ? (
							<>
								<View style={{ gap: 10 }}>
									<Text variant="body-sm/semibold" color="text-muted">
										CURRENT COLOR
									</Text>
									<View
										style={{
											flexDirection: 'row',
											alignItems: 'center',
											gap: 12,
										}}
									>
										<View
											style={{
												width: 56,
												height: 56,
												borderRadius: 16,
												backgroundColor: colorIntToHex(currentAccent),
												borderWidth: 2,
												borderColor: 'rgba(255,255,255,0.28)',
											}}
										/>
										<View style={{ flex: 1, gap: 2 }}>
											<Text variant="body-md/semibold" color="text-strong">
												{colorIntToHex(currentAccent)}
											</Text>
											<Text variant="body-sm/medium" color="text-muted">
												RGB {rgb.r}, {rgb.g}, {rgb.b}
											</Text>
										</View>
									</View>
								</View>
								<Text variant="body-sm/semibold" color="text-muted">
									PRESET COLORS
								</Text>
								<View
									style={{
										flexDirection: 'row',
										flexWrap: 'wrap',
										gap: 12,
										justifyContent: 'flex-start',
									}}
								>
									{PRESET_COLORS.map(preset => {
										const isSelected =
											(currentAccent & 0xffffff) === (preset.int & 0xffffff)
										const markerColor = isLightColor(preset.int)
											? '#111214'
											: '#FFFFFF'
										return (
											<TouchableOpacity
												key={preset.hex}
												accessibilityRole="button"
												accessibilityLabel={preset.name}
												accessibilityState={{ selected: isSelected }}
												onPress={() => applyAccent(preset.int)}
												style={{
													width: 38,
													height: 38,
													borderRadius: 19,
													backgroundColor: preset.hex,
													alignItems: 'center',
													justifyContent: 'center',
													borderWidth: isSelected ? 3 : 1,
													borderColor: isSelected
														? '#FFFFFF'
														: 'rgba(255,255,255,0.2)',
												}}
											>
												{isSelected ? (
													<View
														style={{
															width: 10,
															height: 10,
															borderRadius: 5,
															backgroundColor: markerColor,
														}}
													/>
												) : null}
											</TouchableOpacity>
										)
									})}
								</View>
								<Text variant="body-sm/semibold" color="text-muted">
									FINE TUNE
								</Text>
								<View style={{ gap: 10 }}>
									<View style={{ gap: 6 }}>
										<Text variant="body-sm/semibold" color="text-muted">
											HUE: {Math.round(hsv.h)}°
										</Text>
										<Slider
											value={hsv.h}
											minValue={0}
											maxValue={360}
											step={1}
											onChange={(val: number) => applyHsv({ h: val })}
											accessibilityLabel="Hue"
										/>
									</View>
									<View style={{ gap: 6 }}>
										<Text variant="body-sm/semibold" color="text-muted">
											SATURATION: {Math.round(hsv.s)}%
										</Text>
										<Slider
											value={hsv.s}
											minValue={0}
											maxValue={100}
											step={1}
											onChange={(val: number) => applyHsv({ s: val })}
											accessibilityLabel="Saturation"
										/>
									</View>
									<View style={{ gap: 6 }}>
										<Text variant="body-sm/semibold" color="text-muted">
											BRIGHTNESS: {Math.round(hsv.v)}%
										</Text>
										<Slider
											value={hsv.v}
											minValue={0}
											maxValue={100}
											step={1}
											onChange={(val: number) => applyHsv({ v: val })}
											accessibilityLabel="Brightness"
										/>
									</View>
								</View>
								<View style={{ gap: 4 }}>
									<TextInput
										label="Hex color"
										placeholder="#5865F2"
										value={hexText}
										maxLength={9}
										onChange={(text: string) => {
											setHexText(text)
											const parsed = hexToColorInt(text)
											if (parsed !== null) {
												setHsv(colorIntToHsv(parsed))
												update({ accentColor: parsed })
											}
										}}
									/>
									<Text
										variant="body-sm/medium"
										color="text-muted"
										style={hexIsValid ? undefined : { color: '#F23F43' }}
									>
										{hexIsValid
											? 'Hex updates as you move the sliders.'
											: 'Use 3 or 6 hex digits, like #FF6B35.'}
									</Text>
								</View>
							</>
						) : null}
					</Card>
				</TableRowGroup>

				<TableRowGroup title="Engine">
					<Card style={{ padding: 16 }}>
						<Text variant="body-sm/medium" color="text-muted">
							{status}
						</Text>
					</Card>
				</TableRowGroup>

				<Text variant="body-sm/medium" color="text-muted">
					Bubbles are drawn on this phone only. Changes apply right away.
				</Text>
			</Page>
		</ScrollView>
	)
}
