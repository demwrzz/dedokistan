--!strict
-- DEDOKISTAN TOWER (client): Forge (weapons with live 3D previews), daily reward + quests,
-- weapon cooldown HUD and the kill feed. Only displays and sends requests; the server decides.

local Players = game:GetService("Players")
local RunService = game:GetService("RunService")
local TweenService = game:GetService("TweenService")
local HttpService = game:GetService("HttpService")
local SoundService = game:GetService("SoundService")
local ReplicatedStorage = game:GetService("ReplicatedStorage")

local Katalog = require(ReplicatedStorage:WaitForChild("Katalog"))
local Silahlar = require(ReplicatedStorage:WaitForChild("Silahlar"))
local player = Players.LocalPlayer
local shopNet = ReplicatedStorage:WaitForChild("Shop") :: Folder
local shopRequest = shopNet:WaitForChild("Request") :: RemoteEvent
local combat = ReplicatedStorage:WaitForChild("Combat") :: Folder
local swingRemote = combat:WaitForChild("Swing") :: RemoteEvent
local feed = combat:WaitForChild("Feed") :: RemoteEvent

local BG = Color3.fromRGB(16, 16, 24)
local CARD = Color3.fromRGB(28, 28, 40)
local CARD2 = Color3.fromRGB(40, 40, 56)
local MUTED = Color3.fromRGB(170, 170, 195)
local GOLD = Color3.fromRGB(255, 214, 90)
local CYAN = Color3.fromRGB(60, 220, 255)
local GREEN = Color3.fromRGB(60, 220, 120)
local RED = Color3.fromRGB(255, 70, 90)
local ORANGE = Color3.fromRGB(255, 120, 40)
local WHITE = Color3.new(1, 1, 1)

-- ------------------------------------------------------------------ helpers
local function sfx(name: string, pitch: number?)
	local base = SoundService:FindFirstChild("SFX_" .. name)
	if base and base:IsA("Sound") then
		local s = base:Clone()
		s.PlaybackSpeed = pitch or 1
		s.Parent = SoundService
		s:Play()
		s.Ended:Once(function()
			s:Destroy()
		end)
	end
end
local function corner(o: GuiObject, r: number)
	local c = Instance.new("UICorner")
	c.CornerRadius = UDim.new(0, r)
	c.Parent = o
end
local function stroke(o: GuiObject, color: Color3, t: number, thick: number?): UIStroke
	local s = Instance.new("UIStroke")
	s.Color = color
	s.Transparency = t
	s.Thickness = thick or 1.5
	s.ApplyStrokeMode = Enum.ApplyStrokeMode.Border
	s.Parent = o
	return s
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
local function coinsNow(): number
	local ls = player:FindFirstChild("leaderstats")
	local c = ls and ls:FindFirstChild("Coins")
	return if c and c:IsA("IntValue") then c.Value else 0
end
local function owns(id: string): boolean
	local s = player:GetAttribute("Owned")
	return typeof(s) == "string" and table.find(string.split(s, ","), id) ~= nil
end

-- ------------------------------------------------------------------ root
local gui = Instance.new("ScreenGui")
gui.Name = "TowerForge"
gui.ResetOnSpawn = false
gui.IgnoreGuiInset = true
gui.ZIndexBehavior = Enum.ZIndexBehavior.Sibling
gui.DisplayOrder = 2
local uiScale = Instance.new("UIScale")
uiScale.Parent = gui
local camera = workspace.CurrentCamera
local function rescale()
	local v = camera.ViewportSize
	uiScale.Scale = math.clamp(math.min(v.X / 1000, v.Y / 640), 0.62, 1.15)
end
camera:GetPropertyChangedSignal("ViewportSize"):Connect(rescale)
rescale()

local function sideButton(label: string, y: number, a: Color3, b: Color3): TextButton
	local btn = button(gui, label, a)
	btn.AnchorPoint = Vector2.new(0, 0.5)
	btn.Position = UDim2.new(0, 12, 0.5, y)
	btn.Size = UDim2.fromOffset(128, 44)
	btn.TextSize = 16
	gradient(btn, a, b)
	stroke(btn, WHITE, 0.6, 2)
	return btn
