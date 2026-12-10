--!strict
-- DEDOKISTAN TOWER (server)
-- A tower built from random floors. No checkpoints: fall and you start over.
-- Every round is timed; when time runs out the tower is reshuffled.
-- Coins: reach new floors, grab floating coins, finish the tower. Spend them in the shop.
-- The try-on system (DenemeOdasi) still works: climb wearing the limiteds you picked in the app.
-- All gameplay decisions (deaths, coins, finishes) are made on the server.

local Players = game:GetService("Players")
local Lighting = game:GetService("Lighting")
local RunService = game:GetService("RunService")
local TweenService = game:GetService("TweenService")
local ReplicatedStorage = game:GetService("ReplicatedStorage")
local CollectionService = game:GetService("CollectionService")
local ServerScriptService = game:GetService("ServerScriptService")

local Veri = require(ServerScriptService:WaitForChild("Veri"))

local FLOORS = 8
local FLOOR_H = 18
local ROUND_TIME = 7 * 60
local RADIUS = 13
local SHAFT = 44
local TOP_Y = FLOORS * FLOOR_H

-- ------------------------------------------------------------------ shared state
local net = Instance.new("Folder")
net.Name = "Kule"
net:SetAttribute("Bitis", 0)
net:SetAttribute("KatSayisi", FLOORS)
net:SetAttribute("KatYukseklik", FLOOR_H)
net:SetAttribute("Katlar", "")
net:SetAttribute("Round", 0)
local duyuru = Instance.new("RemoteEvent") -- server -> client only
duyuru.Name = "Duyuru"
duyuru.Parent = net
net.Parent = ReplicatedStorage

local lobby = Instance.new("Folder")
lobby.Name = "Lobby"
lobby.Parent = workspace

local towerFolder: Folder? = nil
local killers: { BasePart } = {}
local movers: { (number) -> () } = {}
local coins: { { part: BasePart, id: string } } = {}
local round = 0
local roundStart = 0
local firstFinisher = false

-- ------------------------------------------------------------------ helpers
local function part(name: string, size: Vector3, cf: CFrame, color: Color3, mat: Enum.Material?, parent: Instance): Part
	local p = Instance.new("Part")
	p.Name = name
	p.Anchored = true
	p.Size = size
	p.CFrame = cf
	p.Color = color
	p.Material = mat or Enum.Material.SmoothPlastic
	p.TopSurface = Enum.SurfaceType.Smooth
	p.BottomSurface = Enum.SurfaceType.Smooth
	p.Parent = parent
	return p
end

local function light(p: BasePart, color: Color3, range: number, brightness: number)
	local l = Instance.new("PointLight")
	l.Color = color
	l.Range = range
	l.Brightness = brightness
	l.Parent = p
end

local function label(parent: Instance, text: string, size: number, color: Color3, font: Enum.Font): TextLabel
	local t = Instance.new("TextLabel")
	t.Size = UDim2.new(1, 0, size, 0)
	t.BackgroundTransparency = 1
	t.Text = text
	t.TextColor3 = color
	t.Font = font
	t.TextScaled = true
	t.Parent = parent
	return t
end

local function sign(p: BasePart, face: Enum.NormalId, pps: number): SurfaceGui
	local g = Instance.new("SurfaceGui")
	g.Face = face
	g.SizingMode = Enum.SurfaceGuiSizingMode.PixelsPerStud
	g.PixelsPerStud = pps
	g.LightInfluence = 0
	g.Parent = p
	return g
end

local RED = Color3.fromRGB(255, 40, 60)
local PURPLE = Color3.fromRGB(124, 92, 255)
local CYAN = Color3.fromRGB(60, 220, 255)
local GOLD = Color3.fromRGB(255, 214, 90)
local PINE = Color3.fromRGB(20, 90, 50)

-- ------------------------------------------------------------------ lobby (static)
part("Ground", Vector3.new(260, 2, 260), CFrame.new(0, -1, 30), Color3.fromRGB(235, 242, 255), Enum.Material.Snow, lobby)
local shaftFloor = part("ShaftFloor", Vector3.new(SHAFT, 0.2, SHAFT), CFrame.new(0, 0.05, 0), Color3.fromRGB(40, 38, 58), Enum.Material.Marble, lobby)
light(shaftFloor, PURPLE, 30, 1)

local spawnPad = Instance.new("SpawnLocation")
spawnPad.Name = "Spawn"
spawnPad.Anchored = true
spawnPad.Size = Vector3.new(14, 0.4, 14)
spawnPad.CFrame = CFrame.new(0, 0.2, 40)
spawnPad.Color = PURPLE
spawnPad.Material = Enum.Material.Neon
spawnPad.Transparency = 0.25
spawnPad.Duration = 0
spawnPad.Neutral = true
spawnPad.Parent = lobby
-- spawn ring
for i = 0, 15 do
	local a = i / 16 * math.pi * 2
	local b = part("SpawnRing", Vector3.new(1, 0.5, 2.8), CFrame.new(math.cos(a) * 9, 0.25, 40 + math.sin(a) * 9) * CFrame.Angles(0, -a, 0), CYAN, Enum.Material.Neon, lobby)
	b.CanCollide = false
end
-- walkway into the tower
part("Walkway", Vector3.new(12, 0.3, 16), CFrame.new(0, 0.15, 29), Color3.fromRGB(50, 48, 70), Enum.Material.Marble, lobby)
for _, x in { -6.2, 6.2 } do
	local e = part("WalkwayEdge", Vector3.new(0.4, 0.4, 16), CFrame.new(x, 0.2, 29), CYAN, Enum.Material.Neon, lobby)
	e.CanCollide = false
