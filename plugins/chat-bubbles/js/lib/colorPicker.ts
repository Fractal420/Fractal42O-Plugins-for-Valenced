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
	const clean = hex.replace(/^#/, '').trim()
	if (clean.length === 3) {
		const r = clean[0] + clean[0]
		const g = clean[1] + clean[1]
		const b = clean[2] + clean[2]
		const num = parseInt(`${r}${g}${b}`, 16)
		return Number.isNaN(num) ? null : num
	}
	if (clean.length === 6) {
		const num = parseInt(clean, 16)
		return Number.isNaN(num) ? null : num
	}
	if (clean.length === 8) {
		const num = parseInt(clean.slice(2), 16)
		return Number.isNaN(num) ? null : num
	}
	return null
}
