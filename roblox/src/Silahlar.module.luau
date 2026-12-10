--!strict
-- Weapon models, built from parts so the place stays a single file.
-- build(id) returns a Model whose PrimaryPart "Handle" is the grip (blade points up +Y).
-- Used by the server (inside a Tool) and by the Forge (3D preview in a ViewportFrame).

local Silahlar = {}

type Ctx = { model: Model, handle: BasePart }

local function c(r: number, g: number, b: number): Color3
	return Color3.fromRGB(r, g, b)
end

local function p(x: Ctx, name: string, size: Vector3, cf: CFrame, color: Color3, mat: Enum.Material, shape: Enum.PartType?): Part
	local q = Instance.new("Part")
	q.Name = name
	q.Size = size
	q.CFrame = x.handle.CFrame * cf
	q.Color = color
	q.Material = mat
	q.Shape = shape or Enum.PartType.Block
	q.CanCollide = false
	q.CanTouch = false
	q.CanQuery = false
	q.Massless = true
	q.TopSurface = Enum.SurfaceType.Smooth
	q.BottomSurface = Enum.SurfaceType.Smooth
	q.Parent = x.model
	return q
end

local function ball(x: Ctx, name: string, d: number, pos: Vector3, color: Color3, mat: Enum.Material): Part
	return p(x, name, Vector3.new(d, d, d), CFrame.new(pos), color, mat, Enum.PartType.Ball)
end

-- flat disc lying in the XZ plane (cylinder axis is X, so rotate it upright)
local function disc(x: Ctx, name: string, d: number, thick: number, y: number, color: Color3, mat: Enum.Material): Part
	return p(x, name, Vector3.new(thick, d, d), CFrame.new(0, y, 0) * CFrame.Angles(0, 0, math.rad(90)), color, mat, Enum.PartType.Cylinder)
end

-- diamond tip: a square turned 45° on top of a blade
local function tip(x: Ctx, w: number, thick: number, y: number, color: Color3, mat: Enum.Material): Part
	local s = w / math.sqrt(2)
	return p(x, "Tip", Vector3.new(s, s, thick), CFrame.new(0, y, 0) * CFrame.Angles(0, 0, math.rad(45)), color, mat)
end

local function particles(at: BasePart, tex: string, color: Color3, rate: number, size: number, speed: number, accel: Vector3)
	local e = Instance.new("ParticleEmitter")
	e.Texture = tex
	e.Rate = rate
	e.Lifetime = NumberRange.new(0.4, 0.9)
	e.Speed = NumberRange.new(speed * 0.5, speed)
	e.SpreadAngle = Vector2.new(180, 180)
	e.Acceleration = accel
	e.LightEmission = 1
	e.Color = ColorSequence.new(color)
	e.Size = NumberSequence.new({ NumberSequenceKeypoint.new(0, size), NumberSequenceKeypoint.new(1, 0) })
	e.Transparency = NumberSequence.new({ NumberSequenceKeypoint.new(0, 0.1), NumberSequenceKeypoint.new(1, 1) })
	e.Parent = at
end

local function glow(at: BasePart, color: Color3, range: number)
	local l = Instance.new("PointLight")
	l.Color = color
	l.Range = range
	l.Brightness = 1.5
	l.Parent = at
end

-- swing trail between blade base and tip
local function trail(x: Ctx, base: number, top: number, a: Color3, b: Color3)
	local a0 = Instance.new("Attachment")
	a0.Name = "TrailBase"
	a0.Position = Vector3.new(0, base, 0)
	a0.Parent = x.handle
	local a1 = Instance.new("Attachment")
	a1.Name = "TrailTip"
	a1.Position = Vector3.new(0, top, 0)
	a1.Parent = x.handle
	local t = Instance.new("Trail")
	t.Name = "SwingTrail"
	t.Attachment0 = a0
	t.Attachment1 = a1
	t.Lifetime = 0.25
	t.LightEmission = 1
	t.Color = ColorSequence.new(a, b)
	t.Transparency = NumberSequence.new({ NumberSequenceKeypoint.new(0, 0.2), NumberSequenceKeypoint.new(1, 1) })
	t.Parent = x.handle
end

local SPARK = "rbxasset://textures/particles/sparkles_main.dds"
local FIRE = "rbxasset://textures/particles/fire_main.dds"
local SMOKE = "rbxasset://textures/particles/smoke_main.dds"

local function grip(x: Ctx, color: Color3, wrap: Color3)
	-- the Handle itself is the grip; add wraps and a pommel
	for i = -2, 2 do
		p(x, "Wrap", Vector3.new(0.42, 0.12, 0.42), CFrame.new(0, i * 0.26, 0) * CFrame.Angles(0, math.rad(45), 0), wrap, Enum.Material.Fabric)
	end
	local _ = color
end