end
local forgeButton = sideButton("⚔️ FORGE", -60, Color3.fromRGB(255, 110, 90), Color3.fromRGB(170, 30, 60))
local questButton = sideButton("📜 QUESTS", -8, Color3.fromRGB(90, 200, 255), Color3.fromRGB(40, 90, 220))
local badge = Instance.new("Frame")
badge.Size = UDim2.fromOffset(16, 16)
badge.Position = UDim2.new(1, -10, 0, -6)
badge.BackgroundColor3 = RED
badge.Visible = false
badge.Parent = questButton
corner(badge, 8)
stroke(badge, WHITE, 0, 2)

-- modal helpers
local shade = Instance.new("TextButton")
shade.Text = ""
shade.AutoButtonColor = false
shade.Size = UDim2.fromScale(1, 1)
shade.BackgroundColor3 = Color3.new(0, 0, 0)
shade.BackgroundTransparency = 1
shade.Visible = false
shade.ZIndex = 40
shade.Parent = gui

local function window(w: number, h: number, accent: Color3, top: Color3): (Frame, UIScale)
	local f = Instance.new("Frame")
	f.AnchorPoint = Vector2.new(0.5, 0.5)
	f.Position = UDim2.fromScale(0.5, 0.52)
	f.Size = UDim2.fromOffset(w, h)
	f.BackgroundColor3 = BG
	f.Visible = false
	f.ZIndex = 41
	f.Parent = gui
	corner(f, 24)
	stroke(f, accent, 0.3, 2.5)
	gradient(f, top, Color3.fromRGB(12, 12, 20))
	local s = Instance.new("UIScale")
	s.Parent = f
	local pad = Instance.new("UIPadding")
	for _, k in { "PaddingLeft", "PaddingRight", "PaddingTop", "PaddingBottom" } do
		(pad :: any)[k] = UDim.new(0, 18)
	end
	pad.Parent = f
	return f, s
end

local openWindow: Frame? = nil
local function close()
	local w = openWindow
	if not w then
		return
	end
	openWindow = nil
	sfx("close")
	local s = w:FindFirstChildOfClass("UIScale")
	if s then
		tween(s, 0.2, { Scale = 0.7 }, Enum.EasingStyle.Quad, Enum.EasingDirection.In)
	end
	tween(shade, 0.2, { BackgroundTransparency = 1 })
	task.delay(0.2, function()
		if openWindow ~= w then
			w.Visible = false
		end
		if not openWindow then
			shade.Visible = false
		end
	end)
end
local function open(w: Frame)
	if openWindow == w then
		close()
		return
	end
	if openWindow then
		openWindow.Visible = false
	end
	openWindow = w
	w.Visible = true
	shade.Visible = true
	local s = w:FindFirstChildOfClass("UIScale")
	if s then
		s.Scale = 0.6
		tween(s, 0.45, { Scale = 1 }, Enum.EasingStyle.Back)
	end
	w.Position = UDim2.fromScale(0.5, 0.62)
	tween(w, 0.45, { Position = UDim2.fromScale(0.5, 0.52) }, Enum.EasingStyle.Back)
	tween(shade, 0.3, { BackgroundTransparency = 0.45 })
	sfx("open")
end
shade.Activated:Connect(close)

local function header(w: Frame, title: string, a: Color3, b: Color3)
	local t = text(w, title, 30, WHITE, Enum.Font.GothamBlack)
	t.TextXAlignment = Enum.TextXAlignment.Left
	t.ZIndex = 42
	gradient(t, a, b, 0)
	local x = button(w, "✕", CARD2)
	x.Size = UDim2.fromOffset(40, 40)
	x.AnchorPoint = Vector2.new(1, 0)
	x.Position = UDim2.new(1, 0, 0, -2)
	x.ZIndex = 43
	x.Activated:Connect(close)
end

-- ------------------------------------------------------------------ FORGE
local forge, _ = window(720, 450, ORANGE, Color3.fromRGB(60, 22, 30))
header(forge, "⚔️ THE FORGE", GOLD, ORANGE)
local forgeCoins = text(forge, "🪙 0", 20, GOLD, Enum.Font.GothamBlack)
forgeCoins.TextXAlignment = Enum.TextXAlignment.Right
forgeCoins.Size = UDim2.new(1, -56, 0, 36)
forgeCoins.ZIndex = 42

local list = Instance.new("ScrollingFrame")
list.Position = UDim2.fromOffset(0, 50)
list.Size = UDim2.new(0, 230, 1, -50)
list.BackgroundTransparency = 1
list.BorderSizePixel = 0
list.ScrollBarThickness = 4
list.ScrollBarImageColor3 = ORANGE
list.AutomaticCanvasSize = Enum.AutomaticSize.Y
list.CanvasSize = UDim2.new()
list.ZIndex = 42
list.Parent = forge
local ll = Instance.new("UIListLayout")
ll.Padding = UDim.new(0, 8)
ll.SortOrder = Enum.SortOrder.LayoutOrder
ll.Parent = list

