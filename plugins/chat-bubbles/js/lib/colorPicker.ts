export interface HsvColor {
	h: number
	s: number
	v: number
}

export interface RgbColor {
	r: number
	g: number
	b: number
}

export const PRESET_COLORS = [
	{ name: 'Blurple', hex: '#5865F2', int: 0x5865f2 },
	{ name: 'Green', hex: '#57F287', int: 0x57f287 },
	{ name: 'Yellow', hex: '#FEE75C', int: 0xfee75c },
	{ name: 'Fuchsia', hex: '#EB459E', int: 0xeb459e },
	{ name: 'Red', hex: '#ED4245', int: 0xed4245 },
	{ name: 'Cyan', hex: '#00A8FC', int: 0x00a8fc },
	{ name: 'Dark Gray', hex: '#2B2D31', int: 0x2b2d31 },
	{ name: 'Midnight', hex: '#1E1F22', int: 0x1e1f22 },
	{ name: 'AMOLED', hex: '#111214', int: 0x111214 },
	{ name: 'White', hex: '#FFFFFF', int: 0xffffff },
]

export function colorIntToHex(color: number | null | undefined): string {
	if (typeof color !== 'number') return '#5865F2'
	const value = (color & 0xffffff) >>> 0
	return `#${value.toString(16).padStart(6, '0').toUpperCase()}`
}

export function hexToColorInt(hex: string): number | null {
	if (!hex) return null
	const clean = hex.trim().replace(/^#/, '')
	if (/^[0-9a-fA-F]{3}$/.test(clean)) {
		const r = clean[0] + clean[0]
		const g = clean[1] + clean[1]
		const b = clean[2] + clean[2]
		return parseInt(`${r}${g}${b}`, 16)
	}
	if (/^[0-9a-fA-F]{6}$/.test(clean)) return parseInt(clean, 16)
	if (/^[0-9a-fA-F]{8}$/.test(clean)) return parseInt(clean.slice(2), 16)
	return null
}

function clamp(value: number, min: number, max: number): number {
	return Math.max(min, Math.min(max, value))
}

export function colorIntToRgb(color: number): RgbColor {
	const value = color & 0xffffff
	return {
		r: (value >> 16) & 0xff,
		g: (value >> 8) & 0xff,
		b: value & 0xff,
	}
}

export function rgbToHex(r: number, g: number, b: number): string {
	const part = (value: number) =>
		Math.round(clamp(value, 0, 255))
			.toString(16)
			.padStart(2, '0')
	return `#${part(r)}${part(g)}${part(b)}`.toUpperCase()
}

function rgbToHsv(r: number, g: number, b: number): HsvColor {
	const rn = clamp(r, 0, 255) / 255
	const gn = clamp(g, 0, 255) / 255
	const bn = clamp(b, 0, 255) / 255
	const max = Math.max(rn, gn, bn)
	const min = Math.min(rn, gn, bn)
	const delta = max - min

	let h = 0
	if (delta > 0) {
		if (max === rn) h = ((gn - bn) / delta) % 6
		else if (max === gn) h = (bn - rn) / delta + 2
		else h = (rn - gn) / delta + 4
		h *= 60
		if (h < 0) h += 360
	}

	return {
		h: Math.round(h) % 360,
		s: Math.round((max === 0 ? 0 : delta / max) * 100),
		v: Math.round(max * 100),
	}
}

export function colorIntToHsv(color: number): HsvColor {
	const { r, g, b } = colorIntToRgb(color)
	return rgbToHsv(r, g, b)
}

export function hsvToRgb(hsv: HsvColor): RgbColor {
	const h = ((hsv.h % 360) + 360) % 360
	const s = clamp(hsv.s, 0, 100) / 100
	const v = clamp(hsv.v, 0, 100) / 100
	const c = v * s
	const x = c * (1 - Math.abs(((h / 60) % 2) - 1))
	const m = v - c

	let rp = 0
	let gp = 0
	let bp = 0
	if (h < 60) {
		rp = c
		gp = x
	} else if (h < 120) {
		rp = x
		gp = c
	} else if (h < 180) {
		gp = c
		bp = x
	} else if (h < 240) {
		gp = x
		bp = c
	} else if (h < 300) {
		rp = x
		bp = c
	} else {
		rp = c
		bp = x
	}

	return {
		r: Math.round((rp + m) * 255),
		g: Math.round((gp + m) * 255),
		b: Math.round((bp + m) * 255),
	}
}

export function hsvToHex(hsv: HsvColor): string {
	const { r, g, b } = hsvToRgb(hsv)
	return rgbToHex(r, g, b)
}

export function hsvToColorInt(hsv: HsvColor): number {
	const { r, g, b } = hsvToRgb(hsv)
	return (r << 16) | (g << 8) | b
}

export function isLightColor(color: number): boolean {
	const { r, g, b } = colorIntToRgb(color)
	return (0.299 * r + 0.587 * g + 0.114 * b) / 255 >= 0.62
}
