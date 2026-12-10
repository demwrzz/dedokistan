--!strict
-- Sword combat (server). Owning a Forge weapon lets you eliminate other players, with a cooldown.
-- The client only says "I swung"; the server checks the weapon, cooldown, distance, facing,
-- safe zone and spawn protection, then picks the target itself.

local Players = game:GetService("Players")
local ReplicatedStorage = game:GetService("ReplicatedStorage")
local ServerScriptService = game:GetService("ServerScriptService")

local Katalog = require(ReplicatedStorage:WaitForChild("Katalog"))
local Silahlar = require(ReplicatedStorage:WaitForChild("Silahlar"))
local Veri = require(ServerScriptService:WaitForChild("Veri"))

local SHAFT = 44
local KILL_REWARD = 10

local net = Instance.new("Folder")
net.Name = "Combat"
local swing = Instance.new("RemoteEvent")
swing.Name = "Swing"
swing.Parent = net
local feed = Instance.new("RemoteEvent") -- server -> clients: kill feed + your cooldown
feed.Name = "Feed"
feed.Parent = net
net.Parent = ReplicatedStorage

local lastSwing: { [Player]: number } = {}
local spam: { [Player]: number } = {}

local function sound(parent: Instance, id: string, vol: number)
	local s = Instance.new("Sound")
	s.SoundId = id
	s.Volume = vol
	s.RollOffMaxDistance = 120
	s.Parent = parent
	s:Play()
	s.Ended:Once(function()
		s:Destroy()
	end)
end

-- PvP only inside the tower shaft; the lobby is a safe zone
local function inArena(pos: Vector3): boolean
	return math.abs(pos.X) < SHAFT / 2 and math.abs(pos.Z) < SHAFT / 2
end

local function rootOf(ch: Model?): (BasePart?, Humanoid?)
	if not ch then
		return nil, nil
	end
	local r = ch:FindFirstChild("HumanoidRootPart")
	local h = ch:FindFirstChildOfClass("Humanoid")
	if r and r:IsA("BasePart") and h and h.Health > 0 then
		return r, h
	end
	return nil, nil
end

-- ------------------------------------------------------------------ give the equipped weapon as a Tool
local function giveWeapon(p: Player)
	local pr = Veri.al(p)
	local ch = p.Character
	local backpack = p:FindFirstChildOfClass("Backpack")
	if not pr or not ch or not backpack then
		return
	end
	for _, where in { backpack, ch } do
		for _, t in where:GetChildren() do
			if t:IsA("Tool") and t:GetAttribute("WeaponId") then
				t:Destroy()
			end
		end
	end
	local id = pr.weapon
	local it = id and Katalog.byId[id]
	if not id or not it then
		return
	end
	local model = Silahlar.build(id)
	if not model then
		return
	end
	local tool = Instance.new("Tool")
	tool.Name = it.name
	tool.ToolTip = it.name .. " · " .. tostring(it.cooldown) .. "s cooldown"
	tool.CanBeDropped = false
	tool.RequiresHandle = true
	tool:SetAttribute("WeaponId", id)
	tool:SetAttribute("Cooldown", it.cooldown)
	-- hold the blade pointing forward and a bit up
	tool.Grip = CFrame.Angles(math.rad(60), 0, 0)
	Silahlar.weld(model)
	for _, d in model:GetChildren() do
		d.Parent = tool
	end
	model:Destroy()
	tool.Equipped:Connect(function()
		local h = tool:FindFirstChild("Handle")
		if h then
			sound(h, "rbxasset://sounds/unsheath.wav", 0.8)
		end
	end)
	tool.Parent = backpack
end

local function watch(p: Player)
	p.CharacterAdded:Connect(function()
		task.wait(0.5)
		giveWeapon(p)
	end)
	p:GetAttributeChangedSignal("Weapon"):Connect(function()
		giveWeapon(p)
	end)
	p:GetAttributeChangedSignal("ProfileReady"):Connect(function()
		giveWeapon(p)
	end)
end
Players.PlayerAdded:Connect(watch)
for _, p in Players:GetPlayers() do
	watch(p)
end
Players.PlayerRemoving:Connect(function(p)
	lastSwing[p] = nil
	spam[p] = nil
end)

-- ------------------------------------------------------------------ swings
swing.OnServerEvent:Connect(function(p: Player)
	-- crude flood guard (on top of the weapon cooldown)
	local now = os.clock()
	if spam[p] and now - spam[p] < 0.15 then
		return
	end
	spam[p] = now

	local ch = p.Character
	local root, hum = rootOf(ch)
	local pr = Veri.al(p)
	if not root or not hum or not ch or not pr or not pr.weapon then
		return
	end
	local tool = ch:FindFirstChildOfClass("Tool")
	if not tool or tool:GetAttribute("WeaponId") ~= pr.weapon then
		return
	end
	local it = Katalog.byId[pr.weapon]
	if not it or not it.cooldown or not it.range then
		return
	end
	local last = lastSwing[p] or 0
	if now - last < it.cooldown - 0.15 then
		feed:FireClient(p, "cooldown", it.cooldown - (now - last))
		return
	end
	lastSwing[p] = now
	feed:FireClient(p, "swung", it.cooldown)

	-- animation (the R6 Animate script plays a slash when it sees this) + sound
	local anim = Instance.new("StringValue")
	anim.Name = "toolanim"
	anim.Value = "Slash"
	anim.Parent = tool
	local handle = tool:FindFirstChild("Handle")
	if handle then
		sound(handle, "rbxasset://sounds/swordslash.wav", 0.9)
	end

	if not inArena(root.Position) or ch:FindFirstChildOfClass("ForceField") then
		return
	end

	-- find the closest valid target in front of you
	local look = root.CFrame.LookVector
	local best: Player? = nil
	local bestDist = math.huge
	for _, other in Players:GetPlayers() do
		if other ~= p then
			local orRoot, _ = rootOf(other.Character)
			if orRoot and other.Character and not other.Character:FindFirstChildOfClass("ForceField") and inArena(orRoot.Position) then
				local off = orRoot.Position - root.Position
				local dist = off.Magnitude
				local facing = dist < 4 or (off.Unit:Dot(look) > 0.35)
				if dist <= it.range and facing and dist < bestDist then
					best = other
					bestDist = dist
				end
			end
		end
	end
	if not best then
		return
	end
	local vRoot, vHum = rootOf(best.Character)
	if not vRoot or not vHum then
		return
	end
	-- the hit: knock them back, boom, eliminate
	vRoot.AssemblyLinearVelocity = (vRoot.Position - root.Position).Unit * 60 + Vector3.new(0, 40, 0)
	local boom = Instance.new("Explosion")
	boom.Position = vRoot.Position
	boom.BlastPressure = 0
	boom.BlastRadius = 2
	boom.DestroyJointRadiusPercent = 0
	boom.ExplosionType = Enum.ExplosionType.NoCraters
	boom.Parent = workspace
	sound(vRoot, "rbxasset://sounds/swordlunge.wav", 1)
	vHum.Health = 0

	local got = Veri.paraEkle(p, KILL_REWARD)
	Veri.degistir(p, function(x)
		x.kills += 1
	end)
	Veri.gorev(p, "kill", 1)
	feed:FireAllClients("kill", p.DisplayName, best.DisplayName, it.name, it.icon)
	feed:FireClient(p, "reward", got)
end)