end

-- glass shaft with a door on the lobby side
local wallH = TOP_Y + 30
local function wall(size: Vector3, pos: Vector3)
	local w = part("ShaftWall", size, CFrame.new(pos), Color3.fromRGB(120, 110, 200), Enum.Material.Glass, lobby)
	w.Transparency = 0.82
end
wall(Vector3.new(SHAFT + 2, wallH, 1), Vector3.new(0, wallH / 2, -SHAFT / 2))
wall(Vector3.new(1, wallH, SHAFT), Vector3.new(SHAFT / 2, wallH / 2, 0))
wall(Vector3.new(1, wallH, SHAFT), Vector3.new(-SHAFT / 2, wallH / 2, 0))
wall(Vector3.new(17, wallH, 1), Vector3.new(-14.5, wallH / 2, SHAFT / 2))
wall(Vector3.new(17, wallH, 1), Vector3.new(14.5, wallH / 2, SHAFT / 2))
wall(Vector3.new(12, wallH - 14, 1), Vector3.new(0, 14 + (wallH - 14) / 2, SHAFT / 2))
-- door frame
for _, x in { -6.3, 6.3 } do
	part("DoorFrame", Vector3.new(0.6, 14, 1.4), CFrame.new(x, 7, SHAFT / 2), GOLD, Enum.Material.Neon, lobby)
end
part("DoorFrame", Vector3.new(13.2, 0.6, 1.4), CFrame.new(0, 14, SHAFT / 2), GOLD, Enum.Material.Neon, lobby)

-- floor rings on the shaft walls
for i = 1, FLOORS do
	local y = i * FLOOR_H
	local col = Color3.fromHSV(i / FLOORS * 0.8, 0.6, 1)
	for _, d in { { 0, SHAFT / 2 - 0.6, SHAFT, 0.3 }, { 0, -SHAFT / 2 + 0.6, SHAFT, 0.3 }, { SHAFT / 2 - 0.6, 0, 0.3, SHAFT }, { -SHAFT / 2 + 0.6, 0, 0.3, SHAFT } } do
		local c = part("FloorLine", Vector3.new(d[3], 0.25, d[4]), CFrame.new(d[1], y - 1.2, d[2]), col, Enum.Material.Neon, lobby)
		c.CanCollide = false
	end
end

-- big title sign above the door
do
	local board = part("TitleSign", Vector3.new(44, 12, 1), CFrame.new(0, 22, SHAFT / 2 + 1.2), Color3.fromRGB(14, 14, 22), nil, lobby)
	local g = sign(board, Enum.NormalId.Back, 30)
	local l = Instance.new("UIListLayout")
	l.HorizontalAlignment = Enum.HorizontalAlignment.Center
	l.VerticalAlignment = Enum.VerticalAlignment.Center
	l.Parent = g
	local t = label(g, "DEDOKISTAN TOWER", 0.55, Color3.new(1, 1, 1), Enum.Font.GothamBlack)
	local grad = Instance.new("UIGradient")
	grad.Color = ColorSequence.new({ ColorSequenceKeypoint.new(0, CYAN), ColorSequenceKeypoint.new(0.5, Color3.new(1, 1, 1)), ColorSequenceKeypoint.new(1, PURPLE) })
	grad.Parent = t
	task.spawn(function()
		while true do
			grad.Rotation = (grad.Rotation + 2) % 360
			task.wait(0.05)
		end
	end)
	label(g, "NO CHECKPOINTS  ·  FALL = START OVER  ·  THE TOWER CHANGES EVERY ROUND", 0.22, CYAN, Enum.Font.GothamBold)
	local edge = part("TitleEdge", Vector3.new(45, 13, 0.6), CFrame.new(0, 22, SHAFT / 2 + 0.8), PURPLE, Enum.Material.Neon, lobby)
	light(edge, PURPLE, 40, 1.5)
end

-- Christmas tree
do
	local base = Vector3.new(-34, 0, 44)
	part("TreeTrunk", Vector3.new(3, 5, 3), CFrame.new(base + Vector3.new(0, 2.5, 0)), Color3.fromRGB(90, 55, 30), Enum.Material.Wood, lobby)
	for i = 0, 4 do
		local r = 16 - i * 3
		local h = part("TreeLayer", Vector3.new(4, r, r), CFrame.new(base + Vector3.new(0, 6 + i * 4.2, 0)) * CFrame.Angles(0, 0, math.rad(90)), PINE, Enum.Material.Grass, lobby)
		h.Shape = Enum.PartType.Cylinder
		for j = 0, 7 do
			local a = j / 8 * math.pi * 2 + i
			local b = part("Ornament", Vector3.new(1, 1, 1), CFrame.new(base + Vector3.new(math.cos(a) * r / 2, 5 + i * 4.2, math.sin(a) * r / 2)), Color3.fromHSV((j * 0.13 + i * 0.3) % 1, 0.8, 1), Enum.Material.Neon, lobby)
			b.Shape = Enum.PartType.Ball
			b.CanCollide = false
			CollectionService:AddTag(b, "TowerBlink")
		end
	end
	local star = part("TreeStar", Vector3.new(3, 3, 3), CFrame.new(base + Vector3.new(0, 26.5, 0)), GOLD, Enum.Material.Neon, lobby)
	star.Shape = Enum.PartType.Ball
	light(star, GOLD, 40, 3)
	CollectionService:AddTag(star, "TowerSpin")
	-- presents
	for j = 0, 5 do
		local a = j / 6 * math.pi * 2
		local s = 2 + (j % 3)
		local gift = part("Gift", Vector3.new(s, s, s), CFrame.new(base + Vector3.new(math.cos(a) * 9, s / 2, math.sin(a) * 9)) * CFrame.Angles(0, a, 0), Color3.fromHSV(j / 6, 0.7, 0.95), nil, lobby)
		part("Ribbon", Vector3.new(s + 0.05, s + 0.05, 0.4), gift.CFrame, Color3.new(1, 1, 1), nil, lobby).CanCollide = false
	end