local stage = Instance.new("Frame")
stage.Position = UDim2.fromOffset(246, 50)
stage.Size = UDim2.new(1, -246, 1, -50)
stage.BackgroundColor3 = CARD
stage.ZIndex = 42
stage.Parent = forge
corner(stage, 18)
local stageStroke = stroke(stage, GOLD, 0.4, 2)
local stageGrad = gradient(stage, Color3.fromRGB(70, 40, 20), Color3.fromRGB(20, 16, 26))

local vp = Instance.new("ViewportFrame")
vp.Size = UDim2.new(0.55, 0, 1, -20)
vp.Position = UDim2.fromOffset(10, 10)
vp.BackgroundTransparency = 1
vp.Ambient = Color3.fromRGB(150, 150, 170)
vp.LightColor = Color3.new(1, 1, 1)
vp.LightDirection = Vector3.new(-1, -1, -1)
vp.ZIndex = 43
vp.Parent = stage
local vpCam = Instance.new("Camera")
vpCam.FieldOfView = 40
vpCam.Parent = vp
vp.CurrentCamera = vpCam
-- glowing pedestal behind the model
local halo = Instance.new("Frame")
halo.AnchorPoint = Vector2.new(0.5, 0.5)
halo.Position = UDim2.fromScale(0.5, 0.5)
halo.Size = UDim2.fromScale(0.8, 0.8)
halo.BackgroundColor3 = GOLD
halo.BackgroundTransparency = 0.75
halo.ZIndex = 42
halo.Parent = vp
corner(halo, 999)
local haloGrad = Instance.new("UIGradient")
haloGrad.Transparency = NumberSequence.new({ NumberSequenceKeypoint.new(0, 0), NumberSequenceKeypoint.new(1, 1) })
haloGrad.Parent = halo

local info = Instance.new("Frame")
info.BackgroundTransparency = 1
info.Position = UDim2.new(0.55, 14, 0, 14)
info.Size = UDim2.new(0.45, -28, 1, -28)
info.ZIndex = 43
info.Parent = stage
local rarityLabel = text(info, "LEGENDARY", 13, GOLD, Enum.Font.GothamBlack)
rarityLabel.TextXAlignment = Enum.TextXAlignment.Left
rarityLabel.ZIndex = 44
local nameLabel = text(info, "", 24, WHITE, Enum.Font.GothamBlack)
nameLabel.Position = UDim2.fromOffset(0, 20)
nameLabel.Size = UDim2.new(1, 0, 0, 56)
nameLabel.TextWrapped = true
nameLabel.TextXAlignment = Enum.TextXAlignment.Left
nameLabel.TextYAlignment = Enum.TextYAlignment.Top
nameLabel.ZIndex = 44
local descLabel = text(info, "", 13, MUTED, Enum.Font.GothamMedium)
descLabel.Position = UDim2.fromOffset(0, 80)
descLabel.Size = UDim2.new(1, 0, 0, 40)
descLabel.TextWrapped = true
descLabel.TextXAlignment = Enum.TextXAlignment.Left
descLabel.TextYAlignment = Enum.TextYAlignment.Top
descLabel.ZIndex = 44

local function statBar(y: number, label: string): (Frame, TextLabel)
	local l = text(info, label, 12, MUTED, Enum.Font.GothamBold)
	l.Position = UDim2.fromOffset(0, y)
	l.TextXAlignment = Enum.TextXAlignment.Left
	l.ZIndex = 44
	local v = text(info, "", 12, WHITE, Enum.Font.GothamBlack)
	v.Position = UDim2.fromOffset(0, y)
	v.TextXAlignment = Enum.TextXAlignment.Right
	v.ZIndex = 44
	local back = Instance.new("Frame")
	back.Position = UDim2.fromOffset(0, y + 20)
	back.Size = UDim2.new(1, 0, 0, 8)
	back.BackgroundColor3 = CARD2
	back.ZIndex = 44
	back.Parent = info
	corner(back, 4)
	local fill = Instance.new("Frame")
	fill.Size = UDim2.fromScale(0, 1)
	fill.BackgroundColor3 = WHITE
	fill.ZIndex = 45
	fill.Parent = back
	corner(fill, 4)
	gradient(fill, CYAN, GOLD, 0)
	return fill, v
