import type {
	BubbleStyle,
	ChatBubblesStorage,
	NativeBubbleConfig,
} from '../types'

const DEFAULT_ACCENT = 0x5865f2
const PERSON_COLORS = [
	0x5865f2, 0x3ba55c, 0xd9772f, 0x9b59b6, 0x00a8fc, 0xeb459e, 0xed4245,
	0x8b5cf6,
]

function mix(a: number, b: number, amount: number): number {
	const t = Math.max(0, Math.min(1, amount))
	const red = Math.round(((a >> 16) & 0xff) * (1 - t) + ((b >> 16) & 0xff) * t)
	const green = Math.round(((a >> 8) & 0xff) * (1 - t) + ((b >> 8) & 0xff) * t)
	const blue = Math.round((a & 0xff) * (1 - t) + (b & 0xff) * t)
	return (red << 16) | (green << 8) | blue
}

export function hexToArgbString(color: number, alpha = 0xff): string {
	const argb = (((alpha & 0xff) << 24) | (color & 0xffffff)) >>> 0
	return `#${argb.toString(16).padStart(8, '0').toUpperCase()}`
}

export function argbToRgba(color: string): string {
	const raw = color.replace('#', '').trim()
	const value =
		raw.length === 6
			? (0xff000000 | parseInt(raw, 16)) >>> 0
			: parseInt(raw, 16) >>> 0
	const alpha = ((value >>> 24) & 0xff) / 255
	const red = (value >>> 16) & 0xff
	const green = (value >>> 8) & 0xff
	const blue = value & 0xff
	return `rgba(${red}, ${green}, ${blue}, ${alpha.toFixed(2)})`
}

function makeLook(style: BubbleStyle, accent: number) {
	if (style === 'glass') {
		return {
			ownTop: hexToArgbString(mix(accent, 0xffffff, 0.12), 0xb8),
			ownBottom: hexToArgbString(mix(accent, 0x8b5cf6, 0.3), 0xb8),
			ownBorder: hexToArgbString(mix(accent, 0xffffff, 0.4), 0xcc),
			ownText: hexToArgbString(0xffffff),
			otherBg: hexToArgbString(0x2b2d31, 0x9e),
			otherBorder: hexToArgbString(0xffffff, 0x4d),
			otherText: hexToArgbString(0xf2f3f5),
			palette: PERSON_COLORS.map(c =>
				hexToArgbString(mix(0x2b2d31, c, 0.55), 0xa8),
			),
			borderWidth: 1.3,
		}
	}
	if (style === 'neon') {
		return {
			ownTop: hexToArgbString(mix(accent, 0x05070d, 0.72)),
			ownBottom: hexToArgbString(mix(accent, 0x05070d, 0.86)),
			ownBorder: hexToArgbString(mix(accent, 0xffffff, 0.15)),
			ownText: hexToArgbString(0xf8faff),
			otherBg: hexToArgbString(0x111622, 0xe6),
			otherBorder: hexToArgbString(accent, 0xb0),
			otherText: hexToArgbString(0xf5f3ff),
			palette: PERSON_COLORS.map(c =>
				hexToArgbString(mix(0x0a0d14, c, 0.3), 0xf0),
			),
			borderWidth: 1.6,
		}
	}
	const dark = mix(0x1e1f22, accent, 0.1)
	return {
		ownTop: hexToArgbString(accent),
		ownBottom: hexToArgbString(mix(accent, 0x8b5cf6, 0.55)),
		ownBorder: hexToArgbString(0xffffff, 0x40),
		ownText: hexToArgbString(0xffffff),
		otherBg: hexToArgbString(dark),
		otherBorder: hexToArgbString(accent, 0x60),
		otherText: hexToArgbString(0xf2f3f5),
		palette: PERSON_COLORS.map(c => hexToArgbString(mix(dark, c, 0.68))),
		borderWidth: 1,
	}
}

export function buildNativeConfig(
	settings: ChatBubblesStorage,
): NativeBubbleConfig {
	const accent =
		settings.customAccent && typeof settings.accentColor === 'number'
			? settings.accentColor & 0xffffff
			: DEFAULT_ACCENT
	const look = makeLook(settings.style, accent)
	return {
		style: settings.style,
		...look,
		bubbleRadius: Math.round(Number(settings.bubbleRadius) || 18),
		avatarRadius: Math.round(Number(settings.avatarRadius) || 0),
		maxWidth: Math.round(Number(settings.maxWidth) || 78),
		bubbleOpacity: Math.round(Number(settings.bubbleOpacity) || 100),
		tails: settings.tails !== false,
		tapForTime: settings.tapForTime !== false,
		colorByPerson: settings.colorByPerson !== false,
		showInServers: settings.showInServers !== false,
	}
}
