import { callNativeMethod } from '@valenced/modules/native'

export interface SaveResult {
	fileName: string
	files: number
	bytes: number
}

export interface RestoreInfo {
	fileName: string
	createdAt: number
	packageName: string
	size: number
}

export interface RestoreResult {
	ok: boolean
	at: number
	fileName: string
	files: number
	bytes: number
	error: string
	note: string
}

export interface BackupStatus {
	hasPending: boolean
	pending: RestoreInfo
	hasResult: boolean
	result: RestoreResult
}

/** Zips the app data folder to a file the user picks. Resolves to null if the user cancels. */
export function saveBackup(): Promise<SaveResult | null> {
	return callNativeMethod('fractal420.app-backup.save', [])
}

/** Copies a picked backup ZIP to staging for the next start. Resolves to null if the user cancels. */
export function prepareRestore(): Promise<RestoreInfo | null> {
	return callNativeMethod('fractal420.app-backup.prepareRestore', [])
}

/** Deletes the staged restore so the next start leaves the data alone. */
export function cancelRestore(): Promise<boolean> {
	return callNativeMethod('fractal420.app-backup.cancelRestore', [])
}

/** Returns the staged restore and the result of the last restore. */
export function getStatus(): Promise<BackupStatus> {
	return callNativeMethod('fractal420.app-backup.getStatus', [])
}

/** Copies text to the clipboard. */
export function copyText(text: string): Promise<boolean> {
	return callNativeMethod('fractal420.app-backup.copyText', [text])
}

declare module '@valenced/modules/native' {
	interface NativeMethods {
		'fractal420.app-backup.save': [[], SaveResult | null]
		'fractal420.app-backup.prepareRestore': [[], RestoreInfo | null]
		'fractal420.app-backup.cancelRestore': [[], boolean]
		'fractal420.app-backup.getStatus': [[], BackupStatus]
		'fractal420.app-backup.copyText': [[text: string], boolean]
	}
}
