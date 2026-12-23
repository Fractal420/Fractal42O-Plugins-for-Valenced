import { callNativeMethod } from '@valenced/modules/native'
import type { BubbleStatus, NativeBubbleConfig } from './types'

/** Starts the native message view hooks and bubble styling. */
export async function hookBubbles(): Promise<boolean | null> {
	try {
		return await callNativeMethod('fractal420.chat-bubbles.hook', [])
	} catch (err) {
		console.warn('[ChatBubbles] hook failed:', err)
		return null
	}
}

/** Stops styling new and existing message views. */
export async function unhookBubbles(): Promise<boolean | null> {
	try {
		return await callNativeMethod('fractal420.chat-bubbles.unhook', [])
	} catch (err) {
		console.warn('[ChatBubbles] unhook failed:', err)
		return null
	}
}

/** Sends the current look and options to the native hooks. */
export async function configureBubbles(
	config: NativeBubbleConfig,
): Promise<boolean | null> {
	try {
		return await callNativeMethod('fractal420.chat-bubbles.configure', [config])
	} catch (err) {
		console.warn('[ChatBubbles] configure failed:', err)
		return null
	}
}

/** Reads the native hook state for the settings screen. */
export async function getBubbleStatus(): Promise<BubbleStatus | null> {
	try {
		return await callNativeMethod('fractal420.chat-bubbles.status', [])
	} catch (err) {
		console.warn('[ChatBubbles] status failed:', err)
		return null
	}
}

declare module '@valenced/modules/native' {
	interface NativeMethods {
		'fractal420.chat-bubbles.hook': [[], boolean | null]
		'fractal420.chat-bubbles.unhook': [[], boolean | null]
		'fractal420.chat-bubbles.configure': [
			[config: NativeBubbleConfig],
			boolean | null,
		]
		'fractal420.chat-bubbles.status': [[], BubbleStatus | null]
	}
}