end
local speedFill, speedValue = statBar(128, "ATTACK SPEED")
local reachFill, reachValue = statBar(166, "REACH")
local actionButton = button(info, "", ORANGE)
actionButton.Size = UDim2.new(1, 0, 0, 46)
actionButton.Position = UDim2.new(0, 0, 1, -46)
actionButton.TextSize = 17
actionButton.ZIndex = 44
local hint = text(info, "Equip it, then click / tap to swing. One hit eliminates!", 11, MUTED, Enum.Font.GothamMedium)
hint.Position = UDim2.new(0, 0, 1, -82)
hint.Size = UDim2.new(1, 0, 0, 30)
hint.TextWrapped = true
hint.ZIndex = 44

local weapons = {}
for _, it in Katalog.items do
	if it.kind == "weapon" then
		table.insert(weapons, it)
	end
end
table.sort(weapons, function(a, b)
	return a.price < b.price
end)
local selected = weapons[1] and weapons[1].id or ""
local preview: Model? = nil
local previewCenter = Vector3.new()
local previewDist = 8
local rows: { [string]: TextButton } = {}

local function showPreview(id: string)
	if preview then
		preview:Destroy()
		preview = nil
	end
	local m = Silahlar.build(id)
	if not m then
		return
	end
	for _, d in m:GetDescendants() do
		if d:IsA("BasePart") then
			d.Anchored = true
		elseif d:IsA("ParticleEmitter") or d:IsA("Trail") or d:IsA("PointLight") then
			d:Destroy() -- not rendered in viewports anyway
		end
	end
	m.Parent = vp
	local cf, size = m:GetBoundingBox()
	previewCenter = cf.Position
	previewDist = math.max(size.X, size.Y, size.Z) * 1.7 + 1.5
	preview = m
end

local function renderForge()
	forgeCoins.Text = "🪙 " .. comma(coinsNow())
	local equipped = player:GetAttribute("Weapon")
	for i, it in weapons do
		local row = rows[it.id]
		if not row then
			row = button(list, "", CARD)
			row.Size = UDim2.new(1, -8, 0, 58)
			row.LayoutOrder = i
			row.ZIndex = 43
			row.AutoButtonColor = false
			local ic = text(row, it.icon, 26, WHITE)
			ic.Size = UDim2.fromOffset(50, 58)
			ic.ZIndex = 44
			local n = text(row, it.name, 14, WHITE, Enum.Font.GothamBlack)
			n.Name = "N"
			n.Position = UDim2.fromOffset(52, 9)
			n.Size = UDim2.new(1, -58, 0, 20)
			n.TextXAlignment = Enum.TextXAlignment.Left
			n.TextTruncate = Enum.TextTruncate.AtEnd
			n.ZIndex = 44
			local r = text(row, "", 11, WHITE, Enum.Font.GothamBold)
			r.Name = "R"
			r.Position = UDim2.fromOffset(52, 31)
			r.Size = UDim2.new(1, -58, 0, 16)
			r.TextXAlignment = Enum.TextXAlignment.Left
			r.ZIndex = 44
			stroke(row, Katalog.rarity[it.rarity or "Rare"] or WHITE, 0.6, 1.5).Name = "S"
			row.Activated:Connect(function()
				selected = it.id
				sfx("tab")
				renderForge()
			end)
			rows[it.id] = row
		end
		local rc = Katalog.rarity[it.rarity or "Rare"] or WHITE
		local r = row:FindFirstChild("R") :: TextLabel
		r.TextColor3 = rc
		r.Text = string.upper(it.rarity or "") .. "  ·  " .. (if equipped == it.id then "EQUIPPED" elseif owns(it.id) then "OWNED" else "🪙 " .. comma(it.price))
		row.BackgroundColor3 = if selected == it.id then CARD2 else CARD
		local s = row:FindFirstChild("S") :: UIStroke
		s.Transparency = if selected == it.id then 0 else 0.6
		s.Thickness = if selected == it.id then 2.5 else 1.5
	end
	local it = Katalog.byId[selected]
	if not it then
		return
	end
	local rc = Katalog.rarity[it.rarity or "Rare"] or WHITE
	rarityLabel.Text = "★ " .. string.upper(it.rarity or "")
	rarityLabel.TextColor3 = rc
	nameLabel.Text = it.name
	descLabel.Text = it.desc
	stageStroke.Color = rc
	stageGrad.Color = ColorSequence.new(rc:Lerp(Color3.new(0, 0, 0), 0.65), Color3.fromRGB(16, 14, 24))
	halo.BackgroundColor3 = it.colors[1]
	local cd = it.cooldown or 5
	local rg = it.range or 8
	tween(speedFill, 0.5, { Size = UDim2.fromScale(math.clamp((6 - cd) / 4, 0.05, 1), 1) })
	tween(reachFill, 0.5, { Size = UDim2.fromScale(math.clamp(rg / 14, 0.05, 1), 1) })
	speedValue.Text = string.format("%.1fs cooldown", cd)
	reachValue.Text = rg .. " studs"
	if not owns(it.id) then
		actionButton.Text = "FORGE IT  ·  🪙 " .. comma(it.price)
		actionButton.BackgroundColor3 = if coinsNow() >= it.price then ORANGE else Color3.fromRGB(90, 80, 70)
	elseif equipped == it.id then
		actionButton.Text = "✓ EQUIPPED (tap to put away)"
		actionButton.BackgroundColor3 = GREEN
	else
		actionButton.Text = "EQUIP"
		actionButton.BackgroundColor3 = Color3.fromRGB(40, 150, 220)
	end
	if not preview or preview.Name ~= it.id then
		showPreview(it.id)
	end