local BUILD: { [string]: (Ctx) -> () } = {}

BUILD.w_huzurlus = function(x)
	grip(x, c(45, 32, 26), c(230, 200, 120))
	ball(x, "Pommel", 0.55, Vector3.new(0, -0.8, 0), c(255, 205, 80), Enum.Material.Metal)
	ball(x, "PommelGem", 0.3, Vector3.new(0, -1.05, 0), c(80, 230, 255), Enum.Material.Neon)
	p(x, "Guard", Vector3.new(2.1, 0.28, 0.45), CFrame.new(0, 0.75, 0), c(255, 205, 80), Enum.Material.Metal)
	for _, s in { -1, 1 } do
		ball(x, "GuardEnd", 0.42, Vector3.new(s * 1.08, 0.82, 0), c(255, 220, 120), Enum.Material.Metal)
		p(x, "GuardWing", Vector3.new(0.5, 0.18, 0.3), CFrame.new(s * 0.75, 0.95, 0) * CFrame.Angles(0, 0, math.rad(s * 25)), c(255, 225, 140), Enum.Material.Metal)
	end
	p(x, "GuardGem", Vector3.new(0.42, 0.42, 0.55), CFrame.new(0, 0.75, 0) * CFrame.Angles(0, 0, math.rad(45)), c(80, 230, 255), Enum.Material.Neon)
	local blade = p(x, "Blade", Vector3.new(0.52, 4.3, 0.12), CFrame.new(0, 3.05, 0), c(240, 248, 255), Enum.Material.Metal)
	blade.Reflectance = 0.35
	for _, s in { -1, 1 } do
		p(x, "Edge", Vector3.new(0.07, 4.2, 0.14), CFrame.new(s * 0.27, 3.05, 0), c(120, 240, 255), Enum.Material.Neon)
	end
	p(x, "Fuller", Vector3.new(0.1, 3.4, 0.14), CFrame.new(0, 2.8, 0), c(160, 245, 255), Enum.Material.Neon).Transparency = 0.25
	tip(x, 0.52, 0.12, 5.2, c(240, 248, 255), Enum.Material.Metal)
	particles(blade, SPARK, c(160, 245, 255), 8, 0.35, 1.5, Vector3.new(0, 1, 0))
	glow(blade, c(120, 240, 255), 8)
	trail(x, 1.2, 5.3, c(255, 255, 255), c(80, 230, 255))
end

BUILD.w_emox = function(x)
	local BLACK = c(18, 12, 22)
	local PINK = c(255, 60, 200)
	p(x, "Shaft", Vector3.new(0.24, 5.4, 0.24), CFrame.new(0, 2.1, 0), BLACK, Enum.Material.Metal)
	for _, y in { -0.6, 1.4, 3.2, 4.7 } do
		p(x, "Ring", Vector3.new(0.34, 0.12, 0.34), CFrame.new(0, y, 0), PINK, Enum.Material.Neon)
	end
	p(x, "Spike", Vector3.new(0.18, 0.5, 0.18), CFrame.new(0, -0.95, 0) * CFrame.Angles(0, math.rad(45), 0), PINK, Enum.Material.Neon)
	ball(x, "Skull", 0.6, Vector3.new(0, 4.95, 0), c(235, 230, 240), Enum.Material.SmoothPlastic)
	for _, s in { -1, 1 } do
		ball(x, "Eye", 0.16, Vector3.new(s * 0.12, 5.0, -0.27), PINK, Enum.Material.Neon)
	end
	-- curved blade: segments along an arc, growing thinner towards the point
	local center = Vector3.new(0, 3.0, 0)
	local R = 2.1
	local n = 9
	for k = 0, n - 1 do
		local th = math.rad(95 - k * 10)
		local pos = center + Vector3.new(0, math.sin(th) * R, -math.cos(th) * R)
		local h = 0.95 - k * 0.09
		local seg = p(x, "Blade", Vector3.new(0.12, h, 0.5), CFrame.new(pos) * CFrame.Angles(th - math.rad(90), 0, 0) * CFrame.new(0, -h / 2 + 0.15, 0), BLACK, Enum.Material.Metal)
		seg.Reflectance = 0.15
		p(x, "BladeEdge", Vector3.new(0.14, 0.09, 0.52), seg.CFrame * CFrame.new(0, -h / 2, 0), PINK, Enum.Material.Neon)
	end
	local tipPart = ball(x, "Point", 0.22, center + Vector3.new(0, math.sin(math.rad(5)) * R - 0.4, -math.cos(math.rad(5)) * R), PINK, Enum.Material.Neon)
	particles(tipPart, SPARK, PINK, 10, 0.4, 1, Vector3.new(0, -2, 0))
	glow(tipPart, PINK, 10)
	trail(x, 3, 5.6, PINK, c(60, 0, 80))
end

