--!strict
-- DEDOKISTAN TOWER (client): HUD, animated banners, shop UI, coin/bounce effects.
-- The client only displays things and sends REQUESTS; the server decides everything.

local Players = game:GetService("Players")
local RunService = game:GetService("RunService")
local TweenService = game:GetService("TweenService")
local ReplicatedStorage = game:GetService("ReplicatedStorage")
local CollectionService = game:GetService("CollectionService")
local ProximityPromptService = game:GetService("ProximityPromptService")
local SoundService = game:GetService("SoundService")

local Katalog = require(ReplicatedStorage:WaitForChild("Katalog"))
local player = Players.LocalPlayer
local net = ReplicatedStorage:WaitForChild("Kule") :: Folder
local duyuru = net:WaitForChild("Duyuru") :: RemoteEvent
local shopNet = ReplicatedStorage:WaitForChild("Shop") :: Folder
local shopRequest = shopNet:WaitForChild("Request") :: RemoteEvent
local shopResult = shopNet:WaitForChild("Result") :: RemoteEvent

local BG = Color3.fromRGB(16, 16, 24)
local CARD = Color3.fromRGB(28, 28, 40)
local CARD2 = Color3.fromRGB(40, 40, 56)
local MUTED = Color3.fromRGB(170, 170, 195)
local GOLD = Color3.fromRGB(255, 214, 90)
local PURPLE = Color3.fromRGB(124, 92, 255)
local CYAN = Color3.fromRGB(60, 220, 255)
local GREEN = Color3.fromRGB(60, 220, 120)
local RED = Color3.fromRGB(255, 70, 90)
local WHITE = Color3.new(1, 1, 1)

local sfx: (string, number?) -> () -- defined in the audio section below

-- ------------------------------------------------------------------ ui helpers
local function corner(o: GuiObject, r: number)
	local c = Instance.new("UICorner")
	c.CornerRadius = UDim.new(0, r)
	c.Parent = o
end
local function stroke(o: GuiObject, color: Color3, t: number, thick: number?)
	local s = Instance.new("UIStroke")
	s.Color = color
	s.Transparency = t
	s.Thickness = thick or 1.5
	s.ApplyStrokeMode = Enum.ApplyStrokeMode.Border
	s.Parent = o
end
local function pad(o: GuiObject, p: number)
	local u = Instance.new("UIPadding")
	u.PaddingLeft = UDim.new(0, p)
	u.PaddingRight = UDim.new(0, p)
	u.PaddingTop = UDim.new(0, p)
	u.PaddingBottom = UDim.new(0, p)
	u.Parent = o
end
local function gradient(o: GuiObject, a: Color3, b: Color3, rot: number?): UIGradient
	local g = Instance.new("UIGradient")
	g.Color = ColorSequence.new(a, b)
	g.Rotation = rot or 90
	g.Parent = o
	return g
end
local function text(parent: Instance, t: string, size: number, color: Color3, font: Enum.Font?): TextLabel
	local l = Instance.new("TextLabel")
	l.BackgroundTransparency = 1
	l.Text = t
	l.TextSize = size
	l.TextColor3 = color
	l.Font = font or Enum.Font.GothamBold
	l.Size = UDim2.new(1, 0, 0, size + 6)
	l.Parent = parent
	return l
end
local function button(parent: Instance, t: string, color: Color3): TextButton
	local b = Instance.new("TextButton")
	b.Text = t
	b.TextSize = 15
	b.Font = Enum.Font.GothamBlack
	b.TextColor3 = WHITE
	b.BackgroundColor3 = color
	b.AutoButtonColor = true
	corner(b, 12)
	b.Parent = parent
	b.Activated:Connect(function()
		sfx("click")
	end)
	return b
end
local function tween(o: Instance, t: number, props: { [string]: any }, style: Enum.EasingStyle?, dir: Enum.EasingDirection?): Tween
	local tw = TweenService:Create(o, TweenInfo.new(t, style or Enum.EasingStyle.Quint, dir or Enum.EasingDirection.Out), props)
	tw:Play()
	return tw
end
local function comma(n: number): string
	local s = tostring(math.floor(n))
	local out = s:reverse():gsub("(%d%d%d)", "%1,"):reverse()
	return (out:gsub("^,", ""))