end
actionButton.Activated:Connect(function()
	local it = Katalog.byId[selected]
	if not it then
		return
	end
	shopRequest:FireServer(if owns(it.id) then "equip" else "buy", it.id)
end)
forgeButton.Activated:Connect(function()
	renderForge()
	open(forge)
end)
game:GetService("ProximityPromptService").PromptTriggered:Connect(function(prompt)
	if game:GetService("CollectionService"):HasTag(prompt, "TowerForgePrompt") then
		renderForge()
		if openWindow ~= forge then
			open(forge)
		end
	end
end)
for _, a in { "Owned", "Weapon" } do
	player:GetAttributeChangedSignal(a):Connect(function()
		if openWindow == forge then
			renderForge()
		end
	end)
end

-- ------------------------------------------------------------------ QUESTS + DAILY
local quests, _ = window(560, 470, CYAN, Color3.fromRGB(20, 40, 70))
header(quests, "📜 QUESTS", WHITE, CYAN)

local daily = Instance.new("Frame")
daily.Position = UDim2.fromOffset(0, 50)
daily.Size = UDim2.new(1, 0, 0, 132)
daily.BackgroundColor3 = CARD
daily.ZIndex = 42
daily.Parent = quests
corner(daily, 16)
stroke(daily, GOLD, 0.4, 2)
gradient(daily, Color3.fromRGB(80, 60, 20), Color3.fromRGB(30, 26, 30))
local dTitle = text(daily, "🎁 DAILY REWARD", 16, GOLD, Enum.Font.GothamBlack)
dTitle.Position = UDim2.fromOffset(14, 8)
dTitle.Size = UDim2.new(1, -28, 0, 22)
dTitle.TextXAlignment = Enum.TextXAlignment.Left
dTitle.ZIndex = 43
local dSub = text(daily, "", 12, MUTED, Enum.Font.GothamMedium)
dSub.Position = UDim2.fromOffset(14, 8)
dSub.Size = UDim2.new(1, -28, 0, 22)
dSub.TextXAlignment = Enum.TextXAlignment.Right
dSub.ZIndex = 43
local days = Instance.new("Frame")
days.BackgroundTransparency = 1
days.Position = UDim2.fromOffset(14, 36)
days.Size = UDim2.new(1, -150, 0, 80)
days.ZIndex = 43
days.Parent = daily
local dl = Instance.new("UIGridLayout")
dl.CellSize = UDim2.new(1 / 7, -6, 1, 0)
dl.CellPadding = UDim2.fromOffset(6, 0)
dl.Parent = days
local DAILY = { 50, 75, 100, 150, 200, 300, 500 }
local dayBoxes = {}
for i, v in DAILY do
	local b = Instance.new("Frame")
	b.BackgroundColor3 = CARD2
	b.ZIndex = 44
	b.LayoutOrder = i
	b.Parent = days
	corner(b, 10)
	local t = text(b, "DAY " .. i, 10, MUTED, Enum.Font.GothamBold)
	t.Position = UDim2.fromOffset(0, 6)
	t.ZIndex = 45
	local ic = text(b, if i == 7 then "💰" else "🪙", 20, WHITE)
	ic.Position = UDim2.fromOffset(0, 22)
	ic.ZIndex = 45
	local val = text(b, tostring(v), 13, GOLD, Enum.Font.GothamBlack)
	val.Position = UDim2.fromOffset(0, 52)
	val.ZIndex = 45
	dayBoxes[i] = b