BUILD.w_frostbite = function(x)
	grip(x, c(240, 240, 255), c(70, 140, 230))
	disc(x, "Tsuba", 1.05, 0.14, 0.78, c(150, 220, 255), Enum.Material.Glass)
	disc(x, "TsubaRim", 1.15, 0.08, 0.78, c(230, 250, 255), Enum.Material.Neon)
	ball(x, "Pommel", 0.42, Vector3.new(0, -0.75, 0), c(150, 220, 255), Enum.Material.Glass)
	local blade = p(x, "Blade", Vector3.new(0.34, 4.7, 0.1), CFrame.new(0, 3.2, 0), c(185, 230, 255), Enum.Material.Ice)
	blade.Transparency = 0.15
	p(x, "Edge", Vector3.new(0.06, 4.6, 0.12), CFrame.new(0.18, 3.2, 0), c(240, 255, 255), Enum.Material.Neon)
	tip(x, 0.34, 0.1, 5.55, c(220, 245, 255), Enum.Material.Ice)
	for i = 0, 3 do
		local y = 1.8 + i * 0.9
		p(x, "Crystal", Vector3.new(0.18, 0.5, 0.18), CFrame.new(-0.2, y, 0) * CFrame.Angles(0, 0, math.rad(35 + i * 8)), c(200, 240, 255), Enum.Material.Glass).Transparency = 0.2
	end
	particles(blade, SPARK, c(220, 245, 255), 10, 0.25, 1, Vector3.new(0, -3, 0))
	glow(blade, c(150, 220, 255), 8)
	trail(x, 1.2, 5.6, c(255, 255, 255), c(60, 150, 255))
end

BUILD.w_inferno = function(x)
	grip(x, c(30, 25, 25), c(120, 30, 20))
	ball(x, "Pommel", 0.5, Vector3.new(0, -0.8, 0), c(60, 50, 50), Enum.Material.CorrodedMetal)
	p(x, "Guard", Vector3.new(1.5, 0.4, 0.55), CFrame.new(0.2, 0.8, 0), c(55, 45, 45), Enum.Material.CorrodedMetal)
	local blade = p(x, "Blade", Vector3.new(1.4, 3.3, 0.16), CFrame.new(0.35, 2.65, 0), c(60, 55, 58), Enum.Material.Metal)
	p(x, "Spine", Vector3.new(0.2, 3.3, 0.22), CFrame.new(-0.3, 2.65, 0), c(35, 30, 32), Enum.Material.Metal)
	p(x, "Edge", Vector3.new(0.16, 3.4, 0.2), CFrame.new(1.08, 2.65, 0), c(255, 130, 20), Enum.Material.Neon)
	p(x, "TopCut", Vector3.new(1.6, 0.3, 0.17), CFrame.new(0.4, 4.35, 0) * CFrame.Angles(0, 0, math.rad(-12)), c(255, 90, 10), Enum.Material.Neon)
	for i = 0, 2 do
		disc(x, "Hole", 0.28, 0.18, 0, c(255, 170, 40), Enum.Material.Neon).CFrame = blade.CFrame * CFrame.new(-0.05, -0.9 + i * 0.9, 0) * CFrame.Angles(0, math.rad(90), 0)
	end
	particles(blade, FIRE, c(255, 140, 30), 22, 0.9, 2, Vector3.new(0, 4, 0))
	glow(blade, c(255, 120, 30), 12)
	trail(x, 1.2, 4.4, c(255, 220, 80), c(200, 30, 10))
end

BUILD.w_voidreaper = function(x)
	local VOID = c(15, 10, 28)
	local PURPLE = c(170, 80, 255)
	grip(x, VOID, c(90, 40, 160))
	ball(x, "Pommel", 0.55, Vector3.new(0, -0.82, 0), PURPLE, Enum.Material.Neon)
	p(x, "Guard", Vector3.new(1.2, 0.35, 0.5), CFrame.new(0, 0.8, 0), VOID, Enum.Material.Slate)
	for _, s in { -1, 1 } do
		p(x, "Wing", Vector3.new(1.1, 0.22, 0.3), CFrame.new(s * 0.95, 1.05, 0) * CFrame.Angles(0, 0, math.rad(s * 35)), VOID, Enum.Material.Slate)
		p(x, "WingGlow", Vector3.new(1.0, 0.07, 0.32), CFrame.new(s * 0.95, 1.18, 0) * CFrame.Angles(0, 0, math.rad(s * 35)), PURPLE, Enum.Material.Neon)
	end
	local blade = p(x, "Blade", Vector3.new(0.75, 5, 0.15), CFrame.new(0, 3.45, 0), VOID, Enum.Material.Slate)
	for _, s in { -1, 1 } do
		p(x, "Edge", Vector3.new(0.07, 4.9, 0.17), CFrame.new(s * 0.38, 3.45, 0), PURPLE, Enum.Material.Neon)
	end
	for i = 0, 5 do
		p(x, "Rune", Vector3.new(0.18, 0.18, 0.17), CFrame.new(0, 1.5 + i * 0.7, 0) * CFrame.Angles(0, 0, math.rad(45)), PURPLE, Enum.Material.Neon)
	end
	tip(x, 0.75, 0.15, 5.95, VOID, Enum.Material.Slate)
	particles(blade, SMOKE, PURPLE, 14, 1.1, 0.8, Vector3.new(0, 1, 0))
	glow(blade, PURPLE, 12)
	trail(x, 1.2, 6.1, PURPLE, c(10, 0, 30))
