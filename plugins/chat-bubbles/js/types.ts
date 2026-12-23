export type BubbleStyle = 'aurora' | 'glass' | 'neon'

export interface ChatBubblesStorage {
	style: BubbleStyle
	avatarRadius: number
	bubbleRadius: number
	bubbleOpacity: number
	maxWidth: number
	tails: boolean
	tapForTime: boolean
	colorByPerson: boolean
	showInServers: boolean
	customAccent: boolean
	accentColor: number | null
}

export interface NativeBubbleConfig {
	style: BubbleStyle
	ownTop: string
	ownBottom: string
	ownBorder: string
	ownText: string
	otherBg: string
	otherBorder: string
	otherText: string
	palette: string[]
	bubbleRadius: number
	avatarRadius: number
	maxWidth: number
	bubbleOpacity: number
	borderWidth: number
	tails: boolean
	tapForTime: boolean
	colorByPerson: boolean
	showInServers: boolean
}

export interface BubbleStatus {
	hooked?: boolean
	styled?: number
	method?: string
	error?: string | null
}