end
local claimDaily = button(daily, "CLAIM", GREEN)
claimDaily.AnchorPoint = Vector2.new(1, 0)
claimDaily.Position = UDim2.new(1, -14, 0, 44)
claimDaily.Size = UDim2.fromOffset(118, 64)
claimDaily.TextSize = 18
claimDaily.ZIndex = 44
claimDaily.Activated:Connect(function()
	shopRequest:FireServer("daily", "x")
end)

local qList = Instance.new("Frame")
qList.BackgroundTransparency = 1
qList.Position = UDim2.fromOffset(0, 196)
qList.Size = UDim2.new(1, 0, 1, -230)
qList.ZIndex = 42
qList.Parent = quests
local ql = Instance.new("UIListLayout")
ql.Padding = UDim.new(0, 8)
ql.Parent = qList
local resetLabel = text(quests, "", 12, MUTED, Enum.Font.GothamMedium)
resetLabel.Position = UDim2.new(0, 0, 1, -22)
resetLabel.ZIndex = 42

type Quest = { id: string, text: string, p: number, goal: number, reward: number, claimed: boolean }
local function questData(): { Quest }
	local raw = player:GetAttribute("Quests")
	if typeof(raw) ~= "string" then
		return {}
	end
	local ok, data = pcall(function()
		return HttpService:JSONDecode(raw)
	end)
	return if ok and typeof(data) == "table" then data :: any else {}
end

local function renderQuests()
	local ready = player:GetAttribute("DailyReady") == true
	local raw = player:GetAttribute("DailyStreak")
	local streak: number = if typeof(raw) == "number" then raw else 0
	-- ready: the next claim is day streak+1; claimed today: today was day streak
	local nextDay = (if ready then streak else math.max(streak - 1, 0)) % 7 + 1
	for i, b in dayBoxes do
		local done = (ready and i < nextDay) or (not ready and streak > 0 and i <= nextDay)
		local today = ready and i == nextDay
		b.BackgroundColor3 = if today then Color3.fromRGB(255, 170, 40) elseif done then Color3.fromRGB(40, 90, 60) else CARD2
	end
	dSub.Text = if streak > 0 then "🔥 " .. tostring(streak) .. " day streak" else "Come back every day!"
	claimDaily.Text = if ready then "CLAIM\n🪙 " .. DAILY[nextDay] else "✓ CLAIMED"
	claimDaily.Active = ready
	claimDaily.AutoButtonColor = ready
	claimDaily.BackgroundColor3 = if ready then GREEN else CARD2

	for _, c in qList:GetChildren() do
		if c:IsA("Frame") then
			c:Destroy()
		end
	end
	local anyReady = ready
	for _, q in questData() do
		local row = Instance.new("Frame")
		row.Size = UDim2.new(1, 0, 0, 64)
		row.BackgroundColor3 = CARD
		row.ZIndex = 43
		row.Parent = qList
		corner(row, 14)
		local complete = q.p >= q.goal
		stroke(row, if q.claimed then GREEN elseif complete then GOLD else Color3.fromRGB(80, 80, 110), 0.4, 1.5)
		local t = text(row, (if q.claimed then "✅ " else "") .. q.text, 15, WHITE, Enum.Font.GothamBlack)
		t.Position = UDim2.fromOffset(14, 8)
		t.Size = UDim2.new(1, -150, 0, 20)
		t.TextXAlignment = Enum.TextXAlignment.Left
		t.ZIndex = 44
		local back = Instance.new("Frame")
		back.Position = UDim2.fromOffset(14, 38)
		back.Size = UDim2.new(1, -230, 0, 10)
		back.BackgroundColor3 = CARD2
		back.ZIndex = 44
		back.Parent = row
		corner(back, 5)
		local fill = Instance.new("Frame")
		fill.Size = UDim2.fromScale(0, 1)
		fill.BackgroundColor3 = WHITE
		fill.ZIndex = 45
		fill.Parent = back
		corner(fill, 5)
		gradient(fill, CYAN, GREEN, 0)
		tween(fill, 0.6, { Size = UDim2.fromScale(math.clamp(q.p / q.goal, 0, 1), 1) })
		local pv = text(row, q.p .. " / " .. q.goal, 12, MUTED, Enum.Font.GothamBold)
		pv.AnchorPoint = Vector2.new(1, 0)
		pv.Position = UDim2.new(1, -140, 0, 33)
		pv.Size = UDim2.fromOffset(70, 20)
		pv.ZIndex = 44
		local b = button(row, if q.claimed then "DONE" elseif complete then "CLAIM 🪙 " .. q.reward else "🪙 " .. q.reward, if complete and not q.claimed then GREEN else CARD2)
		b.AnchorPoint = Vector2.new(1, 0.5)
		b.Position = UDim2.new(1, -10, 0.5, 0)
		b.Size = UDim2.fromOffset(122, 42)
		b.TextSize = 13
		b.ZIndex = 44
		if complete and not q.claimed then
			anyReady = true
			b.Activated:Connect(function()
				shopRequest:FireServer("quest", q.id)
			end)
		end
	end
	badge.Visible = anyReady
