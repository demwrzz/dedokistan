--!strict
-- Shop catalog (shared). Prices live here and are ONLY trusted on the server.

export type Item = {
	id: string,
	name: string,
	kind: "trail" | "aura" | "perk" | "weapon",
	price: number,
	colors: { Color3 },
	desc: string,
	icon: string,
	-- weapons only
	cooldown: number?,
	range: number?,
	rarity: string?,
}

local function c(r: number, g: number, b: number): Color3
	return Color3.fromRGB(r, g, b)
end

local items: { Item } = {
	-- Trails
	{ id = "trail_frost", name = "Frost", kind = "trail", price = 0, colors = { c(255, 255, 255), c(150, 220, 255) }, desc = "A cold white streak. Free!", icon = "❄️" },
	{ id = "trail_inferno", name = "Inferno", kind = "trail", price = 150, colors = { c(255, 220, 60), c(255, 60, 20) }, desc = "Leave fire behind you.", icon = "🔥" },
	{ id = "trail_ocean", name = "Ocean", kind = "trail", price = 150, colors = { c(80, 240, 255), c(20, 80, 255) }, desc = "Deep blue waves.", icon = "🌊" },
	{ id = "trail_toxic", name = "Toxic", kind = "trail", price = 300, colors = { c(200, 255, 40), c(40, 200, 60) }, desc = "Radioactive green goo.", icon = "☢️" },
	{ id = "trail_candy", name = "Candy Cane", kind = "trail", price = 450, colors = { c(255, 255, 255), c(255, 40, 70) }, desc = "Festive red and white.", icon = "🍬" },
	{ id = "trail_rainbow", name = "Rainbow", kind = "trail", price = 750, colors = { c(255, 60, 60), c(255, 200, 40), c(60, 255, 120), c(60, 160, 255), c(200, 80, 255) }, desc = "Every color at once.", icon = "🌈" },
	{ id = "trail_galaxy", name = "Galaxy", kind = "trail", price = 1200, colors = { c(255, 120, 255), c(90, 40, 255), c(20, 10, 60) }, desc = "A slice of deep space.", icon = "🌌" },
	{ id = "trail_gold", name = "24K Gold", kind = "trail", price = 2500, colors = { c(255, 245, 170), c(255, 190, 40) }, desc = "For true tower legends.", icon = "👑" },
	-- Auras
	{ id = "aura_sparkle", name = "Sparkles", kind = "aura", price = 400, colors = { c(255, 255, 200) }, desc = "Glitter wherever you go.", icon = "✨" },
	{ id = "aura_snow", name = "Blizzard", kind = "aura", price = 600, colors = { c(220, 240, 255) }, desc = "Your own personal snowstorm.", icon = "🌨️" },
	{ id = "aura_flame", name = "Flame Aura", kind = "aura", price = 900, colors = { c(255, 120, 30) }, desc = "You are literally on fire.", icon = "☄️" },
	{ id = "aura_void", name = "Void", kind = "aura", price = 1500, colors = { c(150, 60, 255) }, desc = "Dark purple energy.", icon = "🔮" },
	{ id = "aura_hearts", name = "Lovestruck", kind = "aura", price = 700, colors = { c(255, 90, 150) }, desc = "Floating pink hearts.", icon = "💖" },
	-- Perks
	{ id = "perk_speed", name = "Speed Coil", kind = "perk", price = 1000, colors = { c(80, 200, 255) }, desc = "+4 walk speed.", icon = "⚡" },
	{ id = "perk_jump", name = "Spring Shoes", kind = "perk", price = 1500, colors = { c(120, 255, 140) }, desc = "Jump a little higher.", icon = "🦘" },
	{ id = "perk_coins", name = "Coin Magnet", kind = "perk", price = 2000, colors = { c(255, 214, 90) }, desc = "Earn 2x coins from everything.", icon = "🧲" },
	-- Weapons (Forge). One hit eliminates; better blades recharge faster and reach further.
	{ id = "w_thunderfang", name = "Thunderfang Dagger", kind = "weapon", price = 600, colors = { c(255, 240, 80), c(255, 170, 20) }, desc = "Quick, crackling and cheap.", icon = "⚡", cooldown = 5, range = 7, rarity = "Rare" },
	{ id = "w_frostbite", name = "Frostbite Katana", kind = "weapon", price = 1200, colors = { c(200, 240, 255), c(60, 150, 255) }, desc = "Forged from glacier ice.", icon = "❄️", cooldown = 4.5, range = 9, rarity = "Rare" },
	{ id = "w_inferno", name = "Inferno Cleaver", kind = "weapon", price = 2000, colors = { c(255, 170, 40), c(200, 30, 10) }, desc = "Heavy blade, burning edge.", icon = "🔥", cooldown = 4, range = 10, rarity = "Epic" },
	{ id = "w_huzurlus", name = "Huzurlus Blade", kind = "weapon", price = 3500, colors = { c(255, 255, 255), c(80, 230, 255) }, desc = "A holy blade that brings eternal peace.", icon = "🗡️", cooldown = 3.2, range = 11, rarity = "Legendary" },
	{ id = "w_emox", name = "Emox Scythe", kind = "weapon", price = 5000, colors = { c(255, 60, 200), c(30, 10, 40) }, desc = "Dark, dramatic and deadly. Huge reach.", icon = "🖤", cooldown = 3, range = 13, rarity = "Legendary" },
	{ id = "w_voidreaper", name = "Void Reaper", kind = "weapon", price = 7500, colors = { c(170, 80, 255), c(10, 5, 25) }, desc = "Swallows light. And players.", icon = "🌑", cooldown = 2.6, range = 12, rarity = "Mythic" },
	{ id = "w_celestial", name = "Celestial Saber", kind = "weapon", price = 10000, colors = { c(255, 250, 220), c(255, 200, 60) }, desc = "Forged in a dying star.", icon = "🌟", cooldown = 2.2, range = 12, rarity = "Mythic" },
}

local RARITY: { [string]: Color3 } = {
	Rare = c(80, 170, 255),
	Epic = c(190, 90, 255),
	Legendary = c(255, 190, 40),
	Mythic = c(255, 70, 120),
}

local byId: { [string]: Item } = {}
for _, it in items do
	byId[it.id] = it
end

return {
	items = items,
	byId = byId,
	defaultTrail = "trail_frost",
	rarity = RARITY,
}