end

BUILD.w_celestial = function(x)
	local GOLD = c(255, 205, 70)
	grip(x, c(250, 250, 255), GOLD)
	ball(x, "Pommel", 0.5, Vector3.new(0, -0.8, 0), GOLD, Enum.Material.Neon)
	disc(x, "Halo", 1.5, 0.1, 0.85, GOLD, Enum.Material.Neon)
	disc(x, "HaloInner", 1.1, 0.14, 0.85, c(255, 250, 230), Enum.Material.Glass)
	for i = 0, 3 do
		local a = math.rad(i * 90 + 45)
		p(x, "Ray", Vector3.new(0.12, 0.12, 0.9), CFrame.new(math.cos(a) * 0.95, 0.85, math.sin(a) * 0.95) * CFrame.Angles(0, -a + math.rad(90), 0), GOLD, Enum.Material.Neon)
	end
	local blade = p(x, "Blade", Vector3.new(0.48, 4.8, 0.1), CFrame.new(0, 3.3, 0), c(255, 252, 235), Enum.Material.Neon)
	for _, s in { -1, 1 } do
		p(x, "Edge", Vector3.new(0.06, 4.7, 0.12), CFrame.new(s * 0.25, 3.3, 0), GOLD, Enum.Material.Neon)
	end
	tip(x, 0.48, 0.1, 5.7, c(255, 252, 235), Enum.Material.Neon)
	ball(x, "Star", 0.35, Vector3.new(0, 6.15, 0), GOLD, Enum.Material.Neon)
	particles(blade, SPARK, GOLD, 16, 0.45, 2, Vector3.new(0, 2, 0))
	glow(blade, c(255, 230, 150), 14)
	trail(x, 1.2, 5.9, c(255, 255, 255), GOLD)
end

BUILD.w_thunderfang = function(x)
	local Y = c(255, 230, 60)
	grip(x, c(40, 40, 50), c(255, 200, 30))
	ball(x, "Pommel", 0.4, Vector3.new(0, -0.72, 0), Y, Enum.Material.Neon)
	p(x, "Guard", Vector3.new(1.1, 0.22, 0.35), CFrame.new(0, 0.72, 0), c(60, 60, 70), Enum.Material.Metal)
	-- zig-zag lightning blade
	local parts = {
		{ 0.0, 1.25, 15 },
		{ 0.08, 1.95, -20 },
		{ -0.02, 2.6, 15 },
	}
	local last: Part? = nil
	for _, s in parts do
		last = p(x, "Blade", Vector3.new(0.4, 0.8, 0.1), CFrame.new(s[1], s[2], 0) * CFrame.Angles(0, 0, math.rad(s[3])), Y, Enum.Material.Neon)
	end
	tip(x, 0.4, 0.1, 3.05, Y, Enum.Material.Neon)
	if last then
		particles(last, SPARK, c(255, 255, 180), 18, 0.3, 4, Vector3.new())
		glow(last, Y, 8)
	end
	trail(x, 0.9, 3.1, c(255, 255, 255), c(255, 170, 20))
end

function Silahlar.build(id: string): Model?
	local f = BUILD[id]
	if not f then
		return nil
	end
	local m = Instance.new("Model")
	m.Name = id
	local h = Instance.new("Part")
	h.Name = "Handle"
	h.Size = Vector3.new(0.34, 1.35, 0.34)
	h.CFrame = CFrame.new()
	h.Color = Color3.fromRGB(40, 30, 28)
	h.Material = Enum.Material.Wood
	h.CanCollide = false
	h.CanTouch = false
	h.CanQuery = false
	h.Massless = true
	h.Parent = m
	m.PrimaryPart = h
	f({ model = m, handle = h })
	return m
end

-- Weld every part to the Handle (for tools). Call after build().
function Silahlar.weld(m: Model)
	local h = m.PrimaryPart
	if not h then
		return
	end
	for _, d in m:GetDescendants() do
		if d:IsA("BasePart") and d ~= h then
			local w = Instance.new("WeldConstraint")
			w.Part0 = h
			w.Part1 = d
			w.Parent = d
			d.Anchored = false
		end
	end
	h.Anchored = false
end

return Silahlar