end
questButton.Activated:Connect(function()
	renderQuests()
	open(quests)
end)
for _, a in { "Quests", "DailyReady", "DailyStreak" } do
	player:GetAttributeChangedSignal(a):Connect(renderQuests)
end

-- ------------------------------------------------------------------ weapon cooldown HUD
local hud = Instance.new("Frame")
hud.AnchorPoint = Vector2.new(0.5, 1)
hud.Position = UDim2.new(0.5, 0, 1, -90)
hud.Size = UDim2.fromOffset(240, 46)
hud.BackgroundColor3 = BG
hud.BackgroundTransparency = 0.15
hud.Visible = false
hud.Parent = gui
corner(hud, 23)
local hudStroke = stroke(hud, GREEN, 0.2, 2)
local hudFill = Instance.new("Frame")
hudFill.Size = UDim2.fromScale(1, 1)
hudFill.BackgroundColor3 = GREEN
hudFill.BackgroundTransparency = 0.6
hudFill.Parent = hud
corner(hudFill, 23)
local hudText = text(hud, "⚔ READY", 18, WHITE, Enum.Font.GothamBlack)
hudText.Size = UDim2.fromScale(1, 1)
hudText.ZIndex = 2

local readyAt = 0
local cooldown = 5
local equippedTool: Tool? = nil

local function hookTool(t: Instance)
	if not t:IsA("Tool") or not t:GetAttribute("WeaponId") then
		return
	end
	t.Equipped:Connect(function()
		equippedTool = t
		local cd = t:GetAttribute("Cooldown")
		cooldown = if typeof(cd) == "number" then cd else 5
		hud.Visible = true
	end)
	t.Unequipped:Connect(function()
		if equippedTool == t then
			equippedTool = nil
			hud.Visible = false
		end
	end)
	t.Activated:Connect(function()
		if os.clock() >= readyAt - 0.1 then
			swingRemote:FireServer()
		end
	end)
end
local function watchContainer(c: Instance)
	for _, t in c:GetChildren() do
		hookTool(t)
	end
	c.ChildAdded:Connect(hookTool)
end
task.spawn(function()
	watchContainer(player:WaitForChild("Backpack"))
end)
player.CharacterAdded:Connect(function()
	hud.Visible = false
	equippedTool = nil
	task.spawn(function()
		watchContainer(player:WaitForChild("Backpack"))
	end)
end)

-- ------------------------------------------------------------------ kill feed
local feedFrame = Instance.new("Frame")
feedFrame.AnchorPoint = Vector2.new(1, 0)
feedFrame.Position = UDim2.new(1, -16, 0.32, 0)
feedFrame.Size = UDim2.fromOffset(300, 220)
feedFrame.BackgroundTransparency = 1
feedFrame.Parent = gui
local fl = Instance.new("UIListLayout")
fl.Padding = UDim.new(0, 6)
fl.HorizontalAlignment = Enum.HorizontalAlignment.Right
fl.SortOrder = Enum.SortOrder.LayoutOrder
fl.Parent = feedFrame
local feedNo = 0