end

-- Shop stand
do
	local base = CFrame.new(34, 0, 44) * CFrame.Angles(0, math.rad(-100), 0)
	part("ShopCounter", Vector3.new(14, 4, 4), base * CFrame.new(0, 2, 0), Color3.fromRGB(40, 30, 60), Enum.Material.Wood, lobby)
	part("ShopTop", Vector3.new(14.4, 0.4, 4.4), base * CFrame.new(0, 4.2, 0), GOLD, Enum.Material.Neon, lobby)
	for _, x in { -6.5, 6.5 } do
		part("ShopPole", Vector3.new(0.8, 10, 0.8), base * CFrame.new(x, 5, -1.5), Color3.fromRGB(240, 240, 255), Enum.Material.Metal, lobby)
	end
	-- striped awning
	for i = 0, 6 do
		part("Awning", Vector3.new(2, 0.3, 5), base * CFrame.new(-6 + i * 2, 10.2, 0.2) * CFrame.Angles(math.rad(-15), 0, 0), if i % 2 == 0 then RED else Color3.new(1, 1, 1), nil, lobby)
	end
	local s = part("ShopSign", Vector3.new(12, 3, 0.4), base * CFrame.new(0, 12.5, -0.5), Color3.fromRGB(14, 14, 22), nil, lobby)
	label(sign(s, Enum.NormalId.Back, 40), "🛒 SHOP", 1, GOLD, Enum.Font.GothamBlack)
	light(s, GOLD, 20, 2)
	local prompt = Instance.new("ProximityPrompt")
	prompt.Name = "ShopPrompt"
	prompt.ActionText = "Open Shop"
	prompt.ObjectText = "Tower Shop"
	prompt.MaxActivationDistance = 14
	prompt.HoldDuration = 0
	prompt.RequiresLineOfSight = false
	prompt.Parent = s
	CollectionService:AddTag(prompt, "TowerShopPrompt")
end

-- Forge (anvil + lava + sign)
do
	local base = CFrame.new(22, 0, 62) * CFrame.Angles(0, math.rad(-150), 0)
	local DARK = Color3.fromRGB(45, 42, 48)
	part("AnvilBase", Vector3.new(3, 2.4, 2.4), base * CFrame.new(0, 1.2, 0), DARK, Enum.Material.Metal, lobby)
	part("AnvilWaist", Vector3.new(2, 1, 1.6), base * CFrame.new(0, 2.9, 0), DARK, Enum.Material.Metal, lobby)
	part("AnvilTop", Vector3.new(5, 1, 2.2), base * CFrame.new(0.4, 3.9, 0), Color3.fromRGB(70, 68, 76), Enum.Material.Metal, lobby)
	local horn = part("AnvilHorn", Vector3.new(1.6, 0.8, 0.8), base * CFrame.new(-2.7, 3.9, 0), Color3.fromRGB(70, 68, 76), Enum.Material.Metal, lobby)
	horn.Shape = Enum.PartType.Cylinder
	local sword = part("DisplaySword", Vector3.new(0.3, 4, 0.1), base * CFrame.new(0.6, 6.6, 0) * CFrame.Angles(0, 0, math.rad(10)), Color3.fromRGB(240, 248, 255), Enum.Material.Neon, lobby)
	CollectionService:AddTag(sword, "TowerSpin")
	local pot = part("LavaPot", Vector3.new(2.2, 4, 4), base * CFrame.new(5.5, 1.1, 0) * CFrame.Angles(0, 0, math.rad(90)), DARK, Enum.Material.Metal, lobby)
	pot.Shape = Enum.PartType.Cylinder
	local lava = part("Lava", Vector3.new(0.2, 3.4, 3.4), base * CFrame.new(5.5, 2.25, 0) * CFrame.Angles(0, 0, math.rad(90)), Color3.fromRGB(255, 110, 20), Enum.Material.Neon, lobby)
	lava.Shape = Enum.PartType.Cylinder
	light(lava, Color3.fromRGB(255, 120, 30), 22, 3)
	local fire = Instance.new("Fire")
	fire.Heat = 8
	fire.Size = 4
	fire.Color = Color3.fromRGB(255, 120, 30)
	fire.SecondaryColor = Color3.fromRGB(255, 220, 80)
	fire.Parent = lava
	local s = part("ForgeSign", Vector3.new(10, 3, 0.4), base * CFrame.new(0, 10.5, 1), Color3.fromRGB(14, 14, 22), nil, lobby)
	label(sign(s, Enum.NormalId.Back, 40), "⚔️ FORGE", 1, Color3.fromRGB(255, 140, 60), Enum.Font.GothamBlack)
	for _, x in { -4.5, 4.5 } do
		part("ForgePole", Vector3.new(0.6, 10, 0.6), base * CFrame.new(x, 5, 1), DARK, Enum.Material.Metal, lobby)
	end
	local prompt = Instance.new("ProximityPrompt")
	prompt.ActionText = "Open Forge"
	prompt.ObjectText = "The Forge"
	prompt.MaxActivationDistance = 14
	prompt.HoldDuration = 0
	prompt.RequiresLineOfSight = false
	prompt.Parent = s
	CollectionService:AddTag(prompt, "TowerForgePrompt")
