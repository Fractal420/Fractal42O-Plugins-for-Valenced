import { callNativeMethod } from '@valenced/modules/native'

/** Saves the picked image as a square PNG in plugin storage. Resolves to its absolute path. */
export function saveIcon(path: string): Promise<string> {
	return callNativeMethod('fractal420.free-app-icons.saveIcon', [path])
}

/** Pins a home screen shortcut with the saved image that opens Discord. */
export function pinShortcut(label: string): Promise<boolean> {
	return callNativeMethod('fractal420.free-app-icons.pinShortcut', [label])
}

declare module '@valenced/modules/native' {
	interface NativeMethods {
		'fractal420.free-app-icons.saveIcon': [[path: string], string]
		'fractal420.free-app-icons.pinShortcut': [[label: string], boolean]
	}
}