local function popup(msg: string, color: Color3)
	local l = text(gui, msg, 28, color, Enum.Font.GothamBlack)
	l.AnchorPoint = Vector2.new(0.5, 0.5)
	l.Position = UDim2.fromScale(0.5, 0.66)
	l.Size = UDim2.fromOffset(400, 40)
	l.TextStrokeTransparency = 0.4
	local s = Instance.new("UIScale")
	s.Scale = 0.3
	s.Parent = l
	tween(s, 0.35, { Scale = 1 }, Enum.EasingStyle.Back)
	task.delay(1.2, function()
		tween(l, 0.5, { Position = UDim2.fromScale(0.5, 0.58), TextTransparency = 1, TextStrokeTransparency = 1 })
		task.delay(0.5, function()
			l:Destroy()
		end)
	end)
end

feed.OnClientEvent:Connect(function(kind: unknown, a: unknown, b: unknown, c: unknown, d: unknown)
	if kind == "swung" and typeof(a) == "number" then
		cooldown = a
		readyAt = os.clock() + a
	elseif kind == "cooldown" and typeof(a) == "number" then
		readyAt = os.clock() + a
		sfx("error")
	elseif kind == "reward" and typeof(a) == "number" then
		popup("💀 ELIMINATED  +" .. a .. " 🪙", RED)
		sfx("coin")
	elseif kind == "kill" and typeof(a) == "string" and typeof(b) == "string" then
		feedNo += 1
		local row = Instance.new("TextLabel")
		row.AutomaticSize = Enum.AutomaticSize.X
		row.Size = UDim2.fromOffset(0, 30)
		row.BackgroundColor3 = BG
		row.BackgroundTransparency = 0.2
		row.TextColor3 = WHITE
		row.Font = Enum.Font.GothamBold
		row.TextSize = 14
		row.RichText = true
		local mine = a == player.DisplayName or b == player.DisplayName
		row.Text = string.format("  <font color=\"#FFD65A\">%s</font>  %s  <font color=\"#FF6A7A\">%s</font>  ", a, (if typeof(d) == "string" then d else "⚔") .. " ⚔", b)
		row.LayoutOrder = -feedNo
		row.Parent = feedFrame
		corner(row, 10)
		stroke(row, if mine then RED else Color3.fromRGB(80, 80, 110), 0.3, if mine then 2 else 1)
		local _ = c
		task.delay(6, function()
			tween(row, 0.5, { BackgroundTransparency = 1, TextTransparency = 1 })
			task.delay(0.5, function()
				row:Destroy()
			end)
		end)
	end
end)

gui.Parent = player:WaitForChild("PlayerGui")

-- open the quests window once on join if the daily reward is waiting
task.spawn(function()
	local t0 = os.clock()
	while player:GetAttribute("ProfileReady") ~= true and os.clock() - t0 < 30 do
		task.wait(0.5)
	end
	task.wait(3)
	renderQuests()
	if player:GetAttribute("DailyReady") == true and not openWindow then
		open(quests)
	end
end)

-- ------------------------------------------------------------------ per frame
local reset = 0
RunService.RenderStepped:Connect(function(dt)
	local now = os.clock()
	if preview and openWindow == forge then
		local tilt = CFrame.Angles(0, 0, math.rad(-35))
		preview:PivotTo(CFrame.new(previewCenter) * CFrame.Angles(0, now * 1.1, 0) * tilt * CFrame.new(-previewCenter))
		vpCam.CFrame = CFrame.lookAt(previewCenter + Vector3.new(0, previewDist * 0.15, previewDist), previewCenter)
		haloGrad.Rotation = (haloGrad.Rotation + dt * 40) % 360
		halo.BackgroundTransparency = 0.7 + math.sin(now * 2) * 0.08
	end
	if hud.Visible then
		local left = readyAt - now
		if left > 0 then
			hudFill.Size = UDim2.fromScale(1 - left / cooldown, 1)
			hudFill.BackgroundColor3 = ORANGE
			hudStroke.Color = ORANGE
			hudText.Text = string.format("⏳ %.1fs", left)
		else
			hudFill.Size = UDim2.fromScale(1, 1)
			hudFill.BackgroundColor3 = GREEN
			hudStroke.Color = GREEN
			hudText.Text = "⚔ READY — CLICK TO SWING"
			hudText.TextSize = 15
		end
	end
	reset += dt
	if reset > 1 and openWindow == quests then
		reset = 0
		local secs = 86400 - (os.time() % 86400)
		resetLabel.Text = string.format("New quests in %02d:%02d:%02d", secs // 3600, secs % 3600 // 60, secs % 60)
	end
end)