end

-- Global leaderboard
local boardList: Frame
do
	local b = part("Leaderboard", Vector3.new(18, 22, 1), CFrame.new(-38, 13, 14) * CFrame.Angles(0, math.rad(70), 0), Color3.fromRGB(14, 14, 22), nil, lobby)
	local edge = part("LeaderboardEdge", Vector3.new(19, 23, 0.6), b.CFrame * CFrame.new(0, 0, 0.5), GOLD, Enum.Material.Neon, lobby)
	light(edge, GOLD, 25, 1)
	part("LeaderboardLeg", Vector3.new(1.5, 2, 1.5), b.CFrame * CFrame.new(0, -12, 0), Color3.fromRGB(30, 30, 40), Enum.Material.Metal, lobby)
	local g = sign(b, Enum.NormalId.Back, 25)
	local pad = Instance.new("UIPadding")
	pad.PaddingTop = UDim.new(0, 16)
	pad.PaddingLeft = UDim.new(0, 18)
	pad.PaddingRight = UDim.new(0, 18)
	pad.Parent = g
	local title = label(g, "🏆 TOP CLIMBERS", 0.1, GOLD, Enum.Font.GothamBlack)
	title.Size = UDim2.new(1, 0, 0, 50)
	boardList = Instance.new("Frame")
	boardList.BackgroundTransparency = 1
	boardList.Size = UDim2.new(1, 0, 1, -70)
	boardList.Position = UDim2.fromOffset(0, 62)
	boardList.Parent = g
	local l = Instance.new("UIListLayout")
	l.Padding = UDim.new(0, 6)
	l.SortOrder = Enum.SortOrder.LayoutOrder
	l.Parent = boardList
end

local nameCache: { [number]: string } = {}
local function refreshBoard()
	local ok, pages = pcall(function()
		return Veri.siralama():GetSortedAsync(false, 10)
	end)
	if not ok or not pages then
		return
	end
	local list = (pages :: any):GetCurrentPage()
	for _, c in boardList:GetChildren() do
		if c:IsA("TextLabel") then
			c:Destroy()
		end
	end
	for i, row in list do
		local id = tonumber(row.key) or 0
		local name = nameCache[id]
		if not name then
			local ok2, n = pcall(function()
				return Players:GetNameFromUserIdAsync(id)
			end)
			name = if ok2 and n then n else "Player"
			nameCache[id] = name
		end
		local t = Instance.new("TextLabel")
		t.Size = UDim2.new(1, 0, 0, 40)
		t.BackgroundColor3 = if i == 1 then Color3.fromRGB(90, 70, 20) elseif i <= 3 then Color3.fromRGB(50, 46, 70) else Color3.fromRGB(28, 28, 40)
		t.TextColor3 = if i == 1 then GOLD else Color3.new(1, 1, 1)
		t.Font = Enum.Font.GothamBold
		t.TextScaled = true
		t.TextXAlignment = Enum.TextXAlignment.Left
		t.Text = string.format("  #%d  %s  ·  %d wins", i, name or "Player", row.value)
		t.LayoutOrder = i
		local c = Instance.new("UICorner")
		c.CornerRadius = UDim.new(0, 8)
		c.Parent = t
		t.Parent = boardList
	end
end
task.spawn(function()
	while true do
		refreshBoard()
		task.wait(75)
	end
end)

-- snowfall over the whole map (one emitter, visible to everyone)
do
	local sky = part("SnowEmitter", Vector3.new(240, 1, 240), CFrame.new(0, TOP_Y + 40, 30), Color3.new(1, 1, 1), nil, lobby)
	sky.Transparency = 1
	sky.CanCollide = false
	sky.CanQuery = false
	local e = Instance.new("ParticleEmitter")
	e.Texture = "rbxasset://textures/particles/sparkles_main.dds"
	e.Rate = 120
	e.Lifetime = NumberRange.new(14, 18)
	e.Speed = NumberRange.new(9, 13)
	e.EmissionDirection = Enum.NormalId.Bottom
	e.SpreadAngle = Vector2.new(15, 15)
	e.Size = NumberSequence.new(0.35)
	e.LightEmission = 0.4
	e.Parent = sky
end

-- ------------------------------------------------------------------ floor builders
-- Each floor is built in local space: start (0, 0, +14), exit landing (0, 18, -14).
-- Floors are stacked with a 180° turn so one floor's exit is the next floor's start.
-- Rule: paths leave towards +x and arrive from +x (prevents head bumps between floors).

type Floor = { cf: CFrame, folder: Folder, color: Color3 }

local function block(f: Floor, name: string, x: number, top: number, z: number, sx: number, sz: number, color: Color3?, mat: Enum.Material?): Part
	return part(name, Vector3.new(sx, 1, sz), f.cf * CFrame.new(x, top - 0.5, z), color or f.color, mat or Enum.Material.SmoothPlastic, f.folder)
end