end
local function mmss(sec: number): string
	sec = math.max(0, math.floor(sec))
	return string.format("%d:%02d", sec // 60, sec % 60)
end

-- ------------------------------------------------------------------ audio
-- All ids are public Roblox / APM library audio, usable in any experience.
local musicGroup = Instance.new("SoundGroup")
musicGroup.Name = "TowerMusic"
musicGroup.Volume = 0.45
musicGroup.Parent = SoundService
local sfxGroup = Instance.new("SoundGroup")
sfxGroup.Name = "TowerSFX"
sfxGroup.Volume = 0.8
sfxGroup.Parent = SoundService

local setHurry: (boolean) -> ()
local duckMusic: (number) -> ()
local SFX: { [string]: { id: number, vol: number } } = {
	click = { id = 15675059323, vol = 0.5 },
	tab = { id = 15675028888, vol = 0.5 },
	open = { id = 15675046931, vol = 0.6 },
	close = { id = 15674975792, vol = 0.4 },
	coin = { id = 127645268874265, vol = 0.8 },
	floor = { id = 15675043410, vol = 0.7 },
	purchase = { id = 10066947742, vol = 0.8 },
	error = { id = 15675075163, vol = 0.6 },
	spring = { id = 12222124, vol = 0.7 },
	victory = { id = 12222253, vol = 0.8 },
	winner = { id = 9041812129, vol = 0.9 },
	death = { id = 1844442622, vol = 0.7 },
	round = { id = 15675085146, vol = 0.8 },
	pop = { id = 15675055424, vol = 0.6 },
	tick = { id = 15675032796, vol = 0.6 },
}
local sfxPool: { [string]: Sound } = {}
for name, s in SFX do
	local snd = Instance.new("Sound")
	snd.Name = "SFX_" .. name
	snd.SoundId = "rbxassetid://" .. s.id
	snd.Volume = s.vol
	snd.SoundGroup = sfxGroup
	snd.Parent = SoundService
	sfxPool[name] = snd
end
sfx = function(name: string, pitch: number?)
	local base = sfxPool[name]
	if not base then
		return
	end
	-- clone so overlapping plays don't cut each other off
	local s = base:Clone()
	s.PlaybackSpeed = pitch or 1
	s.Parent = SoundService
	s:Play()
	s.Ended:Once(function()
		s:Destroy()
	end)
	task.delay(8, function()
		if s.Parent then
			s:Destroy()
		end
	end)
end

-- ------------------------------------------------------------------ root
local gui = Instance.new("ScreenGui")
gui.Name = "TowerHUD"
gui.ResetOnSpawn = false
gui.ZIndexBehavior = Enum.ZIndexBehavior.Sibling
gui.IgnoreGuiInset = true
local scale = Instance.new("UIScale")
scale.Parent = gui

local camera = workspace.CurrentCamera
local function rescale()
	local v = camera.ViewportSize
	scale.Scale = math.clamp(math.min(v.X / 1000, v.Y / 640), 0.62, 1.15)
end
camera:GetPropertyChangedSignal("ViewportSize"):Connect(rescale)
rescale()

-- ------------------------------------------------------------------ top: timer + progress
local top = Instance.new("Frame")
top.AnchorPoint = Vector2.new(0.5, 0)
top.Position = UDim2.new(0.5, 0, 0, 46)
top.Size = UDim2.fromOffset(300, 84)
top.BackgroundColor3 = BG
top.BackgroundTransparency = 0.12
top.Parent = gui
corner(top, 20)
stroke(top, PURPLE, 0.45, 2)
gradient(top, Color3.fromRGB(40, 32, 70), Color3.fromRGB(14, 14, 22))
local topScale = Instance.new("UIScale")
topScale.Parent = top

local timer = text(top, "⏱ 7:00", 30, WHITE, Enum.Font.GothamBlack)
timer.Position = UDim2.fromOffset(0, 6)
local floorLabel = text(top, "Floor 1/8", 13, MUTED, Enum.Font.GothamMedium)
floorLabel.Position = UDim2.fromOffset(0, 40)
local barBack = Instance.new("Frame")
barBack.AnchorPoint = Vector2.new(0.5, 0)
barBack.Position = UDim2.new(0.5, 0, 0, 64)
barBack.Size = UDim2.new(0.86, 0, 0, 8)
barBack.BackgroundColor3 = Color3.fromRGB(45, 45, 64)
barBack.Parent = top
corner(barBack, 4)
local bar = Instance.new("Frame")
bar.Size = UDim2.fromScale(0, 1)
bar.BackgroundColor3 = WHITE
bar.Parent = barBack
corner(bar, 4)
local barGrad = gradient(bar, CYAN, GOLD, 0)
for i = 1, 7 do
	local tick = Instance.new("Frame")
	tick.Size = UDim2.new(0, 2, 1, 4)
	tick.Position = UDim2.new(i / 8, -1, 0, -2)
	tick.BackgroundColor3 = BG
	tick.BorderSizePixel = 0
	tick.Parent = barBack
end
-- climber marker on the bar
local marker = Instance.new("TextLabel")
marker.BackgroundTransparency = 1
marker.Text = "🧗"
marker.TextSize = 18
marker.Size = UDim2.fromOffset(20, 20)
marker.AnchorPoint = Vector2.new(0.5, 1)
marker.Position = UDim2.new(0, 0, 0, -1)
marker.Parent = barBack

-- ------------------------------------------------------------------ top right: coins
local coinPill = Instance.new("Frame")
coinPill.Position = UDim2.new(0, 16, 0, 64)
coinPill.Size = UDim2.fromOffset(170, 48)
coinPill.BackgroundColor3 = BG
coinPill.BackgroundTransparency = 0.12
coinPill.Parent = gui
corner(coinPill, 24)
stroke(coinPill, GOLD, 0.3, 2)
local coinScale = Instance.new("UIScale")
coinScale.Parent = coinPill
local coinIcon = text(coinPill, "🪙", 26, WHITE)
coinIcon.Size = UDim2.fromOffset(44, 48)
local coinText = text(coinPill, "0", 22, GOLD, Enum.Font.GothamBlack)
coinText.Size = UDim2.new(1, -54, 1, 0)
coinText.Position = UDim2.fromOffset(44, 0)
coinText.TextXAlignment = Enum.TextXAlignment.Left

local winsPill = coinPill:Clone()
winsPill.Position = UDim2.new(0, 16, 0, 118)
winsPill.Size = UDim2.fromOffset(170, 40)
winsPill.Parent = gui
for _, c in winsPill:GetChildren() do
	if c:IsA("TextLabel") then
		c:Destroy()
	end
end
local winsLabel = text(winsPill, "🏆 0 wins", 16, WHITE, Enum.Font.GothamBold)
winsLabel.Size = UDim2.fromScale(1, 1)

local shown = 0
local counter = Instance.new("NumberValue")
counter.Changed:Connect(function(v)
	coinText.Text = comma(v)
end)
local function setCoins(n: number, animate: boolean)
	if animate and n > shown then
		tween(counter, 0.8, { Value = n }, Enum.EasingStyle.Quad)
		coinScale.Scale = 1.18
		tween(coinScale, 0.5, { Scale = 1 }, Enum.EasingStyle.Elastic)
	else
		counter.Value = n
	end
	shown = n
end

-- floating "+15" text that flies into the coin pill
local function flyCoins(amount: number)
	if amount <= 0 then
		return
	end
	local l = text(gui, "+" .. amount .. " 🪙", 30, GOLD, Enum.Font.GothamBlack)
	l.Size = UDim2.fromOffset(200, 40)
	l.AnchorPoint = Vector2.new(0.5, 0.5)
	l.Position = UDim2.fromScale(0.5, 0.58)
	l.TextStrokeTransparency = 0.4
	l.ZIndex = 20
	local s = Instance.new("UIScale")
	s.Scale = 0.3
	s.Parent = l
	tween(s, 0.35, { Scale = 1.2 }, Enum.EasingStyle.Back)
	task.delay(0.5, function()
		tween(l, 0.6, { Position = UDim2.new(0, 110, 0, 88), TextTransparency = 0.2 }, Enum.EasingStyle.Quad, Enum.EasingDirection.In)
		tween(s, 0.6, { Scale = 0.5 }, Enum.EasingStyle.Quad, Enum.EasingDirection.In)
		task.delay(0.62, function()
			l:Destroy()
		end)
	end)
end

-- ------------------------------------------------------------------ center banner
local banner = Instance.new("Frame")
banner.AnchorPoint = Vector2.new(0.5, 0.5)
banner.Position = UDim2.fromScale(0.5, 0.3)
banner.Size = UDim2.fromOffset(520, 110)
banner.BackgroundTransparency = 1
banner.Visible = false
banner.ZIndex = 10
banner.Parent = gui
local bannerScale = Instance.new("UIScale")
bannerScale.Parent = banner
local bannerTitle = text(banner, "", 54, WHITE, Enum.Font.GothamBlack)
bannerTitle.Size = UDim2.new(1, 0, 0, 64)
bannerTitle.TextStrokeTransparency = 0.5
bannerTitle.ZIndex = 10
local bannerGrad = gradient(bannerTitle, WHITE, GOLD, 90)
local bannerSub = text(banner, "", 20, WHITE, Enum.Font.GothamBold)
bannerSub.Position = UDim2.fromOffset(0, 66)
bannerSub.TextStrokeTransparency = 0.6
bannerSub.ZIndex = 10

local bannerId = 0
local function showBanner(title: string, sub: string, a: Color3, b: Color3, hold: number)
	bannerId += 1
	local my = bannerId
	bannerTitle.Text = title
	bannerSub.Text = sub
	bannerGrad.Color = ColorSequence.new(a, b)
	banner.Visible = true
	bannerTitle.TextTransparency = 0
	bannerSub.TextTransparency = 0
	bannerScale.Scale = 0.4
	banner.Rotation = -6
	tween(bannerScale, 0.55, { Scale = 1 }, Enum.EasingStyle.Back)
	tween(banner, 0.55, { Rotation = 0 }, Enum.EasingStyle.Back)
	task.delay(hold, function()
		if my ~= bannerId then
			return
		end
		tween(bannerScale, 0.35, { Scale = 1.3 }, Enum.EasingStyle.Quad, Enum.EasingDirection.In)
		tween(bannerTitle, 0.35, { TextTransparency = 1 })
		tween(bannerSub, 0.35, { TextTransparency = 1 })
		task.delay(0.36, function()
			if my == bannerId then
				banner.Visible = false
			end
		end)
	end)
end

-- small toast (shop results etc.)
local toast = Instance.new("TextLabel")
toast.AnchorPoint = Vector2.new(0.5, 1)
toast.Position = UDim2.new(0.5, 0, 1, 80)
toast.Size = UDim2.fromOffset(440, 46)
toast.BackgroundColor3 = CARD
toast.TextColor3 = WHITE
toast.Font = Enum.Font.GothamBold
toast.TextSize = 16
toast.TextWrapped = true
toast.ZIndex = 30
toast.Parent = gui
corner(toast, 14)
local toastStroke = Instance.new("UIStroke")
toastStroke.Thickness = 2
toastStroke.Parent = toast
local toastId = 0
local function showToast(msg: string, good: boolean)
	toastId += 1
	local my = toastId
	toast.Text = msg
	toastStroke.Color = if good then GREEN else RED
	tween(toast, 0.4, { Position = UDim2.new(0.5, 0, 1, -24) }, Enum.EasingStyle.Back)
	task.delay(2.8, function()
		if my == toastId then
			tween(toast, 0.3, { Position = UDim2.new(0.5, 0, 1, 80) })
		end
	end)
end

-- confetti
local CONFETTI = { GOLD, CYAN, PURPLE, Color3.fromRGB(255, 90, 160), GREEN, WHITE }
local function confetti(n: number)
	for i = 1, n do
		local c = Instance.new("Frame")
		c.Size = UDim2.fromOffset(math.random(8, 14), math.random(14, 22))
		c.Position = UDim2.new(math.random(), 0, 0, -30)
		c.BackgroundColor3 = CONFETTI[math.random(#CONFETTI)]
		c.BorderSizePixel = 0
		c.Rotation = math.random(0, 360)
		c.ZIndex = 25
		c.Parent = gui
		local t = 1.8 + math.random() * 1.6
		task.delay(math.random() * 0.6, function()
			tween(c, t, {
				Position = UDim2.new(c.Position.X.Scale + (math.random() - 0.5) * 0.3, 0, 1.1, 0),
				Rotation = c.Rotation + math.random(-720, 720),
			}, Enum.EasingStyle.Quad, Enum.EasingDirection.In)
			task.delay(t, function()
				c:Destroy()
			end)
		end)
		if i % 20 == 0 then
			task.wait()
		end
	end
end

-- red flash on death
local flash = Instance.new("Frame")
flash.Size = UDim2.fromScale(1, 1)
flash.BackgroundColor3 = RED
flash.BackgroundTransparency = 1
flash.ZIndex = 5
flash.Parent = gui

-- ------------------------------------------------------------------ left: shop button
local shopButton = button(gui, "🛒 SHOP", Color3.fromRGB(255, 170, 40))
shopButton.AnchorPoint = Vector2.new(0, 0.5)
shopButton.Position = UDim2.new(0, 12, 0.5, -112)
shopButton.Size = UDim2.fromOffset(128, 44)
shopButton.TextSize = 17
gradient(shopButton, Color3.fromRGB(255, 220, 120), Color3.fromRGB(255, 140, 30))
stroke(shopButton, WHITE, 0.6, 2)
-- gentle idle wiggle so people notice it
task.spawn(function()
	while true do
		task.wait(6)
		tween(shopButton, 0.12, { Rotation = -5 })
		task.wait(0.12)
		tween(shopButton, 0.12, { Rotation = 5 })
		task.wait(0.12)
		tween(shopButton, 0.2, { Rotation = 0 }, Enum.EasingStyle.Elastic)
	end
end)

-- ------------------------------------------------------------------ shop window
local shade = Instance.new("TextButton")
shade.Text = ""
shade.AutoButtonColor = false
shade.Size = UDim2.fromScale(1, 1)
shade.BackgroundColor3 = Color3.new(0, 0, 0)
shade.BackgroundTransparency = 1
shade.Visible = false
shade.ZIndex = 40
shade.Parent = gui

local shop = Instance.new("Frame")
shop.AnchorPoint = Vector2.new(0.5, 0.5)
shop.Position = UDim2.fromScale(0.5, 0.52)
shop.Size = UDim2.fromOffset(640, 440)
shop.BackgroundColor3 = BG
shop.Visible = false
shop.ZIndex = 41
shop.Parent = gui
corner(shop, 24)
stroke(shop, GOLD, 0.35, 2.5)
gradient(shop, Color3.fromRGB(36, 28, 64), Color3.fromRGB(12, 12, 20))
local shopScale = Instance.new("UIScale")
shopScale.Parent = shop
pad(shop, 18)

local head = text(shop, "🛒 TOWER SHOP", 30, WHITE, Enum.Font.GothamBlack)
head.TextXAlignment = Enum.TextXAlignment.Left
head.ZIndex = 42
gradient(head, GOLD, Color3.fromRGB(255, 140, 60), 0)
local shopCoins = text(shop, "🪙 0", 20, GOLD, Enum.Font.GothamBlack)
shopCoins.TextXAlignment = Enum.TextXAlignment.Right
shopCoins.Size = UDim2.new(1, -56, 0, 36)
shopCoins.ZIndex = 42
local close = button(shop, "✕", CARD2)
close.Size = UDim2.fromOffset(40, 40)
close.AnchorPoint = Vector2.new(1, 0)
close.Position = UDim2.new(1, 0, 0, -2)
close.ZIndex = 42

local tabsRow = Instance.new("Frame")
tabsRow.BackgroundTransparency = 1
tabsRow.Position = UDim2.fromOffset(0, 48)
tabsRow.Size = UDim2.new(1, 0, 0, 38)
tabsRow.ZIndex = 42
tabsRow.Parent = shop
local tl = Instance.new("UIListLayout")
tl.FillDirection = Enum.FillDirection.Horizontal
tl.Padding = UDim.new(0, 8)
tl.Parent = tabsRow

local grid = Instance.new("ScrollingFrame")
grid.Position = UDim2.fromOffset(0, 96)
grid.Size = UDim2.new(1, 0, 1, -96)
grid.BackgroundTransparency = 1
grid.BorderSizePixel = 0
grid.ScrollBarThickness = 5
grid.ScrollBarImageColor3 = GOLD
grid.AutomaticCanvasSize = Enum.AutomaticSize.Y
grid.CanvasSize = UDim2.new()
grid.ZIndex = 42
grid.Parent = shop
local gl = Instance.new("UIGridLayout")
gl.CellSize = UDim2.fromOffset(190, 200)
gl.CellPadding = UDim2.fromOffset(12, 12)
gl.SortOrder = Enum.SortOrder.LayoutOrder
gl.Parent = grid
local gp = Instance.new("UIPadding")
gp.PaddingTop = UDim.new(0, 4)
gp.PaddingLeft = UDim.new(0, 4)
gp.Parent = grid

local TABS = { { "trail", "✨ Trails" }, { "aura", "🔮 Auras" }, { "perk", "⚡ Perks" } }
local currentTab = "trail"
local tabButtons: { [string]: TextButton } = {}
local spinners: { UIGradient } = {}

local function owns(id: string): boolean
	local s = player:GetAttribute("Owned")
	return typeof(s) == "string" and table.find(string.split(s, ","), id) ~= nil
end
local function perkOn(id: string): boolean
	local s = player:GetAttribute("Perks")
	return typeof(s) == "string" and table.find(string.split(s, ","), id) ~= nil
end
local function coinsNow(): number
	local ls = player:FindFirstChild("leaderstats")
	local c = ls and ls:FindFirstChild("Coins")
	return if c and c:IsA("IntValue") then c.Value else 0
end

local function renderShop()
	for _, c in grid:GetChildren() do
		if c:IsA("GuiObject") then
			c:Destroy()
		end
	end
	table.clear(spinners)
	for k, b in tabButtons do
		b.BackgroundColor3 = if k == currentTab then PURPLE else CARD2
	end
	shopCoins.Text = "🪙 " .. comma(coinsNow())
	local equippedTrail = player:GetAttribute("Trail")
	local equippedAura = player:GetAttribute("Aura")
	local list = {}
	for _, it in Katalog.items do
		if it.kind == currentTab then
			table.insert(list, it)
		end
	end
	table.sort(list, function(a, b)
		return a.price < b.price
	end)
	for i, it in list do
		local card = Instance.new("Frame")
		card.BackgroundColor3 = CARD
		card.LayoutOrder = i
		card.ZIndex = 43
		card.Parent = grid
		corner(card, 16)
		local owned = owns(it.id)
		local on = (it.kind == "trail" and equippedTrail == it.id) or (it.kind == "aura" and equippedAura == it.id) or (it.kind == "perk" and perkOn(it.id))
		stroke(card, if on then GREEN elseif owned then CYAN else Color3.fromRGB(80, 80, 110), if on then 0 else 0.5, if on then 2.5 else 1.5)

		local preview = Instance.new("Frame")
		preview.Size = UDim2.new(1, -16, 0, 84)
		preview.Position = UDim2.fromOffset(8, 8)
		preview.BackgroundColor3 = WHITE
		preview.ZIndex = 44
		preview.Parent = card
		corner(preview, 12)
		local g = Instance.new("UIGradient")
		local kp = {}
		local cols = it.colors
		if #cols == 1 then
			cols = { cols[1], cols[1]:Lerp(Color3.new(0, 0, 0), 0.55) }
		end
		for j, col in cols do
			table.insert(kp, ColorSequenceKeypoint.new((j - 1) / (#cols - 1), col))
		end
		g.Color = ColorSequence.new(kp)
		g.Parent = preview
		table.insert(spinners, g)
		local icon = text(preview, it.icon, 44, WHITE)
		icon.Size = UDim2.fromScale(1, 1)
		icon.ZIndex = 45

		local name = text(card, it.name, 17, WHITE, Enum.Font.GothamBlack)
		name.Position = UDim2.fromOffset(0, 96)
		name.ZIndex = 44
		local desc = text(card, it.desc, 12, MUTED, Enum.Font.GothamMedium)
		desc.Position = UDim2.fromOffset(8, 118)
		desc.Size = UDim2.new(1, -16, 0, 30)
		desc.TextWrapped = true
		desc.ZIndex = 44

		local label: string
		local color: Color3
		if not owned then
			label = if it.price == 0 then "FREE" else "🪙 " .. comma(it.price)
			color = if coinsNow() >= it.price then Color3.fromRGB(255, 170, 40) else Color3.fromRGB(90, 80, 70)
		elseif it.kind == "perk" then
			label = if on then "✓ ON" else "OFF"
			color = if on then GREEN else CARD2
		elseif on then
			label = if it.kind == "aura" then "✓ EQUIPPED (tap to remove)" else "✓ EQUIPPED"
			color = GREEN
		else
			label = "EQUIP"
			color = CYAN
		end
		local b = button(card, label, color)
		b.Size = UDim2.new(1, -16, 0, 38)
		b.Position = UDim2.new(0, 8, 1, -46)
		b.TextSize = if #label > 14 then 11 else 15
		b.ZIndex = 44
		b.Activated:Connect(function()
			tween(b, 0.08, { Size = UDim2.new(1, -24, 0, 34), Position = UDim2.new(0, 12, 1, -44) })
			task.delay(0.08, function()
				tween(b, 0.3, { Size = UDim2.new(1, -16, 0, 38), Position = UDim2.new(0, 8, 1, -46) }, Enum.EasingStyle.Elastic)
			end)
			if not owned then
				shopRequest:FireServer("buy", it.id)
			else
				shopRequest:FireServer("equip", it.id)
			end
		end)
	end
end

for i, t in TABS do
	local b = button(tabsRow, t[2], CARD2)
	b.Size = UDim2.fromOffset(130, 36)
	b.LayoutOrder = i
	b.ZIndex = 43
	tabButtons[t[1]] = b
	b.Activated:Connect(function()
		currentTab = t[1]
		sfx("tab")
		renderShop()
	end)
end

local shopOpen = false
local function setShop(open: boolean)
	if open == shopOpen then
		return
	end
	shopOpen = open
	if open then
		renderShop()
		shop.Visible = true
		shade.Visible = true
		shopScale.Scale = 0.6
		shop.Position = UDim2.fromScale(0.5, 0.62)
		tween(shopScale, 0.45, { Scale = 1 }, Enum.EasingStyle.Back)
		tween(shop, 0.45, { Position = UDim2.fromScale(0.5, 0.52) }, Enum.EasingStyle.Back)
		tween(shade, 0.3, { BackgroundTransparency = 0.45 })
		sfx("open")
	else
		sfx("close")
		tween(shopScale, 0.2, { Scale = 0.7 }, Enum.EasingStyle.Quad, Enum.EasingDirection.In)
		tween(shade, 0.2, { BackgroundTransparency = 1 })
		task.delay(0.2, function()
			if not shopOpen then
				shop.Visible = false
				shade.Visible = false
			end
		end)
	end
end
shopButton.Activated:Connect(function()
	setShop(not shopOpen)
end)
close.Activated:Connect(function()
	setShop(false)
end)
shade.Activated:Connect(function()
	setShop(false)
end)
ProximityPromptService.PromptTriggered:Connect(function(prompt)
	if CollectionService:HasTag(prompt, "TowerShopPrompt") then
		setShop(true)
	end
end)

shopResult.OnClientEvent:Connect(function(ok: unknown, msg: unknown)
	if typeof(msg) == "string" then
		showToast(msg, ok == true)
	end
	if ok == true then
		confetti(40)
		sfx("purchase")
	else
		sfx("error")
	end
end)
for _, a in { "Owned", "Perks", "Trail", "Aura" } do
	player:GetAttributeChangedSignal(a):Connect(function()
		if shopOpen then
			renderShop()
		end
	end)
end

-- ------------------------------------------------------------------ music: shuffled playlist with crossfades
local PLAYLIST = {
	{ id = 9046954223, name = "Jingle Bells (Club Mix)" },
	{ id = 1837301807, name = "Outrun Arcade" },
	{ id = 72710061789341, name = "Hyperdrive" },
	{ id = 9038477351, name = "Reindeer Express" },
	{ id = 1847692770, name = "EDM Party Time" },
	{ id = 1839931160, name = "8 Bit Dubstep" },
	{ id = 9046753811, name = "Sleigh Ride" },
}
local musicOn = true
local hurry = false
local current: Sound? = nil
local trackNo = 0
local order = {}
for i = 1, #PLAYLIST do
	order[i] = i
end
Random.new():Shuffle(order)

local nowPlaying = Instance.new("TextLabel")
nowPlaying.AnchorPoint = Vector2.new(0, 1)
nowPlaying.Position = UDim2.new(0, 16, 1, -16)
nowPlaying.Size = UDim2.fromOffset(260, 34)
nowPlaying.BackgroundColor3 = BG
nowPlaying.BackgroundTransparency = 1
nowPlaying.TextTransparency = 1
nowPlaying.TextColor3 = WHITE
nowPlaying.Font = Enum.Font.GothamBold
nowPlaying.TextSize = 14
nowPlaying.Parent = gui
corner(nowPlaying, 17)

local function announce(name: string)
	nowPlaying.Text = "🎵  " .. name
	tween(nowPlaying, 0.5, { BackgroundTransparency = 0.2, TextTransparency = 0 })
	task.delay(4, function()
		tween(nowPlaying, 0.8, { BackgroundTransparency = 1, TextTransparency = 1 })
	end)
end

local playNext: () -> ()
playNext = function()
	trackNo = trackNo % #order + 1
	local t = PLAYLIST[order[trackNo]]
	local old = current
	local s = Instance.new("Sound")
	s.Name = "Music"
	s.SoundId = "rbxassetid://" .. t.id
	s.Volume = 0
	s.PlaybackSpeed = if hurry then 1.06 else 1
	s.SoundGroup = musicGroup
	s.Parent = SoundService
	current = s
	s:Play()
	tween(s, 2, { Volume = 1 }, Enum.EasingStyle.Sine)
	if old then
		tween(old, 2, { Volume = 0 }, Enum.EasingStyle.Sine)
		task.delay(2.1, function()
			old:Destroy()
		end)
	end
	if musicOn then
		announce(t.name)
	end
	-- start the next song a little before this one ends (crossfade)
	task.spawn(function()
		local waited = 0
		while s.TimeLength == 0 and waited < 10 do
			waited += task.wait(0.25)
		end
		if s.TimeLength == 0 then
			-- failed to load: skip
			if current == s then
				playNext()
			end
			return
		end
		while current == s and s.TimePosition < s.TimeLength - 2.5 do
			task.wait(0.5)
		end
		if current == s then
			playNext()
		end
	end)
end

setHurry = function(on: boolean)
	if on == hurry then
		return
	end
	hurry = on
	if current then
		tween(current, 1, { PlaybackSpeed = if on then 1.06 else 1 })
	end
end

duckMusic = function(seconds: number)
	tween(musicGroup, 0.3, { Volume = 0.08 })
	task.delay(seconds, function()
		tween(musicGroup, 1.5, { Volume = if musicOn then 0.45 else 0 })
	end)
end

local musicButton = button(gui, "🔊 MUSIC", Color3.fromRGB(60, 50, 110))
musicButton.AnchorPoint = Vector2.new(0, 0.5)
musicButton.Position = UDim2.new(0, 12, 0.5, 96)
musicButton.Size = UDim2.fromOffset(128, 40)
musicButton.TextSize = 14
stroke(musicButton, WHITE, 0.7, 1.5)
musicButton.Activated:Connect(function()
	musicOn = not musicOn
	musicButton.Text = if musicOn then "🔊 MUSIC" else "🔇 MUSIC"
	tween(musicGroup, 0.6, { Volume = if musicOn then 0.45 else 0 })
end)

task.spawn(function()
	-- preload effects so the first coin/jump sounds instantly
	local list = {}
	for _, s in sfxPool do
		table.insert(list, s)
	end
	pcall(function()
		game:GetService("ContentProvider"):PreloadAsync(list)
	end)
end)
playNext()

gui.Parent = player:WaitForChild("PlayerGui")

-- ------------------------------------------------------------------ stats binding
task.spawn(function()
	local ls = player:WaitForChild("leaderstats")
	local c = ls:WaitForChild("Coins") :: IntValue
	local w = ls:WaitForChild("Wins") :: IntValue
	setCoins(c.Value, false)
	c.Changed:Connect(function()
		setCoins(c.Value, true)
		if shopOpen then
			shopCoins.Text = "🪙 " .. comma(c.Value)
		end
	end)
	local function wins()
		local best = player:GetAttribute("Best")
		winsLabel.Text = "🏆 " .. comma(w.Value) .. " wins" .. (if typeof(best) == "number" and best > 0 then "  ·  ⚡ " .. mmss(best) else "")
	end
	w.Changed:Connect(wins)
	player:GetAttributeChangedSignal("Best"):Connect(wins)
	wins()
end)

-- ------------------------------------------------------------------ server events
local collected: { [string]: boolean } = {}
duyuru.OnClientEvent:Connect(function(kind: unknown, a: unknown, b: unknown, c: unknown)
	if kind == "floor" and typeof(a) == "number" then
		local names = net:GetAttribute("Katlar")
		local name = if typeof(names) == "string" then (string.split(names, "|")[a] or "") else ""
		showBanner("FLOOR " .. a, name, WHITE, CYAN, 1.6)
		if typeof(b) == "number" then
			flyCoins(b)
		end
		sfx("floor")
	elseif kind == "coin" and typeof(a) == "string" then
		collected[a] = true
		for _, co in CollectionService:GetTagged("TowerCoin") do
			if co:GetAttribute("CoinId") == a and co:IsA("BasePart") then
				tween(co, 0.3, { Size = co.Size * 2, Transparency = 1 })
			end
		end
		if typeof(b) == "number" then
			flyCoins(b)
		end
		sfx("coin", 0.95 + math.random() * 0.15)
	elseif kind == "finish" and typeof(a) == "string" and typeof(b) == "number" then
		if a == player.DisplayName then
			showBanner("TOWER COMPLETE!", "Time " .. mmss(b) .. (if typeof(c) == "number" then "  ·  +" .. c .. " 🪙" else ""), GOLD, Color3.fromRGB(255, 120, 60), 3.5)
			confetti(140)
			sfx("victory")
			duckMusic(6)
			task.delay(0.5, sfx, "winner")
			if typeof(c) == "number" then
				flyCoins(c)
			end
		else
			showToast("🏆 " .. a .. " beat the tower in " .. mmss(b) .. "!", true)
			sfx("pop")
		end
	elseif kind == "round" then
		table.clear(collected)
		showBanner("NEW TOWER!", "Time's up — the floors have been shuffled", CYAN, PURPLE, 3)
		sfx("round")
	end
end)

-- ------------------------------------------------------------------ death effect
local function hookCharacter(ch: Model)
	local h = ch:WaitForChild("Humanoid", 10)
	if h and h:IsA("Humanoid") then
		h.Died:Connect(function()
			sfx("death")
			flash.BackgroundTransparency = 0.35
			tween(flash, 0.9, { BackgroundTransparency = 1 })
			showBanner("OOF!", "Back to the bottom. Try again!", RED, Color3.fromRGB(255, 160, 80), 1.8)
		end)
	end
end
player.CharacterAdded:Connect(hookCharacter)
if player.Character then
	task.spawn(hookCharacter, player.Character)
end

-- ------------------------------------------------------------------ per frame: HUD, coins, bounce pads, decorations
local lastBounce = 0
local ray = RaycastParams.new()
ray.FilterType = Enum.RaycastFilterType.Exclude
local slow = 0
local lastTick = -1

RunService.RenderStepped:Connect(function(dt)
	local now = os.clock()
	local ch = player.Character
	local root = ch and ch:FindFirstChild("HumanoidRootPart")

	-- spinning, bobbing coins
	for _, co in CollectionService:GetTagged("TowerCoin") do
		if co:IsA("BasePart") and not collected[co:GetAttribute("CoinId") :: string] then
			local base = co:GetAttribute("BaseY")
			if typeof(base) ~= "number" then
				base = co.Position.Y
				co:SetAttribute("BaseY", base)
			end
			local p = co.Position
			co.CFrame = CFrame.new(p.X, (base :: number) + math.sin(now * 2.5) * 0.4, p.Z) * CFrame.Angles(0, now * 3, 0)
		end
	end
	for _, s in CollectionService:GetTagged("TowerSpin") do
		if s:IsA("BasePart") then
			s.CFrame = s.CFrame * CFrame.Angles(0, dt * 1.5, 0)
		end
	end
	-- spinning preview gradients in the shop
	if shopOpen then
		for _, g in spinners do
			g.Rotation = (g.Rotation + dt * 60) % 360
		end
	end

	-- bounce pads (only moves your own character)
	if root and root:IsA("BasePart") and ch and now - lastBounce > 0.4 then
		ray.FilterDescendantsInstances = { ch }
		local hit = workspace:Raycast(root.Position, Vector3.new(0, -3.6, 0), ray)
		local power = hit and hit.Instance:GetAttribute("Ziplat")
		if typeof(power) == "number" then
			lastBounce = now
			local v = root.AssemblyLinearVelocity
			root.AssemblyLinearVelocity = Vector3.new(v.X, math.clamp(power, 0, 90), v.Z)
			sfx("spring", 0.9 + math.random() * 0.2)
		end
	end

	slow += dt
	if slow < 0.1 then
		return
	end
	slow = 0
	-- blinking tree lights
	for i, o in CollectionService:GetTagged("TowerBlink") do
		if o:IsA("BasePart") then
			o.Transparency = if math.floor(now * 2 + i * 0.37) % 3 == 0 then 0.6 else 0
		end
	end
	-- timer
	local fin = net:GetAttribute("Bitis")
	if typeof(fin) == "number" then
		local left = fin - workspace:GetServerTimeNow()
		timer.Text = "⏱ " .. mmss(left)
		local sec = math.floor(left)
		if left < 10.5 and left > 0 and sec ~= lastTick then
			lastTick = sec
			sfx("tick", 1 + (10 - sec) * 0.05)
		end
		setHurry(left < 30)
		if left < 30 then
			timer.TextColor3 = RED
			topScale.Scale = 1 + math.abs(math.sin(now * 4)) * 0.06
		else
			timer.TextColor3 = WHITE
			topScale.Scale = 1
		end
	end
	-- progress
	local floors = net:GetAttribute("KatSayisi")
	local fh = net:GetAttribute("KatYukseklik")
	local names = net:GetAttribute("Katlar")
	if root and root:IsA("BasePart") and typeof(floors) == "number" and typeof(fh) == "number" then
		local r = math.clamp(root.Position.Y / (floors * fh), 0, 1)
		local fl = math.clamp(math.floor((root.Position.Y - 1) / fh) + 1, 1, floors)
		local name = if typeof(names) == "string" then (string.split(names, "|")[fl] or "") else ""
		floorLabel.Text = string.format("FLOOR %d/%d  ·  %s", fl, floors, string.upper(name))
		bar.Size = bar.Size:Lerp(UDim2.fromScale(r, 1), 0.35)
		marker.Position = UDim2.new(bar.Size.X.Scale, 0, 0, -1)
		barGrad.Offset = Vector2.new(math.sin(now) * 0.2, 0)
	end
end)