local function deadly(p: BasePart)
	p.Color = RED
	p.Material = Enum.Material.Neon
	CollectionService:AddTag(p, "TowerKill")
	table.insert(killers, p)
end

-- Spiral path: 1.5 turns, rising 18 studs. cb(i, x, top, z, angle).
local function spiral(steps: number, cb: (number, number, number, number, number) -> ())
	local a0, a1 = 0.7, 3 * math.pi - 0.7
	for i = 1, steps do
		local a = a0 + (a1 - a0) * (i - 1) / (steps - 1)
		local top = FLOOR_H * i / (steps + 1)
		cb(i, math.sin(a) * RADIUS, top, math.cos(a) * RADIUS, a)
	end
end

local function move(fn: (number) -> ())
	table.insert(movers, fn)
end

local BUILDERS: { { name: string, build: (Floor) -> () } } = {
	{
		name = "Rainbow Steps",
		build = function(f)
			spiral(12, function(i, x, top, z)
				block(f, "Step", x, top, z, 4.5, 4.5, Color3.fromHSV((i / 12) % 1, 0.6, 1), Enum.Material.Neon).Transparency = 0.1
			end)
		end,
	},
	{
		name = "Lava Strips",
		build = function(f)
			spiral(11, function(i, x, top, z, a)
				local b = block(f, "Stone", x, top, z, 5, 5, Color3.fromRGB(70, 60, 60), Enum.Material.Basalt)
				if i % 2 == 0 then
					local s = part("Lava", Vector3.new(1.8, 0.3, 5.02), b.CFrame * CFrame.Angles(0, a, 0) * CFrame.new(1.6, 0.62, 0), RED, Enum.Material.Neon, f.folder)
					deadly(s)
				end
			end)
		end,
	},
	{
		name = "Vanishing Glass",
		build = function(f)
			spiral(12, function(i, x, top, z)
				local b = block(f, "Glass", x, top, z, 4.5, 4.5, CYAN, Enum.Material.Glass)
				if i % 2 == 1 then
					local phase = (i % 4) * 0.8
					move(function(t)
						local on = ((t + phase) % 3.2) < 2.2
						local warn = ((t + phase) % 3.2) > 1.7 and on
						b.CanCollide = on
						b.Transparency = if not on then 0.88 elseif warn then 0.5 else 0.1
					end)
				end
			end)
		end,
	},
	{
		name = "Ice Rink",
		build = function(f)
			spiral(11, function(_, x, top, z, a)
				local b = block(f, "Ice", x, top, z, 5.5, 3.6, Color3.fromRGB(190, 230, 255), Enum.Material.Ice)
				b.CFrame = b.CFrame * CFrame.Angles(0, a, 0)
				b.CustomPhysicalProperties = PhysicalProperties.new(0.9, 0.02, 0, 100, 1)
			end)
		end,
	},
	{
		name = "Conveyor Chaos",
		build = function(f)
			spiral(11, function(i, x, top, z, a)
				local b = block(f, "Conveyor", x, top, z, 6, 4, Color3.fromRGB(60, 60, 70), Enum.Material.DiamondPlate)
				b.CFrame = b.CFrame * CFrame.Angles(0, a, 0)
				local dir = (f.cf - f.cf.Position):VectorToWorldSpace(Vector3.new(-math.cos(a), 0, math.sin(a)))
				b.AssemblyLinearVelocity = dir * (if i % 2 == 0 then 9 else -6)
				local arrow = part("Arrow", Vector3.new(1.2, 0.1, 2.6), b.CFrame * CFrame.new(0, 0.55, 0), if i % 2 == 0 then RED else Color3.fromRGB(80, 255, 140), Enum.Material.Neon, f.folder)
				arrow.CanCollide = false
			end)
		end,
	},
	{
		name = "Spinning Blades",
		build = function(f)
			spiral(12, function(_, x, top, z)
				block(f, "Step", x, top, z, 4.5, 4.5)
			end)
			part("Pillar", Vector3.new(4, FLOOR_H - 2, 4), f.cf * CFrame.new(0, FLOOR_H / 2 - 1, 0), Color3.fromRGB(30, 30, 40), Enum.Material.Metal, f.folder)
			for j, y in { 5.5, 12 } do
				local arm = part("Blade", Vector3.new(30, 0.8, 0.8), f.cf * CFrame.new(0, y, 0), RED, Enum.Material.Neon, f.folder)
				arm.CanCollide = false
				deadly(arm)
				local center = f.cf * CFrame.new(0, y, 0)
				local speed = if j == 1 then 0.9 else -1.15
				move(function(t)
					arm.CFrame = center * CFrame.Angles(0, t * speed, 0)
				end)
			end
		end,
	},
	{
		name = "Sliding Walls",
		build = function(f)
			spiral(11, function(_, x, top, z)
				block(f, "Step", x, top, z, 5, 5)
			end)
			for j, y in { 3.5, 9, 14.5 } do
				local w = part("Wall", Vector3.new(1.2, 3.2, 24), f.cf * CFrame.new(0, y, 0), RED, Enum.Material.Neon, f.folder)
				w.CanCollide = false
				w.Transparency = 0.2
				deadly(w)
				local phase = j * 1.7
				move(function(t)
					w.CFrame = f.cf * CFrame.new(math.sin(t * 0.8 + phase) * 17, y, 0)
				end)
			end
		end,
	},
	{
		name = "Tiny Tiles",
		build = function(f)
			spiral(13, function(i, x, top, z)
				block(f, "Tile", x, top, z, 2.2, 2.2, Color3.fromHSV(0.55 + i * 0.02, 0.7, 1), Enum.Material.Neon)
			end)
		end,
	},
	{
		name = "Bounce House",
		build = function(f)
			spiral(11, function(i, x, top, z)
				local b = block(f, "Pad", x, top, z, 5, 5)
				if i % 3 == 2 then
					b.Color = Color3.fromRGB(80, 255, 140)
					b.Material = Enum.Material.Neon
					b:SetAttribute("Ziplat", 60)
					CollectionService:AddTag(b, "TowerBounce")
				end
			end)
		end,
	},
	{
		name = "The Climb",
		build = function(f)
			block(f, "Step", 9, 1.5, 10, 5, 5)
			local truss = Instance.new("TrussPart")
			truss.Anchored = true
			truss.Size = Vector3.new(2, 12, 2)
			truss.CFrame = f.cf * CFrame.new(13, 6, 6)
			truss.Color = f.color
			truss.Parent = f.folder
			block(f, "Landing", 11, 12, 1, 6, 6)
			block(f, "Step", 9, 15, -7.5, 4, 4)
			deadly(block(f, "Trap", -8, 6, 0, 8, 8))
		end,
	},
	{
		name = "Tightrope",
		build = function(f)
			block(f, "Beam", 10.5, 0, 14, 11, 1.4)
			block(f, "Beam", 15, 3, 3, 1.4, 12)
			block(f, "Step", 10, 6.5, -6, 3, 3)
			block(f, "Beam", -1, 6.5, -6, 18, 1.4)
			block(f, "Step", -13, 10, -3, 3, 3)
			block(f, "Step", -13, 13.5, 4, 3, 3)
			block(f, "Beam", -0.5, 13.5, 4, 21, 1.4)
			block(f, "Step", 12, 15.5, -3, 3, 3)
			block(f, "Step", 8, 17, -8, 3, 3)
		end,
	},
	{
		name = "Pendulums",
		build = function(f)
			spiral(11, function(_, x, top, z)
				block(f, "Step", x, top, z, 5, 5, Color3.fromRGB(90, 80, 120), Enum.Material.Slate)
			end)
			for j = 0, 3 do
				local a = 1.2 + j * 1.9
				local pivot = f.cf * CFrame.new(math.sin(a) * RADIUS, FLOOR_H - 0.5, math.cos(a) * RADIUS)
				local ball = part("Pendulum", Vector3.new(3.5, 3.5, 3.5), pivot, RED, Enum.Material.Neon, f.folder)
				ball.Shape = Enum.PartType.Ball
				ball.CanCollide = false
				deadly(ball)
				local rope = part("Rope", Vector3.new(0.3, 10, 0.3), pivot, Color3.fromRGB(200, 200, 210), Enum.Material.Metal, f.folder)
				rope.CanCollide = false
				rope.CanQuery = false
				local len = 6 + (j % 2) * 3
				local phase = j * 1.3
				move(function(t)
					local swing = math.sin(t * 1.6 + phase) * math.rad(65)
					local rot = pivot * CFrame.Angles(0, a, 0) * CFrame.Angles(0, 0, swing)
					ball.CFrame = rot * CFrame.new(0, -len, 0)
					rope.Size = Vector3.new(0.3, len, 0.3)
					rope.CFrame = rot * CFrame.new(0, -len / 2, 0)
				end)
			end
		end,
	},
	{
		name = "Laser Grid",
		build = function(f)
			spiral(11, function(_, x, top, z)
				block(f, "Step", x, top, z, 5, 5, Color3.fromRGB(30, 30, 44), Enum.Material.Metal)
			end)
			for j, y in { 2.5, 6.5, 10.5, 14.5 } do
				local laser = part("Laser", Vector3.new(SHAFT - 4, 0.4, 0.4), f.cf * CFrame.new(0, y + 1.2, 0) * CFrame.Angles(0, j * 0.8, 0), RED, Enum.Material.Neon, f.folder)
				laser.CanCollide = false
				deadly(laser)
				local phase = j * 0.9
				local home = laser.CFrame
				move(function(t)
					local c = (t + phase) % 4
					if c < 2 then
						laser.Transparency = 0 -- on
						laser.CFrame = home
					elseif c < 3 then
						laser.Transparency = 1 -- off: move it far away so it cannot hurt
						laser.CFrame = home + Vector3.new(0, -5000, 0)
					else
						-- warning blink before turning on
						laser.Transparency = if math.floor(t * 10) % 2 == 0 then 0.7 else 1
						laser.CFrame = home + Vector3.new(0, -5000, 0)
					end
				end)
			end
		end,
	},
}

-- ------------------------------------------------------------------ build the tower
local function buildTower()
	round += 1
	firstFinisher = false
	if towerFolder then
		towerFolder:Destroy()
	end
	table.clear(killers)
	table.clear(movers)
	table.clear(coins)

	local tf = Instance.new("Folder")
	tf.Name = "Tower"
	local order = {}
	for i = 1, #BUILDERS do
		order[i] = i
	end
	local rng = Random.new()
	rng:Shuffle(order)
	local names = {}
	for i = 1, FLOORS do
		local b = BUILDERS[order[(i - 1) % #order + 1]]
		local ff = Instance.new("Folder")
		ff.Name = string.format("%02d_%s", i, b.name)
		ff.Parent = tf
		local f: Floor = {
			cf = CFrame.new(0, (i - 1) * FLOOR_H, 0) * CFrame.Angles(0, if i % 2 == 0 then math.pi else 0, 0),
			folder = ff,
			color = Color3.fromHSV((i / FLOORS * 0.75 + rng:NextNumber() * 0.1) % 1, 0.55, 1),
		}
		b.build(f)
		local landing = block(f, "Landing", 0, FLOOR_H, -14, 10, 8, Color3.fromRGB(50, 48, 70), Enum.Material.Marble)
		part("LandingEdge", Vector3.new(10.2, 0.2, 8.2), landing.CFrame * CFrame.new(0, -0.45, 0), f.color, Enum.Material.Neon, ff)
		-- a floating coin on every floor, above the spiral path
		local a = 0.7 + rng:NextNumber() * (3 * math.pi - 1.4)
		local coinTop = FLOOR_H * (a - 0.7) / (3 * math.pi - 1.4) * 0.9 + 3
		local coin = part("Coin", Vector3.new(0.5, 2.6, 2.6), f.cf * CFrame.new(math.sin(a) * RADIUS, coinTop, math.cos(a) * RADIUS), GOLD, Enum.Material.Neon, ff)
		coin.Shape = Enum.PartType.Cylinder
		coin.CanCollide = false
		coin.CanQuery = false
		light(coin, GOLD, 8, 1)
		CollectionService:AddTag(coin, "TowerCoin")
		local id = round .. "_" .. i
		coin:SetAttribute("CoinId", id)
		table.insert(coins, { part = coin, id = id })
		table.insert(names, b.name)
	end

	-- the finish: golden platform and arch next to the last landing
	local side = if FLOORS % 2 == 0 then 1 else -1
	local finish = part("Finish", Vector3.new(SHAFT - 2, 1, 8), CFrame.new(0, TOP_Y - 0.3, side * 17), GOLD, Enum.Material.Neon, tf)
	finish.Transparency = 0.1
	light(finish, GOLD, 60, 3)
	for _, x in { -9, 9 } do
		part("Arch", Vector3.new(1.5, 12, 1.5), CFrame.new(x, TOP_Y + 6, side * 17), GOLD, Enum.Material.Neon, tf)
	end
	local top = part("ArchTop", Vector3.new(19.5, 2.5, 1.5), CFrame.new(0, TOP_Y + 12, side * 17), GOLD, Enum.Material.Neon, tf)
	label(sign(top, if side == 1 then Enum.NormalId.Back else Enum.NormalId.Front, 20), "🏆 FINISH", 1, Color3.fromRGB(60, 30, 0), Enum.Font.GothamBlack)
	-- firework emitter (bursts when someone finishes)
	local fw = Instance.new("Attachment")
	fw.Name = "Fireworks"
	fw.Parent = top
	local e = Instance.new("ParticleEmitter")
	e.Name = "Burst"
	e.Texture = "rbxasset://textures/particles/sparkles_main.dds"
	e.Rate = 0
	e.Lifetime = NumberRange.new(1.2, 2)
	e.Speed = NumberRange.new(25, 45)
	e.SpreadAngle = Vector2.new(70, 70)
	e.Acceleration = Vector3.new(0, -25, 0)
	e.Drag = 1.5
	e.LightEmission = 1
	e.Size = NumberSequence.new({ NumberSequenceKeypoint.new(0, 1.2), NumberSequenceKeypoint.new(1, 0) })
	e.Color = ColorSequence.new({
		ColorSequenceKeypoint.new(0, GOLD),
		ColorSequenceKeypoint.new(0.5, Color3.fromRGB(255, 90, 160)),
		ColorSequenceKeypoint.new(1, CYAN),
	})
	e.Parent = fw
	-- 3D sounds at the top: rocket launch + bang for the fireworks (everyone nearby hears them)
	for name, id in { Rocket = 12222095, Cheer = 12222253 } do
		local s = Instance.new("Sound")
		s.Name = name
		s.SoundId = "rbxassetid://" .. id
		s.Volume = 1.2
		s.RollOffMaxDistance = 260
		s.RollOffMinDistance = 20
		s.Parent = top
	end

	tf.Parent = workspace
	towerFolder = tf
	roundStart = workspace:GetServerTimeNow()
	net:SetAttribute("Katlar", table.concat(names, "|"))
	net:SetAttribute("Round", round)
	net:SetAttribute("Bitis", roundStart + ROUND_TIME)
end

-- ------------------------------------------------------------------ players
type State = { round: number, best: number, finished: boolean, got: { [string]: boolean } }
local states: { [Player]: State } = {}

-- per-player progress, reset automatically when a new round starts
local function state(p: Player): State
	local s = states[p]
	if not s or s.round ~= round then
		s = { round = round, best = 0, finished = false, got = {} }
		states[p] = s
	end
	return s
end

Players.PlayerAdded:Connect(function(p)
	local ls = p:WaitForChild("leaderstats", 30)
	if ls and p.Parent then
		local fl = Instance.new("IntValue")
		fl.Name = "Floor"
		fl.Parent = ls
	end
end)
Players.PlayerRemoving:Connect(function(p)
	states[p] = nil
end)

local function floorStat(p: Player): IntValue?
	local ls = p:FindFirstChild("leaderstats")
	local v = ls and ls:FindFirstChild("Floor")
	return if v and v:IsA("IntValue") then v else nil
end

local function finish(p: Player, s: State)
	s.finished = true
	local secs = math.floor(workspace:GetServerTimeNow() - roundStart)
	local reward = 100 + math.max(0, math.floor((ROUND_TIME - secs) / 3))
	if not firstFinisher then
		firstFinisher = true
		reward += 50
	end
	local got = Veri.paraEkle(p, reward)
	Veri.degistir(p, function(pr)
		pr.wins += 1
		if pr.best == 0 or secs < pr.best then
			pr.best = secs
		end
	end)
	duyuru:FireAllClients("finish", p.DisplayName, secs, got)
	duyuru:FireClient(p, "reward", got, "Tower complete!")
	Veri.gorev(p, "finish", 1)
	local tf = towerFolder
	local fw = tf and tf:FindFirstChild("Burst", true)
	for _, name in { "Rocket", "Cheer" } do
		local s = tf and tf:FindFirstChild(name, true)
		if s and s:IsA("Sound") then
			s:Play()
		end
	end
	if fw and fw:IsA("ParticleEmitter") then
		fw:Emit(120)
		task.delay(0.4, function()
			if fw.Parent then
				fw:Emit(100)
			end
		end)
	end
end

local killParams = OverlapParams.new()
killParams.FilterType = Enum.RaycastFilterType.Include

local acc = 0
RunService.Heartbeat:Connect(function(dt)
	local t = workspace:GetServerTimeNow()
	for _, fn in movers do
		fn(t)
	end
	acc += dt
	if acc < 0.1 then
		return
	end
	acc = 0
	killParams.FilterDescendantsInstances = killers
	for _, p in Players:GetPlayers() do
		local c = p.Character
		local root = c and c:FindFirstChild("HumanoidRootPart")
		local h = c and c:FindFirstChildOfClass("Humanoid")
		if not (root and root:IsA("BasePart") and h and h.Health > 0) then
			continue
		end
		local pos = root.Position
		local s = state(p)
		-- deadly parts
		if #killers > 0 and #workspace:GetPartBoundsInBox(root.CFrame * CFrame.new(0, -0.9, 0), Vector3.new(2.6, 5.6, 2.6), killParams) > 0 then
			h.Health = 0
			continue
		end
		-- floor progress (coins only for the first time you reach a floor each round)
		local fl = math.clamp(math.floor((pos.Y - 1) / FLOOR_H) + 1, 1, FLOORS)
		local stat = floorStat(p)
		if stat and stat.Value ~= fl then
			stat.Value = fl
		end
		if fl > s.best and h.FloorMaterial ~= Enum.Material.Air then
			if s.best > 0 then
				local got = Veri.paraEkle(p, 5 * fl)
				duyuru:FireClient(p, "floor", fl, got)
				Veri.gorev(p, "floors", fl - s.best)
				Veri.gorev(p, "floor", fl)
			end
			s.best = fl
		end
		-- floating coins
		for _, co in coins do
			if not s.got[co.id] and (co.part.Position - pos).Magnitude < 4.5 then
				s.got[co.id] = true
				local got = Veri.paraEkle(p, 15)
				duyuru:FireClient(p, "coin", co.id, got)
				Veri.gorev(p, "coin", 1)
			end
		end
		-- finish
		if not s.finished and pos.Y > TOP_Y + 1.5 and pos.Y < TOP_Y + 10 and h.FloorMaterial ~= Enum.Material.Air then
			finish(p, s)
		end
	end
end)

-- ------------------------------------------------------------------ round loop
buildTower()
task.spawn(function()
	while true do
		task.wait(1)
		local left = (net:GetAttribute("Bitis") :: number) - workspace:GetServerTimeNow()
		if left <= 0 then
			for _, p in Players:GetPlayers() do
				Veri.gorev(p, "round", 1)
			end
			buildTower()
			duyuru:FireAllClients("round", round)
			for _, p in Players:GetPlayers() do
				local c = p.Character
				if c then
					c:PivotTo(CFrame.new(math.random(-5, 5), 4, 40 + math.random(-4, 4)))
				end
			end
		end
	end
end)

-- ------------------------------------------------------------------ lighting: winter night
Lighting.ClockTime = 20.5
Lighting.Brightness = 2
Lighting.Ambient = Color3.fromRGB(46, 42, 70)
Lighting.OutdoorAmbient = Color3.fromRGB(80, 74, 120)
Lighting.EnvironmentDiffuseScale = 0.6
Lighting.EnvironmentSpecularScale = 0.8
local sky = Instance.new("Sky")
sky.StarCount = 5000
sky.Parent = Lighting
local atmo = Instance.new("Atmosphere")
atmo.Density = 0.28
atmo.Color = Color3.fromRGB(120, 100, 200)
atmo.Decay = Color3.fromRGB(60, 40, 110)
atmo.Glare = 0.3
atmo.Haze = 1.2
atmo.Parent = Lighting
local bloom = Instance.new("BloomEffect")
bloom.Intensity = 0.8
bloom.Size = 26
bloom.Threshold = 1.5
bloom.Parent = Lighting
local cc = Instance.new("ColorCorrectionEffect")
cc.Contrast = 0.1
cc.Saturation = 0.18
cc.Parent = Lighting
local sun = Instance.new("SunRaysEffect")
sun.Intensity = 0.05
sun.Parent = Lighting

TweenService:Create(shaftFloor, TweenInfo.new(3, Enum.EasingStyle.Sine, Enum.EasingDirection.InOut, -1, true), {
	Color = Color3.fromRGB(30, 60, 90),
}):Play()
